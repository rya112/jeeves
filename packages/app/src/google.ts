/**
 * The person's Google account, read-only: calendar and tasks, with a single link. The login and
 * the requests live in GooglePlugin.java: the token never comes through here, and the plugin
 * only does GET on Google's APIs. In the browser (development and tests), a sample account.
 */
import { Capacitor, registerPlugin } from '@capacitor/core';
import {
  addDays,
  type CalendarChoices,
  type CalendarEvent,
  calendarWindow,
  isCalendarVisible,
  type Page,
  parseCalendarsPage,
  parseEventsPage,
  parseTaskListsPage,
  parseTasksPage,
  type Task,
} from '@jeeves/core';
import { type AppStorage, type GoogleData, NOTHING_READ } from './storage.ts';

export type FailureReason = 'cancelled' | 'partial' | 'reconnect' | 'offline' | 'not-registered' | 'api-disabled' | 'failed';

const MESSAGE: Record<FailureReason, string> = {
  cancelled: 'O vínculo não foi concluído.',
  partial: 'Faltou uma permissão. Vincule de novo e deixe marcadas a agenda e as tarefas.',
  reconnect: 'O Google pediu para vincular a conta de novo.',
  offline: 'Sem conexão com o Google agora.',
  'not-registered': 'O Google não reconheceu este app. Confira o cadastro no Google Cloud (nome do pacote e SHA-1).',
  'api-disabled': 'O Google recusou a leitura. Confira se a Google Calendar API e a Google Tasks API estão ativadas no Google Cloud.',
  failed: 'Não foi possível ler a agenda e as tarefas do Google agora.',
};

export class GoogleError extends Error {
  readonly reason: FailureReason;
  /** What Google answered (code and text), to find the cause; never the token. */
  readonly detail: string | null;
  constructor(reason: FailureReason, detail: string | null = null) {
    super(MESSAGE[reason]);
    this.reason = reason;
    this.detail = detail;
  }
}

export interface GoogleResponse {
  /** HTTP status; 0 when offline. */
  readonly status: number;
  readonly body: string;
}

type PageOptions = { pageToken?: string };

/** What the native side offers. */
export interface GooglePlugin {
  /** Opens Google's screen if the permissions have not been given yet. */
  connect(): Promise<void>;
  /** Removes the app's access from the Google account; `revoked` tells whether Google confirmed. */
  disconnect(): Promise<{ revoked: boolean }>;
  calendars(options: PageOptions): Promise<GoogleResponse>;
  /** `from` and `to` in ISO 8601. */
  events(options: PageOptions & { calendarId: string; from: string; to: string }): Promise<GoogleResponse>;
  taskLists(options: PageOptions): Promise<GoogleResponse>;
  tasks(options: PageOptions & { listId: string }): Promise<GoogleResponse>;
}

export interface GoogleAccount {
  connect(): Promise<void>;
  disconnect(): Promise<{ revoked: boolean }>;
  /** The open tasks and the events of the visible calendars, from `day` on. Throws `GoogleError`. */
  read(day: string, choices: CalendarChoices): Promise<GoogleData>;
}

/**
 * How many days the app reads, today included. Twice the two weeks of reminders: they still know the
 * calendar if the app is opened offline a while after the last read.
 */
export const CALENDAR_DAYS = 28;

/** Guards against a response that never ends: 50 pages are 5,000 tasks in one list. */
export const MAX_PAGES = 50;

const REASON_BY_CODE: Record<string, FailureReason> = {
  CANCELLED: 'cancelled',
  PARTIAL: 'partial',
  RECONNECT: 'reconnect',
  OFFLINE: 'offline',
  NOT_REGISTERED: 'not-registered',
};

function toGoogleError(e: unknown): GoogleError {
  if (e instanceof GoogleError) return e;
  const { code, data } = (e ?? {}) as { code?: string; data?: { detail?: unknown } };
  const detail = typeof data?.detail === 'string' ? data.detail : null;
  return new GoogleError(REASON_BY_CODE[code ?? ''] ?? 'failed', detail);
}

/** "HTTP 403: Google Tasks API has not been used in project…", from an error response. */
function describeResponse({ status, body }: GoogleResponse): string {
  let message: unknown;
  try {
    message = (JSON.parse(body) as { error?: { message?: unknown } } | null)?.error?.message;
  } catch {
    // Not JSON: the status alone will do.
  }
  return typeof message === 'string' ? `HTTP ${status}: ${message.slice(0, 200)}` : `HTTP ${status}`;
}

function bodyOrThrow(response: GoogleResponse): string {
  const { status, body } = response;
  if (status === 200) return body;
  if (status === 0) throw new GoogleError('offline');
  if (status === 401) throw new GoogleError('reconnect', describeResponse(response));
  // 403 is also used for too many requests, which goes away by itself.
  if (status === 403 && !/rateLimitExceeded|quotaExceeded/i.test(body)) throw new GoogleError('api-disabled', describeResponse(response));
  throw new GoogleError('failed', describeResponse(response));
}

async function readAllPages<T>(request: (page: PageOptions) => Promise<GoogleResponse>, parse: (body: string) => Page<T>): Promise<T[]> {
  const items: T[] = [];
  let pageToken: string | undefined;
  for (let i = 0; i < MAX_PAGES; i++) {
    const page = parse(bodyOrThrow(await request(pageToken ? { pageToken } : {})));
    items.push(...page.items);
    if (page.nextPageToken === null) return items;
    pageToken = page.nextPageToken;
  }
  // Half a list would look complete: better to say it failed.
  throw new GoogleError('failed');
}

