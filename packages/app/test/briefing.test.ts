import { describe, expect, it } from 'vitest';
import { daySummary, greeting, timeUntil } from '../src/briefing.ts';

it('greets by the time of day', () => {
  expect(['04:59', '05:00', '11:59', '12:00', '17:59', '18:00', '00:00'].map(greeting)).toEqual([
    'Boa noite.',
    'Bom dia.',
    'Bom dia.',
    'Boa tarde.',
    'Boa tarde.',
    'Boa noite.',
    'Boa noite.',
  ]);
});

describe('daySummary', () => {
  it.each([
    [{ events: 0, tasks: 0, overdue: 0 }, 'Nada marcado para hoje.'],
    [{ events: 1, tasks: 0, overdue: 0 }, 'Hoje há 1 compromisso.'],
    [{ events: 3, tasks: 2, overdue: 1 }, 'Hoje há 3 compromissos e 2 tarefas, uma delas atrasada.'],
    [{ events: 0, tasks: 5, overdue: 2 }, 'Hoje há 5 tarefas, 2 delas atrasadas.'],
    [{ events: 0, tasks: 1, overdue: 1 }, 'Hoje há 1 tarefa atrasada.'],
    [{ events: 2, tasks: 2, overdue: 2 }, 'Hoje há 2 compromissos e 2 tarefas atrasadas.'],
  ])('%o', (counts, text) => {
    expect(daySummary(counts)).toBe(text);
  });
});

it('time until the next event', () => {
  expect(timeUntil('09:05', '09:30')).toBe('em 25 minutos');
  expect(timeUntil('09:29', '09:30')).toBe('em 1 minuto');
  expect(timeUntil('09:30', '10:30')).toBe('em 1 h');
  expect(timeUntil('09:50', '12:00')).toBe('em 2 h 10 min');
});
