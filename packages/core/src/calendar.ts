/**
 * Calendar: the events of the person's Google calendars, read-only. The app does the querying
 * (GooglePlugin.java); this is only the pure part, parsing the responses and what to show on
 * each day.
 */
import { addDays, dayInTimeZone, timeInTimeZone } from './dates.ts';
import { asObject, type Json, type Page, parsePage } from './pages.ts';

/** One event occurrence (Google delivers recurring events already expanded). */
export interface CalendarEvent {
  readonly id: string;
  readonly title: string;
  /** Instants in milliseconds. For all-day events, midnight UTC of the first day and of the day after the last. */
  readonly start: number;
  readonly end: number;
  readonly allDay: boolean;
  readonly calendarId: string;
}

/** An event as it appears on one day. */
export interface DayEvent {
  readonly id: string;
  readonly title: string;
  /** "HH:MM" it starts on this day; `null` if all-day or started on an earlier day. */
  readonly startTime: string | null;
  /** "HH:MM" it ends, if it ends on this day. */
  readonly endTime: string | null;
  readonly allDay: boolean;
}

const UNTITLED = '(sem título)';

const utcDay = (ms: number) => new Date(ms).toISOString().slice(0, 10);

/** The events that touch `day` (in the device's time zone): all-day first, then by time. */
export function eventsOnDay(events: readonly CalendarEvent[], day: string, timeZone: string): DayEvent[] {
  const onDay: DayEvent[] = [];
  for (const e of events) {
    const title = e.title.trim() || UNTITLED;
    if (e.allDay) {
      // The end of an all-day event is exclusive: a one-day event ends at the next midnight.
      if (utcDay(e.start) <= day && day < utcDay(e.end)) onDay.push({ id: e.id, title, startTime: null, endTime: null, allDay: true });
      continue;
    }
    const firstDay = dayInTimeZone(new Date(e.start), timeZone);
    // Ending exactly at midnight does not count as the next day.
    const lastDay = e.end > e.start ? dayInTimeZone(new Date(e.end - 1), timeZone) : firstDay;
    if (day < firstDay || day > lastDay) continue;
    onDay.push({
      id: e.id,
      title,
      startTime: firstDay === day ? timeInTimeZone(new Date(e.start), timeZone) : null,
      endTime: lastDay === day && e.end > e.start ? timeInTimeZone(new Date(e.end), timeZone) : null,
      allDay: false,
    });
  }
  const sortKey = (e: DayEvent) => (e.allDay ? '' : (e.startTime ?? '00:00'));
  return onDay.sort((a, b) => sortKey(a).localeCompare(sortKey(b)));
}

/** "Dia todo: Aniversário", "09:00–10:00 Dentista", "até 08:00 Plantão". */
export function describeEvent(e: DayEvent): string {
  if (e.allDay) return `Dia todo: ${e.title}`;
  if (e.startTime === null) return e.endTime ? `até ${e.endTime} ${e.title}` : `${e.title} (o dia todo)`;
  return `${e.startTime}${e.endTime ? `–${e.endTime}` : ''} ${e.title}`;
}

/** From `day` to `day + days`, as instants, with a day to spare for time zones and all-day events. */
export function calendarWindow(day: string, days: number): { from: number; to: number } {
  return { from: Date.parse(`${addDays(day, -1)}T00:00:00Z`), to: Date.parse(`${addDays(day, days + 1)}T00:00:00Z`) };
}

/** One of the account's calendars. */
export interface Calendar {
  readonly id: string;
  readonly name: string;
  /** "#rrggbb". */
  readonly color: string;
  /** Whether it is showing in Google Calendar itself. */
  readonly selected: boolean;
}

const DEFAULT_COLOR = '#8e8e93';

