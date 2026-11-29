import { createServer } from 'node:http';
import type { IncomingMessage, ServerResponse } from 'node:http';
import { pathToFileURL } from 'node:url';
import { ApiError, Pairing, MAX_BODY_BYTES, envelope, newRequestId, validateRequest, runAnalysis } from './core.ts';
import type { Decoder, Upstream } from './core.ts';

type Dependencies = { ready: boolean; pairing?: Pairing; decode: Decoder; upstream: Upstream; model: string };
export function createHandler(deps: Dependencies) {
  let inFlight = false;
  let lastAnalysis = 0;
  return async (req: IncomingMessage, res: ServerResponse) => {
    const requestId = newRequestId(), started = Date.now();
    let imageCount = 0, ownsSlot = false;
    const controller = new AbortController();
    req.on('aborted', () => controller.abort());
    res.on('close', () => { if (!res.writableEnded) controller.abort(); });
    const send = (status: number, data: object) => {
      if (res.destroyed) return;
      res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
      res.end(JSON.stringify(data));
    };
    try {
      if (req.url === '/health' && req.method === 'GET') { send(deps.ready ? 200 : 503, { status: deps.ready ? 'ok' : 'unconfigured', ready: deps.ready }); return; }
      if (req.method !== 'POST' || !['/api/pair', '/api/analyze'].includes(req.url ?? '')) throw new ApiError(404, 'NOT_FOUND', 'Endpoint not found');
      if (!deps.ready || !deps.pairing) throw new ApiError(503, 'AI_UNAVAILABLE', 'AI service unavailable');
      if (req.url === '/api/analyze') {
        if (!deps.pairing.authorized(req.headers.authorization)) throw new ApiError(401, 'AUTH_REQUIRED', 'Pair device again');
        if (inFlight || Date.now() - lastAnalysis < 1000) throw new ApiError(429, 'RATE_LIMITED', 'Analysis already active or requested too quickly');
        inFlight = true; ownsSlot = true;
      }
      if (!/^application\/json(?:;|$)/i.test(req.headers['content-type'] ?? '')) throw new ApiError(415, 'UNSUPPORTED_TYPE', 'Use application/json');
      const max = req.url === '/api/pair' ? 1024 : MAX_BODY_BYTES;
      if (Number(req.headers['content-length'] ?? 0) > max) throw new ApiError(413, 'BODY_TOO_LARGE', 'Request too large');
      const chunks: Buffer[] = []; let size = 0;
      for await (const chunk of req) { const buffer = Buffer.from(chunk); size += buffer.length; if (size > max) throw new ApiError(413, 'BODY_TOO_LARGE', 'Request too large'); chunks.push(buffer); }
      let body: unknown;
      try { body = JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { throw new ApiError(400, 'INVALID_REQUEST', 'Invalid JSON'); }
      if (req.url === '/api/pair') {
        const code = body && typeof body === 'object' ? (body as Record<string, unknown>).code : undefined;
        // Trust socket identity only. Configure reverse proxy rate limiting too; X-Forwarded-For is not trusted.
        send(200, deps.pairing.pair(code, req.socket.remoteAddress ?? 'local')); return;
      }
      const validated = validateRequest(body, deps.decode); imageCount = validated.images.length;
      const answer = await runAnalysis(validated, deps.model, deps.upstream, 55_000, controller.signal);
      send(200, envelope(requestId, imageCount, answer));
    } catch (error: unknown) {
      const failure = error instanceof ApiError ? error : new ApiError(500, 'INTERNAL_ERROR', 'Request processing failed');
      send(failure.status, envelope(requestId, imageCount, null, failure));
    } finally {
      if (ownsSlot) { inFlight = false; lastAnalysis = Date.now(); }
      console.info(JSON.stringify({ requestId, method: req.method, route: ['/health', '/api/pair', '/api/analyze'].includes(req.url ?? '') ? req.url : 'other', status: res.statusCode, imageCount, durationMs: Date.now() - started }));
    }
  };
}

export async function start() {
  const model = process.env.OPENAI_MODEL?.trim() ?? '';
  const code = process.env.PAIRING_CODE ?? '';
  const configured = !!process.env.OPENAI_API_KEY && !!model && /^\d{6}$/.test(code);
  let decode: Decoder = () => { throw Error('Not configured'); };
  let upstream: Upstream = async () => { throw Error('Not configured'); };
  if (configured) {
    const [{ default: OpenAI }, { default: jpeg }] = await Promise.all([import('openai'), import('jpeg-js')]);
    const openai = new OpenAI({ apiKey: process.env.OPENAI_API_KEY, timeout: 50_000, maxRetries: 0 });
    decode = bytes => jpeg.decode(bytes, { useTArray: true, formatAsRGBA: false, tolerantDecoding: false, maxResolutionInMP: 8, maxMemoryUsageInMB: 64 });
    upstream = (payload, signal) => openai.responses.create(payload as Parameters<typeof openai.responses.create>[0], { signal }) as ReturnType<Upstream>;
  }
  const ttl = Number(process.env.TOKEN_TTL_SECONDS ?? 28800);
  if (!Number.isFinite(ttl)) throw Error('Invalid TOKEN_TTL_SECONDS');
  const server = createServer(createHandler({ ready: configured, model, decode, upstream, pairing: configured ? new Pairing(code, ttl) : undefined }));
  server.requestTimeout = 20_000; server.headersTimeout = 10_000; server.timeout = 75_000; server.maxHeadersCount = 30;
  server.listen(Number(process.env.PORT ?? 8787), process.env.HOST ?? '127.0.0.1', () => console.info(JSON.stringify({ event: 'LISTENING', ready: configured })));
  const shutdown = () => { server.close(); setTimeout(() => process.exit(0), 5000).unref(); };
  process.once('SIGTERM', shutdown); process.once('SIGINT', shutdown);
  return server;
}
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) await start();
