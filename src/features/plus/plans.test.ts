import { describe, expect, it } from '@jest/globals';

import { comparison, formatPeso, plans, yearlyPerMonth, yearlySavingPercent } from './plans';

describe('formatPeso', () => {
  it('adds thousands separators and shows cents only when needed', () => {
    expect(formatPeso(1590)).toBe('₱1,590');
    expect(formatPeso(199)).toBe('₱199');
    expect(formatPeso(132.5)).toBe('₱132.50');
  });
});

describe('plan copy matches the prices', () => {
  it('yearly saves 33% and works out to ₱132.50 a month', () => {
    expect(yearlySavingPercent()).toBe(33);
    expect(yearlyPerMonth()).toBe(132.5);
    expect(plans[0].detail).toBe('Save 33%. That is ₱132.50 a month.');
  });

  it('rounds the saving down so it is never overstated', () => {
    expect(yearlySavingPercent(1000, 100)).toBe(16); // 16.67% -> 16
  });

  it('buttons name the price of the selected plan', () => {
    expect(plans.map((p) => p.cta)).toEqual(['Subscribe for ₱1,590 a year', 'Subscribe for ₱199 a month']);
  });
});

describe('comparison', () => {
  it('keeps emergency help free', () => {
    expect(comparison.find((r) => r.feature === 'Emergency help')?.free).toBe('Yes');
  });
});
