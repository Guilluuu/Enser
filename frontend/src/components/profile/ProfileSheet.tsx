import React from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { X, LogOut, Trophy, Zap, Award, Lock } from 'lucide-react';
import { useAuthStore } from '../../store/authStore';
import { usersApi, authApi } from '../../api/endpoints';
import { Achievement, UserAchievement } from '../../types';

interface ProfileSheetProps {
  isOpen: boolean;
  onClose: () => void;
}

const LEVEL_THRESHOLDS = [0, 50, 150, 300, 500, 750, 1000];

export const ProfileSheet: React.FC<ProfileSheetProps> = ({ isOpen, onClose }) => {
  const { user, clearAuth } = useAuthStore();
  const queryClient = useQueryClient();
  const { data: achievements = [], isLoading: loadingUser } = useQuery<UserAchievement[]>({
    queryKey: ['users', user?.uuid, 'achievements'],
    queryFn: () => usersApi.getUserAchievements(user!.uuid),
    enabled: isOpen && !!user?.uuid,
  });
  const { data: allAchievements = [], isLoading: loadingCatalogue } = useQuery<Achievement[]>({
    queryKey: ['achievements'],
    queryFn: usersApi.getAllAchievements,
    enabled: isOpen && !!user?.uuid,
  });
  const loading = loadingUser || loadingCatalogue;

  if (!isOpen || !user) return null;

  const handleLogout = async () => {
    try {
      await authApi.logout();
    } catch {
      // Local state must still be cleared if the server is unreachable.
    } finally {
      clearAuth();
      queryClient.clear();
      onClose();
    }
  };

  const currentPoints = user.points || 0;
  const currentLevel = user.level || 0;

  const currentLevelThreshold = LEVEL_THRESHOLDS[currentLevel] ?? 0;
  const nextLevelThreshold = LEVEL_THRESHOLDS[currentLevel + 1] ?? LEVEL_THRESHOLDS[LEVEL_THRESHOLDS.length - 1];
  const isMaxLevel = currentLevel >= LEVEL_THRESHOLDS.length - 1;

  const pointsIntoCurrentLevel = Math.max(0, currentPoints - currentLevelThreshold);
  const pointsRequiredForNext = isMaxLevel ? 1 : Math.max(1, nextLevelThreshold - currentLevelThreshold);
  const progressPercent = isMaxLevel
    ? 100
    : Math.min(100, Math.round((pointsIntoCurrentLevel / pointsRequiredForNext) * 100));
  const remainingPoints = isMaxLevel ? 0 : Math.max(0, nextLevelThreshold - currentPoints);

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-sm animate-in fade-in duration-200">
      <div className="bg-white rounded-3xl max-w-md w-full max-h-[85vh] overflow-y-auto shadow-2xl border border-zinc-100 flex flex-col">
        {/* Header */}
        <div className="px-6 py-4 flex items-center justify-between border-b border-zinc-100 sticky top-0 bg-white/95 backdrop-blur-md z-10">
          <h3 className="text-base font-bold tracking-tight text-zinc-900">
            Perfil de Usuario
          </h3>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-zinc-100 hover:bg-zinc-200 flex items-center justify-center text-zinc-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-6 space-y-6">
          {/* User badge (Apple ID style) */}
          <div className="flex items-center gap-4">
            <div className="w-14 h-14 rounded-full bg-zinc-100 border border-zinc-200 text-zinc-800 flex items-center justify-center text-xl font-bold">
              {user.username.charAt(0).toUpperCase()}
            </div>
            <div>
              <h4 className="text-lg font-bold text-zinc-900 tracking-tight">{user.username}</h4>
              <p className="text-xs text-zinc-500 font-normal">{user.email}</p>
              <div className="mt-1.5 flex items-center gap-1.5">
                <span className="text-[11px] font-medium px-2 py-0.5 rounded-full bg-zinc-100 text-zinc-800 border border-zinc-200">
                  Nivel {user.level}
                </span>
                <span className="text-[11px] font-medium px-2 py-0.5 rounded-full bg-amber-50 text-amber-800 border border-amber-200">
                  {user.points} pts
                </span>
              </div>
            </div>
          </div>

          {/* Level Progress */}
          <div className="bg-zinc-50/70 p-4 rounded-2xl border border-zinc-100 space-y-2.5">
            <div className="flex justify-between items-center text-xs">
              <span className="font-medium text-zinc-700 flex items-center gap-1.5">
                <Zap className="w-3.5 h-3.5 text-zinc-500" /> Progreso de nivel
              </span>
              <span className="text-zinc-500 font-medium">
                {isMaxLevel ? `${currentPoints} pts (Máximo)` : `${currentPoints} / ${nextLevelThreshold} pts`}
              </span>
            </div>
            <div className="w-full bg-zinc-200 h-1.5 rounded-full overflow-hidden">
              <div
                className="bg-zinc-900 h-full rounded-full transition-all duration-300"
                style={{ width: `${progressPercent}%` }}
              />
            </div>
            {!isMaxLevel && (
              <p className="text-[11px] text-zinc-400 text-right">
                {remainingPoints} pts para el Nivel {currentLevel + 1}
              </p>
            )}
          </div>

          {/* Achievements Grid */}
          <div>
            <div className="flex items-center justify-between mb-3">
              <h5 className="text-xs font-semibold uppercase tracking-wider text-zinc-500 flex items-center gap-1.5">
                <Trophy className="w-3.5 h-3.5 text-zinc-400" /> Logros conseguidos ({achievements.length})
              </h5>
            </div>

            {loading ? (
              <div className="text-center py-6 text-zinc-400 text-xs animate-pulse">
                Cargando logros...
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-2.5">
                {allAchievements.map((ach) => {
                  const unlocked = achievements.some((uAch) => uAch.achievement.id === ach.id);
                  return (
                    <div
                      key={ach.id}
                      className={`p-3 rounded-2xl border text-xs transition-all flex items-start gap-2.5 ${
                        unlocked
                          ? 'bg-amber-500/5 border-amber-500/20 text-zinc-900 shadow-xs'
                          : 'bg-zinc-50/50 border-zinc-100 text-zinc-400 opacity-60'
                      }`}
                    >
                      <div className="w-6 h-6 rounded-lg flex items-center justify-center shrink-0 mt-0.5">
                        {unlocked ? (
                          <Award className="w-4 h-4 text-amber-600" />
                        ) : (
                          <Lock className="w-3.5 h-3.5 text-zinc-400" />
                        )}
                      </div>
                      <div className="min-w-0">
                        <div className="font-semibold text-zinc-900 truncate">{ach.name}</div>
                        <div className="text-[10px] text-zinc-500 line-clamp-2 mt-0.5 font-normal leading-normal">
                          {ach.description}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Logout button */}
          <div className="pt-1">
            <button
              onClick={handleLogout}
              className="w-full py-2.5 rounded-xl bg-zinc-100 hover:bg-zinc-200 text-zinc-700 text-xs font-medium flex items-center justify-center gap-2 transition-colors cursor-pointer"
            >
              <LogOut className="w-3.5 h-3.5" />
              Cerrar sesión
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
