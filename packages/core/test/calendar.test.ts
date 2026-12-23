import { describe, expect, it } from 'vitest';
import {
  type Calendar,
  type CalendarEvent,
  calendarWindow,
  type DayEvent,
  DEFAULT_REMINDER_SETTINGS,
  describeEvent,
  eventsOnDay,
  isCalendarVisible,
  parseCalendarChoices,
  parseCalendarsPage,
  parseEventsPage,
  parseStoredCalendars,
  parseStoredEvents,
  planReminders,
  splitDay,
} from '../src/index.ts';

const SP = 'America/Sao_Paulo'; // UTC-3, no daylight saving
const TODAY = '2026-12-09';
/** An instant in São Paulo. */
const sp = (day: string, time: string) => Date.parse(`${day}T${time}:00-03:00`);
const event = (id: string, title: string, start: number, end: number, allDay = false): CalendarEvent => ({
  id,
  title,
  start,
  end,
  allDay,
  calendarId: '1',
});

describe('eventsOnDay', () => {
  it('all-day first, then by time; other days are left out', () => {
    const events = [
      event('a', 'Dentista', sp(TODAY, '14:00'), sp(TODAY, '15:00')),
      event('b', 'Reunião', sp(TODAY, '09:00'), sp(TODAY, '10:30')),
      event('c', 'Aniversário da Ana', Date.parse(`${TODAY}T00:00:00Z`), Date.parse('2026-12-10T00:00:00Z'), true),
      event('d', 'Amanhã', sp('2026-12-10', '09:00'), sp('2026-12-10', '10:00')),
    ];
    expect(eventsOnDay(events, TODAY, SP).map(describeEvent)).toEqual([
      'Dia todo: Aniversário da Ana',
      '09:00–10:30 Reunião',
      '14:00–15:00 Dentista',
    ]);
  });

  it('all-day uses the calendar day, not the time zone; the end is exclusive', () => {
    const vacation = event('f', 'Férias', Date.parse('2026-12-20T00:00:00Z'), Date.parse('2026-12-23T00:00:00Z'), true);
    expect(eventsOnDay([vacation], '2026-12-19', SP)).toEqual([]);
    expect(eventsOnDay([vacation], '2026-12-20', SP)).toHaveLength(1);
    expect(eventsOnDay([vacation], '2026-12-22', SP)).toHaveLength(1);
    expect(eventsOnDay([vacation], '2026-12-23', SP)).toEqual([]);
  });

  it('an event across midnight shows on both days; one ending at midnight, only on the first', () => {
    const shift = event('p', 'Plantão', sp(TODAY, '22:00'), sp('2026-12-10', '06:00'));
    expect(eventsOnDay([shift], TODAY, SP).map(describeEvent)).toEqual(['22:00 Plantão']);
    expect(eventsOnDay([shift], '2026-12-10', SP).map(describeEvent)).toEqual(['até 06:00 Plantão']);
    const party = event('q', 'Festa', sp(TODAY, '20:00'), sp('2026-12-10', '00:00'));
    expect(eventsOnDay([party], '2026-12-10', SP)).toEqual([]);
  });

  it('an empty title becomes "(sem título)"', () => {
    expect(eventsOnDay([event('x', '  ', sp(TODAY, '08:00'), sp(TODAY, '08:30'))], TODAY, SP)[0]?.title).toBe('(sem título)');
  });
});

describe('window and settings', () => {
  it('the window has a day to spare at each end', () => {
    expect(calendarWindow(TODAY, 14)).toEqual({ from: Date.parse('2026-12-08T00:00:00Z'), to: Date.parse('2026-12-24T00:00:00Z') });
  });
});

