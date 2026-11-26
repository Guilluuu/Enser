import React, { useState } from 'react';
import type { CreateReviewRequest, Review } from '../../types';
import { X, Star, Layers, Accessibility, Eye, Wind, Droplets, Baby, Armchair } from 'lucide-react';

interface ReviewModalProps {
  initialReview?: Review;
  onClose: () => void;
  onSubmit: (data: CreateReviewRequest) => void;
  isSubmitting: boolean;
}

const scores = [1, 2, 3, 4, 5];
const scoreFields = [
  { field: 'cleanScore', label: 'Nivel de limpieza' },
  { field: 'smellScore', label: 'Olor percibido' },
] as const;

const features = [
  { field: 'hasPaper', label: 'Papel higiénico', Icon: Layers },
  { field: 'isAccessible', label: 'Accesible', Icon: Accessibility },
  { field: 'hasMirror', label: 'Espejo', Icon: Eye },
  { field: 'hasDryer', label: 'Secador', Icon: Wind },
  { field: 'hasDiaperTable', label: 'Cambiador', Icon: Baby },
  { field: 'hasBenches', label: 'Bancos', Icon: Armchair },
  { field: 'hasShowers', label: 'Duchas', Icon: Droplets },
] as const;

export const ReviewModal: React.FC<ReviewModalProps> = ({
  onClose,
  onSubmit,
  isSubmitting,
  initialReview,
}) => {
  const [draft, setDraft] = useState<CreateReviewRequest>(() => ({
    stars: initialReview?.stars ?? 5,
    opinionText: initialReview?.opinionText ?? '',
    hasPaper: initialReview?.hasPaper ?? true,
    isAccessible: initialReview?.isAccessible ?? false,
    smellScore: initialReview?.smellScore ?? 4,
    cleanScore: initialReview?.cleanScore ?? 4,
    hasMirror: initialReview?.hasMirror ?? true,
    hasDryer: initialReview?.hasDryer ?? false,
    hasShowers: initialReview?.hasShowers ?? false,
    hasDiaperTable: initialReview?.hasDiaperTable ?? false,
    hasBenches: initialReview?.hasBenches ?? false,
  }));

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    onSubmit(draft);
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-sm animate-in fade-in duration-200">
      <div className="bg-white rounded-3xl max-w-md w-full max-h-[90vh] overflow-y-auto shadow-2xl border border-zinc-100 flex flex-col">
        {/* Header */}
        <div className="px-6 py-4 flex items-center justify-between border-b border-zinc-100 sticky top-0 bg-white/95 backdrop-blur-md z-10">
          <div>
            <h3 className="text-base font-bold text-zinc-900 tracking-tight">
              {initialReview ? 'Editar reseña' : 'Valorar baño'}
            </h3>
            <p className="text-xs text-zinc-500 font-normal">Comparte tu experiencia para ayudar a otros usuarios</p>
          </div>
          <button
            onClick={onClose}
            disabled={isSubmitting}
            className="w-8 h-8 rounded-full bg-zinc-100 hover:bg-zinc-200 flex items-center justify-center text-zinc-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Form Body */}
        <form onSubmit={handleSubmit} className="p-6 space-y-5">
          {/* Star selector */}
          <div className="flex flex-col items-center justify-center py-2 space-y-1.5">
            <span className="text-[11px] font-semibold text-zinc-400 uppercase tracking-wider">
              Puntuación general
            </span>
            <div className="flex items-center gap-1.5">
              {scores.map((score) => (
                <button
                  type="button"
                  key={score}
                  onClick={() => setDraft((current) => ({ ...current, stars: score }))}
                  className="p-1 hover:scale-110 active:scale-95 transition-transform cursor-pointer"
                >
                  <Star
                    className={`w-7 h-7 transition-colors ${
                      score <= draft.stars
                        ? 'fill-amber-400 text-amber-400'
                        : 'text-zinc-200 fill-zinc-200'
                    }`}
                  />
                </button>
              ))}
            </div>
          </div>

          {/* Comment */}
          <div>
            <label className="block text-xs font-medium text-zinc-700 mb-1.5">
              Comentario u observaciones (opcional)
            </label>
            <textarea
              rows={3}
              value={draft.opinionText}
              onChange={({ target: { value } }) => setDraft((current) => ({ ...current, opinionText: value }))}
              placeholder="Estado general, accesos, mantenimiento..."
              className="w-full text-xs rounded-xl border border-zinc-200 p-3 text-zinc-800 placeholder-zinc-400 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all resize-none"
            />
          </div>

          {/* Segmented Score Pills: Clean & Smell */}
          <div className="space-y-3 bg-zinc-50/70 p-3.5 rounded-2xl border border-zinc-100">
            {scoreFields.map(({ field, label }) => (
              <div key={field}>
                <div className="flex justify-between items-center mb-1.5 text-xs">
                  <span className="font-medium text-zinc-700">{label}</span>
                  <span className="text-zinc-500 font-semibold">{draft[field]}/5</span>
                </div>
                <div className="grid grid-cols-5 gap-1.5 bg-zinc-200/50 p-1 rounded-xl">
                  {scores.map((score) => (
                    <button
                      type="button"
                      key={score}
                      onClick={() => setDraft((current) => ({ ...current, [field]: score }))}
                      className={`py-1.5 text-xs font-semibold rounded-lg transition-all cursor-pointer ${
                        draft[field] === score
                          ? 'bg-zinc-900 text-white shadow-xs'
                          : 'text-zinc-600 hover:text-zinc-900'
                      }`}
                    >
                      {score}
                    </button>
                  ))}
                </div>
              </div>
            ))}
          </div>

          {/* Toggle buttons for features */}
          <div>
            <span className="block text-xs font-medium text-zinc-700 mb-2">
              Servicios observados
            </span>
            <div className="grid grid-cols-2 gap-2 text-xs">
              {features.map(({ field, label, Icon }) => (
                <ToggleChip
                  key={field}
                  label={label}
                  checked={draft[field]}
                  onChange={() => setDraft((current) => ({ ...current, [field]: !current[field] }))}
                  icon={<Icon className="w-3.5 h-3.5" />}
                />
              ))}
            </div>
          </div>

          {/* Submit action */}
          <div className="pt-2">
            <button
              type="submit"
              disabled={isSubmitting}
              className="w-full bg-zinc-900 hover:bg-black active:scale-[0.98] text-white py-3 rounded-2xl font-medium text-xs shadow-md transition-all cursor-pointer disabled:opacity-50"
            >
              {isSubmitting ? (initialReview ? 'Guardando...' : 'Publicando...') : (initialReview ? 'Guardar cambios' : 'Publicar valoración')}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

function ToggleChip({
  label,
  checked,
  onChange,
  icon,
}: {
  label: string;
  checked: boolean;
  onChange: () => void;
  icon: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onChange}
      className={`flex items-center gap-2 p-2.5 rounded-xl border text-xs font-medium transition-all text-left cursor-pointer ${
        checked
          ? 'bg-zinc-900 text-white border-zinc-900 shadow-xs'
          : 'bg-zinc-50 border-zinc-200/80 text-zinc-600 hover:border-zinc-300'
      }`}
    >
      <span className={checked ? 'text-zinc-300' : 'text-zinc-400'}>{icon}</span>
      <span className="truncate">{label}</span>
    </button>
  );
}
