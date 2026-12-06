import type { EmergencyContact, EmergencyInfo, UserProfile } from '@/data/records';

// Profile and emergency-info helpers. Pure and tested. PHI: never log what goes through here.

/** "YYYY-MM-DD" in the phone's local calendar (a birthday has no time zone). */
export function toBirthDate(date: Date) {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** The stored birthday as a local Date at midnight, or undefined if it is not a real date. */
export function fromBirthDate(value: string | undefined): Date | undefined {
  const m = value?.match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!m) return undefined;
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const date = new Date(y, mo - 1, d);
  return date.getFullYear() === y && date.getMonth() === mo - 1 && date.getDate() === d ? date : undefined;
}

/** Whole years on `now`. Undefined when there is no valid birthday. */
export function ageOn(birthDate: string | undefined, now: Date): number | undefined {
  const b = fromBirthDate(birthDate);
  if (!b) return undefined;
  let age = now.getFullYear() - b.getFullYear();
  const beforeBirthday = now.getMonth() < b.getMonth() || (now.getMonth() === b.getMonth() && now.getDate() < b.getDate());
  if (beforeBirthday) age--;
  return age;
}

/** Oldest birthday the form accepts (120 years back). */
export function earliestBirthDate(now: Date) {
  return new Date(now.getFullYear() - 120, now.getMonth(), now.getDate());
}

/** An error to show, or undefined when the birthday is fine (not in the future, not over 120 years ago). */
export function birthDateError(birthDate: string | undefined, now: Date): string | undefined {
  if (!birthDate) return undefined;
  const b = fromBirthDate(birthDate);
  if (!b) return 'Choose a real date';
  if (b > now) return 'Your birthday cannot be in the future';
  if (b < earliestBirthDate(now)) return 'Check the year';
  return undefined;
}

/** "March 4, 1956". Months spelled out so day and month are never mixed up. */
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
export function formatBirthDate(birthDate: string | undefined) {
  const b = fromBirthDate(birthDate);
  return b ? `${MONTHS[b.getMonth()]} ${b.getDate()}, ${b.getFullYear()}` : undefined;
}

export const SEX_LABEL: Record<NonNullable<UserProfile['sex']>, string> = {
  female: 'Female',
  male: 'Male',
  other: 'Another option',
};

/** The second line on the Profile card, e.g. "72 years old · reyjoy@…". */
export function profileSummary(profile: Pick<UserProfile, 'birthDate'> | undefined, email: string | undefined, now: Date) {
  const age = ageOn(profile?.birthDate, now);
  return [age !== undefined ? `${age} years old` : undefined, email].filter(Boolean).join(' · ') || 'Signed in';
}

// ---------- emergency contacts ----------

export const MAX_CONTACTS = 10;

/** Digits with an optional leading +, spaces and dashes removed: what the dialer gets. */
export function dialable(phone: string) {
  const trimmed = phone.trim();
  return (trimmed.startsWith('+') ? '+' : '') + trimmed.replace(/\D/g, '');
}

export type ContactErrors = { name?: string; phone?: string };

/** Errors per field; empty when the contact can be saved. Relation is optional. */
export function contactErrors(c: { name: string; phone: string }): ContactErrors {
  const errors: ContactErrors = {};
  if (!c.name.trim()) errors.name = 'Enter a name';
  const digits = dialable(c.phone).replace('+', '');
  if (!c.phone.trim()) errors.phone = 'Enter a phone number';
  else if (digits.length < 3 || digits.length > 15 || /[^\d\s+()-]/.test(c.phone)) errors.phone = 'Use numbers only, like 0917 123 4567';
  return errors;
}

/** The contact as saved: trimmed text, short relation. */
export function cleanContact(c: EmergencyContact): EmergencyContact {
  return { name: c.name.trim().slice(0, 60), relation: c.relation.trim().slice(0, 40), phone: c.phone.trim().slice(0, 30) };
}

/**
 * The whole emergency map to write (Firestore replaces it), without empty optional fields.
 * `index` = the contact being edited; undefined adds a new one; `contact` null removes it.
 */
export function withContact(info: EmergencyInfo | undefined, index: number | undefined, contact: EmergencyContact | null): EmergencyInfo {
  const contacts = [...(info?.contacts ?? [])];
  if (index === undefined) {
    if (contact) contacts.push(cleanContact(contact));
  } else if (contact) {
    contacts[index] = cleanContact(contact);
  } else {
    contacts.splice(index, 1);
  }
  return compactEmergency({ ...info, contacts: contacts.slice(0, MAX_CONTACTS) });
}

/** Same as withContact, for the medical info fields. Blank text removes the field. */
export function withMedicalInfo(
  info: EmergencyInfo | undefined,
  medical: { allergies: string; conditions: string; bloodType: string },
): EmergencyInfo {
  return compactEmergency({
    contacts: info?.contacts ?? [],
    allergies: medical.allergies.trim().slice(0, 500),
    conditions: medical.conditions.trim().slice(0, 500),
    bloodType: medical.bloodType.trim().slice(0, 5),
  });
}

/** Firestore rejects undefined values, so leave out empty optional fields. */
function compactEmergency(e: EmergencyInfo): EmergencyInfo {
  const out: EmergencyInfo = { contacts: e.contacts };
  if (e.allergies) out.allergies = e.allergies;
  if (e.conditions) out.conditions = e.conditions;
  if (e.bloodType) out.bloodType = e.bloodType;
  return out;
}

export const BLOOD_TYPES = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'];

/**
 * The message the user can send or read out in an emergency. Only what they chose to add; no medicines or
 * readings. Preview only: Renoko never sends it by itself.
 */
export function emergencyText(firstName: string | undefined, info: EmergencyInfo | undefined, number: string) {
  const lines = [`This is ${firstName ?? 'a Renoko user'}. I need help. Please call ${number} or come to me.`];
  if (info?.allergies) lines.push(`Allergies: ${info.allergies}`);
  if (info?.conditions) lines.push(`Conditions: ${info.conditions}`);
  if (info?.bloodType) lines.push(`Blood type: ${info.bloodType}`);
  return lines.join('\n');
}
