import React, { useEffect, useState } from 'react';
import { isAxiosError } from 'axios';
import { api } from '../../api/axios';

const signupPath = '/auth/oauth2/google/signup';

interface PendingSignup {
  csrfToken: string;
  csrfHeader: string;
}

interface GoogleSignupProps {
  onFinish: (result: string | null) => void;
}

export function GoogleSignup({ onFinish }: GoogleSignupProps) {
  const [pending, setPending] = useState<PendingSignup>();
  const [username, setUsername] = useState('');
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    api.get<PendingSignup>(signupPath, { signal: controller.signal })
      .then(({ data }) => setPending(data))
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        onFinish(isAxiosError(failure) && failure.response?.status === 410 ? 'expired' : 'error');
      });
    return () => controller.abort();
  }, [onFinish]);

  async function complete(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!pending || busy || !username.trim()) return;
    setBusy(true);
    setError(undefined);
    try {
      await api.post(signupPath, { username: username.trim() }, {
        headers: { [pending.csrfHeader]: pending.csrfToken },
      });
      onFinish('success');
    } catch (failure) {
      if (isAxiosError(failure)) {
        const code = failure.response?.data?.code;
        if (code === 'username_taken') {
          setError('Ese nombre de usuario ya está ocupado.');
          return;
        }
        if (code === 'email_in_use') {
          onFinish(code);
          return;
        }
        if (failure.response?.status === 403 || failure.response?.status === 410) {
          onFinish('expired');
          return;
        }
      }
      setError('No hemos podido completar el alta. Vuelve a intentarlo.');
    } finally {
      setBusy(false);
    }
  }

  async function cancel() {
    if (!pending || busy) return;
    setBusy(true);
    try {
      await api.delete(signupPath, { headers: { [pending.csrfHeader]: pending.csrfToken } });
      onFinish(null);
    } catch (failure) {
      if (isAxiosError(failure) && failure.response?.status === 403) {
        onFinish('expired');
      } else {
        setError('No hemos podido cancelar el alta. Vuelve a intentarlo.');
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4 backdrop-blur-sm">
      <section role="dialog" aria-modal="true" aria-labelledby="google-signup-title"
        className="w-full max-w-sm rounded-3xl bg-white p-6 shadow-2xl">
        <h2 id="google-signup-title" className="text-lg font-bold text-zinc-900">Elige tu nombre de usuario</h2>
        <p className="my-2 text-sm text-zinc-500">Este nombre aparecerá en tus contribuciones públicas.</p>
        {error && <p role="alert" className="my-2 text-sm text-red-700">{error}</p>}
        <form onSubmit={complete} className="mt-4 space-y-3">
          <label htmlFor="google-alias" className="block text-sm font-medium">Nombre de usuario</label>
          <input id="google-alias" autoComplete="username" required maxLength={50}
            value={username} onChange={(event) => setUsername(event.target.value)}
            className="w-full rounded-xl border border-zinc-200 px-3 py-2 text-sm" />
          <button type="submit" disabled={busy || !pending || !username.trim()}
            className="w-full rounded-xl bg-zinc-900 py-2 text-sm text-white disabled:opacity-50">
            Crear cuenta
          </button>
          <button type="button" disabled={busy || !pending} onClick={() => void cancel()}
            className="w-full py-2 text-sm text-zinc-600 disabled:opacity-50">Cancelar</button>
        </form>
      </section>
    </div>
  );
}
