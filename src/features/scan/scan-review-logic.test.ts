import { describe, expect, it } from '@jest/globals';

import { parsePrescription } from './prescription-parser';
import { addTime, draftFromScan, emptyDraft, hasErrors, medicineFromDraft, timeKey, validateDraft } from './scan-review-logic';

const today = new Date(2026, 10, 26, 10, 0);

describe('scan review', () => {
  it('turns a scanned medicine into the record to save, starting today', () => {
    const [scanned] = parsePrescription(['Amoxicillin 500 mg cap', '1 cap three times a day after meals for 7 days', '#21']).medicines;
    const med = medicineFromDraft(draftFromScan(scanned), today, 'Asia/Manila');
    expect(med).toEqual({
      name: 'Amoxicillin 500 mg',
      strength: '500 mg',
      form: 'capsule',
      amount: '1 capsule',
      food: 'with',
      times: ['08:00', '14:00', '20:00'],
      startDate: '2026-11-26',
      endDate: '2026-12-02',
      remindersOn: true,
      pillsLeft: 21,
      fromScan: true,
      timeZone: 'Asia/Manila',
    });
  });

  it('does not repeat the strength when the name already has it', () => {
    const d = { ...emptyDraft(), name: 'Losartan 50 mg', strength: '50 mg', amount: '1 tablet', times: ['08:00'] };
    expect(medicineFromDraft(d, today, 'UTC')).toMatchObject({ name: 'Losartan 50 mg', fromScan: false, endDate: undefined });
  });

  it('asks for the name, amount and a time before saving', () => {
    const errors = validateDraft(emptyDraft());
    expect(Object.keys(errors).sort()).toEqual(['amount', 'name', 'times']);
    expect(hasErrors(errors)).toBe(true);
  });

  it('explains "as needed" medicines instead of guessing a time', () => {
    const [scanned] = parsePrescription(['Cetirizine 10 mg', '1 tab as needed']).medicines;
    const errors = validateDraft(draftFromScan(scanned));
    expect(errors).toEqual({ times: expect.stringContaining('only when needed') });
  });

  it('passes a complete draft', () => {
    expect(hasErrors(validateDraft({ ...emptyDraft(), name: 'Metformin', amount: '1 tablet', times: ['08:00'] }))).toBe(false);
  });

  it('keeps times sorted, unique and at most 8', () => {
    expect(addTime(['20:00', '08:00'], '08:00')).toEqual(['08:00', '20:00']);
    expect(addTime(['20:00'], '06:30')).toEqual(['06:30', '20:00']);
    const many = Array.from({ length: 9 }, (_, i) => `${String(i + 10)}:00`).reduce(addTime, [] as string[]);
    expect(many).toHaveLength(8);
    expect(timeKey(new Date(2026, 0, 1, 7, 5))).toBe('07:05');
  });
});
