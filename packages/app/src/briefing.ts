/** The words of the Today screen: greeting, the day in one sentence, time until the next event. */

/** "Bom dia.", from the current time ("HH:MM"). */
export function greeting(time: string): string {
  if (time >= '05:00' && time < '12:00') return 'Bom dia.';
  return time >= '12:00' && time < '18:00' ? 'Boa tarde.' : 'Boa noite.';
}

export interface DayCounts {
  readonly events: number;
  /** Open tasks for today, including the overdue ones. */
  readonly tasks: number;
  readonly overdue: number;
}

/** "Hoje há 3 compromissos e 2 tarefas, uma delas atrasada." */
export function daySummary({ events, tasks, overdue }: DayCounts): string {
  const allOverdue = overdue > 0 && overdue === tasks;
  const parts: string[] = [];
  if (events > 0) parts.push(events === 1 ? '1 compromisso' : `${events} compromissos`);
  if (tasks > 0) {
    const late = allOverdue ? (tasks === 1 ? ' atrasada' : ' atrasadas') : '';
    parts.push(`${tasks === 1 ? '1 tarefa' : `${tasks} tarefas`}${late}`);
  }
  if (parts.length === 0) return 'Nada marcado para hoje.';
  const someOverdue = overdue === 1 ? ', uma delas atrasada' : `, ${overdue} delas atrasadas`;
  return `Hoje há ${parts.join(' e ')}${overdue > 0 && !allOverdue ? someOverdue : ''}.`;
}

/** "em 25 minutos", "em 2 h 10 min"; both times on the same day. */
export function timeUntil(from: string, to: string): string {
  const minutes = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3));
  const total = minutes(to) - minutes(from);
  if (total < 60) return `em ${total} ${total === 1 ? 'minuto' : 'minutos'}`;
  const rest = total % 60;
  return `em ${Math.floor(total / 60)} h${rest > 0 ? ` ${rest} min` : ''}`;
}

/** "22/12 às 07:05", in the device's time zone. */
export function formatReadAt(iso: string): string {
  const d = new Date(iso);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)} às ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
