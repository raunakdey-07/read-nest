import { describe, expect, it } from 'vitest';
import { appFor, appRoles, appUrl, parseApp, servesRole } from './appRole';

describe('Separate apps per role (PORT)', () => {
  it('TC-PORT-006 · Each app serves only its own role; the all-in-one app serves all three', () => {
    expect(appRoles('all')).toEqual(['CONSUMER', 'LIBRARIAN', 'ADMIN']);
    expect(appRoles('student')).toEqual(['CONSUMER']);
    expect(appRoles('owner')).toEqual(['LIBRARIAN']);
    expect(appRoles('admin')).toEqual(['ADMIN']);
    expect(servesRole('ADMIN', 'owner')).toBe(false);
    expect(servesRole('LIBRARIAN', 'owner')).toBe(true);
    expect(servesRole('CONSUMER', 'all')).toBe(true);
  });

  it('TC-PORT-007 · VITE_APP_ROLE is read safely (anything unknown = all-in-one)', () => {
    expect(parseApp('owner')).toBe('owner');
    expect(parseApp(' ADMIN ')).toBe('admin');
    expect(parseApp('')).toBe('all');
    expect(parseApp(undefined)).toBe('all');
    expect(parseApp('superuser')).toBe('all');
  });

  it('TC-PORT-008 · Each role has its own port on a laptop and its own web address when deployed', () => {
    expect(appFor('CONSUMER')).toBe('student');
    expect(appUrl('CONSUMER', {})).toBe('http://localhost:5173');
    expect(appUrl('LIBRARIAN', {})).toBe('http://localhost:5174');
    expect(appUrl('ADMIN', {})).toBe('http://localhost:5175');
    expect(appUrl('LIBRARIAN', { VITE_OWNER_URL: 'https://readnest-owner.onrender.com/' })).toBe('https://readnest-owner.onrender.com');
  });
});
