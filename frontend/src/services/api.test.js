import { describe, expect, it } from 'vitest';
import { extractErrorMessage, formatToday } from './api.js';

describe('extractErrorMessage', () => {
  it('joins backend field validation errors', () => {
    const error = {
      response: {
        data: {
          fieldErrors: [
            { field: 'email', message: 'must be valid' },
            { field: 'password', message: 'is required' },
          ],
        },
      },
    };

    expect(extractErrorMessage(error)).toBe('email: must be valid; password: is required');
  });

  it('returns the backend message or the fallback', () => {
    expect(extractErrorMessage({ response: { data: { message: 'Conflict' } } })).toBe('Conflict');
    expect(extractErrorMessage({}, 'Fallback')).toBe('Fallback');
  });
});

describe('formatToday', () => {
  it('returns a zero-padded local YYYY-MM-DD date', () => {
    expect(formatToday()).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });
});
