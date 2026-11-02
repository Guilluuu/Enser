import React, { useState } from 'react';
import { CreateReviewRequest, Review } from '../../types';
import { X, Star, Layers, Accessibility, Eye, Wind, Droplets, Baby, Armchair } from 'lucide-react';

interface ReviewModalProps {
  toiletId: string;
  isOpen: boolean;
  initialReview?: Review;
  onClose: () => void;
  onSubmit: (data: CreateReviewRequest) => void;
  isSubmitting: boolean;
}

// Unmount the form on close and remount on identity/mode changes to reset every field.
export const ReviewModal: React.FC<ReviewModalProps> = (props) => {
  if (!props.isOpen) return null;
  return <ReviewForm key={`${props.toiletId}:${props.initialReview?.id ?? 'new'}`} {...props} />;
};

const ReviewForm: React.FC<ReviewModalProps> = ({
  onClose,
  onSubmit,
  isSubmitting,
  initialReview,
}) => {
  const [stars, setStars] = useState(initialReview?.stars ?? 5);
  const [opinionText, setOpinionText] = useState(initialReview?.opinionText ?? '');
  const [hasPaper, setHasPaper] = useState(initialReview?.hasPaper ?? true);
  const [isAccessible, setIsAccessible] = useState(initialReview?.isAccessible ?? false);
  const [smellScore, setSmellScore] = useState(initialReview?.smellScore ?? 4);
  const [cleanScore, setCleanScore] = useState(initialReview?.cleanScore ?? 4);
  const [hasMirror, setHasMirror] = useState(initialReview?.hasMirror ?? true);
  const [hasDryer, setHasDryer] = useState(initialReview?.hasDryer ?? false);
  const [hasShowers, setHasShowers] = useState(initialReview?.hasShowers ?? false);
  const [hasDiaperTable, setHasDiaperTable] = useState(initialReview?.hasDiaperTable ?? false);
  const [hasBenches, setHasBenches] = useState(initialReview?.hasBenches ?? false);


  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    onSubmit({
      stars,
      opinionText,
      hasPaper,
      isAccessible,
      smellScore,
      cleanScore,
      hasMirror,
      hasDryer,
      hasShowers,
      hasDiaperTable,
      hasBenches,
    });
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
              {[1, 2, 3, 4, 5].map((s) => (
                <button
                  type="button"
                  key={s}
                  onClick={() => setStars(s)}
                  className="p-1 hover:scale-110 active:scale-95 transition-transform cursor-pointer"
                >
                  <Star
                    className={`w-7 h-7 transition-colors ${
                      s <= stars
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
              value={opinionText}
              onChange={(e) => setOpinionText(e.target.value)}
              placeholder="Estado general, accesos, mantenimiento..."
              className="w-full text-xs rounded-xl border border-zinc-200 p-3 text-zinc-800 placeholder-zinc-400 focus:outline-none focus:ring-1 focus:ring-zinc-900 focus:border-zinc-900 transition-all resize-none"
            />
          </div>

          {/* Segmented Score Pills: Clean & Smell */}
          <div className="space-y-3 bg-zinc-50/70 p-3.5 rounded-2xl border border-zinc-100">
            <div>
              <div className="flex justify-between items-center mb-1.5 text-xs">
                <span className="font-medium text-zinc-700">Nivel de limpieza</span>
                <span className="text-zinc-500 font-semibold">{cleanScore}/5</span>
              </div>
              <div className="grid grid-cols-5 gap-1.5 bg-zinc-200/50 p-1 rounded-xl">
                {[1, 2, 3, 4, 5].map((val) => (
                  <button
                    type="button"
                    key={val}
                    onClick={() => setCleanScore(val)}
                    className={`py-1.5 text-xs font-semibold rounded-lg transition-all cursor-pointer ${
                      cleanScore === val
                        ? 'bg-zinc-900 text-white shadow-xs'
                        : 'text-zinc-600 hover:text-zinc-900'
                    }`}
                  >
                    {val}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <div className="flex justify-between items-center mb-1.5 text-xs">
                <span className="font-medium text-zinc-700">Olor percibido</span>
                <span className="text-zinc-500 font-semibold">{smellScore}/5</span>
              </div>
              <div className="grid grid-cols-5 gap-1.5 bg-zinc-200/50 p-1 rounded-xl">
                {[1, 2, 3, 4, 5].map((val) => (
                  <button
                    type="button"
                    key={val}
                    onClick={() => setSmellScore(val)}
                    className={`py-1.5 text-xs font-semibold rounded-lg transition-all cursor-pointer ${
                      smellScore === val
                        ? 'bg-zinc-900 text-white shadow-xs'
                        : 'text-zinc-600 hover:text-zinc-900'
                    }`}
                  >
                    {val}
                  </button>
                ))}
              </div>
            </div>
          </div>

          {/* Toggle buttons for features */}
          <div>
            <span className="block text-xs font-medium text-zinc-700 mb-2">
              Servicios observados
            </span>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <ToggleChip
                label="Papel higiénico"
                checked={hasPaper}
                onChange={() => setHasPaper(!hasPaper)}
                icon={<Layers className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Accesible"
                checked={isAccessible}
                onChange={() => setIsAccessible(!isAccessible)}
                icon={<Accessibility className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Espejo"
                checked={hasMirror}
                onChange={() => setHasMirror(!hasMirror)}
                icon={<Eye className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Secador"
                checked={hasDryer}
                onChange={() => setHasDryer(!hasDryer)}
                icon={<Wind className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Cambiador"
                checked={hasDiaperTable}
                onChange={() => setHasDiaperTable(!hasDiaperTable)}
                icon={<Baby className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Bancos"
                checked={hasBenches}
                onChange={() => setHasBenches(!hasBenches)}
                icon={<Armchair className="w-3.5 h-3.5" />}
              />
              <ToggleChip
                label="Duchas"
                checked={hasShowers}
                onChange={() => setHasShowers(!hasShowers)}
                icon={<Droplets className="w-3.5 h-3.5" />}
              />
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
