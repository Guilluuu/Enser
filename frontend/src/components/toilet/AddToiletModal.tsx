import React, { useState } from 'react';
import { X, MapPin, Plus } from 'lucide-react';
import { isAxiosError } from 'axios';
import { toiletsApi } from '../../api/endpoints';
import { Toilet } from '../../types';

interface AddToiletModalProps {
  isOpen: boolean;
  coords: { lat: number; lng: number } | null;
  onClose: () => void;
  onSuccess: (newToilet: Toilet) => void;
}

export const AddToiletModal: React.FC<AddToiletModalProps> = ({
  isOpen,
  coords,
  onClose,
  onSuccess,
}) => {
  const [city, setCity] = useState('Santiago de Compostela');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!isOpen || !coords) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);

    try {
      const res = await toiletsApi.createToilet({
        latitude: coords.lat,
        longitude: coords.lng,
        city,
      });
      onSuccess(res);
      onClose();
    } catch (err: unknown) {
      const response = isAxiosError(err) ? err.response : undefined;
      const serverMsg = response?.data?.detail;
      setError(serverMsg || (response?.status === 401 || response?.status === 403
        ? 'No tienes permiso o ha caducado la sesión. Inicia sesión nuevamente.'
        : 'Error al registrar el baño en esta ubicación.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-sm animate-in fade-in duration-200">
      <div className="bg-white rounded-3xl max-w-sm w-full shadow-2xl border border-zinc-100 p-6 flex flex-col">
        <div className="flex items-center justify-between mb-2">
          <div className="flex items-center gap-2">
            <div className="w-7 h-7 rounded-full bg-zinc-100 text-zinc-900 flex items-center justify-center">
              <Plus className="w-4 h-4" />
            </div>
            <h3 className="text-base font-bold tracking-tight text-zinc-900">
              Nuevo baño público
            </h3>
          </div>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-zinc-100 hover:bg-zinc-200 flex items-center justify-center text-zinc-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <p className="text-xs text-zinc-500 mb-4 font-normal">
          Se registrará una nueva ubicación en el mapa comunitario.
        </p>

        {error && (
          <div className="mb-4 p-3 rounded-xl bg-red-50 text-red-700 text-xs border border-red-100 font-normal">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="bg-zinc-50/80 p-3.5 rounded-2xl text-xs space-y-1 text-zinc-600 border border-zinc-100">
            <div className="flex items-center gap-1.5 font-semibold text-zinc-800">
              <MapPin className="w-3.5 h-3.5 text-zinc-500" /> Coordenadas geográficas
            </div>
            <div className="font-mono text-[11px] text-zinc-500">
              {coords.lat.toFixed(5)}, {coords.lng.toFixed(5)}
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-zinc-700 mb-1.5">
              Ciudad o municipio
            </label>
            <input
              type="text"
              required
              value={city}
              onChange={(e) => setCity(e.target.value)}
              className="w-full text-xs px-3.5 py-3 rounded-xl border border-zinc-200 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all text-zinc-900"
            />
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full bg-zinc-900 hover:bg-black active:scale-[0.98] text-white py-3 rounded-xl font-medium text-xs shadow-md transition-all cursor-pointer disabled:opacity-50"
          >
            {loading ? 'Registrando...' : 'Confirmar ubicación'}
          </button>
        </form>
      </div>
    </div>
  );
};
