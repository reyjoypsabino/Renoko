// Renoko Plus plans from Figma "profile / plus (yearly|monthly)" (71:2, 71:76).
// Display prices only. PLANNED: read localized prices from the App Store / Google Play products; the store
// shows the final price before the user pays.

export type PlanId = 'yearly' | 'monthly';

export const PRICES = { yearly: 1590, monthly: 199 } as const;
const CURRENCY = '₱';

/** "₱1,590" or "₱132.50" (cents only when needed). */
export function formatPeso(amount: number) {
  const whole = Number.isInteger(amount);
  const [int, dec] = amount.toFixed(whole ? 0 : 2).split('.');
  return `${CURRENCY}${int.replace(/\B(?=(\d{3})+(?!\d))/g, ',')}${dec ? `.${dec}` : ''}`;
}

/** Whole-percent saving of yearly vs. 12 monthly payments, rounded down so we never overstate it. */
export function yearlySavingPercent(yearly: number = PRICES.yearly, monthly: number = PRICES.monthly) {
  return Math.floor((1 - yearly / (monthly * 12)) * 100);
}

export function yearlyPerMonth(yearly: number = PRICES.yearly) {
  return Math.round((yearly / 12) * 100) / 100;
}

export type Plan = { id: PlanId; title: string; detail: string; cta: string; tag?: string };

export const plans: Plan[] = [
  {
    id: 'yearly',
    title: `${formatPeso(PRICES.yearly)} per year`,
    detail: `Save ${yearlySavingPercent()}%. That is ${formatPeso(yearlyPerMonth())} a month.`,
    cta: `Subscribe for ${formatPeso(PRICES.yearly)} a year`,
    tag: 'Best value',
  },
  {
    id: 'monthly',
    title: `${formatPeso(PRICES.monthly)} per month`,
    detail: 'Pay month by month.',
    cta: `Subscribe for ${formatPeso(PRICES.monthly)} a month`,
  },
];

/** Free vs. Plus. Emergency help is free on both, always. */
export const comparison: { feature: string; free: string; plus: string }[] = [
  { feature: 'Emergency help', free: 'Yes', plus: 'Yes' },
  { feature: 'Reminders', free: '2', plus: 'Unlimited' },
  { feature: 'Check-ups and vitals', free: 'Yes', plus: 'Yes' },
  { feature: 'Prescription scanning', free: 'No', plus: 'Yes' },
  { feature: 'AI chat', free: 'No', plus: 'Yes' },
  { feature: 'People you manage', free: 'Just you', plus: 'Up to 5' },
];
