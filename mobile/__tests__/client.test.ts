import { api } from '../src/api/client';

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
