/**
 * Firestore security-rules tests. Run with `npm run test:rules` (starts the Firestore emulator).
 * Synthetic data only. Never put real patient data in tests.
 */
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  type RulesTestEnvironment,
} from '@firebase/rules-unit-testing';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import {
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  type Firestore,
} from 'firebase/firestore';

let env: RulesTestEnvironment;

beforeAll(async () => {
  const [host = '127.0.0.1', portStr = '8080'] = (process.env.FIRESTORE_EMULATOR_HOST ?? '').split(':');
  env = await initializeTestEnvironment({
    projectId: 'demo-renoko-rules',
    firestore: {
      rules: readFileSync(resolve(__dirname, '../firestore.rules'), 'utf8'),
      host: host || '127.0.0.1',
      port: Number(portStr) || 8080,
    },
  });
});

afterAll(async () => {
  await env.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
});

const alice = () => env.authenticatedContext('alice').firestore() as unknown as Firestore;
const bob = () => env.authenticatedContext('bob').firestore() as unknown as Firestore;
const guest = () => env.unauthenticatedContext().firestore() as unknown as Firestore;

const created = () => ({ createdAt: serverTimestamp(), updatedAt: serverTimestamp() });

const profile = () => ({ firstName: 'Test', region: 'PH', aiConsent: false, ...created() });

const medicine = (over: Record<string, unknown> = {}) => ({
  name: 'Testamol 5 mg',
  strength: '5 mg',
  form: 'tablet',
  amount: '1 tablet',
  food: 'any',
  times: ['08:00', '20:00'],
  startDate: '2026-11-01',
  endDate: null,
  remindersOn: true,
  pillsLeft: 10,
  fromScan: false,
  timeZone: 'Asia/Manila',
  ...created(),
  ...over,
});

const dose = (over: Record<string, unknown> = {}) => ({
  medicineId: 'm1',
  date: '2026-11-25',
  time: '08:00',
  state: 'taken',
  takenAt: Timestamp.now(),
  snoozedUntil: null,
  updatedAt: serverTimestamp(),
  ...over,
});

const appointment = (over: Record<string, unknown> = {}) => ({
  doctor: 'Dr. Test',
  reason: 'Check-up',
  startsAt: Timestamp.now(),
  timeZone: 'Asia/Manila',
  reminder: '1d',
  ...created(),
  ...over,
});

const bp = (over: Record<string, unknown> = {}) => ({
  type: 'blood-pressure',
  systolic: 120,
  diastolic: 80,
  pulse: 70,
  unit: 'mmHg',
  measuredAt: Timestamp.now(),
  source: 'manual',
  ...created(),
  ...over,
});

/** Write as an admin (rules off), to set up data another user then tries to reach. */
async function seed(path: string, value: Record<string, unknown>) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore() as unknown as Firestore, path), value);
  });
}

describe('deny by default', () => {
  it('blocks signed-out users from any user data', async () => {
    await seed('users/alice', { aiConsent: false });
    await assertFails(getDoc(doc(guest(), 'users/alice')));
    await assertFails(setDoc(doc(guest(), 'users/alice'), profile()));
  });

  it('blocks collections that have no rules', async () => {
    await assertFails(setDoc(doc(alice(), 'shares/x'), { a: 1 }));
    await assertFails(getDoc(doc(alice(), 'anything/x')));
    await assertFails(setDoc(doc(alice(), 'users/alice/notes/x'), { a: 1 }));
  });
});

