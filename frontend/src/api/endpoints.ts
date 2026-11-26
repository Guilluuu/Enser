import { api, refreshSession } from './axios.ts';
import type {
  Toilet,
  NearestToilet,
  Review,
  ToiletImage,
  Achievement,
  User,
  PageResponse,
  CursorPageResponse,
  CreateToiletRequest,
  CreateReviewRequest,
} from '../types/index.ts';

export const authApi = {
  login: async (credentials: { username?: string; email?: string; password: string }) => {
    const res = await api.post('/auth/login', credentials);
    return res;
  },
  register: async (data: { username: string; email: string; password: string }) => {
    const res = await api.post('/auth/register', data);
    return res.data;
  },
  refresh: refreshSession,
  logout: async () => {
    const res = await api.post('/auth/logout');
    return res.data;
  },
  getMe: async (): Promise<User> => {
    const res = await api.get('/users/me');
    return res.data;
  },
};

export const toiletsApi = {
  getMapToilets: async (bounds: {
    minLat: number;
    maxLat: number;
    minLng: number;
    maxLng: number;
  }): Promise<Toilet[]> => {
    const res = await api.get('/toilets/map', { params: bounds });
    return res.data;
  },
  getToilet: async (id: string): Promise<Toilet> => {
    const res = await api.get(`/toilets/${id}`);
    return res.data;
  },
  getNearest: async (latitude: number, longitude: number): Promise<NearestToilet | null> => {
    const res = await api.get<NearestToilet>('/toilets/nearest', {
      params: { latitude, longitude },
      timeout: 10000,
    });
    return res.status === 204 ? null : res.data;
  },
  createToilet: async (data: CreateToiletRequest): Promise<Toilet> => {
    const res = await api.post('/toilets', {
      latitude: data.latitude,
      longitude: data.longitude,
      city: data.city,
      id: null,
      tier: null,
      averageStars: null,
      creatorId: null,
      hasGoldenCrown: false,
      createdAt: null,
    });
    return res.data;
  },
  getToiletOfMonth: async (city: string): Promise<Toilet | null> => {
    try {
      const res = await api.get('/toilets/month', { params: { city } });
      return res.data;
    } catch {
      return null;
    }
  },
};

export const reviewsApi = {
  getReviewsByCursor: async (toiletId: string, cursor: string | null, signal?: AbortSignal): Promise<CursorPageResponse<Review>> => {
    const res = await api.get(`/toilets/${toiletId}/reviews/cursor`, { params: { cursor, size: 10 }, signal });
    return res.data;
  },
  getReviews: async (toiletId: string, page = 0, size = 10): Promise<PageResponse<Review>> => {
    const res = await api.get(`/toilets/${toiletId}/reviews`, { params: { page, size } });
    return res.data;
  },
  createReview: async (toiletId: string, data: CreateReviewRequest): Promise<Review> => {
    const res = await api.post(`/toilets/${toiletId}/reviews`, data);
    return res.data;
  },
  updateReview: async (original: Review, data: CreateReviewRequest): Promise<Review> => {
    const fields: (keyof CreateReviewRequest)[] = [
      'stars', 'opinionText', 'hasPaper', 'isAccessible', 'smellScore', 'cleanScore',
      'hasMirror', 'hasDryer', 'hasShowers', 'hasDiaperTable', 'hasBenches',
    ];
    const operations = fields
      .filter((field) => data[field] !== (field === 'opinionText' ? original[field] ?? '' : original[field]))
      .map((field) => ({
        op: field === 'opinionText' && original[field] == null ? 'add' : 'replace',
        path: `/${field}`,
        value: data[field],
      }));
    const res = await api.patch(`/reviews/${original.id}`, operations, {
      headers: { 'Content-Type': 'application/json-patch+json' },
    });
    return res.data;
  },
  getUserReviews: async (userId: string): Promise<Review[]> => {
    const res = await api.get(`/users/${userId}/reviews`);
    return res.data;
  },
};

export const imagesApi = {
  getImages: async (toiletId: string): Promise<ToiletImage[]> => {
    const res = await api.get(`/toilets/${toiletId}/images`);
    return res.data;
  },
  uploadImage: async (toiletId: string, file: File): Promise<ToiletImage> => {
    const formData = new FormData();
    formData.append('file', file);
    const res = await api.post(`/toilets/${toiletId}/images`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return res.data;
  },
};

export const usersApi = {
  getUserAchievements: async (userId: string): Promise<import('../types').UserAchievement[]> => {
    const res = await api.get(`/users/${userId}/achievements`);
    return res.data;
  },
  getAllAchievements: async (): Promise<Achievement[]> => {
    const res = await api.get('/achievements');
    return res.data;
  },
};
