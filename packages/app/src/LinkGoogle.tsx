import { useState } from 'preact/hooks';
import { GoogleError } from './google.ts';

/** The button that opens Google's screen, with the failure right below it. */
export function LinkGoogle({ label, link }: { label: string; link(): Promise<void> }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<{ text: string; detail: string | null } | null>(null);

  async function run() {
    setError(null);
    setBusy(true);
    try {
      await link();
    } catch (e) {
      setError({
        text: e instanceof Error ? e.message : 'Não foi possível falar com o Google.',
        detail: e instanceof GoogleError ? e.detail : null,
      });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div class="link-google">
      <button type="button" class="primary" disabled={busy} onClick={() => void run()}>
        {busy ? 'Falando com o Google…' : label}
      </button>
      {error && (
        <div class="error" role="alert">
          <p>{error.text}</p>
          {error.detail && <p class="error-detail">Resposta do Google: {error.detail}</p>}
        </div>
      )}
    </div>
  );
}
