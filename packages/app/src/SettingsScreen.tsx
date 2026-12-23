import { isCalendarVisible } from '@jeeves/core';
import { Icon, type IconName } from './components.tsx';
import type { AppStorage, StoredGoogle } from './storage.ts';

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

function accountStatus(google: StoredGoogle | null): string {
  if (!google) return 'Não vinculada';
  return google.needsReconnect ? 'O Google pediu para vincular de novo' : 'Vinculada: agenda e tarefas';
}

/** What the app reads and when it reminds, each with its own screen. */
export function SettingsScreen({ storage, google }: { storage: AppStorage; google: StoredGoogle | null }) {
  const choices = storage.calendarChoices();
  const visible = google?.calendars.filter((c) => isCalendarVisible(c, choices)).length ?? 0;
  const { enabled, morning, evening } = storage.reminderSettings();
  return (
    <main>
      <h1>Ajustes</h1>
      <section>
        <h2>O que o Jeeves lê</h2>
        <ul class="list">
          <SettingLink href="#google" icon="account" title="Conta Google" status={accountStatus(google)} />
          {google && google.calendars.length > 0 && (
            <SettingLink
              href="#google"
              icon="calendar"
              title="Calendários"
              status={`${visible} de ${google.calendars.length} ${google.calendars.length === 1 ? 'aparece' : 'aparecem'} no app`}
            />
          )}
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
