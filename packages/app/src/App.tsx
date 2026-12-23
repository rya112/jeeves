import { groupTasksByDate, longDay, splitDay } from '@jeeves/core';
import { daySummary, formatReadAt, greeting, timeUntil } from './briefing.ts';
import type { TodayCalendar } from './calendar.ts';
import { EventList, Icon, TaskList } from './components.tsx';
import { Logo } from './Logo.tsx';
import type { StoredTasks } from './storage.ts';

function Agenda({ calendar, time }: { calendar: TodayCalendar; time: string }) {
  if (calendar.status === 'off') return null;
  if (calendar.status !== 'ok') {
    return (
      <p class="hint">
        {calendar.status === 'no-permission'
          ? 'A agenda está ligada, mas o Android não deixa mais o app ler o calendário.'
          : 'Não foi possível ler a agenda agora.'}{' '}
        <a href="#calendar">Ver agenda</a>
      </p>
    );
  }
  const { allDay, focus, ongoing, later, past } = splitDay(calendar.events, time);
  return (
    <>
      {focus?.startTime && (
        <section class="focus" aria-label={ongoing ? 'Compromisso de agora' : 'Próximo compromisso'}>
          <p>{ongoing ? 'Agora' : `A seguir, ${timeUntil(time, focus.startTime)}`}</p>
          <h2>{focus.title}</h2>
          <p class="focus-time">
            {focus.startTime}
            {focus.endTime && ` às ${focus.endTime}`}
          </p>
        </section>
      )}
      {allDay.length > 0 && (
        <section>
          <h2>O dia todo</h2>
          <ul class="list">
            {allDay.map((e) => (
              <li key={e.id} class="row">
                <span class="title">{e.title}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
      {later.length > 0 && (
        <section>
          <h2>{focus ? 'Depois' : 'Agenda'}</h2>
          <EventList events={later} />
        </section>
      )}
      {past.length > 0 && (
        <details>
          <summary>Mais cedo ({past.length})</summary>
          <EventList events={past} />
        </details>
      )}
      {calendar.events.length === 0 && (
        <section>
          <h2>Agenda</h2>
          <p class="hint">Nenhum compromisso hoje.</p>
        </section>
      )}
    </>
  );
}

/** Nothing linked yet: what the app is, and the two sources to turn on. */
function Welcome() {
  return (
    <main class="welcome">
      <div class="welcome-banner">
        <span>Jeeves</span>
        <Logo class="welcome-logo" />
      </div>
      <header>
        <h1>Às suas ordens.</h1>
        <p class="lead">O Jeeves reúne o seu dia num lugar só. Ele só lê, nunca muda nada.</p>
      </header>
      <section>
        <h2>Agenda</h2>
        <p class="hint">Os compromissos dos calendários deste celular.</p>
        <a class="primary" href="#calendar">
          Ligar agenda
        </a>
      </section>
      <section>
        <h2>Tarefas do Google</h2>
        <p class="hint">O login é o do Android. O app não vê a sua senha.</p>
        <a class="primary" href="#google">
          Vincular tarefas do Google
        </a>
      </section>
    </main>
  );
}

/** The Today screen: the day's calendar and tasks, read-only. */
export function App({
  day,
  time,
  calendar,
  tasks,
  error,
  loading,
  onRefresh,
}: {
  day: string;
  /** "HH:MM" now, in the device's time zone. */
  time: string;
  /** `null` before the first read. */
  calendar: TodayCalendar | null;
  /** `null` if Google is not linked. */
  tasks: StoredTasks | null;
  error: string | null;
  loading: boolean;
  onRefresh(): void;
}) {
  const calendarOff = calendar?.status === 'off';
  if (calendarOff && !tasks) return <Welcome />;

  const { overdue, today, upcoming, undated } = groupTasksByDate(tasks?.tasks ?? [], day);
  const more = upcoming.length + undated.length;
  // Only sums up the day once there is something read: "nothing today" must be true.
  const hasRead = calendar?.status === 'ok' || Boolean(tasks?.readAt);
  return (
    <main>
      <header>
        <div class="top">
          <Logo class="top-logo" />
          <span>{longDay(day)}</span>
          <button
            type="button"
            class={loading ? 'refresh loading' : 'refresh'}
            aria-label={loading ? 'Lendo' : 'Atualizar'}
            disabled={loading}
            onClick={onRefresh}
          >
            <Icon name="refresh" />
          </button>
        </div>
        <h1>{greeting(time)}</h1>
        {hasRead && (
          <p class="lead">
            {daySummary({
              events: calendar?.status === 'ok' ? calendar.events.length : 0,
              tasks: overdue.length + today.length,
              overdue: overdue.length,
            })}
          </p>
        )}
      </header>
      {calendar && <Agenda calendar={calendar} time={time} />}
      {tasks && (
        <section>
          <h2>Tarefas</h2>
          {error && (
            <p class="hint">
              {error} {tasks.readAt && `Mostrando a leitura de ${formatReadAt(tasks.readAt)}. `}
              <a href="#google">Ver conta do Google</a>
            </p>
          )}
          {overdue.length + today.length > 0 && <TaskList tasks={[...overdue, ...today]} day={day} />}
          {tasks.readAt && overdue.length + today.length === 0 && <p class="hint">Nenhuma tarefa vence hoje.</p>}
          {more > 0 && (
            <a class="more" href="#tasks">
              {more === 1 ? 'Ver mais 1 tarefa' : `Ver mais ${more} tarefas`}
              <Icon name="next" />
            </a>
          )}
        </section>
      )}
      {calendarOff && (
        <a class="primary" href="#calendar">
          Ligar agenda
        </a>
      )}
      {calendar && !tasks && (
        <a class="primary" href="#google">
          Vincular tarefas do Google
        </a>
      )}
    </main>
  );
}