function parseCalendar(c: Json): Calendar | null {
  if (typeof c.id !== 'string' || c.id === '') return null;
  const text = (x: unknown) => (typeof x === 'string' ? x.trim() : '');
  return {
    id: c.id,
    name: text(c.summaryOverride) || text(c.summary) || text(c.name) || c.id,
    color: [c.backgroundColor, c.color].find((x): x is string => typeof x === 'string' && /^#[0-9a-f]{6}$/i.test(x)) ?? DEFAULT_COLOR,
    selected: c.selected === true,
  };
}

/** The account's calendars (calendarList.list response). */
export function parseCalendarsPage(body: string): Page<Calendar> {
  return parsePage(body, (c) => (c.deleted === true ? null : parseCalendar(c)));
}

/**
 * The events of one calendar (events.list response, with recurring events expanded). Left out:
 * cancelled ones, those the person declined, and "working location", which is not an appointment.
 */
export function parseEventsPage(body: string, calendarId: string): Page<CalendarEvent> {
  return parsePage(body, (e) => {
    if (typeof e.id !== 'string' || e.status === 'cancelled' || e.eventType === 'workingLocation') return null;
    const attendees = Array.isArray(e.attendees) ? e.attendees.map(asObject) : [];
    if (attendees.some((a) => a.self === true && a.responseStatus === 'declined')) return null;
    const [from, to] = [asObject(e.start), asObject(e.end)];
    const allDay = typeof from.date === 'string';
    // All-day events come as days; midnight UTC keeps them on the day written, in any time zone.
    const instant = (x: Json) => {
      const written = allDay ? x.date : x.dateTime;
      return typeof written === 'string' ? Date.parse(allDay ? `${written}T00:00:00Z` : written) : Number.NaN;
    };
    const [start, end] = [instant(from), instant(to)];
    if (Number.isNaN(start) || Number.isNaN(end)) return null;
    // The same event may be in two calendars.
    return { id: `${calendarId}/${e.id}`, title: typeof e.summary === 'string' ? e.summary : '', start, end, allDay, calendarId };
  });
}

/** Calendars and events stored on the device; whatever makes no sense is left out. */
export function parseStoredCalendars(value: unknown): Calendar[] {
  return Array.isArray(value) ? value.map((c) => parseCalendar(asObject(c))).filter((c) => c !== null) : [];
}

export function parseStoredEvents(value: unknown): CalendarEvent[] {
  if (!Array.isArray(value)) return [];
  return value.map(asObject).flatMap((e) => {
    const { id, title, start, end, allDay, calendarId } = e;
    if (typeof id !== 'string' || typeof title !== 'string' || typeof calendarId !== 'string') return [];
    if (!Number.isFinite(start) || !Number.isFinite(end)) return [];
    return [{ id, title, start: start as number, end: end as number, allDay: allDay === true, calendarId }];
  });
}

/**
 * The calendars the person turned on or off in the app, by id. The others follow Google
 * Calendar: a new calendar shows up here if it shows there.
 */
export type CalendarChoices = Readonly<Record<string, boolean>>;

export function parseCalendarChoices(value: unknown): CalendarChoices {
  return Object.fromEntries(Object.entries(asObject(value)).filter((e): e is [string, boolean] => typeof e[1] === 'boolean'));
}

export function isCalendarVisible(calendar: Calendar, choices: CalendarChoices): boolean {
  return (Object.hasOwn(choices, calendar.id) ? choices[calendar.id] : undefined) ?? calendar.selected;
}

/** The day split around the current time, for the Today screen. */
export interface DayAgenda {
  readonly allDay: readonly DayEvent[];
  /** The event to highlight: the one happening now or, without one, the next to start. */
  readonly focus: DayEvent | null;
  readonly ongoing: boolean;
  /** What is still to come or has no known end, besides the highlighted one. */
  readonly later: readonly DayEvent[];
  readonly past: readonly DayEvent[];
}

/** `events` from `eventsOnDay`; `time` is "HH:MM" on that same day. */
export function splitDay(events: readonly DayEvent[], time: string): DayAgenda {
  const timed = events.filter((e) => !e.allDay);
  const isPast = (e: DayEvent) => e.endTime !== null && e.endTime <= time;
  const open = timed.filter((e) => !isPast(e));
  const current = open.find((e) => e.startTime !== null && e.startTime <= time && e.endTime !== null);
  const focus = current ?? open.find((e) => e.startTime !== null && e.startTime > time) ?? null;
  return {
    allDay: events.filter((e) => e.allDay),
    focus,
    ongoing: current !== undefined,
    later: open.filter((e) => e !== focus),
    past: timed.filter(isPast),
  };
}
