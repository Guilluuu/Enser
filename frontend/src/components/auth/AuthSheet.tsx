import React, { useEffect, useState } from 'react';
import { X, Lock, Mail, User as UserIcon, ArrowRight, ShieldCheck } from 'lucide-react';
import { isAxiosError } from 'axios';
import { api, apiBasePath } from '../../api/axios';
import { authApi } from '../../api/endpoints';
import { useAuthStore } from '../../store/authStore';

interface AuthSheetProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
  googleError?: string;
}

export const AuthSheet: React.FC<AuthSheetProps> = ({ isOpen, onClose, onSuccess, googleError }) => {
  const [isRegister, setIsRegister] = useState(false);
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const [googleEnabled, setGoogleEnabled] = useState(false);
  useEffect(() => {
    if (!isOpen) return;
    const controller = new AbortController();
    api.get<{ google: boolean }>('/auth/providers', { signal: controller.signal })
      .then(({ data }) => setGoogleEnabled(data.google))
      .catch(() => { if (!controller.signal.aborted) setGoogleEnabled(false); });
    return () => controller.abort();
  }, [isOpen]);

  const { setAuth } = useAuthStore();

  if (!isOpen) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);

    try {
      if (isRegister) {
        await authApi.register({ username, email, password });
      }

      const loginRes = await authApi.login({
        username: isRegister ? username : (email.includes('@') ? undefined : email),
        email: email.includes('@') ? email : undefined,
        password,
      });

      const tokenHeader = loginRes.headers['authorization'];
      const token = tokenHeader && tokenHeader.startsWith('Bearer ') ? tokenHeader.substring(7) : '';

      if (token) {

        const me = await authApi.getMe();
        setAuth(token, me);
        onSuccess();
        onClose();
      }
    } catch (err: unknown) {
      useAuthStore.getState().clearAuth();
      setError((isAxiosError(err) ? err.response?.data?.detail : undefined) || 'Credenciales incorrectas o error al registrar.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-sm animate-in fade-in duration-200">
      <div className="bg-white rounded-3xl max-w-sm w-full shadow-2xl border border-zinc-100 p-6 flex flex-col">
        {/* Header */}
        <div className="flex items-center justify-between mb-2">
          <div className="flex items-center gap-2">
            <div className="w-7 h-7 rounded-full bg-zinc-100 text-zinc-800 flex items-center justify-center">
              <ShieldCheck className="w-4 h-4 text-zinc-700" />
            </div>
            <h3 className="text-lg font-bold tracking-tight text-zinc-900">
              {isRegister ? 'Crear cuenta' : 'Iniciar sesión'}
            </h3>
          </div>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-zinc-100 hover:bg-zinc-200 flex items-center justify-center text-zinc-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <p className="text-xs text-zinc-500 mb-5 font-normal">
          {isRegister
            ? 'Regístrate para añadir baños, fotos y opiniones en el mapa.'
            : 'Accede con tu cuenta para interactuar con la comunidad.'}
        </p>

        {(error || googleError) && (
          <div className="mb-4 p-3 rounded-xl bg-red-50 text-red-700 text-xs border border-red-100 font-normal">
            {error || googleError}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-3">
          {isRegister && (
            <div>
              <div className="relative">
                <UserIcon className="w-4 h-4 text-zinc-400 absolute left-3.5 top-3.5" />
                <input
                  type="text"
                  required
                  placeholder="Nombre de usuario"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  className="w-full text-xs pl-10 pr-4 py-3 rounded-xl border border-zinc-200 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all placeholder-zinc-400"
                />
              </div>
            </div>
          )}

          <div>
            <div className="relative">
              <Mail className="w-4 h-4 text-zinc-400 absolute left-3.5 top-3.5" />
              <input
                type={isRegister ? 'email' : 'text'}
                required
                placeholder={isRegister ? 'Correo electrónico' : 'Usuario o email'}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="w-full text-xs pl-10 pr-4 py-3 rounded-xl border border-zinc-200 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all placeholder-zinc-400"
              />
            </div>
          </div>

          <div>
            <div className="relative">
              <Lock className="w-4 h-4 text-zinc-400 absolute left-3.5 top-3.5" />
              <input
                type="password"
                required
                placeholder="Contraseña"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full text-xs pl-10 pr-4 py-3 rounded-xl border border-zinc-200 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all placeholder-zinc-400"
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full mt-2 bg-zinc-900 hover:bg-black active:scale-[0.98] text-white py-3 rounded-xl font-medium text-xs shadow-md transition-all flex items-center justify-center gap-1.5 cursor-pointer disabled:opacity-50"
          >
            {loading ? (
              'Comprobando...'
            ) : (
              <>
                <span>{isRegister ? 'Registrarme' : 'Continuar'}</span>
                <ArrowRight className="w-3.5 h-3.5 text-zinc-400" />
              </>
            )}
          </button>
        </form>

        {googleEnabled && (
          <a href={`${apiBasePath}/auth/oauth2/authorization/google`}
            className="mt-3 rounded-xl border border-zinc-200 bg-white px-4 py-3 text-center text-xs font-medium text-zinc-900 hover:bg-zinc-50">
            Continuar con Google
          </a>
        )}

        <div className="mt-5 text-center">
          <button
            type="button"
            onClick={() => {
              setIsRegister(!isRegister);
              setError(null);
            }}
            className="text-xs text-zinc-500 hover:text-zinc-900 transition-colors font-medium cursor-pointer"
          >
            {isRegister
              ? '¿Ya tienes cuenta? Inicia sesión'
              : '¿No tienes cuenta? Crear una'}
          </button>
        </div>
      </div>
    </div>
  );
};
