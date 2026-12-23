import { groupTasksByDate, type Task } from '@jeeves/core';
import { formatReadAt } from './briefing.ts';
import { TaskList } from './components.tsx';
import type { StoredGoogle } from './storage.ts';

/** All open tasks, grouped by date. Read-only. */
export function TasksScreen({ day, google, error }: { day: string; google: StoredGoogle | null; error: string | null }) {
  if (!google) {
    return (
      <main>
        <h1>Tarefas</h1>
        <p>Com a conta Google vinculada, as suas tarefas abertas aparecem aqui.</p>
        <a class="primary" href="#google">
          Vincular Google
        </a>
      </main>
    );
  }
  const { overdue, today, upcoming, undated } = groupTasksByDate(google.tasks, day);
  const groups: { title: string; tasks: readonly Task[] }[] = [
    { title: 'Atrasadas', tasks: overdue },
    { title: 'Hoje', tasks: today },
    { title: 'Próximas', tasks: upcoming },
    { title: 'Sem data', tasks: undated },
  ];
  return (
    <main>
      <header>
        <h1>Tarefas</h1>
        <p class="hint">{google.readAt ? `Lidas do Google em ${formatReadAt(google.readAt)}` : 'Ainda sem leitura.'}</p>
      </header>
      {error && (
        <p class="hint">
          {error} <a href="#google">Ver conta Google</a>
        </p>
      )}
      {google.readAt && google.tasks.length === 0 && <p>Nenhuma tarefa em aberto.</p>}
      {groups
        .filter((g) => g.tasks.length > 0)
        .map((g) => (
          <section key={g.title}>
            <h2 class={g.title === 'Atrasadas' ? 'overdue' : undefined}>{g.title}</h2>
            <TaskList tasks={g.tasks} day={day} />
          </section>
        ))}
    </main>
  );
}
