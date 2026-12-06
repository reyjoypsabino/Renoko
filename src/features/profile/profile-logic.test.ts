import { describe, expect, it } from '@jest/globals';

import {
  ageOn,
  birthDateError,
  contactErrors,
  dialable,
  emergencyText,
  formatBirthDate,
  fromBirthDate,
  profileSummary,
  toBirthDate,
  withContact,
  withMedicalInfo,
} from './profile-logic';

// Synthetic people only.
const now = new Date(2026, 11, 5, 10, 0);

describe('birthday and age', () => {
  it('round-trips a local date', () => {
    expect(toBirthDate(new Date(1956, 2, 4))).toBe('1956-03-04');
    expect(fromBirthDate('1956-03-04')?.getDate()).toBe(4);
  });

  it('rejects dates that do not exist', () => {
    expect(fromBirthDate('2023-02-30')).toBeUndefined();
    expect(fromBirthDate('1956-3-4')).toBeUndefined();
    expect(fromBirthDate(undefined)).toBeUndefined();
  });

  it('counts whole years, one less before the birthday', () => {
    expect(ageOn('1956-12-05', now)).toBe(70);
    expect(ageOn('1956-12-06', now)).toBe(69);
    expect(ageOn('1956-03-04', now)).toBe(70);
    expect(ageOn(undefined, now)).toBeUndefined();
  });

  it('handles a February 29 birthday', () => {
    expect(ageOn('2000-02-29', new Date(2025, 1, 28))).toBe(24);
    expect(ageOn('2000-02-29', new Date(2025, 2, 1))).toBe(25);
  });

  it('refuses future and impossible birthdays', () => {
    expect(birthDateError('2027-01-01', now)).toBe('Your birthday cannot be in the future');
    expect(birthDateError('1890-01-01', now)).toBe('Check the year');
    expect(birthDateError('1956-03-04', now)).toBeUndefined();
    expect(birthDateError(undefined, now)).toBeUndefined();
  });

  it('spells out the month', () => {
    expect(formatBirthDate('1956-03-04')).toBe('March 4, 1956');
    expect(formatBirthDate(undefined)).toBeUndefined();
  });

  it('builds the profile card line', () => {
    expect(profileSummary({ birthDate: '1956-03-04' }, 'test@example.com', now)).toBe('70 years old · test@example.com');
    expect(profileSummary({}, 'test@example.com', now)).toBe('test@example.com');
    expect(profileSummary(undefined, undefined, now)).toBe('Signed in');
  });
});

describe('emergency contacts', () => {
  const ana = { name: 'Ana Test', relation: 'Daughter', phone: '0917 000 0001' };
  const ben = { name: 'Ben Test', relation: 'Neighbor', phone: '+63 917 000 0002' };

  it('keeps only what the dialer needs', () => {
    expect(dialable(' +63 917-000-0002 ')).toBe('+639170000002');
    expect(dialable('(02) 8000 0000')).toBe('0280000000');
  });

  it('needs a name and a usable number; relation is optional', () => {
    expect(contactErrors({ name: '', phone: '' })).toEqual({ name: 'Enter a name', phone: 'Enter a phone number' });
    expect(contactErrors({ name: 'Ana', phone: 'call me' }).phone).toBe('Use numbers only, like 0917 123 4567');
    expect(contactErrors({ name: 'Ana', phone: '12' }).phone).toBeDefined();
    expect(contactErrors({ name: 'Ana', phone: '0917 000 0001' })).toEqual({});
    expect(contactErrors({ name: 'Ana', phone: '911' })).toEqual({});
  });

  it('adds, edits and removes, trimming text', () => {
    const added = withContact(undefined, undefined, { ...ana, name: '  Ana Test  ' });
    expect(added.contacts).toEqual([ana]);
    const two = withContact(added, undefined, ben);
    expect(two.contacts.map((c) => c.name)).toEqual(['Ana Test', 'Ben Test']);
    const edited = withContact(two, 0, { ...ana, relation: 'Sister' });
    expect(edited.contacts[0].relation).toBe('Sister');
    expect(withContact(edited, 0, null).contacts).toEqual([ben]);
  });

  it('keeps medical info and never writes empty fields', () => {
    const info = { contacts: [ana], allergies: 'Penicillin' };
    expect(withContact(info, undefined, ben)).toEqual({ contacts: [ana, ben], allergies: 'Penicillin' });
    const medical = withMedicalInfo(info, { allergies: ' ', conditions: 'Asthma ', bloodType: 'O+' });
    expect(medical).toEqual({ contacts: [ana], conditions: 'Asthma', bloodType: 'O+' });
    expect('allergies' in medical).toBe(false);
  });

  it('stops at 10 contacts', () => {
    let info = withContact(undefined, undefined, ana);
    for (let i = 0; i < 12; i++) info = withContact(info, undefined, ben);
    expect(info.contacts).toHaveLength(10);
  });

  it('previews the emergency text with only what the user added', () => {
    expect(emergencyText('Ana', { contacts: [], allergies: 'Penicillin' }, '911')).toBe(
      'This is Ana. I need help. Please call 911 or come to me.\nAllergies: Penicillin',
    );
    expect(emergencyText(undefined, undefined, '112')).toBe('This is a Renoko user. I need help. Please call 112 or come to me.');
  });
});
