import test from 'node:test';
import assert from 'node:assert/strict';
import { Readable } from 'node:stream';
import { EventEmitter } from 'node:events';
import { createHandler } from '../src/server.ts';
import { Pairing } from '../src/core.ts';

// In-memory HTTP handler tests: no bound socket, real HTTP transport or AI is claimed.
const jpeg = Buffer.from([255, 216, 255, 192, 0, 8, 8, 0, 48, 0, 64, 1, 255, 217]).toString('base64');
function setup(ready = true) {
  const pairing = new Pairing('123456');
  const token = pairing.pair('123456', 'test').token;
  const handler = createHandler({ ready, pairing, model: 'test-model', decode: () => ({ width: 64, height: 48 }), upstream: async () => ({ output_text: 'mocked model output', status: 'completed' }) });
  return { handler, token };
}
async function send(handler: ReturnType<typeof createHandler>, method: string, url: string, body?: unknown, authorization?: string, raw?: string, headers: object = {}) {
  const input = raw ?? (body ? JSON.stringify(body) : '');
  const req = Readable.from(input ? [Buffer.from(input)] : []) as any;
  Object.assign(req, { method, url, headers: { 'content-type': 'application/json', authorization, ...headers }, socket: { remoteAddress: '127.0.0.1' } });
  const res = new EventEmitter() as any;
  Object.assign(res, { statusCode: 200, writableEnded: false, destroyed: false, writeHead(status: number) { this.statusCode = status; }, end(text: string) { this.body = JSON.parse(text); this.writableEnded = true; } });
  await handler(req, res); return res;
}
test('health is ready only when configured', async () => { assert.equal((await send(setup().handler, 'GET', '/health')).body.ready, true); const res = await send(setup(false).handler, 'GET', '/health'); assert.equal(res.statusCode, 503); assert.equal(res.body.ready, false); });
test('unconfigured service rejects pairing', async () => { assert.equal((await send(setup(false).handler, 'POST', '/api/pair', { code: '123456' })).statusCode, 503); });
test('pair endpoint issues token without images', async () => { const res = await send(setup().handler, 'POST', '/api/pair', { code: '123456' }); assert.equal(res.statusCode, 200); assert.equal(res.body.token.length, 64); });
test('analysis requires pairing', async () => { const res = await send(setup().handler, 'POST', '/api/analyze', { images: [] }); assert.equal(res.statusCode, 401); assert.equal(res.body.success, false); });
test('authorized analysis response matches Android contract (mocked AI/decoder)', async () => { const { handler, token } = setup(); const res = await send(handler, 'POST', '/api/analyze', { images: [{ mimeType: 'image/jpeg', data: jpeg }] }, `Bearer ${token}`); assert.equal(res.statusCode, 200); assert.equal(res.body.imageCount, 1); assert.equal(res.body.success, true); assert.equal(res.body.answer, 'mocked model output'); assert.ok(res.body.requestId); });
test('invalid JSON uses structured error', async () => { const { handler, token } = setup(); const res = await send(handler, 'POST', '/api/analyze', undefined, `Bearer ${token}`, '{'); assert.equal(res.statusCode, 400); assert.equal(res.body.errorCode, 'INVALID_REQUEST'); });
test('unsupported HTTP type rejected', async () => { const { handler, token } = setup(); assert.equal((await send(handler, 'POST', '/api/analyze', {}, `Bearer ${token}`, undefined, { 'content-type': 'text/plain' })).statusCode, 415); });
test('oversized declared body rejected before parsing', async () => { const res = await send(setup().handler, 'POST', '/api/pair', {}, undefined, undefined, { 'content-length': '2048' }); assert.equal(res.statusCode, 413); });
test('unknown routes are structured 404', async () => { const res = await send(setup().handler, 'GET', '/unknown'); assert.equal(res.statusCode, 404); assert.equal(res.body.errorCode, 'NOT_FOUND'); });
