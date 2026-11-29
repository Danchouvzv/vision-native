import OpenAI from 'openai';

// Read-only credential/model check, not a vision request or evidence of camera-to-AI operation.
const key = process.env.OPENAI_API_KEY;
const model = process.env.OPENAI_MODEL;
if (!key || !model) {
  console.error(JSON.stringify({ success: false, errorCode: 'CONFIGURATION_MISSING' }));
  process.exitCode = 1;
} else {
  try {
    const client = new OpenAI({ apiKey: key, timeout: 15_000, maxRetries: 0 });
    const available = await client.models.retrieve(model);
    console.info(JSON.stringify({ success: true, model: available.id, scope: 'credentials-and-model-only' }));
  } catch (error: unknown) {
    const status = (error as { status?: number })?.status;
    const errorCode = status === 401 ? 'INVALID_API_KEY' : status === 403 ? 'ACCESS_DENIED' : status === 404 ? 'MODEL_UNAVAILABLE' : status === 429 ? 'RATE_LIMIT_OR_QUOTA' : 'UPSTREAM_UNREACHABLE';
    // SDK error messages can contain key fragments; deliberately never print the raw error.
    console.error(JSON.stringify({ success: false, errorCode, httpStatus: status ?? null }));
    process.exitCode = 1;
  }
}
