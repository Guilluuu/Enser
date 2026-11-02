import React, { useEffect } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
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

export const App: React.FC = () => {
  const { setAuth } = useAuthStore();

  // Silent refresh token recovery on boot/page load
  useEffect(() => {
    authApi
      .refresh()
      .then(async (res) => {
        const authHeader = res.headers['authorization'];
        if (authHeader && authHeader.startsWith('Bearer ')) {
          const token = authHeader.substring(7);
          const me = await authApi.getMe();
          setAuth(token, me);
        }
      })
      .catch(() => {
        // Not logged in or expired cookie, silent fail
      });
  }, [setAuth]);

  return (
    <QueryClientProvider client={queryClient}>
      <MapPage />
    </QueryClientProvider>
  );
};

export default App;
