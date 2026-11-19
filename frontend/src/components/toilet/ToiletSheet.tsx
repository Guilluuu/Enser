import React, { useState } from 'react';
import {
  Toilet,
  Review,
  ToiletImage,
} from '../../types';
import {
  X,
  Star,
  MessageSquarePlus,
  Check,
  MapPin,
  Calendar,
  Layers,
  Droplets,
  Wind,
  Accessibility,
  Eye,
  Baby,
  Smile,
  Crown,
  Plus,
} from 'lucide-react';
import { getTierBadgeClasses } from '../../lib/utils';

interface ToiletSheetProps {
  toilet: Toilet | null;
  reviews: Review[];
  currentUserId?: string;
  currentUserReview?: Review;
  isOpeningReview: boolean;
  onEditReview: (review: Review) => void;
  images: ToiletImage[];
  isLoadingReviews: boolean;
  isReviewsError: boolean;
  isFetchNextPageError: boolean;
  isFetchingReviews: boolean;
  hasMoreReviews: boolean;
  isLoadingMoreReviews: boolean;
  onLoadMoreReviews: () => void;
  onRetryReviews: () => void;
  isLoadingImages: boolean;
  onClose: () => void;
  onOpenReviewModal: () => void;
  onUploadImage: (file: File) => void;
  isUploadingImage: boolean;
}

