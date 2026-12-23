import { type CalendarEvent, DEFAULT_REMINDER_SETTINGS, MIN_REMINDER_ID, type PlannedReminder, type Task } from '@jeeves/core';
import { describe, expect, it, vi } from 'vitest';
import type { PermissionStatus } from '../src/permission.ts';
import { localInstant, toNotification } from '../src/reminders/notifications.ts';
import { coalesce, reschedule } from '../src/reminders/schedule.ts';
import { createStorage, NOTHING_READ } from '../src/storage.ts';
import { memoryStore } from './helpers.ts';

const DAY = '2026-12-09';
const TIME_ZONE = 'America/Sao_Paulo';
const SIX_AM = new Date('2026-12-09T09:00:00Z');
const CALENDAR = { id: 'c', name: 'Trabalho', color: '#1565c0', selected: true };
const MEETING: CalendarEvent = {
  id: '1',
  title: 'Reunião',
  start: Date.parse('2026-12-09T12:00:00Z'),
  end: Date.parse('2026-12-09T13:00:00Z'),
  allDay: false,
  calendarId: 'c',
};

describe('notifications', () => {
  it("time in the device's time zone", () => {
    const d = localInstant('2026-12-09', '07:05');
    expect([d.getFullYear(), d.getMonth(), d.getDate(), d.getHours(), d.getMinutes()]).toEqual([2026, 11, 9, 7, 5]);
  });

  it('a reminder becomes a notification with expanded text and a channel, without buttons', () => {
    const n = toNotification({
      id: MIN_REMINDER_ID,
      kind: 'morning',
      day: DAY,
      time: '07:00',
      title: 'Bom dia',
      body: 'c',
      lines: ['a', 'b'],
    });
    expect(n).toEqual({
      id: MIN_REMINDER_ID,
      title: 'Bom dia',
      body: 'c',
      largeBody: 'a\nb',
      channelId: 'reminders',
      schedule: { at: localInstant(DAY, '07:00'), allowWhileIdle: true },
    });
  });
});

describe('reschedule', () => {
  function scenario(enabled: boolean, permission: PermissionStatus = 'granted') {
    const storage = createStorage(memoryStore());
    storage.saveReminderSettings({ ...DEFAULT_REMINDER_SETTINGS, enabled });
    const plans: (readonly PlannedReminder[])[] = [];
    const notifications = {
      permission: async () => permission,
      schedule: async (p: readonly PlannedReminder[]) => void plans.push(p),
    };
    const link = (events: readonly CalendarEvent[], tasks: readonly Task[] = []) =>
      storage.saveGoogle({
        ...NOTHING_READ,
        readAt: SIX_AM.toISOString(),
        calendars: [CALENDAR],
        events,
        tasks,
        eventsUntil: '2027-01-05',
      });
    const run = () => reschedule(storage, notifications, DAY, SIX_AM, TIME_ZONE);
    return { storage, plans, link, run };
  }

  it('off or without permission: disarms everything', async () => {
    for (const s of [scenario(false), scenario(true, 'denied')]) {
      s.link([MEETING]);
      expect(await s.run()).toBe(0);
      expect(s.plans).toEqual([[]]);
    }
  });

  it('combines the calendar and the last read of the tasks', async () => {
    const s = scenario(true);
    s.link([MEETING], [{ id: 't', title: 'Pagar luz', due: DAY }]);
    expect(await s.run()).toBe(28);
    expect(s.plans[0]?.slice(0, 2).map((r) => r.lines)).toEqual([
      ['📅 09:00–10:00 Reunião', '1 tarefa para hoje:', '• Pagar luz'],
      ['1 em aberto:', '• Pagar luz'],
    ]);
  });

  it('a calendar turned off after the read is left out right away', async () => {
    const s = scenario(true);
    s.link([MEETING]);
    s.storage.saveCalendarChoices({ [CALENDAR.id]: false });
    await s.run();
    expect(s.plans[0]?.[0]?.lines[0]).toBe('📅 Nenhum compromisso.');
  });

  it('Google not linked, or linked without a read yet: nothing scheduled', async () => {
    const s = scenario(true);
    expect(await s.run()).toBe(0);
    s.storage.saveGoogle(NOTHING_READ);
    expect(await s.run()).toBe(0);
  });
});

describe('coalesce', () => {
  it('merges requests that arrive during a run into a single later one; an error does not break it', async () => {
    let release = () => {};
    const task = vi.fn(() => new Promise<void>((r) => (release = r)));
    const trigger = coalesce(task);
    const done = trigger();
    trigger();
    trigger();
    release();
    await vi.waitFor(() => expect(task).toHaveBeenCalledTimes(2));
    release();
    await done;
    expect(task).toHaveBeenCalledTimes(2);

    const onError = vi.fn();
    await coalesce(() => Promise.reject(new Error('x')), onError)();
    expect(onError).toHaveBeenCalledOnce();
  });
});
