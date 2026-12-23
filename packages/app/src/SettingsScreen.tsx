import type { TodayCalendar } from './calendar.ts';
import { Icon, type IconName } from './components.tsx';
import type { AppStorage } from './storage.ts';

/** Page with the published versions: the app checks nothing, the browser is what opens it. */
export const RELEASES_PAGE = 'https://github.com/rya112/jeeves/releases';

/** The installed version; in published ones, the link to see if there is a newer one. */
function Version() {
  if (!/^v\d+\.\d+\.\d+$/.test(__BUILD__)) return <>{__BUILD__}</>;
  return (
    <a href={RELEASES_PAGE} aria-label={`Versão ${__BUILD__.slice(1)}: ver se há uma mais nova no GitHub`}>
      {__BUILD__}
    </a>
  );
}

function SettingLink({ href, icon, title, status }: { href: string; icon: IconName; title: string; status: string }) {
  return (
    <li>
      <a class="setting" href={href}>
        <Icon name={icon} class="setting-icon" />
        <span>
          <strong>{title}</strong>
          <span class="hint">{status}</span>
        </span>
        <Icon name="next" class="setting-next" />
      </a>
    </li>
  );
}

function calendarStatus(calendar: TodayCalendar | null): string {
  if (!calendar) return 'Lendo…';
  if (calendar.status === 'off') return 'Desligada';
  if (calendar.status === 'no-permission') return 'Sem permissão do Android';
  return calendar.status === 'ok' ? 'Ligada' : 'Ligada, mas a leitura falhou';
}

/** What the app reads and when it reminds, each with its own screen. */
export function SettingsScreen({ storage, calendar }: { storage: AppStorage; calendar: TodayCalendar | null }) {
  const tasks = storage.tasks();
  const { enabled, morning, evening } = storage.reminderSettings();
  return (
    <main>
      <h1>Ajustes</h1>
      <section>
        <h2>O que o Jeeves lê</h2>
        <ul class="list">
          <SettingLink href="#calendar" icon="calendar" title="Agenda" status={calendarStatus(calendar)} />
          <SettingLink
            href="#google"
            icon="tasks"
            title="Tarefas do Google"
            status={!tasks ? 'Não vinculadas' : tasks.needsReconnect ? 'O Google pediu para vincular de novo' : 'Conta vinculada'}
          />
        </ul>
      </section>
      <section>
        <h2>Quando ele avisa</h2>
        <ul class="list">
          <SettingLink
            href="#reminders"
            icon="bell"
            title="Resumo da manhã"
            status={enabled && morning ? `Todos os dias às ${morning}` : 'Desligado'}
          />
          <SettingLink
            href="#reminders"
            icon="bell"
            title="Check-in da noite"
            status={enabled && evening ? `Às ${evening}, se algo ficou em aberto` : 'Desligado'}
          />
        </ul>
      </section>
      <section class="note">
        <h2>Só lê, nunca muda nada</h2>
        <p>Para criar ou concluir, use os apps do Google. Os dados ficam neste celular.</p>
      </section>
      <p class="hint">
        Versão: <Version />
      </p>
    </main>
  );
}
