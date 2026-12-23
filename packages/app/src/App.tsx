import { type DayEvent, groupTasksByDate, longDay, splitDay } from '@jeeves/core';
import { daySummary, formatReadAt, greeting, timeUntil } from './briefing.ts';
import { EventList, Icon, TaskList } from './components.tsx';
import { LinkGoogle } from './LinkGoogle.tsx';
import { Logo } from './Logo.tsx';
import type { StoredGoogle } from './storage.ts';

function Agenda({ events, time }: { events: readonly DayEvent[]; time: string }) {
  const { allDay, focus, ongoing, later, past } = splitDay(events, time);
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
      {events.length === 0 && (
        <section>
          <h2>Agenda</h2>
          <p class="hint">Nenhum compromisso hoje.</p>
        </section>
      )}
    </>
  );
}

/** Google not linked yet: what the app is, and the one thing to do. */
function Welcome({ link }: { link(): Promise<void> }) {
  return (
    <main class="welcome">
      <div class="welcome-banner">
        <span>Jeeves</span>
        <Logo class="welcome-logo" />
      </div>
      <header>
        <h1>Às suas ordens.</h1>
        <p class="lead">O Jeeves reúne a agenda e as tarefas do Google num lugar só. Ele só lê, nunca muda nada.</p>
      </header>
      <LinkGoogle label="Vincular Google" link={link} />
      <p class="hint">
        O login é o do Android: o app não vê a sua senha. Na tela do Google, deixe marcadas a agenda e as tarefas. Os dados ficam neste
        celular.
      </p>
    </main>
  );
}

/** The Today screen: the day's calendar and tasks, read-only. */
export function App({
  day,
  time,
  google,
  events,
  error,
  loading,
  link,
  onRefresh,
}: {
  day: string;
  /** "HH:MM" now, in the device's time zone. */
  time: string;
  /** `null` if Google is not linked. */
  google: StoredGoogle | null;
  /** Today's events; `null` if the last read does not cover today. */
  events: readonly DayEvent[] | null;
  error: string | null;
  loading: boolean;
  link(): Promise<void>;
  onRefresh(): void;
}) {
  if (!google) return <Welcome link={link} />;

  const { overdue, today, upcoming, undated } = groupTasksByDate(google.tasks, day);
  const more = upcoming.length + undated.length;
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
        {/* Only sums up the day once it was read: "nothing today" must be true. */}
        {google.readAt && events && (
          <p class="lead">
            {daySummary({
              events: events.length,
              tasks: overdue.length + today.length,
              overdue: overdue.length,
            })}
          </p>
        )}
      </header>
      {error && (
        <p class="hint">
          {error} {google.readAt && `Mostrando a leitura de ${formatReadAt(google.readAt)}. `}
          <a href="#google">Ver conta Google</a>
        </p>
      )}
      {events && <Agenda events={events} time={time} />}
      {google.readAt && (
        <section>
          <h2>Tarefas</h2>
          {overdue.length + today.length > 0 ? (
            <TaskList tasks={[...overdue, ...today]} day={day} />
          ) : (
            <p class="hint">Nenhuma tarefa vence hoje.</p>
          )}
          {more > 0 && (
            <a class="more" href="#tasks">
              {more === 1 ? 'Ver mais 1 tarefa' : `Ver mais ${more} tarefas`}
              <Icon name="next" />
            </a>
          )}
        </section>
      )}
    </main>
  );
}
