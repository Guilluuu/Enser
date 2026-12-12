import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { AxiosError } from 'axios';
import { api } from '../src/api/axios.ts';
import { toiletsApi, reviewsApi } from '../src/api/endpoints.ts';

const adapter = api.defaults.adapter;
afterEach(() => { api.defaults.adapter = adapter; });
const response = (config, data = {}) => ({ config, data, headers: {}, status: 200, statusText: 'OK' });
const form = {
  stars: 5, opinionText: 'Original', hasPaper: true, isAccessible: true,
  smellScore: 4, cleanScore: 3, hasMirror: true, hasDryer: true,
  hasShowers: true, hasDiaperTable: true, hasBenches: true,
};
const original = {
  ...form, id: 'review-1', userId: 'user-1', toiletId: 'toilet-1', username: 'owner', createdAt: '2026-01-01',
};

test('creating a toilet sends coordinates and city without server-managed fields', async () => {
  const location = { latitude: 42.88, longitude: -8.54, city: 'Santiago de Compostela' };
  const result = { ...location, id: 'new-toilet', tier: 'BRONZE' };
  api.defaults.adapter = async (config) => {
    assert.equal(config.method, 'post');
    assert.equal(config.url, '/toilets');
    assert.deepEqual(JSON.parse(config.data), location);
    return response(config, result);
  };
  assert.deepEqual(await toiletsApi.createToilet({ ...location, tier: 'DIAMOND' }), result);
});

test('monthly toilet sends the required city, including spaces and accents', async () => {
  api.defaults.adapter = async (config) => {
    assert.equal(config.method, 'get');
    assert.equal(config.url, '/toilets/month');
    assert.deepEqual(config.params, { city: 'Santiago de Compostela' });
    return response(config, { id: 'winner' });
  };
  assert.equal((await toiletsApi.getToiletOfMonth('Santiago de Compostela')).id, 'winner');
  api.defaults.adapter = async (config) => {
    assert.deepEqual(config.params, { city: 'A Coruña' });
    return response(config, { id: 'other-winner' });
  };
  assert.equal((await toiletsApi.getToiletOfMonth('A Coruña')).id, 'other-winner');
});

test('monthly toilet keeps the empty-result behavior', async () => {
  api.defaults.adapter = async (config) => {
    throw new AxiosError('Not found', 'ERR_BAD_REQUEST', config, null, { ...response(config), status: 404 });
  };
  assert.equal(await toiletsApi.getToiletOfMonth('A Coruña'), null);
});

test('nearest toilet uses device coordinates and preserves the distance', async () => {
  const result = { toilet: { id: 'nearest' }, distanceMeters: 350.5 };
  api.defaults.adapter = async (config) => {
    assert.equal(config.method, 'get');
    assert.equal(config.url, '/toilets/nearest');
    assert.deepEqual(config.params, { latitude: 42.88, longitude: -8.54 });
    return response(config, result);
  };
  assert.deepEqual(await toiletsApi.getNearest(42.88, -8.54), result);
});

test('nearest toilet distinguishes an empty catalogue from a failed request', async () => {
  api.defaults.adapter = async (config) => ({ ...response(config, ''), status: 204 });
  assert.equal(await toiletsApi.getNearest(0, 0), null);
  api.defaults.adapter = async (config) => {
    throw new AxiosError('Network error', 'ERR_NETWORK', config);
  };
  await assert.rejects(toiletsApi.getNearest(0, 0), { code: 'ERR_NETWORK' });
});

test('reading reviews uses the collection URL for the first and next cursor pages', async () => {
  const first = { content: [original], nextCursor: 'next-page', hasMore: true };
  const last = { content: [], nextCursor: null, hasMore: false };
  api.defaults.adapter = async (config) => {
    assert.equal(config.method, 'get');
    assert.equal(config.url, '/toilets/toilet-1/reviews');
    assert.equal(config.params.size, 10);
    if (config.params.cursor === null) return response(config, first);
    assert.equal(config.params.cursor, first.nextCursor);
    return response(config, last);
  };
  const page = await reviewsApi.getReviewsByCursor('toilet-1', null);
  assert.deepEqual(page, first);
  assert.deepEqual(await reviewsApi.getReviewsByCursor('toilet-1', page.nextCursor), last);
});

test('editing sends JSON-Patch with changed scores and false flags only', async () => {
  api.defaults.adapter = async (config) => {
    assert.equal(config.method, 'patch');
    assert.equal(config.url, '/reviews/review-1');
    assert.equal(config.headers['Content-Type'], 'application/json-patch+json');
    assert.deepEqual(JSON.parse(config.data), [
      { op: 'replace', path: '/stars', value: 2 },
      { op: 'replace', path: '/hasPaper', value: false },
    ]);
    return response(config, { ...original, stars: 2, hasPaper: false });
  };
  const result = await reviewsApi.updateReview(original, { ...form, stars: 2, hasPaper: false, id: 'forged' });
  assert.equal(result.stars, 2);
  assert.equal(original.stars, 5);
});

test('each editable field can be patched independently without sending metadata', async () => {
  for (const field of Object.keys(form)) {
    const value = typeof form[field] === 'boolean' ? false : typeof form[field] === 'number' ? 1 : '';
    api.defaults.adapter = async (config) => {
      assert.deepEqual(JSON.parse(config.data), [{ op: 'replace', path: `/${field}`, value }]);
      return response(config, { ...original, [field]: value });
    };
    await reviewsApi.updateReview(original, { ...form, [field]: value });
  }
});

test('unchanged values produce an empty patch, including a missing optional opinion', async () => {
  api.defaults.adapter = async (config) => {
    assert.deepEqual(JSON.parse(config.data), []);
    return response(config, original);
  };
  await reviewsApi.updateReview(original, form);
  await reviewsApi.updateReview({ ...original, opinionText: null }, { ...form, opinionText: '' });
});

test('adding a previously absent opinion uses an add operation', async () => {
  api.defaults.adapter = async (config) => {
    assert.deepEqual(JSON.parse(config.data), [{ op: 'add', path: '/opinionText', value: 'New opinion' }]);
    return response(config, original);
  };
  await reviewsApi.updateReview({ ...original, opinionText: null }, { ...form, opinionText: 'New opinion' });
});

test('patch authorization errors reach the existing editor error handler', async () => {
  api.defaults.adapter = async (config) => {
    throw new AxiosError('Forbidden', 'ERR_BAD_REQUEST', config, null, { ...response(config), status: 403 });
  };
  await assert.rejects(reviewsApi.updateReview(original, form), (error) => error.response.status === 403);
});
