export type Tier = 'BRONZE' | 'SILVER' | 'GOLD' | 'DIAMOND';

export interface User {
  uuid: string;
  username: string;
  email: string;
  points: number;
  level: number;
  createdAt: string;
}

export interface Toilet {
  id: string;
  latitude: number;
  longitude: number;
  city: string;
  tier: Tier;
  averageStars: number;
  creatorId: string;
  hasGoldenCrown: boolean;
  createdAt: string;
}

export interface NearestToilet {
  toilet: Toilet;
  distanceMeters: number;
}

export interface Review {
  id: string;
  userId: string;
  username: string;
  toiletId: string;
  stars: number;
  opinionText: string | null;
  hasPaper: boolean;
  isAccessible: boolean;
  smellScore: number;
  cleanScore: number;
  hasMirror: boolean;
  hasDryer: boolean;
  hasShowers: boolean;
  hasDiaperTable: boolean;
  hasBenches: boolean;
  createdAt: string;
}

export interface ToiletImage {
  id: string;
  toiletId: string;
  userId: string;
  imageUrl: string;
  thumbnailUrl?: string;
  createdAt: string;
}

export interface Achievement {
  id: number;
  name: string;
  description: string;
  iconUrl?: string;
}

export interface UserAchievement {
  achievement: Achievement;
  unlockedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  totalPages: number;
  totalElements: number;
  size: number;
  number: number;
  last: boolean;
  first: boolean;
}

export interface CursorPageResponse<T> {
  content: T[];
  nextCursor: string | null;
  hasMore: boolean;
}

export interface CreateToiletRequest {
  latitude: number;
  longitude: number;
  city: string;
}

export interface CreateReviewRequest {
  stars: number;
  opinionText: string;
  hasPaper: boolean;
  isAccessible: boolean;
  smellScore: number;
  cleanScore: number;
  hasMirror: boolean;
  hasDryer: boolean;
  hasShowers: boolean;
  hasDiaperTable: boolean;
  hasBenches: boolean;
}
