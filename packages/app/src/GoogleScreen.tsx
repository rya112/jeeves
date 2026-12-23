import { isCalendarVisible } from '@jeeves/core';
import { useState } from 'preact/hooks';
import { formatReadAt } from './briefing.ts';
import type { GoogleAccount } from './google.ts';
import { LinkGoogle } from './LinkGoogle.tsx';
import type { AppStorage, StoredGoogle } from './storage.ts';

/** Links and unlinks the Google account, and chooses which calendars show up. */
export function GoogleScreen({
  storage,
  account,
  google,
  loading,
  link,
  onChange,
  onRefresh,
}: {
  storage: AppStorage;
  account: GoogleAccount;
  /** `null` if not linked. */
  google: StoredGoogle | null;
  loading: boolean;
  link(): Promise<void>;
  onChange(): void;
  onRefresh(): void;
}) {
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const choices = storage.calendarChoices();

  async function unlink() {
    setBusy(true);
    storage.clearGoogle();
    const { revoked } = await account.disconnect().catch(() => ({ revoked: false }));
    setMessage(
      revoked
        ? 'Google desvinculado. A cópia da agenda e das tarefas foi apagada deste celular.'
        : 'A cópia da agenda e das tarefas foi apagada deste celular, mas o Google não confirmou a retirada do acesso. Retire em myaccount.google.com/connections.',
    );
    setBusy(false);
    onChange();
  }

  function setVisible(id: string, visible: boolean) {
    storage.saveCalendarChoices({ ...choices, [id]: visible });
    onChange();
    // The events of a calendar that was off have not been read yet.
    onRefresh();
  }

  return (
    <main>
      <a class="back" href="#settings">
        ← Ajustes
      </a>
      <h1>Conta Google</h1>
      <p>Com um único vínculo, a agenda e as tarefas aparecem no app e nos avisos.</p>

      <section class="card" aria-label="O que o app faz com a conta">
        <h2>O que o app faz com a conta</h2>
        <ul class="card-list">
          <li>Só lê. Para criar, mudar ou concluir, use os apps do Google.</li>
          <li>O login é o do próprio Android: o Jeeves não vê a sua senha.</li>
          <li>A última leitura fica só neste celular. O app fala direto com o Google, sem servidor no meio.</li>
        </ul>
      </section>

      <div class="card">
        {google && (
          <p class="card-text">
            <strong>{google.needsReconnect ? 'O Google pediu para vincular de novo.' : 'Google vinculado.'}</strong>{' '}
            {loading ? 'Lendo…' : google.readAt ? `Última leitura: ${formatReadAt(google.readAt)}.` : 'Ainda sem leitura.'}
          </p>
        )}
        {(!google || google.needsReconnect || !google.readAt) && (
          <LinkGoogle label={google ? 'Vincular de novo' : 'Vincular Google'} link={link} />
        )}
        {google && (
          <button type="button" class="secondary" disabled={busy} onClick={() => void unlink()}>
            Desvincular
          </button>
        )}
      </div>
      {message && !google && (
        <p class="message" role="status">
          {message}
        </p>
      )}

      {google && google.calendars.length > 0 && (
        <fieldset class="settings calendars">
          <legend>
            <h2>Calendários</h2>
          </legend>
          {google.calendars.map((c) => (
            <label key={c.id} class="calendar">
              <input
                class="calendar-checkbox"
                type="checkbox"
                checked={isCalendarVisible(c, choices)}
                onChange={(e) => setVisible(c.id, e.currentTarget.checked)}
              />
              <span class="calendar-color" style={{ background: c.color }} aria-hidden="true" />
              <span>{c.name}</span>
            </label>
          ))}
          <p class="hint">Os desmarcados não aparecem no app. No começo, vale o que está marcado no Google Agenda.</p>
        </fieldset>
      )}
    </main>
  );
}
