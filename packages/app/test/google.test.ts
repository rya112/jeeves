import { describe, expect, it, vi } from 'vitest';
import {
  CALENDAR_DAYS,
  createGoogleAccount,
  GoogleError,
  type GooglePlugin,
  type GoogleResponse,
  linkGoogle,
  MAX_PAGES,
  refreshGoogle,
} from '../src/google.ts';
import { createStorage, NOTHING_READ, type StoredGoogle } from '../src/storage.ts';
import { memoryStore } from './helpers.ts';

const DAY = '2026-12-22';
const ok = (x: unknown): GoogleResponse => ({ status: 200, body: JSON.stringify(x) });

const MEETING = {
  id: 'e1',
  summary: 'Reunião',
  start: { dateTime: '2026-12-22T09:00:00-03:00' },
  end: { dateTime: '2026-12-22T10:00:00-03:00' },
};

function fakePlugin(overrides: Partial<GooglePlugin> = {}): GooglePlugin {
  return {
    connect: async () => {},
    disconnect: async () => ({ revoked: true }),
    calendars: async () => ok({ items: [{ id: 'work', summary: 'Trabalho', selected: true }] }),
    events: async () => ok({ items: [MEETING] }),
    taskLists: async () => ok({ items: [{ id: 'L1' }] }),
    tasks: async () => ok({ items: [{ id: 't1', title: 'A' }] }),
    ...overrides,
  };
}
const reasonOf = (p: Promise<unknown>) =>
  p.then(
    () => 'did not fail',
    (e: unknown) => (e instanceof GoogleError ? e.reason : e),
  );

describe('read', () => {
  it('tasks: combines all lists and all pages', async () => {
    const tasks = vi.fn(async ({ listId, pageToken }: { listId: string; pageToken?: string }) =>
      listId === 'L1' && !pageToken
        ? ok({ items: [{ id: 'a', title: 'A' }], nextPageToken: 'p2' })
        : ok({ items: [{ id: `${listId}-${pageToken ?? '1'}`, title: 'x' }] }),
    );
    const taskLists = async ({ pageToken }: { pageToken?: string }) =>
      pageToken ? ok({ items: [{ id: 'L2' }] }) : ok({ items: [{ id: 'L1' }], nextPageToken: 'q' });
    const { tasks: read } = await createGoogleAccount(fakePlugin({ taskLists, tasks })).read(DAY, {});
    expect(read.map((t) => t.id)).toEqual(['a', 'L1-p2', 'L2-1']);
    expect(tasks.mock.calls.map(([o]) => o)).toEqual([{ listId: 'L1' }, { listId: 'L1', pageToken: 'p2' }, { listId: 'L2' }]);
  });

  it('calendar: only asks for the visible ones, from today on, all pages', async () => {
    const calendars = async () =>
      ok({ items: ['work', 'home', 'holidays'].map((id) => ({ id, summary: id, selected: id !== 'holidays' })) });
    const events = vi.fn(async ({ pageToken }: Parameters<GooglePlugin['events']>[0]) =>
      pageToken ? ok({ items: [{ ...MEETING, id: 'e2' }] }) : ok({ items: [MEETING], nextPageToken: 'p2' }),
    );
    const read = await createGoogleAccount(fakePlugin({ calendars, events })).read(DAY, { home: false });
    expect(read.calendars.map((c) => c.id)).toEqual(['work', 'home', 'holidays']);
    expect(read.events.map((e) => e.id)).toEqual(['work/e1', 'work/e2']);
    // One day of slack on each side, for the time zones; the last day read is complete.
    const window = { calendarId: 'work', from: '2026-12-21T00:00:00.000Z', to: '2027-01-20T00:00:00.000Z' };
    expect(events.mock.calls.map(([o]) => o)).toEqual([window, { ...window, pageToken: 'p2' }]);
    expect(CALENDAR_DAYS).toBe(28);
    expect(read.eventsUntil).toBe('2027-01-18');
  });

  it('a calendar that no longer exists does not keep the others from being read', async () => {
    const calendars = async () => ok({ items: ['gone', 'work'].map((id) => ({ id, selected: true })) });
    const events = async ({ calendarId }: { calendarId: string }) =>
      calendarId === 'gone' ? { status: 404, body: '' } : ok({ items: [MEETING] });
    const read = await createGoogleAccount(fakePlugin({ calendars, events })).read(DAY, {});
    expect(read.events.map((e) => e.id)).toEqual(['work/e1']);
  });

  it('tells the reason for the failure, from the status or from the plugin code', async () => {
    const withStatus = (status: number, body = '') =>
      reasonOf(createGoogleAccount(fakePlugin({ tasks: async () => ({ status, body }) })).read(DAY, {}));
    expect(await withStatus(0)).toBe('offline');
    expect(await withStatus(401)).toBe('reconnect');
    expect(await withStatus(403, '{"error":{"status":"PERMISSION_DENIED"}}')).toBe('api-disabled');
    expect(await withStatus(403, '{"reason":"rateLimitExceeded"}')).toBe('failed');
    expect(await withStatus(500)).toBe('failed');
    const rejecting = (code?: string) =>
      reasonOf(createGoogleAccount(fakePlugin({ taskLists: () => Promise.reject(Object.assign(new Error('x'), { code })) })).read(DAY, {}));
    expect(await rejecting('CANCELLED')).toBe('cancelled');
    expect(await rejecting('PARTIAL')).toBe('partial');
    expect(await rejecting('RECONNECT')).toBe('reconnect');
    expect(await rejecting('OFFLINE')).toBe('offline');
    expect(await rejecting('NOT_REGISTERED')).toBe('not-registered');
    expect(await rejecting()).toBe('failed');
  });

  it('keeps what Google answered, from the plugin or from the response', async () => {
    const detailOf = (plugin: Partial<GooglePlugin>) =>
      createGoogleAccount(fakePlugin(plugin))
        .read(DAY, {})
        .then(
          () => 'did not fail',
          (e: unknown) => (e as GoogleError).detail,
        );
    const fromPlugin = Object.assign(new Error('x'), { code: 'NOT_REGISTERED', data: { detail: '10: ' } });
    expect(await detailOf({ taskLists: () => Promise.reject(fromPlugin) })).toBe('10: ');
    const answer = (status: number, body: string) => detailOf({ tasks: async () => ({ status, body }) });
    expect(await answer(403, '{"error":{"message":"API is disabled"}}')).toBe('HTTP 403: API is disabled');
    expect(await answer(500, '<html>')).toBe('HTTP 500');
    expect(await answer(500, 'null')).toBe('HTTP 500');
  });

  it('endless pagination: fails instead of showing half of it', async () => {
    const tasks = vi.fn(async () => ok({ items: [], nextPageToken: 'always' }));
    expect(await reasonOf(createGoogleAccount(fakePlugin({ tasks })).read(DAY, {}))).toBe('failed');
    expect(tasks).toHaveBeenCalledTimes(MAX_PAGES);
  });
});

