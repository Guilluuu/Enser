import React, { useEffect, useState } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { GoogleSignup } from './components/auth/GoogleSignup';
import { MapPage } from './pages/MapPage';
import { authApi } from './api/endpoints';
import { useAuthStore } from './store/authStore';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      retry: 1,
    },
  },
});

const googleMessages: Record<string, string> = {
  cancelled: 'Se canceló el acceso con Google.',
  email_in_use: 'Este correo ya está registrado. Inicia sesión con tu contraseña.',
  expired: 'El alta con Google ha caducado. Vuelve a intentarlo.',
  error: 'No hemos podido iniciar sesión con Google. Vuelve a intentarlo.',
};

function removeGoogleResult() {
  const url = new URL(window.location.href);
  if (url.searchParams.has('googleAuth')) {
    url.searchParams.delete('googleAuth');
    window.history.replaceState(window.history.state, '', url);
  }
}

async function restoreSession() {
  await authApi.refresh();
  const token = useAuthStore.getState().token;
  if (!token) throw new Error('Missing access token');
  const me = await authApi.getMe();
  useAuthStore.getState().setAuth(useAuthStore.getState().token ?? token, me);
}

export const App: React.FC = () => {
  const [googleResult, setGoogleResult] = useState(() => new URLSearchParams(window.location.search).get('googleAuth'));

  useEffect(() => {
    if (googleResult !== 'signup') removeGoogleResult();
  }, [googleResult]);

  const signupPending = googleResult === 'signup';
  useEffect(() => {
    if (signupPending) return;
    let active = true;
    restoreSession().catch(() => {
      if (active) setGoogleResult((result) => result === 'success' ? 'error' : result);
    });
    return () => { active = false; };
  }, [signupPending]);

  const googleError = googleResult && Object.hasOwn(googleMessages, googleResult)
    ? googleMessages[googleResult] : undefined;

  return (
    <QueryClientProvider client={queryClient}>
      <MapPage googleError={googleError} dismissGoogleError={() => setGoogleResult(null)} />
      {googleResult === 'signup' && <GoogleSignup onFinish={setGoogleResult} />}
    </QueryClientProvider>
  );
};

export default App;
