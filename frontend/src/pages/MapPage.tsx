import React, { useState, useRef, useEffect } from 'react';
import { useQuery, useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { MapView } from '../components/map/MapView';
import { ToiletSheet } from '../components/toilet/ToiletSheet';
import { ReviewModal } from '../components/review/ReviewModal';
import { AuthSheet } from '../components/auth/AuthSheet';
import { ProfileSheet } from '../components/profile/ProfileSheet';
import { AddToiletModal } from '../components/toilet/AddToiletModal';
import { toiletsApi, reviewsApi, imagesApi, authApi } from '../api/endpoints';
import { useAuthStore } from '../store/authStore';
import { isAxiosError } from 'axios';
import type { Toilet, Review, CreateReviewRequest, MapBounds } from '../types';
import { Plus, User as UserIcon, Crown, Check, CircleAlert, LoaderCircle } from 'lucide-react';

interface MapPageProps {
  googleError?: string;
  dismissGoogleError: () => void;
}

function formatDistance(meters: number): string {
  return new Intl.NumberFormat('es-ES', {
    style: 'unit',
    unit: meters < 1000 ? 'meter' : 'kilometer',
    maximumFractionDigits: meters < 1000 ? 0 : 1,
  }).format(meters < 1000 ? meters : meters / 1000);
}

export const MapPage: React.FC<MapPageProps> = ({ googleError, dismissGoogleError }) => {
  const queryClient = useQueryClient();
  const { user, isAuthenticated } = useAuthStore();

  // Bounding box state for fetching toilets currently in view
  const [bounds, setBounds] = useState<MapBounds>({
    minLat: 42.85,
    maxLat: 42.90,
    minLng: -8.57,
    maxLng: -8.51,
  });

  // Modal / UI states
  const [selectedToilet, setSelectedToilet] = useState<Toilet | null>(null);
  const [reviewEditor, setReviewEditor] = useState<{ toiletId: string; userId: string; review?: Review } | null>(null);
  const [isOpeningReview, setIsOpeningReview] = useState(false);
  const activeToiletId = useRef(selectedToilet?.id);

  const [isAuthOpen, setIsAuthOpen] = useState(false);
  const [isProfileOpen, setIsProfileOpen] = useState(false);
  const [isAddingToilet, setIsAddingToilet] = useState(false);
  const [pendingCoords, setPendingCoords] = useState<{ lat: number; lng: number } | null>(null);
  const [toast, setToast] = useState<{ message: string; isError: boolean } | null>(null);
  const [isFindingToilet, setIsFindingToilet] = useState(false);
  const [nearestToilet, setNearestToilet] = useState<Toilet | null>(null);

  const toastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  useEffect(() => () => { if (toastTimer.current) clearTimeout(toastTimer.current); }, []);
  const selectToilet = (toilet: Toilet | null) => {
    activeToiletId.current = toilet?.id;
    setReviewEditor(null);
    setSelectedToilet(toilet);
  };

  const showToast = (message: string, isError = false) => {
    if (toastTimer.current) clearTimeout(toastTimer.current);
    setToast({ message, isError });
    toastTimer.current = setTimeout(() => setToast(null), 5000);
  };

  const findNearestToilet = async () => {
    if (isFindingToilet) return;
    const geolocation = navigator.geolocation;
    if (!geolocation) {
      showToast('El navegador no puede acceder a tu ubicación.', true);
      return;
    }

    setIsFindingToilet(true);
    setNearestToilet(null);
    try {
      const position = await new Promise<GeolocationPosition | null>((resolve) => {
        geolocation.getCurrentPosition(resolve, (error) => {
          showToast(error.code === error.PERMISSION_DENIED
            ? 'Permite el acceso a tu ubicación en el navegador para usar Run&Shit.'
            : 'No se pudo obtener tu ubicación. Vuelve a intentarlo.', true);
          resolve(null);
        }, { maximumAge: 0, timeout: 10000 });
      });
      if (!position) return;

      const { latitude, longitude } = position.coords;
      const result = await toiletsApi.getNearest(latitude, longitude);
      if (!result) {
        showToast('Todavía no hay baños registrados.');
        return;
      }

      const { toilet, distanceMeters } = result;
      const cityLabel = toilet.city ? ` en ${toilet.city}` : '';
      selectToilet(null);
      setNearestToilet(toilet);
      showToast(`Baño más cercano${cityLabel} · ${formatDistance(distanceMeters)} en línea recta`);
    } catch {
      showToast('No se pudo buscar el baño más cercano. Comprueba tu conexión y vuelve a intentarlo.', true);
    } finally {
      setIsFindingToilet(false);
    }
  };

  // 1. Fetch toilets within map bounds
  const { data: toilets = [] } = useQuery({
    queryKey: ['toilets', 'map', bounds],
    queryFn: () => toiletsApi.getMapToilets(bounds),
    staleTime: 1000 * 30, // 30 seconds
  });

  const city = selectedToilet?.city || toilets.find((toilet) => toilet.city)?.city;

  // 2. Fetch Toilet of the Month for banner / highlight
  const { data: toiletOfTheMonth } = useQuery({
    queryKey: ['toilets', 'month', city],
    queryFn: () => toiletsApi.getToiletOfMonth(city!),
    enabled: !!city,
    staleTime: 1000 * 60 * 10,
  });

  // 3. Fetch reviews for selected toilet
  const {
    data: reviewsData, isLoading: isLoadingReviews, isError: isReviewsError,
    isFetchNextPageError, isFetching: isFetchingReviews, isFetchingNextPage,
    hasNextPage, fetchNextPage, refetch: refetchReviews,
  } = useInfiniteQuery({
    queryKey: ['toilets', selectedToilet?.id, 'reviews', 'cursor'],
    queryFn: ({ pageParam, signal }) => reviewsApi.getReviewsByCursor(selectedToilet!.id, pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => lastPage.hasMore ? lastPage.nextCursor : undefined,
    enabled: !!selectedToilet,
  });
  const reviews = reviewsData?.pages.flatMap((page) => page.content) ?? [];

  // 4. Fetch images for selected toilet
  const { data: images = [], isLoading: isLoadingImages } = useQuery({
    queryKey: ['toilets', selectedToilet?.id, 'images'],
    queryFn: () =>
      selectedToilet ? imagesApi.getImages(selectedToilet.id) : [],
    enabled: !!selectedToilet,
  });

  const { data: toiletDetail } = useQuery({
    queryKey: ['toilets', selectedToilet?.id, 'detail'],
    queryFn: () => toiletsApi.getToilet(selectedToilet!.id),
    enabled: !!selectedToilet,
  });

  const { data: userReviews = [] } = useQuery({
    queryKey: ['users', user?.uuid, 'reviews'],
    queryFn: () => reviewsApi.getUserReviews(user!.uuid),
    enabled: isAuthenticated && !!user?.uuid,
  });
  const currentUserReview = isAuthenticated
    ? userReviews.find((review) => review.toiletId === selectedToilet?.id)
      ?? reviews.find((review) => review.userId === user?.uuid)
    : undefined;

  const fetchUserReviews = (userId: string) => queryClient.fetchQuery({
    queryKey: ['users', userId, 'reviews'],
    queryFn: () => reviewsApi.getUserReviews(userId),
    staleTime: 0,
  });

  const openReview = async (knownReview?: Review) => {
    if (!isAuthenticated || !user) { setIsAuthOpen(true); return; }
    if (!selectedToilet || isOpeningReview) return;
    const toiletId = selectedToilet.id;
    const userId = user.uuid;
    setIsOpeningReview(true);
    try {
      const existing = knownReview ?? (await fetchUserReviews(userId)).find((r) => r.toiletId === toiletId);
      if (activeToiletId.current === toiletId && useAuthStore.getState().user?.uuid === userId) {
        setReviewEditor({ toiletId, userId, review: existing });
      }
    } catch {
      showToast('No hemos podido cargar tu reseña. Vuelve a intentarlo.');
    } finally {
      setIsOpeningReview(false);
    }
  };

  const refreshReviewCaches = (review: Review) => Promise.all([
    queryClient.invalidateQueries({ queryKey: ['toilets', review.toiletId, 'reviews'] }),
    queryClient.invalidateQueries({ queryKey: ['toilets', review.toiletId, 'detail'] }),
    queryClient.invalidateQueries({ queryKey: ['toilets', 'map'] }),
    queryClient.invalidateQueries({
      queryKey: ['toilets', 'month'],
      predicate: (query) => query.state.data != null,
    }),
    queryClient.invalidateQueries({ queryKey: ['users', review.userId, 'reviews'] }),
  ]);

  const showReviewError = (error: unknown) => {
    const status = isAxiosError(error) ? error.response?.status : undefined;
    showToast(status === 403 ? 'No tienes permiso para editar esta reseña.'
      : status === 401 ? 'Inicia sesión de nuevo para guardar tu reseña.'
      : status === 404 ? 'Esta reseña ya no está disponible.'
      : status === 400 ? 'Revisa las puntuaciones antes de guardar.'
      : 'No se ha podido guardar la reseña. Vuelve a intentarlo.');
  };

  const createReviewMutation = useMutation({
    mutationFn: ({ toiletId, data }: { toiletId: string; userId: string; data: CreateReviewRequest }) =>
      reviewsApi.createReview(toiletId, data),
    onSuccess: async (review) => {
      setReviewEditor(null);
      showToast('🎉 ¡Reseña enviada con éxito! +10 puntos conseguidos.');
      await refreshReviewCaches(review);
      try {
        const me = await authApi.getMe();
        if (useAuthStore.getState().user?.uuid === me.uuid) useAuthStore.getState().setUser(me);
      } catch {
        showToast('Reseña creada. No hemos podido actualizar tus puntos en pantalla.');
      }
    },
    onError: async (error, { toiletId, userId }) => {
      if (isAxiosError(error) && error.response?.status === 409
          && typeof error.response.data?.type === 'string'
          && error.response.data.type.endsWith('/duplicate-review')) {
        showToast('Ya habías valorado este baño. Puedes editar tu reseña.');
        try {
          const existing = (await fetchUserReviews(userId)).find((r) => r.toiletId === toiletId);
          if (existing && activeToiletId.current === toiletId && useAuthStore.getState().user?.uuid === userId) {
            setReviewEditor({ toiletId, userId, review: existing });
          } else if (!existing) {
            showToast('Tu reseña ya existe, pero no hemos podido cargarla. Inténtalo de nuevo.');
          }
        } catch {
          showToast('Tu reseña ya existe. No hemos podido cargarla; vuelve a intentarlo.');
        }
        return;
      }
      showReviewError(error);
    },
  });

  const updateReviewMutation = useMutation({
    mutationFn: ({ review, data }: { review: Review; data: CreateReviewRequest }) =>
      reviewsApi.updateReview(review, data),
    onSuccess: async (review) => {
      setReviewEditor(null);
      showToast('Reseña actualizada correctamente');
      await refreshReviewCaches(review);
    },
    onError: showReviewError,
  });

  // Image upload mutation
  const uploadImageMutation = useMutation({
    mutationFn: (file: File) => imagesApi.uploadImage(selectedToilet!.id, file),
    onSuccess: async () => {
      showToast('📸 ¡Imagen subida! +5 puntos conseguidos.');
      queryClient.invalidateQueries({ queryKey: ['toilets', selectedToilet?.id, 'images'] });
      if (isAuthenticated) {
        const me = await authApi.getMe();
        useAuthStore.getState().setUser(me);
      }
    },
    onError: () => {
      showToast('No se ha podido subir la imagen. Comprueba tu conexión y vuelve a intentarlo.');
    },
  });

  const startToiletAt = (lat: number, lng: number) => {
    setPendingCoords({ lat, lng });
    setIsAddingToilet(false);
  };

  return (
    <div className="relative w-screen h-screen overflow-hidden bg-zinc-100 select-none">
      {/* MAP BACKGROUND */}
      <MapView
        toilets={toilets}
        nearestToilet={nearestToilet}
        onSelectToilet={selectToilet}
        onBoundsChange={setBounds}
        onMapClick={startToiletAt}
        isAddingToilet={isAddingToilet}
      />

      {/* TOP BAR OVERLAY (Toilet of the Month + Profile/Login) */}
      <div className="absolute top-4 inset-x-4 z-20 pointer-events-none flex items-start justify-between gap-2.5 sm:gap-4">
        {toiletOfTheMonth && (
          <button
            type="button"
            onClick={() => selectToilet(toiletOfTheMonth)}
            className="pointer-events-auto min-w-0 flex items-center gap-2 py-2 px-3 sm:px-3.5 bg-white/90 hover:bg-white active:scale-95 text-zinc-900 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 text-xs font-semibold transition-all cursor-pointer group text-left"
          >
            <div className="w-5 h-5 shrink-0 rounded-full bg-amber-50 border border-amber-200/60 flex items-center justify-center text-amber-600">
              <Crown className="w-3 h-3 fill-amber-500 text-amber-500" />
            </div>
            <div className="min-w-0 flex flex-col sm:flex-row sm:items-center sm:gap-1.5 leading-tight">
              <span className="whitespace-nowrap">Baño del Mes</span>
              {toiletOfTheMonth.city && (
                <>
                  <span className="hidden sm:inline text-zinc-400" aria-hidden="true">·</span>
                  <span className="text-[11px] sm:text-xs font-medium sm:font-semibold text-zinc-600 sm:text-zinc-900 break-words">
                    {toiletOfTheMonth.city}
                  </span>
                </>
              )}
            </div>
          </button>
        )}

        {/* TOP RIGHT PROFILE / LOGIN BUTTON (Apple style) */}
        <div className="pointer-events-auto shrink-0 ml-auto">
          {isAuthenticated && user ? (
            <div className="bg-white/90 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 p-1.5 flex items-center">
              <button
                type="button"
                onClick={() => setIsProfileOpen(true)}
                className="flex items-center gap-2 py-1 px-2.5 rounded-xl hover:bg-zinc-100 transition-colors cursor-pointer"
              >
                <div className="w-7 h-7 shrink-0 rounded-full bg-blue-600 text-white font-bold text-xs flex items-center justify-center">
                  {user.username.charAt(0).toUpperCase()}
                </div>
                <span className="text-xs font-semibold text-zinc-800 whitespace-nowrap">
                  Lvl {user.level}
                </span>
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setIsAuthOpen(true)}
              className="flex items-center gap-2 py-2.5 px-4 bg-white/90 hover:bg-white active:scale-95 text-zinc-800 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 text-xs font-semibold transition-all cursor-pointer group"
            >
              <div className="w-6 h-6 shrink-0 rounded-full bg-zinc-100 group-hover:bg-blue-50 text-zinc-500 group-hover:text-[#007aff] flex items-center justify-center transition-colors">
                <UserIcon className="w-3.5 h-3.5" />
              </div>
              <span className="whitespace-nowrap">Entrar</span>
            </button>
          )}
        </div>
      </div>

      {/* FLOATING ACTION BUTTON (Add Toilet) */}
      <div className="absolute bottom-6 left-6 z-20">
        <button
          onClick={() => {
            if (!isAuthenticated) {
              setIsAuthOpen(true);
            } else {
              setIsAddingToilet(!isAddingToilet);
            }
          }}
          className={`flex items-center gap-2.5 px-4.5 py-3 rounded-2xl shadow-xl font-medium text-xs transition-all active:scale-95 cursor-pointer border ${
            isAddingToilet
              ? 'bg-zinc-900 text-white border-zinc-800'
              : 'bg-white/95 backdrop-blur-xl text-zinc-900 border-black/5 hover:bg-white'
          }`}
        >
          <Plus className={`w-4 h-4 ${isAddingToilet ? 'rotate-45 text-zinc-400' : 'text-zinc-600'} transition-transform`} />
          <span>{isAddingToilet ? 'Cancelar colocación' : 'Añadir Baño'}</span>
        </button>
      </div>

      <button
        type="button"
        onClick={() => { void findNearestToilet(); }}
        disabled={isFindingToilet}
        aria-busy={isFindingToilet}
        className="absolute bottom-7 right-6 z-20 flex min-h-11 items-center gap-2 rounded-2xl bg-red-700 px-4 py-2.5 text-sm font-bold text-white shadow-xl transition-colors hover:bg-red-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-700 cursor-pointer disabled:cursor-wait disabled:hover:bg-red-700"
      >
        {isFindingToilet && <LoaderCircle aria-hidden="true" className="size-4 motion-safe:animate-spin" />}
        Run&amp;Shit
      </button>

      <div role="status" aria-atomic="true" className="pointer-events-none absolute inset-x-6 bottom-22 z-[60] flex justify-end">
        {toast && (
          <div className="flex min-w-0 max-w-md items-center gap-2 break-words rounded-2xl border border-white/10 bg-zinc-900/95 px-4 py-2.5 text-xs font-medium text-white shadow-2xl backdrop-blur-md">
            {toast.isError
              ? <CircleAlert aria-hidden="true" className="size-3.5 shrink-0 text-red-300" />
              : <Check aria-hidden="true" className="size-3.5 shrink-0 text-emerald-400" />}
            <span>{toast.message}</span>
          </div>
        )}
      </div>

      {/* BOTTOM SHEET DETAIL */}
      <ToiletSheet
        toilet={toiletDetail ?? selectedToilet}
        currentUserId={isAuthenticated ? user?.uuid : undefined}
        currentUserReview={currentUserReview}
        isOpeningReview={isOpeningReview}
        onEditReview={(review) => { void openReview(review); }}
        reviews={reviews}
        images={images}
        isLoadingReviews={isLoadingReviews}
        isReviewsError={isReviewsError}
        isFetchNextPageError={isFetchNextPageError}
        isFetchingReviews={isFetchingReviews}
        hasMoreReviews={hasNextPage}
        isLoadingMoreReviews={isFetchingNextPage}
        onLoadMoreReviews={() => { if (hasNextPage && !isFetchingReviews) void fetchNextPage(); }}
        onRetryReviews={() => { if (!isFetchingReviews) void refetchReviews(); }}
        isLoadingImages={isLoadingImages}
        onClose={() => selectToilet(null)}
        onOpenReviewModal={() => { void openReview(currentUserReview); }}
        onUploadImage={(file) => {
          if (!isAuthenticated) {
            setIsAuthOpen(true);
          } else {
            uploadImageMutation.mutate(file);
          }
        }}
        isUploadingImage={uploadImageMutation.isPending}
      />

      {/* REVIEW MODAL */}
      {reviewEditor && selectedToilet?.id === reviewEditor.toiletId && user?.uuid === reviewEditor.userId && (
        <ReviewModal
          key={`${reviewEditor.toiletId}:${reviewEditor.review?.id ?? 'new'}`}
          initialReview={reviewEditor.review}
          onClose={() => setReviewEditor(null)}
          onSubmit={(data) => {
            if (reviewEditor.review) {
              updateReviewMutation.mutate({ review: reviewEditor.review, data });
            } else {
              createReviewMutation.mutate({ toiletId: reviewEditor.toiletId, userId: reviewEditor.userId, data });
            }
          }}
          isSubmitting={createReviewMutation.isPending || updateReviewMutation.isPending}
        />
      )}

      {/* AUTH SHEET */}
      <AuthSheet
        isOpen={isAuthOpen || Boolean(googleError)}
        googleError={googleError}
        onClose={() => {
          dismissGoogleError();
          setIsAuthOpen(false);
        }}
        onSuccess={() => {
          showToast('Sesión iniciada correctamente');
        }}
      />

      {/* USER PROFILE MODAL */}
      <ProfileSheet
        isOpen={isProfileOpen}
        onClose={() => setIsProfileOpen(false)}
      />

      {/* ADD TOILET COORDINATES MODAL */}
      <AddToiletModal
        isOpen={!!pendingCoords}
        coords={pendingCoords}
        onClose={() => setPendingCoords(null)}
        onSuccess={(newToilet) => {
          showToast('Baño creado con éxito en el mapa');
          queryClient.invalidateQueries({ queryKey: ['toilets', 'map'] });
          selectToilet(newToilet);
        }}
      />
    </div>
  );
};
