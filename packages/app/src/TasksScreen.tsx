import { groupTasksByDate, type Task } from '@jeeves/core';
import { formatReadAt } from './briefing.ts';
import { TaskList } from './components.tsx';
import type { StoredTasks } from './storage.ts';

/** All open tasks, grouped by date. Read-only. */
export function TasksScreen({ day, tasks, error }: { day: string; tasks: StoredTasks | null; error: string | null }) {
  if (!tasks) {
    return (
      <main>
        <h1>Tarefas</h1>
        <p>Com o Google vinculado, as suas tarefas abertas aparecem aqui.</p>
        <a class="primary" href="#google">
          Vincular tarefas do Google
        </a>
      </main>
    );
  }
  const { overdue, today, upcoming, undated } = groupTasksByDate(tasks.tasks, day);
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
        <p class="hint">{tasks.readAt ? `Lidas do Google em ${formatReadAt(tasks.readAt)}` : 'Ainda sem leitura.'}</p>
      </header>
      {error && (
        <p class="hint">
          {error} <a href="#google">Ver conta do Google</a>
        </p>
      )}
      {tasks.readAt && tasks.tasks.length === 0 && <p>Nenhuma tarefa em aberto.</p>}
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