describe('users/{uid}', () => {
  it('lets the owner create and read their profile', async () => {
    await assertSucceeds(setDoc(doc(alice(), 'users/alice'), profile()));
    await assertSucceeds(getDoc(doc(alice(), 'users/alice')));
  });

  it('keeps other users out', async () => {
    await seed('users/alice', { aiConsent: false });
    await assertFails(getDoc(doc(bob(), 'users/alice')));
    await assertFails(setDoc(doc(bob(), 'users/alice'), profile()));
  });

  it('rejects unknown fields and wrong types', async () => {
    await assertFails(setDoc(doc(alice(), 'users/alice'), { ...profile(), isAdmin: true }));
    await assertFails(setDoc(doc(alice(), 'users/alice'), { ...profile(), aiConsent: 'yes' }));
    await assertFails(setDoc(doc(alice(), 'users/alice'), { ...profile(), region: 'Philippines' }));
  });

  it('requires server timestamps and keeps createdAt fixed', async () => {
    await assertFails(
      setDoc(doc(alice(), 'users/alice'), { ...profile(), createdAt: Timestamp.fromMillis(0), updatedAt: Timestamp.fromMillis(0) }),
    );
    await assertSucceeds(setDoc(doc(alice(), 'users/alice'), profile()));
    await assertFails(updateDoc(doc(alice(), 'users/alice'), { createdAt: Timestamp.fromMillis(0), updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(alice(), 'users/alice'), { firstName: 'New', updatedAt: serverTimestamp() }));
  });

  it('validates emergency info and targets', async () => {
    const base = profile();
    await assertSucceeds(
      setDoc(doc(alice(), 'users/alice'), {
        ...base,
        emergency: { contacts: [], allergies: 'None known', bloodType: 'O+' },
        targets: { bloodPressure: { sysMin: 90, sysMax: 130, diaMin: 60, diaMax: 85 } },
      }),
    );
    await assertFails(
      setDoc(doc(alice(), 'users/alice'), { ...base, targets: { bloodPressure: { sysMin: 140, sysMax: 130, diaMin: 60, diaMax: 85 } } }),
    );
    await assertFails(setDoc(doc(alice(), 'users/alice'), { ...base, emergency: { secret: 'x' } }));
  });

  it('validates birthday and sex, and lets the owner clear them', async () => {
    const ref = () => doc(alice(), 'users/alice');
    await assertSucceeds(setDoc(ref(), { ...profile(), birthDate: '1956-03-04', sex: 'female' }));
    await assertSucceeds(updateDoc(ref(), { birthDate: null, sex: null, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(), { birthDate: '03/04/1956', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(), { birthDate: Timestamp.fromMillis(0), updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(), { sex: 'unknown', updatedAt: serverTimestamp() }));
  });

  it('lets the owner save emergency contacts, up to 10', async () => {
    const ref = () => doc(alice(), 'users/alice');
    await assertSucceeds(setDoc(ref(), profile()));
    const contact = { name: 'Ana Test', relation: 'Daughter', phone: '0917 000 0001' };
    await assertSucceeds(updateDoc(ref(), { emergency: { contacts: [contact], allergies: 'Penicillin' }, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(), { emergency: { contacts: Array(11).fill(contact) }, updatedAt: serverTimestamp() }));
  });

  it('does not allow deleting the profile from the app', async () => {
    await seed('users/alice', { aiConsent: false });
    await assertFails(deleteDoc(doc(alice(), 'users/alice')));
  });
});

describe('medicines', () => {
  const path = 'users/alice/medicines/m1';

  it('lets the owner add, read and delete', async () => {
    await assertSucceeds(setDoc(doc(alice(), path), medicine()));
    await assertSucceeds(getDoc(doc(alice(), path)));
    await assertSucceeds(deleteDoc(doc(alice(), path)));
  });

  it('keeps other users out', async () => {
    await seed(path, { name: 'x' });
    await assertFails(getDoc(doc(bob(), path)));
    await assertFails(setDoc(doc(bob(), path), medicine()));
    await assertFails(deleteDoc(doc(bob(), path)));
  });

  it('validates fields', async () => {
    await assertFails(setDoc(doc(alice(), path), medicine({ name: '' })));
    await assertFails(setDoc(doc(alice(), path), medicine({ food: 'maybe' })));
    await assertFails(setDoc(doc(alice(), path), medicine({ times: [] })));
    await assertFails(setDoc(doc(alice(), path), medicine({ times: ['08:00', '25:00'] })));
    await assertFails(setDoc(doc(alice(), path), medicine({ startDate: 'Nov 1' })));
    await assertFails(setDoc(doc(alice(), path), medicine({ pillsLeft: -1 })));
    await assertFails(setDoc(doc(alice(), path), medicine({ dose: '2 tablets' })));
  });
});

describe('doses', () => {
  const path = 'users/alice/doses/m1_2026-11-25_0800';

  it('lets the owner record a taken dose under its fixed id', async () => {
    await assertSucceeds(setDoc(doc(alice(), path), dose()));
    await assertSucceeds(setDoc(doc(alice(), path), dose({ state: 'skipped', takenAt: null })));
  });

  it('rejects an id that does not match the dose', async () => {
    await assertFails(setDoc(doc(alice(), 'users/alice/doses/other'), dose()));
    await assertFails(setDoc(doc(alice(), path), dose({ time: '09:00' })));
  });

  it('validates state and takenAt', async () => {
    await assertFails(setDoc(doc(alice(), path), dose({ state: 'missed' })));
    await assertFails(setDoc(doc(alice(), path), dose({ state: 'taken', takenAt: null })));
    await assertFails(setDoc(doc(alice(), path), dose({ state: 'skipped' })));
    await assertSucceeds(setDoc(doc(alice(), path), dose({ state: 'open', takenAt: null, snoozedUntil: Timestamp.now() })));
  });

  it('keeps other users out', async () => {
    await seed(path, { medicineId: 'm1' });
    await assertFails(getDoc(doc(bob(), path)));
    await assertFails(setDoc(doc(bob(), 'users/alice/doses/m1_2026-11-25_0800'), dose()));
  });
});

describe('appointments', () => {
  const path = 'users/alice/appointments/a1';

  it('lets the owner add and remove', async () => {
    await assertSucceeds(setDoc(doc(alice(), path), appointment()));
    await assertSucceeds(deleteDoc(doc(alice(), path)));
  });

  it('validates fields', async () => {
    await assertFails(setDoc(doc(alice(), path), appointment({ doctor: '' })));
    await assertFails(setDoc(doc(alice(), path), appointment({ reminder: '2h' })));
    await assertFails(setDoc(doc(alice(), path), appointment({ startsAt: '2026-11-25T09:00:00Z' })));
  });

  it('keeps other users out', async () => {
    await seed(path, { doctor: 'x' });
    await assertFails(getDoc(doc(bob(), path)));
  });
});

describe('vitals', () => {
  const path = 'users/alice/vitals/v1';

  it('accepts a blood pressure reading and a single-value reading', async () => {
    await assertSucceeds(setDoc(doc(alice(), path), bp()));
    await assertSucceeds(
      setDoc(doc(alice(), 'users/alice/vitals/v2'), {
        type: 'weight',
        value: 68.4,
        unit: 'kg',
        measuredAt: Timestamp.now(),
        source: 'manual',
        ...created(),
      }),
    );
  });

  it('accepts blood sugar, heart rate and blood oxygen readings from the add form', async () => {
    const reading = (type: string, value: number, unit: string) => ({
      type,
      value,
      unit,
      measuredAt: Timestamp.now(),
      source: 'manual',
      ...created(),
    });
    await assertSucceeds(setDoc(doc(alice(), 'users/alice/vitals/s1'), reading('blood-sugar', 5.6, 'mmol/L')));
    await assertSucceeds(setDoc(doc(alice(), 'users/alice/vitals/s2'), reading('blood-sugar', 110, 'mg/dL')));
    await assertSucceeds(setDoc(doc(alice(), 'users/alice/vitals/h1'), reading('heart-rate', 72, 'bpm')));
    await assertSucceeds(setDoc(doc(alice(), 'users/alice/vitals/o1'), reading('blood-oxygen', 97, '%')));
    await assertFails(setDoc(doc(alice(), 'users/alice/vitals/o2'), reading('blood-oxygen', 5000, '%')));
    await assertFails(setDoc(doc(alice(), 'users/alice/vitals/w1'), { ...reading('weight', 68, 'kg'), systolic: 120 }));
  });

  it('rejects impossible or mixed readings', async () => {
    await assertFails(setDoc(doc(alice(), path), bp({ systolic: 80, diastolic: 120 })));
    await assertFails(setDoc(doc(alice(), path), bp({ systolic: 1000 })));
    await assertFails(setDoc(doc(alice(), path), bp({ value: 5 })));
    await assertFails(setDoc(doc(alice(), path), bp({ type: 'mood' })));
    await assertFails(setDoc(doc(alice(), path), bp({ source: 'guess' })));
  });

  it('keeps other users out', async () => {
    await seed(path, { type: 'weight' });
    await assertFails(getDoc(doc(bob(), path)));
    await assertFails(setDoc(doc(bob(), path), bp()));
  });
});
