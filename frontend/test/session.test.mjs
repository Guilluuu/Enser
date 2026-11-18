import { test } from 'node:test';
import assert from 'node:assert/strict';
import axios, { AxiosError } from 'axios';
import { api, refreshSession } from '../src/api/axios.ts';
import { useAuthStore } from '../src/store/authStore.ts';

const response = (config, data = {}, headers = {}) => ({ config, data, headers, status: 200, statusText: 'OK' });
const unauthorized = (config) => new AxiosError('Unauthorized', 'ERR_BAD_REQUEST', config, null,
  { ...response(config), status: 401 });

test('session recovery', async (t) => {
  await t.test('refresh stores token before loading a profile, without a fake user', async () => {
    useAuthStore.getState().clearAuth();
    axios.defaults.adapter = async (config) => response(config, {}, { authorization: 'Bearer recovered' });
    await refreshSession();
    assert.equal(useAuthStore.getState().token, 'recovered');
    assert.equal(useAuthStore.getState().user, null);
    api.defaults.adapter = async (config) => {
      assert.equal(config.headers.Authorization, 'Bearer recovered');
      return response(config, { uuid: 'alice' });
    };
    assert.equal((await api.get('/users/me')).data.uuid, 'alice');
  });
  await t.test('concurrent unauthorized requests share one refresh and each retry once', async () => {
    useAuthStore.getState().setToken('expired');
    let refreshes = 0;
    let retries = 0;
    axios.defaults.adapter = async (config) => {
      refreshes++;
      await new Promise((resolve) => setTimeout(resolve, 10));
      assert.equal(config.headers.Authorization, undefined);
      return response(config, {}, { authorization: 'Bearer fresh' });
    };
    api.defaults.adapter = async (config) => {
      if (config.headers.Authorization === 'Bearer expired') throw unauthorized(config);
      retries++;
      assert.equal(config.headers.Authorization, 'Bearer fresh');
      return response(config);
    };
    await Promise.all([api.get('/reviews/1'), api.get('/reviews/2')]);
    assert.equal(refreshes, 1);
    assert.equal(retries, 2);
  });
  await t.test('refresh failure clears the session and never loops', async () => {
    let refreshes = 0;
    useAuthStore.getState().setAuth('expired', { uuid: 'alice' });
    axios.defaults.adapter = async (config) => { refreshes++; throw unauthorized(config); };
    api.defaults.adapter = async (config) => { throw unauthorized(config); };
    await assert.rejects(api.get('/users/me'));
    assert.equal(refreshes, 1);
    assert.equal(useAuthStore.getState().token, null);
    assert.equal(useAuthStore.getState().isAuthenticated, false);
    await assert.rejects(api.post('/auth/login', {}));
    assert.equal(refreshes, 1);
  });
});
