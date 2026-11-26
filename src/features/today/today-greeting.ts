import type { Dose } from '@/data/types';

// Words for the mascot banner at the top of Today. Pure and tested. It only describes what the user
// recorded; it never judges doses or gives advice.

export function greetingTitle(now: Date, firstName?: string) {
  const h = now.getHours();
  const part = h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
  const name = firstName?.trim();
  return name ? `${part}, ${name}` : part;
}

export function greetingText(doses: Dose[], hasMedicines: boolean) {
  if (!hasMedicines) return 'Add your medicines and Renoko will plan your day with you.';
  if (doses.length === 0) return 'No medicines are due today.';
  const taken = doses.filter((d) => d.state === 'taken').length;
  if (taken === doses.length) return `All ${doses.length} doses taken today. Well done!`;
  const word = doses.length === 1 ? 'dose' : 'doses';
  return `${taken} of ${doses.length} ${word} taken today.`;
}
