/**
 * The name and letter shown for the signed-in person, the same on every screen.
 * The first name if they gave one; otherwise "Me", with the first letter of their email.
 */
export function displayName(firstName?: string, email?: string | null) {
  const name = firstName?.trim() || 'Me';
  const initial = (firstName?.trim()?.[0] ?? email?.trim()?.[0] ?? 'M').toUpperCase();
  return { name, initial };
}
