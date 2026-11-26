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
import { Toilet, Review, CreateReviewRequest } from '../types';
import { Plus, User as UserIcon, Crown, Check } from 'lucide-react';

interface MapPageProps {
  googleError?: string;
  dismissGoogleError: () => void;
}

export const MapPage: React.FC<MapPageProps> = ({ googleError, dismissGoogleError }) => {
  const queryClient = useQueryClient();
  const { user, isAuthenticated } = useAuthStore();

  // Bounding box state for fetching toilets currently in view
  const [bounds, setBounds] = useState<{
    minLat: number;
    maxLat: number;
    minLng: number;
    maxLng: number;
  }>({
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
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const toastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  useEffect(() => () => { if (toastTimer.current) clearTimeout(toastTimer.current); }, []);
  const selectToilet = (toilet: Toilet | null) => {
    activeToiletId.current = toilet?.id;
    setReviewEditor(null);
    setSelectedToilet(toilet);
  };

  const showToast = (msg: string) => {
    if (toastTimer.current) clearTimeout(toastTimer.current);
    setToastMessage(msg);
    toastTimer.current = setTimeout(() => setToastMessage(null), 5000);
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

  const handleMapClick = (lat: number, lng: number) => {
    if (isAddingToilet) {
      setPendingCoords({ lat, lng });
      setIsAddingToilet(false);
    }
  };

  return (
    <div className="relative w-screen h-screen overflow-hidden bg-zinc-100 select-none">
      {/* MAP BACKGROUND */}
      <MapView
        toilets={toilets}
        selectedToiletId={selectedToilet?.id || null}
        onSelectToilet={selectToilet}
        onBoundsChange={setBounds}
        onMapClick={handleMapClick}
        isAddingToilet={isAddingToilet}
      />

      {/* TOP RIGHT PROFILE / LOGIN BUTTON (Apple style) */}
      <div className="absolute top-4 right-4 z-20 pointer-events-auto">
        {isAuthenticated && user ? (
          <div className="bg-white/90 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 p-1.5 flex items-center">
            <button
              onClick={() => setIsProfileOpen(true)}
              className="flex items-center gap-2 py-1 px-2.5 rounded-xl hover:bg-zinc-100 transition-colors cursor-pointer"
            >
              <div className="w-7 h-7 rounded-full bg-blue-600 text-white font-bold text-xs flex items-center justify-center">
                {user.username.charAt(0).toUpperCase()}
              </div>
              <span className="text-xs font-semibold text-zinc-800">
                Lvl {user.level}
              </span>
            </button>
          </div>
        ) : (
          <button
            onClick={() => setIsAuthOpen(true)}
            className="flex items-center gap-2 py-2.5 px-4 bg-white/90 hover:bg-white active:scale-95 text-zinc-800 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 text-xs font-semibold transition-all cursor-pointer group"
          >
            <div className="w-6 h-6 rounded-full bg-zinc-100 group-hover:bg-blue-50 text-zinc-500 group-hover:text-[#007aff] flex items-center justify-center transition-colors">
              <UserIcon className="w-3.5 h-3.5" />
            </div>
            <span>Entrar</span>
          </button>
        )}
      </div>

      {/* TOILET OF THE MONTH PILL (Apple style) */}
      {toiletOfTheMonth && (
        <div className="absolute top-4 left-4 z-20">
          <button
            onClick={() => selectToilet(toiletOfTheMonth)}
            className="flex items-center gap-2 py-2 px-3.5 bg-white/90 hover:bg-white active:scale-95 text-zinc-900 backdrop-blur-xl rounded-2xl shadow-lg border border-black/5 text-xs font-semibold transition-all cursor-pointer group"
          >
            <div className="w-5 h-5 rounded-full bg-amber-50 border border-amber-200/60 flex items-center justify-center text-amber-600">
              <Crown className="w-3 h-3 fill-amber-500 text-amber-500" />
            </div>
            <span>Baño del Mes · {toiletOfTheMonth.city}</span>
          </button>
        </div>
      )}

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

      {/* TOAST FEEDBACK NOTIFICATION */}
      {toastMessage && (
        <div role="status" aria-live="polite" className="absolute bottom-6 right-6 z-[60] bg-zinc-900/95 text-white backdrop-blur-md px-4 py-2.5 rounded-2xl shadow-2xl text-xs font-medium animate-in fade-in slide-in-from-bottom duration-200 flex items-center gap-2 border border-white/10">
          <Check className="w-3.5 h-3.5 text-emerald-400" />
          <span>{toastMessage}</span>
        </div>
      )}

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
          toiletId={reviewEditor.toiletId}
          initialReview={reviewEditor.review}
          isOpen={true}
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
