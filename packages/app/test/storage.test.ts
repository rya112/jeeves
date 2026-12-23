import { DEFAULT_REMINDER_SETTINGS } from '@jeeves/core';
import { describe, expect, it } from 'vitest';
import { createStorage, NOTHING_READ, type StoredGoogle } from '../src/storage.ts';
import { memoryStore } from './helpers.ts';

describe('device storage', () => {
  it('empty or corrupted: all defaults and Google not linked', () => {
    const corrupted = memoryStore({ 'jeeves.calendars': '{', 'jeeves.reminders': '7', 'jeeves.google': '"x"' });
    for (const local of [memoryStore(), corrupted]) {
      const s = createStorage(local);
      expect(s.calendarChoices()).toEqual({});
      expect(s.reminderSettings()).toEqual(DEFAULT_REMINDER_SETTINGS);
      expect(s.google()).toBeNull();
    }
    expect(createStorage(memoryStore({ 'jeeves.google': '{"readAt":"x","events":7}' })).google()).toEqual(NOTHING_READ);
  });

  it('reads back what was stored on the next launch; unlinking deletes the copy and the choices', () => {
    const local = memoryStore();
    const stored: StoredGoogle = {
      readAt: '2026-12-22T10:00:00.000Z',
      tasks: [{ id: '1', title: 'A', due: null }],
      calendars: [{ id: 'c', name: 'C', color: '#1565c0', selected: true }],
      events: [{ id: 'c/1', title: 'E', start: 1, end: 2, allDay: false, calendarId: 'c' }],
      eventsUntil: '2027-01-18',
      needsReconnect: false,
    };
    createStorage(local).saveGoogle(stored);
    createStorage(local).saveCalendarChoices({ c: false });
    const s = createStorage(local);
    expect(s.google()).toEqual(stored);
    expect(s.calendarChoices()).toEqual({ c: false });
    s.clearGoogle();
    expect([...local.map.keys()]).toEqual([]);
  });

  it('coming from the version with two links: deletes the old entries and keeps the reminders', () => {
    const local = memoryStore({ 'jeeves.calendar': '{}', 'jeeves.tasks': '{"tasks":[]}', 'jeeves.reminders': '{"enabled":true}' });
    const s = createStorage(local);
    expect(s.google()).toBeNull();
    expect(s.reminderSettings().enabled).toBe(true);
    expect([...local.map.keys()]).toEqual(['jeeves.reminders']);
  });

  it('rejects invalid reminder settings without storing them', () => {
    const s = createStorage(memoryStore());
    expect(() => s.saveReminderSettings({ ...DEFAULT_REMINDER_SETTINGS, morning: '25:00' })).toThrow(/manhã/);
    expect(s.reminderSettings()).toEqual(DEFAULT_REMINDER_SETTINGS);
  });
});
