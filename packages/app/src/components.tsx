import { addDays, type DayEvent, shortDay, type Task } from '@jeeves/core';

const ICONS = {
  today: 'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4',
  tasks: 'M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01',
  settings: 'M4 7h9M17 7h3M4 17h3M11 17h9M15 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4M9 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4',
  account: 'M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8M4 20c.5-3.5 4-5 8-5s7.5 1.5 8 5',
  next: 'M9 6l6 6-6 6',
  refresh: 'M20 11a8 8 0 1 0-2 6M20 5v6h-6',
  calendar: 'M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2M4 10h16M8 3v4M16 3v4',
  bell: 'M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4',
} as const;

export type IconName = keyof typeof ICONS;

export function Icon({ name, class: extra }: { name: IconName; class?: string }) {
  return (
    <svg class={extra ? `icon ${extra}` : 'icon'} viewBox="0 0 24 24" aria-hidden="true">
      <path d={ICONS[name]} />
    </svg>
  );
}

const TABS = [
  { id: 'today', label: 'Hoje' },
  { id: 'tasks', label: 'Tarefas' },
  { id: 'settings', label: 'Ajustes' },
] as const;

export type Tab = (typeof TABS)[number]['id'];

export function TabBar({ current }: { current: Tab }) {
  return (
    <nav class="tabs" aria-label="Principal">
      {TABS.map((t) => (
        <a key={t.id} href={`#${t.id}`} aria-current={t.id === current ? 'page' : undefined}>
          <Icon name={t.id} />
          {t.label}
        </a>
      ))}
    </nav>
  );
}

/** "ontem", "hoje", "amanhã", "ter 08/12"… */
export function dateLabel(due: string, day: string): string {
  if (due === day) return 'hoje';
  if (due === addDays(day, -1)) return 'ontem';
  return due === addDays(day, 1) ? 'amanhã' : shortDay(due);
}

export function TaskList({ tasks, day }: { tasks: readonly Task[]; day: string }) {
  return (
    <ul class="list">
      {tasks.map((t) => (
        <li key={t.id} class="row">
          <span class="title">{t.title}</span>
          {t.due !== null && <span class={t.due < day ? 'when overdue' : 'when'}>{dateLabel(t.due, day)}</span>}
        </li>
      ))}
    </ul>
  );
}

function eventStart(e: DayEvent): string {
  if (e.allDay) return 'Dia todo';
  return e.startTime ?? '00:00';
}

export function EventList({ events }: { events: readonly DayEvent[] }) {
  return (
    <ul class="list">
      {events.map((e) => (
        <li key={e.id} class="row">
          <span class="event-time">{eventStart(e)}</span>
          <span class="title">{e.title}</span>
          {!e.allDay && e.endTime && <span class="when">até {e.endTime}</span>}
        </li>
      ))}
    </ul>
  );
}
