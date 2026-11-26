import { describe, expect, it } from '@jest/globals';

import { displayName } from './display-name';

describe('displayName', () => {
  it('uses the first name when given', () => {
    expect(displayName('sam', 'test@example.com')).toEqual({ name: 'sam', initial: 'S' });
  });

  it('falls back to "Me" with the email letter', () => {
    expect(displayName(undefined, 'empty@example.com')).toEqual({ name: 'Me', initial: 'E' });
    expect(displayName('  ', 'empty@example.com')).toEqual({ name: 'Me', initial: 'E' });
  });

  it('falls back to "M" with no name or email', () => {
    expect(displayName(undefined, null)).toEqual({ name: 'Me', initial: 'M' });
  });
});
