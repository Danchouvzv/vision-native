import test from 'node:test';
import assert from 'node:assert/strict';
import { ApiError, Pairing, envelope, jpegDimensions, validateRequest, responsesPayload, runAnalysis, MAX_IMAGE_BYTES } from '../src/core.ts';

// Structural JPEG fixture only. Decoder is mocked here; no real image/model claim.
const structural = Buffer.from([0xff, 0xd8, 0xff, 0xc0, 0, 8, 8, 0, 48, 0, 64, 1, 0xff, 0xd9]);
const image = { mimeType: 'image/jpeg', data: structural.toString('base64') };
const decodeMock = () => ({ width: 64, height: 48 });
const request = () => validateRequest({ images: [image], instructions: 'Read the scene' }, decodeMock);
const failure = (code: string) => (error: unknown) => error instanceof ApiError && error.code === code;

test('contract contains the exact Android response fields', () => {
  assert.deepEqual(envelope('id', 1, 'actual upstream fixture'), { requestId: 'id', success: true, answer: 'actual upstream fixture', imageCount: 1, errorCode: null, errorMessage: null });
});
test('error contract contains no successful answer', () => { const body = envelope('id', 0, null, new ApiError(504, 'TIMEOUT', 'Timed out')); assert.equal(body.success, false); assert.equal(body.answer, null); assert.equal(body.errorCode, 'TIMEOUT'); });
test('JPEG frame dimensions parsed before decoding', () => { assert.deepEqual(jpegDimensions(structural), { width: 64, height: 48 }); });
test('malformed markers rejected', () => { assert.throws(() => jpegDimensions(Buffer.from([1, 2, 3, 4])), failure('INVALID_IMAGE')); });
test('header truncation rejected', () => { assert.throws(() => jpegDimensions(Buffer.from([0xff, 0xd8, 0xff, 0xc0, 0, 15, 0xff, 0xd9])), failure('INVALID_IMAGE')); });
test('huge pixel dimensions rejected before decoder', () => { const bytes = Buffer.from(structural); bytes.writeUInt16BE(60000, 7); bytes.writeUInt16BE(60000, 9); assert.throws(() => jpegDimensions(bytes), failure('INVALID_IMAGE')); });
test('empty collection rejected', () => { assert.throws(() => validateRequest({ images: [] }, decodeMock), failure('INVALID_COUNT')); });
test('too many photos rejected', () => { assert.throws(() => validateRequest({ images: Array(7).fill(image) }, decodeMock), failure('INVALID_COUNT')); });
test('all images retained in order (mocked decoder)', () => { const body = validateRequest({ images: [image, image, image] }, decodeMock); assert.equal(body.images.length, 3); assert.deepEqual(body.images[0], image); });
test('unsupported MIME rejected', () => { assert.throws(() => validateRequest({ images: [{ ...image, mimeType: 'image/png' }] }, decodeMock), failure('UNSUPPORTED_TYPE')); });
test('noncanonical base64 rejected', () => { assert.throws(() => validateRequest({ images: [{ ...image, data: 'invalid!!' }] }, decodeMock), failure('INVALID_IMAGE')); });
test('image byte limit enforced', () => { assert.throws(() => validateRequest({ images: [{ ...image, data: 'A'.repeat(Math.ceil(MAX_IMAGE_BYTES / 3) * 4 + 4) }] }, decodeMock), failure('INVALID_IMAGE')); });
test('decoder rejection propagates without upstream request (mock)', () => { assert.throws(() => validateRequest({ images: [image] }, () => { throw Error('bad JPEG'); }), failure('INVALID_IMAGE')); });
test('decoder/header disagreement rejected (mock)', () => { assert.throws(() => validateRequest({ images: [image] }, () => ({ width: 1, height: 1 })), failure('INVALID_IMAGE')); });
test('oversized instructions rejected', () => { assert.throws(() => validateRequest({ images: [image], instructions: 'x'.repeat(2001) }, decodeMock), failure('INVALID_REQUEST')); });
test('Responses payload includes every photo and disables storage', () => {
  const payload = responsesPayload(validateRequest({ images: [image, image] }, decodeMock), 'configured-model') as any;
  assert.equal(payload.model, 'configured-model'); assert.equal(payload.store, false); assert.equal(payload.input[0].content.length, 3); assert.match(payload.input[0].content[1].image_url, /^data:image\/jpeg;base64,/);
});
test('returned answer is supplied by mocked upstream, never substituted', async () => { assert.equal(await runAnalysis(request(), 'model', async () => ({ output_text: '  supplied response  ', status: 'completed' })), 'supplied response'); });
test('missing upstream answer rejected', async () => { await assert.rejects(runAnalysis(request(), 'model', async () => ({})), failure('INVALID_RESPONSE')); });
test('incomplete response rejected', async () => { await assert.rejects(runAnalysis(request(), 'model', async () => ({ output_text: 'partial', status: 'incomplete' })), failure('INVALID_RESPONSE')); });
test('rate limits mapped', async () => { await assert.rejects(runAnalysis(request(), 'model', async () => { throw { status: 429 }; }), failure('RATE_LIMITED')); });
test('upstream configuration errors mapped', async () => { await assert.rejects(runAnalysis(request(), 'model', async () => { throw { status: 401 }; }), failure('AI_UNAVAILABLE')); });
test('upstream errors mapped without leaking messages', async () => { await assert.rejects(runAnalysis(request(), 'model', async () => { throw Error('secret'); }), error => error instanceof ApiError && error.code === 'UPSTREAM_ERROR' && !error.message.includes('secret')); });
test('timeout terminates even an uncooperative mocked upstream', async () => { await assert.rejects(runAnalysis(request(), 'model', () => new Promise(() => {}), 10), failure('TIMEOUT')); });
test('external cancellation aborts upstream', async () => { const controller = new AbortController(); const promise = runAnalysis(request(), 'model', () => new Promise(() => {}), 1000, controller.signal); controller.abort(); await assert.rejects(promise, failure('CANCELED')); });
test('pairing returns expiring random tokens', () => { const pair = new Pairing('123456', 60); const result = pair.pair('123456', 'device', 1000); assert.equal(result.token.length, 64); assert.equal(result.expiresAt, 61000); assert.equal(pair.authorized(`Bearer ${result.token}`, 2000), true); assert.equal(pair.authorized(`Bearer ${result.token}`, 62000), false); });
test('wrong code and unpaired token rejected', () => { const pair = new Pairing('123456'); assert.throws(() => pair.pair('000000', 'device'), failure('PAIRING_FAILED')); assert.equal(pair.authorized('Bearer invalid'), false); });
test('pair brute force rate limit enforced', () => { const pair = new Pairing('123456'); for (let i = 0; i < 5; i++) assert.throws(() => pair.pair('000000', 'device')); assert.throws(() => pair.pair('123456', 'device'), failure('RATE_LIMITED')); });
test('pairing code configured explicitly', () => { assert.throws(() => new Pairing('')); });
