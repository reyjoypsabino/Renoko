import { describe, expect, it } from '@jest/globals';

import { nextWindow } from '../../functions/src/window';

describe('nextWindow', () => {
  it('starts a window on the first question', () => {
    expect(nextWindow(undefined, 1000)).toEqual({ allowed: true, state: { start: 1000, count: 1 } });
  });
  it('counts questions inside the window', () => {
    expect(nextWindow({ start: 1000, count: 5 }, 2000, 30, 10_000).state.count).toBe(6);
  });
  it('blocks at the limit', () => {
    expect(nextWindow({ start: 1000, count: 30 }, 2000, 30, 10_000).allowed).toBe(false);
  });
  it('opens a new window once the old one has passed', () => {
    expect(nextWindow({ start: 1000, count: 30 }, 11_000, 30, 10_000)).toEqual({ allowed: true, state: { start: 11_000, count: 1 } });
  });
});
