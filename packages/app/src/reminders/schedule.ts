import { type PlannedReminder, planReminders, timeInTimeZone } from '@jeeves/core';
import type { PermissionStatus } from '../permission.ts';
import { type AppStorage, visibleEvents } from '../storage.ts';

/** What rescheduling uses from the device (a fake in tests). */
export interface Notifications {
  permission(): Promise<PermissionStatus>;
  schedule(plan: readonly PlannedReminder[]): Promise<void>;
}

/** The plan built from what is stored: the settings and the last read of Google. */
export function buildPlan(storage: AppStorage, today: string, now: Date, timeZone: string): PlannedReminder[] {
  const google = storage.google();
  // Linked, but without a first read: there is nothing to say yet.
  const read = google?.readAt ? google : null;
  return planReminders({
    settings: storage.reminderSettings(),
    today,
    now: timeInTimeZone(now, timeZone),
    tasks: read?.tasks ?? null,
    events: read && visibleEvents(read, storage.calendarChoices()),
    eventsUntil: read?.eventsUntil ?? null,
    timeZone,
  });
}

/**
 * Replaces what is scheduled with the new plan. If reminders are off or there is no
 * permission, disarms everything. Returns how many reminders were scheduled.
 */
export async function reschedule(
  storage: AppStorage,
  notifications: Notifications,
  today: string,
  now: Date,
  timeZone: string,
): Promise<number> {
  const allowed = storage.reminderSettings().enabled && (await notifications.permission()) === 'granted';
  const plan = allowed ? buildPlan(storage, today, now, timeZone) : [];
  await notifications.schedule(plan);
  return plan.length;
}

/**
 * Merges back-to-back calls: requests that arrive during a run become a single run afterwards.
 * Errors go to `onError`, without affecting the caller.
 */
export function coalesce(task: () => Promise<unknown>, onError: (e: unknown) => void = () => {}): () => Promise<void> {
  let running: Promise<void> | null = null;
  let again = false;
  return () => {
    if (running) {
      again = true;
      return running;
    }
    running = (async () => {
      try {
        do {
          again = false;
          try {
            await task();
          } catch (e) {
            onError(e);
          }
        } while (again);
      } finally {
        running = null;
      }
    })();
    return running;
  };
}