describe('morning summary with the calendar', () => {
  const settings = { ...DEFAULT_REMINDER_SETTINGS, enabled: true };
  it('includes the events of the day, even without tasks', () => {
    const [reminder] = planReminders({
      settings,
      today: TODAY,
      now: '06:00',
      tasks: [],
      events: [event('b', 'Reunião', sp(TODAY, '09:00'), sp(TODAY, '10:00'))],
      timeZone: SP,
      days: 1,
    });
    expect(reminder?.body).toBe('📅 09:00–10:00 Reunião Nenhuma tarefa vence hoje.');
    expect(reminder?.lines[0]).toBe('📅 09:00–10:00 Reunião');
  });

  it('with a task: the calendar comes first in the lines', () => {
    const [reminder] = planReminders({
      settings,
      today: TODAY,
      now: '06:00',
      tasks: [{ id: 't', title: 'Pagar luz', due: TODAY }],
      events: [event('b', 'Reunião', sp(TODAY, '09:00'), sp(TODAY, '10:00'))],
      timeZone: SP,
      days: 1,
    });
    expect(reminder?.lines.slice(0, 2)).toEqual(['📅 09:00–10:00 Reunião', '1 tarefa para hoje:']);
  });
});

describe('reminders past the last read', () => {
  const settings = { ...DEFAULT_REMINDER_SETTINGS, enabled: true };
  const input = { settings, today: TODAY, now: '06:00', events: [], eventsUntil: TODAY, timeZone: SP, days: 2 };

  it('does not claim there are no events on a day that was not read', () => {
    const mornings = planReminders({ ...input, tasks: [] }).filter((r) => r.kind === 'morning');
    expect(mornings.map((r) => r.body)).toEqual(['📅 Nenhum compromisso. Nenhuma tarefa vence hoje.', 'Nenhuma tarefa vence hoje.']);
  });

  it('without tasks either, that day has no reminder', () => {
    expect(planReminders({ ...input, tasks: null }).map((r) => r.day)).toEqual([TODAY]);
  });
});

describe('Google responses', () => {
  const body = (items: unknown[], more = {}) => JSON.stringify({ items, ...more });

  it("calendars: the person's own name for it, the color and whether it is showing", () => {
    const page = parseCalendarsPage(
      body(
        [
          { id: 'a@x', summary: 'Original', summaryOverride: 'Meu', backgroundColor: '#16a765', selected: true },
          { id: 'b@x', summary: 'Feriados', backgroundColor: 'url(x)' },
          { id: 'c@x', deleted: true },
          { summary: 'no id' },
        ],
        { nextPageToken: 'p2' },
      ),
    );
    expect(page).toEqual({
      items: [
        { id: 'a@x', name: 'Meu', color: '#16a765', selected: true },
        { id: 'b@x', name: 'Feriados', color: '#8e8e93', selected: false },
      ],
      nextPageToken: 'p2',
    });
  });

  it('events: the instant with its offset; all-day on the day written, in any time zone', () => {
    const { items } = parseEventsPage(
      body([
        { id: '1', summary: 'Reunião', start: { dateTime: `${TODAY}T09:00:00-03:00` }, end: { dateTime: `${TODAY}T10:00:00-03:00` } },
        { id: '2', summary: 'Feriado', start: { date: TODAY }, end: { date: '2026-12-10' } },
        { id: '3', start: { dateTime: `${TODAY}T15:00:00Z` }, end: { dateTime: `${TODAY}T16:00:00Z` } },
      ]),
      'cal',
    );
    expect(items[0]).toEqual({ ...event('cal/1', 'Reunião', sp(TODAY, '09:00'), sp(TODAY, '10:00')), calendarId: 'cal' });
    for (const zone of [SP, 'Asia/Tokyo']) {
      expect(eventsOnDay(items.slice(1, 2), TODAY, zone)).toHaveLength(1);
      expect(eventsOnDay(items.slice(1, 2), '2026-12-10', zone)).toEqual([]);
    }
    expect(eventsOnDay(items, TODAY, SP).map(describeEvent)).toEqual([
      'Dia todo: Feriado',
      '09:00–10:00 Reunião',
      '12:00–13:00 (sem título)',
    ]);
  });

  it('left out: cancelled, declined by the person, working location and those without a time', () => {
    const when = { start: { date: TODAY }, end: { date: '2026-12-10' } };
    const declined = (self: boolean) => [{ self, responseStatus: 'declined' }];
    const { items } = parseEventsPage(
      body([
        { id: 'cancelled', status: 'cancelled', ...when },
        { id: 'declined', attendees: declined(true), ...when },
        { id: 'office', eventType: 'workingLocation', ...when },
        { id: 'odd', start: {}, end: {} },
        { id: 'someone-else-declined', attendees: declined(false), ...when },
      ]),
      'cal',
    );
    expect(items.map((e) => e.id)).toEqual(['cal/someone-else-declined']);
  });
});

