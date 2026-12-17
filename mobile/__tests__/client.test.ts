import {
  api,
  restoreSession,
  setSignedOutHandler,
  startSession,
} from '../src/api/client';

const respond = (status: number, body: string) => {
  globalThis.fetch = jest.fn(async () => ({
    ok: true,
    status,
    text: async () => body,
  })) as unknown as typeof fetch;
};

test('202 yanıtının gövdesini döndürür (oluşturulan masalın kimliği)', async () => {
  respond(202, '{"id":42,"status":"PENDING"}');
  await expect(
    api('/api/v1/stories', { method: 'POST', body: {} }),
  ).resolves.toEqual({ id: 42, status: 'PENDING' });
});

test.each([202, 204])('gövdesiz %i yanıtında undefined döner', async status => {
  respond(status, '');
  await expect(api('/api/v1/stories/latest')).resolves.toBeUndefined();
});

describe('oturum yenileme', () => {
  const signedOut = jest.fn();
  const session = {
    accessToken: 'eski',
    tokenType: 'Bearer',
    expiresIn: 900,
    refreshToken: 'r1',
  };
  /** Yenileme isteğine `refresh` yanıtını, diğerlerine belirtece göre 401 ya da 200 döner. */
  const server = (refresh: () => Promise<unknown>) => {
    const fetchMock = jest.fn((url: string, init: RequestInit) => {
      if (url.endsWith('/auth/refresh')) return refresh();
      const fresh =
        (init.headers as Record<string, string>).Authorization ===
        'Bearer yeni';
      return Promise.resolve(reply(fresh ? 200 : 401, '{"id":1}'));
    });
    globalThis.fetch = fetchMock as unknown as typeof fetch;
  };
  const reply = (status: number, body: string) => ({
    ok: status < 400,
    status,
    text: async () => body,
  });

  beforeEach(async () => {
    signedOut.mockReset();
    setSignedOutHandler(signedOut);
    await startSession(session);
  });
  afterEach(() => setSignedOutHandler(null));

  test('yenilenirse istek yeni belirteçle tekrarlanır', async () => {
    server(async () =>
      reply(200, JSON.stringify({ ...session, accessToken: 'yeni' })),
    );
    await expect(api('/api/v1/children')).resolves.toEqual({ id: 1 });
    expect(signedOut).not.toHaveBeenCalled();
  });

  test.each([
    ['bağlantı koparsa', () => Promise.reject(new TypeError('network'))],
    ['sunucu geçici hata verirse', async () => reply(503, '')],
    ['istek sınırı dolarsa', async () => reply(429, '')],
  ])('%s oturum düşmez', async (_, refresh) => {
    server(refresh);
    await expect(api('/api/v1/children')).rejects.toMatchObject({ status: 0 });
    expect(signedOut).not.toHaveBeenCalled();
    await expect(restoreSession()).resolves.toBe(true);
  });

  test('sunucu yenilemeyi reddederse oturum kapanır', async () => {
    server(async () => reply(401, ''));
    await expect(api('/api/v1/children')).rejects.toMatchObject({
      status: 401,
    });
    expect(signedOut).toHaveBeenCalledTimes(1);
    await expect(restoreSession()).resolves.toBe(false);
  });
});

test('yanıt vermeyen sunucuda istek süre sonunda bırakılır', async () => {
  jest.useFakeTimers();
  globalThis.fetch = jest.fn(
    (_: string, init: RequestInit) =>
      new Promise((_resolve, reject) =>
        init.signal?.addEventListener('abort', () =>
          reject(new Error('abort')),
        ),
      ),
  ) as unknown as typeof fetch;
  await Promise.all([
    expect(api('/api/v1/children', { auth: false })).rejects.toMatchObject({
      status: 0,
    }),
    jest.advanceTimersByTimeAsync(45_000),
  ]);
  jest.useRealTimers();
});
