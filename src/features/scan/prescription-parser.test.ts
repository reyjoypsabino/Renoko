import { describe, expect, it } from '@jest/globals';

import { parsePrescription } from './prescription-parser';

// Synthetic prescriptions only (no real patient data).

describe('parsePrescription', () => {
  it('reads a typical printed prescription with two medicines', () => {
    const { medicines } = parsePrescription([
      'City Health Clinic',
      'Patient: Sam Test   Age: 58',
      'Date: 2026-11-26',
      'Rx',
      '1. Amlodipine 5 mg tablet',
      'Sig: 1 tab once a day in the morning',
      '#30',
      '2. Metformin 500mg',
      'Take 1 tablet twice daily after meals for 14 days',
      'Dr. A. Cruz  Lic. No. 0012345',
    ]);
    expect(medicines).toHaveLength(2);
    expect(medicines[0]).toMatchObject({
      name: 'Amlodipine',
      strength: '5 mg',
      form: 'tablet',
      amount: '1 tablet',
      times: ['08:00'],
      timesSuggested: true,
      food: 'any',
      quantity: 30,
      missing: [],
    });
    expect(medicines[1]).toMatchObject({
      name: 'Metformin',
      strength: '500 mg',
      form: 'tablet',
      amount: '1 tablet',
      times: ['08:00', '20:00'],
      food: 'with',
      durationDays: 14,
    });
  });

  it('never reads names, clinic or licence lines as medicines', () => {
    const { medicines } = parsePrescription(['Patient: Maria Santos', 'Dr. Juan Cruz', 'PRC Lic. 12345', 'Address: 45 Oak Ave.']);
    expect(medicines).toEqual([]);
  });

  it('understands Latin abbreviations', () => {
    const [bid, tid, qid, hs] = parsePrescription([
      'Amoxicillin 500 mg cap',
      '1 cap TID x 7 days',
      'Losartan 50 mg',
      '1 tab BID',
      'Paracetamol 500 mg',
      '1 tab QID',
      'Atorvastatin 20 mg',
      '1 tab OD HS',
    ]).medicines;
    expect(bid.times).toEqual(['08:00', '14:00', '20:00']);
    expect(bid).toMatchObject({ form: 'capsule', amount: '1 capsule', durationDays: 7 });
    expect(tid.times).toEqual(['08:00', '20:00']);
    expect(qid.times).toEqual(['08:00', '12:00', '16:00', '20:00']);
    expect(hs.times).toEqual(['21:00']);
  });

  it('uses clock times written on the prescription instead of suggesting', () => {
    const [med] = parsePrescription(['Levothyroxine 50 mcg', '1 tablet at 6:30 am before breakfast']).medicines;
    expect(med).toMatchObject({ strength: '50 mcg', times: ['06:30'], timesSuggested: false, food: 'without' });
  });

  it('understands common Filipino instructions', () => {
    const [med] = parsePrescription(['Metformin 500 mg', 'Uminom ng isang tableta, dalawang beses sa isang araw, pagkatapos kumain']).medicines;
    expect(med).toMatchObject({ times: ['08:00', '20:00'], food: 'with' });
  });

  it('leaves the amount and times empty when the text does not give them (never guesses a dose)', () => {
    const [med] = parsePrescription(['Cetirizine 10 mg', 'as needed for itching']).medicines;
    expect(med).toMatchObject({ name: 'Cetirizine', amount: '', times: [], asNeeded: true });
    expect(med.missing).toEqual(['amount', 'times']);
  });

  it('handles OCR blocks with several lines and odd spacing', () => {
    const { medicines } = parsePrescription(['Rx  Losartan   50mg\n 1  tab  once  daily ', 'Salbutamol 100 mcg inhaler\n2 puffs every 6 hours as needed']);
    expect(medicines.map((m) => [m.name, m.strength, m.amount, m.times.length])).toEqual([
      ['Losartan', '50 mg', '1 tablet', 1],
      ['Salbutamol', '100 mcg', '2 puffs', 4],
    ]);
    expect(medicines[1]).toMatchObject({ form: 'inhaler', asNeeded: true });
  });

  it('reads syrups in ml', () => {
    const [med] = parsePrescription(['Ambroxol syrup 15 mg/5 ml', '5 ml three times a day']).medicines;
    expect(med).toMatchObject({ name: 'Ambroxol', strength: '15 mg/5ml', amount: '5 ml', form: 'syrup' });
    expect(med.times).toHaveLength(3);
  });

  it('returns nothing for text that is not a prescription', () => {
    expect(parsePrescription(['Grocery list', 'eggs, milk, bread']).medicines).toEqual([]);
    expect(parsePrescription([]).medicines).toEqual([]);
  });

  it('keeps at most 8 medicines', () => {
    const lines = Array.from({ length: 12 }, (_, i) => `Medicine${String.fromCharCode(65 + i)}x ${i + 1} mg`);
    expect(parsePrescription(lines).medicines).toHaveLength(8);
  });

  it('ignores product lists that are not prescriptions (grams with no dosing)', () => {
    const { medicines } = parsePrescription([
      'Products',
      'Ligo Sardines',
      'Canned goods 155 g',
      'P25.00 / can Mila Wholesale delivery',
      'Regular milled rice',
      'Rice sold by kilogram',
    ]);
    expect(medicines).toHaveLength(0);
  });

  it('still keeps a medicine written in grams when it has dosing', () => {
    const { medicines } = parsePrescription(['Rx', 'Paracetamol 1 g tablet', '1 tab every 8 hours as needed']);
    expect(medicines).toHaveLength(1);
    expect(medicines[0]).toMatchObject({ name: 'Paracetamol', strength: '1 g' });
  });
});
