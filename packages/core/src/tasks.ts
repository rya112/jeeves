/**
 * The tasks from Google Tasks, read-only. The app does the querying (GooglePlugin.java);
 * this is only the pure part, parsing the responses and grouping by date.
 */
import { isValidDate } from './dates.ts';
import { asObject, type Page, parsePage } from './pages.ts';

/** What the screens need from an open task. */
export interface Task {
  readonly id: string;
  readonly title: string;
  /** 'YYYY-MM-DD', or `null` with no date. Google only exposes the day, not the time. */
  readonly due: string | null;
}

export interface TasksByDate {
  readonly overdue: readonly Task[];
  readonly today: readonly Task[];
  readonly upcoming: readonly Task[];
  readonly undated: readonly Task[];
}

const UNTITLED = '(sem título)';

/** The ids of the account's task lists (tasklists.list response). */
export function parseTaskListsPage(body: string): Page<string> {
  return parsePage(body, (l) => (typeof l.id === 'string' && l.id !== '' ? l.id : null));
}

/** The open tasks of one list (tasks.list response); completed and deleted ones are left out. */
export function parseTasksPage(body: string): Page<Task> {
  return parsePage(body, (t) => {
    if (typeof t.id !== 'string' || t.status === 'completed' || t.deleted === true) return null;
    // "2026-12-22T00:00:00.000Z": the day counts as written, with no time zone conversion.
    const day = typeof t.due === 'string' ? t.due.slice(0, 10) : '';
    return {
      id: t.id,
      title: (typeof t.title === 'string' ? t.title.trim() : '') || UNTITLED,
      due: isValidDate(day) ? day : null,
    };
  });
}

/** Tasks stored on the device; whatever makes no sense is left out. */
export function parseStoredTasks(value: unknown): Task[] {
  if (!Array.isArray(value)) return [];
  return value.map(asObject).flatMap((t) => {
    if (typeof t.id !== 'string' || typeof t.title !== 'string') return [];
    return [{ id: t.id, title: t.title, due: typeof t.due === 'string' && isValidDate(t.due) ? t.due : null }];
  });
}

/** Groups by date relative to `day`; within each group, oldest first. */
export function groupTasksByDate(tasks: readonly Task[], day: string): TasksByDate {
  const dated = tasks.filter((t) => t.due !== null).sort((a, b) => (a.due ?? '').localeCompare(b.due ?? ''));
  return {
    overdue: dated.filter((t) => (t.due ?? '') < day),
    today: dated.filter((t) => t.due === day),
    upcoming: dated.filter((t) => (t.due ?? '') > day),
    undated: tasks.filter((t) => t.due === null),
  };
}