export function createGoogleAccount(plugin: GooglePlugin): GoogleAccount {
  const attempt = async <T>(action: () => Promise<T>): Promise<T> => {
    try {
      return await action();
    } catch (e) {
      throw toGoogleError(e);
    }
  };

  async function readTasks(): Promise<Task[]> {
    const listIds = await readAllPages((page) => plugin.taskLists(page), parseTaskListsPage);
    const tasks: Task[] = [];
    for (const listId of listIds) {
      tasks.push(...(await readAllPages((page) => plugin.tasks({ listId, ...page }), parseTasksPage)));
    }
    return tasks;
  }

  async function readCalendar(day: string, choices: CalendarChoices): Promise<Omit<GoogleData, 'tasks'>> {
    const calendars = await readAllPages((page) => plugin.calendars(page), parseCalendarsPage);
    const { from, to } = calendarWindow(day, CALENDAR_DAYS);
    const window = { from: new Date(from).toISOString(), to: new Date(to).toISOString() };
    const events: CalendarEvent[] = [];
    for (const { id: calendarId } of calendars.filter((c) => isCalendarVisible(c, choices))) {
      const request = async (page: PageOptions) => {
        const response = await plugin.events({ calendarId, ...window, ...page });
        // A subscribed calendar that no longer exists must not keep the others from being read.
        return response.status === 404 || response.status === 410 ? { status: 200, body: '{}' } : response;
      };
      events.push(...(await readAllPages(request, (body) => parseEventsPage(body, calendarId))));
    }
    return { calendars, events, eventsUntil: addDays(day, CALENDAR_DAYS - 1) };
  }

  return {
    connect: () => attempt(() => plugin.connect()),
    disconnect: () => attempt(() => plugin.disconnect()),
    read: (day, choices) => attempt(async () => ({ ...(await readCalendar(day, choices)), tasks: await readTasks() })),
  };
}

/** Reads from Google and stores. On failure, the previous copy stays and the error goes back to the screen. */
export async function refreshGoogle(
  storage: AppStorage,
  google: GoogleAccount,
  day: string,
  now: () => Date = () => new Date(),
): Promise<GoogleError | null> {
  if (storage.google() === null) return null;
  try {
    const data = await google.read(day, storage.calendarChoices());
    // Unlinked while reading: do not bring the deleted copy back.
    if (storage.google() !== null) storage.saveGoogle({ ...data, readAt: now().toISOString(), needsReconnect: false });
    return null;
  } catch (e) {
    const error = toGoogleError(e);
    const stored = storage.google();
    if (error.reason === 'reconnect' && stored) storage.saveGoogle({ ...stored, needsReconnect: true });
    return error;
  }
}

/** Opens Google's screen and does the first read. Throws `GoogleError`. */
export async function linkGoogle(storage: AppStorage, google: GoogleAccount, day: string): Promise<void> {
  await google.connect();
  storage.saveGoogle({ ...(storage.google() ?? NOTHING_READ), needsReconnect: false });
  const failure = await refreshGoogle(storage, google, day);
  if (failure) throw failure;
}

/** On the device, the plugin; in the browser, the sample account. */
export function deviceGoogleAccount(): GoogleAccount {
  return Capacitor.isNativePlatform() ? createGoogleAccount(registerPlugin<GooglePlugin>('Google')) : sampleGoogleAccount();
}

/** To see the app in the browser: two calendars, three events today and four tasks. */
export function sampleGoogleAccount(): GoogleAccount {
  return {
    connect: async () => {},
    disconnect: async () => ({ revoked: true }),
    async read(day, choices) {
      const [y, m, d] = day.split('-').map(Number) as [number, number, number];
      const at = (hours: number, minutes = 0) => new Date(y, m - 1, d, hours, minutes).getTime();
      const midnight = Date.parse(`${day}T00:00:00Z`);
      const calendars = [
        { id: 'personal', name: 'Pessoal', color: '#2e7d32', selected: true },
        { id: 'work', name: 'Trabalho', color: '#1565c0', selected: true },
      ];
      const events: CalendarEvent[] = [
        { id: 'e-1', title: 'Aniversário da Ana', start: midnight, end: midnight + 86_400_000, allDay: true, calendarId: 'personal' },
        { id: 'e-2', title: 'Reunião de equipe', start: at(9), end: at(10), allDay: false, calendarId: 'work' },
        { id: 'e-3', title: 'Academia', start: at(18, 30), end: at(19, 30), allDay: false, calendarId: 'personal' },
      ];
      const visible = new Set(calendars.filter((c) => isCalendarVisible(c, choices)).map((c) => c.id));
      return {
        calendars,
        events: events.filter((e) => visible.has(e.calendarId)),
        eventsUntil: addDays(day, CALENDAR_DAYS - 1),
        tasks: [
          { id: 's-1', title: 'Pagar a conta de luz', due: addDays(day, -1) },
          { id: 's-2', title: 'Comprar pão', due: day },
          { id: 's-3', title: 'Renovar a CNH', due: addDays(day, 5) },
          { id: 's-4', title: 'Escolher um livro', due: null },
        ],
      };
    },
  };
}
