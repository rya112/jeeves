/**
 * What the app stores on the device: the settings and the last read of the Google account, in
 * the WebView's local storage (the app's private area). Everything here can be rebuilt: the
 * real data lives in Google.
 */
import {
  type Calendar,
  type CalendarChoices,
  type CalendarEvent,
  isCalendarVisible,
  isValidDate,
  parseCalendarChoices,
  parseReminderSettings,
  parseStoredCalendars,
  parseStoredEvents,
  parseStoredTasks,
  type ReminderSettings,
  type Task,
  validateReminderSettings,
} from '@jeeves/core';

/** What one read of the Google account brings. */
export interface GoogleData {
  readonly tasks: readonly Task[];
  readonly calendars: readonly Calendar[];
  /** The events of the visible calendars. */
  readonly events: readonly CalendarEvent[];
  /** The last day the events cover; `null` if there was no read yet. */
  readonly eventsUntil: string | null;
}

/** The last read; its existence means Google is linked. */
export interface StoredGoogle extends GoogleData {
  /** When a read last succeeded (ISO 8601), or `null` if there was none yet. */
  readonly readAt: string | null;
  /** Google asked for the account to be linked again. */
  readonly needsReconnect: boolean;
}

export const NOTHING_READ: StoredGoogle = {
  readAt: null,
  tasks: [],
  calendars: [],
  events: [],
  eventsUntil: null,
  needsReconnect: false,
};

export interface AppStorage {
  calendarChoices(): CalendarChoices;
  saveCalendarChoices(c: CalendarChoices): void;
  reminderSettings(): ReminderSettings;
  saveReminderSettings(s: ReminderSettings): void;
  /** `null` if Google is not linked. */
  google(): StoredGoogle | null;
  saveGoogle(g: StoredGoogle): void;
  /** Unlinking: deletes the copy and the calendar choices, which belong to that account. */
  clearGoogle(): void;
}

export type KeyValueStore = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>;

const KEY = { calendars: 'jeeves.calendars', reminders: 'jeeves.reminders', google: 'jeeves.google' } as const;
/** From when the calendar came from Android and only the tasks from Google. */
const OLD_KEYS = ['jeeves.calendar', 'jeeves.tasks'];

export function createStorage(local: KeyValueStore): AppStorage {
  for (const key of OLD_KEYS) local.removeItem(key);
  const read = (key: string): unknown => {
    try {
      return JSON.parse(local.getItem(key) ?? 'null');
    } catch {
      return null; // A corrupted entry does not keep the app from opening: back to the defaults.
    }
  };
  const write = (key: string, value: unknown) => local.setItem(key, JSON.stringify(value));
  return {
    calendarChoices: () => parseCalendarChoices(read(KEY.calendars)),
    saveCalendarChoices: (c) => write(KEY.calendars, c),
    reminderSettings: () => parseReminderSettings(read(KEY.reminders)),
    saveReminderSettings(s) {
      const error = validateReminderSettings(s);
      if (error) throw new Error(error);
      write(KEY.reminders, s);
    },
    google() {
      const v = read(KEY.google);
      if (typeof v !== 'object' || v === null) return null;
      const { readAt, tasks, calendars, events, eventsUntil, needsReconnect } = v as Record<string, unknown>;
      return {
        readAt: typeof readAt === 'string' && !Number.isNaN(Date.parse(readAt)) ? readAt : null,
        tasks: parseStoredTasks(tasks),
        calendars: parseStoredCalendars(calendars),
        events: parseStoredEvents(events),
        eventsUntil: typeof eventsUntil === 'string' && isValidDate(eventsUntil) ? eventsUntil : null,
        needsReconnect: needsReconnect === true,
      };
    },
    saveGoogle: (g) => write(KEY.google, g),
    clearGoogle() {
      local.removeItem(KEY.google);
      local.removeItem(KEY.calendars);
    },
  };
}

/** The stored events, without those of calendars turned off after the read. */
export function visibleEvents(stored: GoogleData, choices: CalendarChoices): CalendarEvent[] {
  const visible = new Set(stored.calendars.filter((c) => isCalendarVisible(c, choices)).map((c) => c.id));
  return stored.events.filter((e) => visible.has(e.calendarId));
}