describe('what is stored', () => {
  it('reads back calendars and events; drops whatever is corrupted', () => {
    const calendars: Calendar[] = [{ id: 'a', name: 'A', color: '#16a765', selected: true }];
    const events = [event('1', 'Reunião', 1, 2)];
    expect(parseStoredCalendars(JSON.parse(JSON.stringify(calendars)))).toEqual(calendars);
    expect(parseStoredEvents(JSON.parse(JSON.stringify(events)))).toEqual(events);
    expect(parseStoredCalendars([null, { name: 'x' }])).toEqual([]);
    expect(parseStoredEvents([null, { ...events[0], start: 'x' }, { id: 1 }])).toEqual([]);
    expect(parseStoredEvents('x')).toEqual([]);
  });

  it("the person's choice wins; without one, it follows Google Calendar", () => {
    const calendar = (id: string, selected: boolean): Calendar => ({ id, name: id, color: '#000000', selected });
    const choices = parseCalendarChoices({ off: false, on: true, odd: 'x' });
    expect(choices).toEqual({ off: false, on: true });
    expect(isCalendarVisible(calendar('off', true), choices)).toBe(false);
    expect(isCalendarVisible(calendar('on', false), choices)).toBe(true);
    expect(isCalendarVisible(calendar('new', true), choices)).toBe(true);
    expect(isCalendarVisible(calendar('new', false), choices)).toBe(false);
    expect(parseCalendarChoices(null)).toEqual({});
  });
});

describe('splitDay', () => {
  const event = (id: string, startTime: string | null, endTime: string | null, allDay = false): DayEvent => ({
    id,
    title: id,
    startTime,
    endTime,
    allDay,
  });
  const day = [
    event('birthday', null, null, true),
    event('meeting', '09:00', '10:00'),
    event('lunch', '12:00', '13:00'),
    event('gym', '18:00', '19:00'),
  ];
  const ids = (events: readonly DayEvent[]) => events.map((e) => e.id);

  it('before, during and after: highlights the current event or the next one', () => {
    const early = splitDay(day, '08:00');
    expect([early.focus?.id, early.ongoing, ids(early.later), ids(early.past)]).toEqual(['meeting', false, ['lunch', 'gym'], []]);
    const during = splitDay(day, '09:00');
    expect([during.focus?.id, during.ongoing, ids(during.later)]).toEqual(['meeting', true, ['lunch', 'gym']]);
    const between = splitDay(day, '10:00');
    expect([between.focus?.id, between.ongoing, ids(between.past)]).toEqual(['lunch', false, ['meeting']]);
    const late = splitDay(day, '21:00');
    expect([late.focus, ids(late.later), ids(late.past)]).toEqual([null, [], ['meeting', 'lunch', 'gym']]);
    expect(ids(late.allDay)).toEqual(['birthday']);
  });

  it('no known end, or started on an earlier day: stays in the list, without the highlight', () => {
    const split = splitDay([event('shift', null, '08:00'), event('reminder', '07:00', null)], '07:30');
    expect([split.focus, ids(split.later), ids(split.past)]).toEqual([null, ['shift', 'reminder'], []]);
  });
});