describe('refreshGoogle', () => {
  const now = () => new Date('2026-12-22T10:00:00Z');
  const previous: StoredGoogle = {
    ...NOTHING_READ,
    readAt: '2026-12-21T10:00:00.000Z',
    tasks: [{ id: 'v', title: 'Old', due: null }],
    eventsUntil: '2027-01-17',
  };
  const linked = (stored = previous) => {
    const storage = createStorage(memoryStore());
    storage.saveGoogle(stored);
    return storage;
  };

  it('without Google linked, makes no call', async () => {
    const calendars = vi.fn();
    expect(await refreshGoogle(createStorage(memoryStore()), createGoogleAccount(fakePlugin({ calendars })), DAY)).toBeNull();
    expect(calendars).not.toHaveBeenCalled();
  });

  it('stores the new read, calendar and tasks together', async () => {
    const storage = linked({ ...previous, needsReconnect: true });
    expect(await refreshGoogle(storage, createGoogleAccount(fakePlugin()), DAY, now)).toBeNull();
    expect(storage.google()).toMatchObject({
      readAt: now().toISOString(),
      tasks: [{ id: 't1', title: 'A', due: null }],
      events: [{ id: 'work/e1', title: 'Reunião', calendarId: 'work' }],
      needsReconnect: false,
    });
  });

  it('offline halfway: the previous copy stays whole', async () => {
    const storage = linked();
    const plugin = fakePlugin({ taskLists: async () => ({ status: 0, body: '' }) });
    expect((await refreshGoogle(storage, createGoogleAccount(plugin), DAY))?.reason).toBe('offline');
    expect(storage.google()).toEqual(previous);
  });

  it('access removed: the copy stays and the screen asks to link again', async () => {
    const storage = linked();
    await refreshGoogle(storage, createGoogleAccount(fakePlugin({ calendars: async () => ({ status: 401, body: '' }) })), DAY);
    expect(storage.google()).toEqual({ ...previous, needsReconnect: true });
  });

  it('unlinking in the middle of a read does not bring the copy back', async () => {
    const storage = linked();
    const tasks = async () => {
      storage.clearGoogle();
      return ok({ items: [{ id: 't1', title: 'A' }] });
    };
    await refreshGoogle(storage, createGoogleAccount(fakePlugin({ tasks })), DAY);
    expect(storage.google()).toBeNull();
  });
});

describe('linkGoogle', () => {
  it('refused or with a permission missing: stays not linked', async () => {
    const storage = createStorage(memoryStore());
    const connect = () => Promise.reject(Object.assign(new Error('x'), { code: 'PARTIAL' }));
    expect(await reasonOf(linkGoogle(storage, createGoogleAccount(fakePlugin({ connect })), DAY))).toBe('partial');
    expect(storage.google()).toBeNull();
  });

  it('links and does the first read; if only the read fails, stays linked and says why', async () => {
    const storage = createStorage(memoryStore());
    await linkGoogle(storage, createGoogleAccount(fakePlugin()), DAY);
    expect(storage.google()?.events).toHaveLength(1);

    const other = createStorage(memoryStore());
    const calendars = async () => ({ status: 403, body: '{}' });
    expect(await reasonOf(linkGoogle(other, createGoogleAccount(fakePlugin({ calendars })), DAY))).toBe('api-disabled');
    expect(other.google()).toEqual(NOTHING_READ);
  });
});