export const ToiletSheet: React.FC<ToiletSheetProps> = ({
  toilet,
  reviews,
  currentUserId,
  currentUserReview,
  isOpeningReview,
  onEditReview,
  images,
  isLoadingReviews,
  isReviewsError,
  isFetchNextPageError,
  isFetchingReviews,
  hasMoreReviews,
  isLoadingMoreReviews,
  onLoadMoreReviews,
  onRetryReviews,
  isLoadingImages,
  onClose,
  onOpenReviewModal,
  onUploadImage,
  isUploadingImage,
}) => {
  const [activeTab, setActiveTab] = useState<'info' | 'reviews' | 'photos'>('info');

  if (!toilet) return null;

  const latestReview = reviews[0];

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files[0]) {
      onUploadImage(e.target.files[0]);
    }
  };

  return (
    <div className="fixed inset-x-0 bottom-0 z-30 flex flex-col justify-end max-w-2xl mx-auto pointer-events-none transition-all duration-300">
      <div className="bg-white/95 backdrop-blur-2xl rounded-t-3xl shadow-[0_-12px_48px_rgba(0,0,0,0.12)] border-t border-black/5 pointer-events-auto max-h-[85vh] flex flex-col overflow-hidden animate-in slide-in-from-bottom duration-300">
        {/* Grab Handle */}
        <div className="w-full flex justify-center pt-3 pb-1 cursor-grab">
          <div className="w-9 h-1 bg-zinc-300 rounded-full" />
        </div>

        {/* Header */}
        <div className="px-6 py-3.5 flex items-start justify-between border-b border-zinc-100">
          <div>
            <div className="flex items-center gap-2 mb-1.5">
              <span className={`text-[11px] px-2.5 py-0.5 rounded-full border ${getTierBadgeClasses(toilet.tier)}`}>
                {toilet.tier}
              </span>
              {toilet.hasGoldenCrown && (
                <span className="flex items-center gap-1 text-[11px] bg-amber-50 text-amber-800 font-medium px-2.5 py-0.5 rounded-full border border-amber-200">
                  <Crown className="w-3 h-3 fill-amber-500 text-amber-500" />
                  Baño del Mes
                </span>
              )}
            </div>
            <h2 className="text-xl font-bold tracking-tight text-zinc-900">
              Baño Público en {toilet.city}
            </h2>
            <p className="text-xs text-zinc-500 flex items-center gap-1 mt-0.5 font-normal">
              <MapPin className="w-3.5 h-3.5 text-zinc-400" />
              {toilet.latitude.toFixed(4)}, {toilet.longitude.toFixed(4)}
            </p>
          </div>

          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-zinc-100 hover:bg-zinc-200 flex items-center justify-center text-zinc-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Rating Score Banner */}
        <div className="px-6 py-3 bg-zinc-50/70 flex items-center justify-between border-b border-zinc-100">
          <div className="flex items-center gap-3">
            <div className="flex items-baseline gap-1">
              <span className="text-2xl font-bold text-zinc-900 tracking-tight">
                {toilet.averageStars > 0 ? toilet.averageStars.toFixed(1) : '—'}
              </span>
              <span className="text-xs text-zinc-400 font-normal">/ 5.0</span>
            </div>
            <div className="flex items-center gap-0.5">
              {[1, 2, 3, 4, 5].map((i) => (
                <Star
                  key={i}
                  className={`w-3.5 h-3.5 ${
                    i <= Math.round(toilet.averageStars)
                      ? 'fill-amber-400 text-amber-400'
                      : 'text-zinc-200 fill-zinc-200'
                  }`}
                />
              ))}
            </div>
            <span className="text-xs text-zinc-500 font-normal">
              ({reviews.length}{hasMoreReviews ? '+' : ''} {reviews.length === 1 ? 'opinión' : 'opiniones'})
            </span>
          </div>

          <button
            onClick={onOpenReviewModal}
            disabled={isOpeningReview}
            className="flex items-center gap-1.5 bg-zinc-900 hover:bg-black active:scale-95 text-white text-xs font-medium px-3.5 py-2 rounded-xl shadow-xs transition-all cursor-pointer"
          >
            <MessageSquarePlus className="w-3.5 h-3.5" />
            {isOpeningReview ? 'Cargando...' : currentUserReview ? 'Editar mi reseña' : 'Valorar'}
          </button>
        </div>

        {/* Segmented Control (iOS style tabs) */}
        <div className="px-6 pt-3 pb-2 bg-white">
          <div className="bg-zinc-100/80 p-1 rounded-xl flex items-center gap-1 text-xs font-medium">
            <button
              onClick={() => setActiveTab('info')}
              className={`flex-1 py-1.5 rounded-lg transition-all cursor-pointer ${
                activeTab === 'info'
                  ? 'bg-white text-zinc-900 shadow-xs font-semibold'
                  : 'text-zinc-500 hover:text-zinc-800'
              }`}
            >
              Servicios
            </button>
            <button
              onClick={() => setActiveTab('reviews')}
              className={`flex-1 py-1.5 rounded-lg transition-all cursor-pointer ${
                activeTab === 'reviews'
                  ? 'bg-white text-zinc-900 shadow-xs font-semibold'
                  : 'text-zinc-500 hover:text-zinc-800'
              }`}
            >
              Opiniones ({reviews.length}{hasMoreReviews ? '+' : ''})
            </button>
            <button
              onClick={() => setActiveTab('photos')}
              className={`flex-1 py-1.5 rounded-lg transition-all cursor-pointer ${
                activeTab === 'photos'
                  ? 'bg-white text-zinc-900 shadow-xs font-semibold'
                  : 'text-zinc-500 hover:text-zinc-800'
              }`}
            >
              Fotos ({images.length})
            </button>
          </div>
        </div>

        {/* Scrollable Content Body */}
        <div className="p-6 overflow-y-auto space-y-5">
          {/* TAB: INFO / FEATURES */}
          {activeTab === 'info' && (
            <div className="space-y-5">
              <div>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-zinc-500 mb-3">
                  Equipamiento disponible
                </h3>

                {latestReview ? (
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                    <FeatureBadge
                      label="Papel higiénico"
                      active={latestReview.hasPaper}
                      icon={<Layers className="w-4 h-4" />}
                    />
                    <FeatureBadge
                      label="Accesible"
                      active={latestReview.isAccessible}
                      icon={<Accessibility className="w-4 h-4" />}
                    />
                    <FeatureBadge
                      label="Espejo"
                      active={latestReview.hasMirror}
                      icon={<Eye className="w-4 h-4" />}
                    />
                    <FeatureBadge
                      label="Secador"
                      active={latestReview.hasDryer}
                      icon={<Wind className="w-4 h-4" />}
                    />
                    <FeatureBadge
                      label="Duchas"
                      active={latestReview.hasShowers}
                      icon={<Droplets className="w-4 h-4" />}
                    />
                    <FeatureBadge
                      label="Cambiador"
                      active={latestReview.hasDiaperTable}
                      icon={<Baby className="w-4 h-4" />}
                    />
                  </div>
                ) : (
                  <div className="bg-zinc-50 rounded-2xl p-4 text-center text-xs text-zinc-500 border border-zinc-100">
                    Aún no hay características reportadas. ¡Sé el primero en valorarlo!
                  </div>
                )}
              </div>

              {/* Cleaning and smell score cards */}
              {latestReview && (
                <div className="grid grid-cols-2 gap-3">
                  <div className="bg-zinc-50 p-3.5 rounded-2xl border border-zinc-100">
                    <div className="flex items-center justify-between text-xs mb-2">
                      <span className="font-medium text-zinc-700 flex items-center gap-1.5">
                        <Smile className="w-3.5 h-3.5 text-zinc-500" /> Limpieza
                      </span>
                      <span className="font-semibold text-zinc-900">{latestReview.cleanScore}/5</span>
                    </div>
                    <div className="w-full bg-zinc-200 h-1.5 rounded-full overflow-hidden">
                      <div
                        className="bg-zinc-900 h-full rounded-full transition-all"
                        style={{ width: `${(latestReview.cleanScore / 5) * 100}%` }}
                      />
                    </div>
                  </div>

                  <div className="bg-zinc-50 p-3.5 rounded-2xl border border-zinc-100">
                    <div className="flex items-center justify-between text-xs mb-2">
                      <span className="font-medium text-zinc-700 flex items-center gap-1.5">
                        <Wind className="w-3.5 h-3.5 text-zinc-500" /> Olor
                      </span>
                      <span className="font-semibold text-zinc-900">{latestReview.smellScore}/5</span>
                    </div>
                    <div className="w-full bg-zinc-200 h-1.5 rounded-full overflow-hidden">
                      <div
                        className="bg-zinc-900 h-full rounded-full transition-all"
                        style={{ width: `${(latestReview.smellScore / 5) * 100}%` }}
                      />
                    </div>
                  </div>
                </div>
              )}
            </div>
          )}

          {/* TAB: REVIEWS */}
          {activeTab === 'reviews' && (
            <div className="space-y-3">
              {isLoadingReviews ? (
                <div className="text-center py-8 text-zinc-400 text-xs animate-pulse">
                  Cargando opiniones...
                </div>
              ) : reviews.length === 0 && !isReviewsError ? (
                <div className="text-center py-10 bg-zinc-50 rounded-2xl border border-dashed border-zinc-200">
                  <p className="text-zinc-500 text-xs">Este baño todavía no tiene opiniones.</p>
                  <button
                    onClick={onOpenReviewModal}
                    disabled={isOpeningReview}
                    className="mt-2 text-xs text-zinc-900 font-semibold hover:underline"
                  >
                    Escribe la primera opinión
                  </button>
                </div>
              ) : (
                reviews.map((r) => (
                  <div key={r.id} className="bg-zinc-50/60 p-4 rounded-2xl space-y-2 border border-zinc-100">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2.5">
                        <div className="w-7 h-7 rounded-full bg-zinc-200 text-zinc-700 font-semibold text-xs flex items-center justify-center">
                          {r.username ? r.username.charAt(0).toUpperCase() : 'U'}
                        </div>
                        <span className="text-xs font-semibold text-zinc-800">{r.username}</span>
                      </div>
                      <div className="flex items-center gap-0.5">
                        {[1, 2, 3, 4, 5].map((i) => (
                          <Star
                            key={i}
                            className={`w-3 h-3 ${
                              i <= r.stars
                                ? 'fill-amber-400 text-amber-400'
                                : 'text-zinc-200 fill-zinc-200'
                            }`}
                          />
                        ))}
                      </div>
                    </div>
                    {currentUserId && r.userId === currentUserId && (
                      <button type="button" onClick={() => onEditReview(r)} disabled={isOpeningReview}
                        className="text-xs font-medium text-zinc-700 hover:underline disabled:opacity-50">
                        Editar
                      </button>
                    )}
                    {r.opinionText && (
                      <p className="text-xs text-zinc-600 leading-relaxed font-normal">{r.opinionText}</p>
                    )}
                    <div className="text-[10px] text-zinc-400 flex items-center gap-1 pt-1">
                      <Calendar className="w-3 h-3" />
                      {new Date(r.createdAt).toLocaleDateString()}
                    </div>
                  </div>
                ))
              )}
              {isReviewsError && (
                <div role="alert" className="text-center text-xs text-red-600 py-3">
                  <p>{isFetchNextPageError ? 'No se han podido cargar más opiniones.' : 'No se han podido actualizar las opiniones.'}</p>
                  {!isFetchNextPageError && (
                    <button type="button" onClick={onRetryReviews} disabled={isFetchingReviews}
                      className="mt-2 font-semibold hover:underline disabled:opacity-50">
                      Reintentar
                    </button>
                  )}
                </div>
              )}
              {hasMoreReviews && (
                <button type="button" onClick={onLoadMoreReviews} disabled={isFetchingReviews}
                  className="w-full rounded-xl bg-zinc-900 px-4 py-3 text-xs font-medium text-white hover:bg-black disabled:opacity-50 disabled:cursor-wait cursor-pointer">
                  {isLoadingMoreReviews ? 'Cargando opiniones...' : 'Cargar más opiniones'}
                </button>
              )}
            </div>
          )}

          {/* TAB: PHOTOS */}
          {activeTab === 'photos' && (
            <div className="space-y-4">
              <div className="grid grid-cols-3 gap-2.5">
                {/* Upload action box as first tile (iOS Photos style) */}
                <label className="aspect-square rounded-2xl border border-dashed border-zinc-300 hover:border-zinc-500 hover:bg-zinc-50 flex flex-col items-center justify-center gap-1.5 cursor-pointer transition-colors text-zinc-500 hover:text-zinc-900">
                  <div className="w-7 h-7 rounded-full bg-zinc-100 flex items-center justify-center">
                    <Plus className="w-4 h-4" />
                  </div>
                  <span className="text-[11px] font-medium">
                    {isUploadingImage ? 'Subiendo...' : 'Añadir foto'}
                  </span>
                  <input
                    type="file"
                    accept="image/*"
                    onChange={handleFileChange}
                    disabled={isUploadingImage}
                    className="hidden"
                  />
                </label>

                {images.map((img) => (
                  <div
                    key={img.id}
                    className="aspect-square rounded-2xl overflow-hidden bg-zinc-100 border border-zinc-200/50 shadow-xs relative group"
                  >
                    <img
                      key={img.thumbnailUrl || img.imageUrl}
                      src={img.thumbnailUrl || img.imageUrl}
                      onError={({ currentTarget }) => {
                        if (currentTarget.getAttribute('src') !== img.imageUrl) {
                          currentTarget.src = img.imageUrl;
                        }
                      }}
                      alt="Foto de baño"
                      className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-200"
                    />
                  </div>
                ))}
              </div>

              {images.length === 0 && !isLoadingImages && (
                <p className="text-center text-[11px] text-zinc-400 pt-2">
                  No hay fotos todavía. Añade una para compartir el estado del baño (+5 pts).
                </p>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

function FeatureBadge({
  label,
  active,
  icon,
}: {
  label: string;
  active: boolean;
  icon: React.ReactNode;
}) {
  return (
    <div
      className={`flex items-center gap-2 p-2.5 rounded-xl border text-xs font-medium transition-all ${
        active
          ? 'bg-zinc-50 border-zinc-200 text-zinc-900'
          : 'bg-zinc-50/40 border-transparent text-zinc-400 opacity-60'
      }`}
    >
      <div className={active ? 'text-zinc-700' : 'text-zinc-400'}>{icon}</div>
      <span className="truncate">{label}</span>
      {active && <Check className="w-3 h-3 text-emerald-600 ml-auto" />}
    </div>
  );
}
