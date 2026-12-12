import test, { afterEach } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const originalFetch = globalThis.fetch;
const env = {
  OPENAI_API_KEY: "test-openai-key",
  TRACELESS_ACCESS_TOKEN: "test-access-token",
};
const validSummary = {
  good: 3,
  warning: 1,
  unavailable: 2,
  checks: ["Vérification locale terminée"],
};

afterEach(() => {
  globalThis.fetch = originalFetch;
});

function request(path, { method = "GET", body, token, headers = {} } = {}) {
  const requestHeaders = new Headers(headers);
  if (token) requestHeaders.set("authorization", `Bearer ${token}`);
  return new Request(`https://traceless.test${path}`, {
    method,
    headers: requestHeaders,
    body: body === undefined ? undefined : body,
  });
}

test("health route returns a minimal status", async () => {
  const response = await worker.fetch(request("/health"), {});
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { status: "ok", service: "traceless-worker" });
});

test("unknown routes return 404", async () => {
  const response = await worker.fetch(request("/unknown"), {});
  assert.equal(response.status, 404);
});

test("analysis refuses missing server configuration", async () => {
  const response = await worker.fetch(
    request("/v1/analyze", { method: "POST", body: JSON.stringify(validSummary) }),
    {},
  );
  assert.equal(response.status, 503);
});

test("analysis requires the bearer token", async () => {
  const response = await worker.fetch(
    request("/v1/analyze", { method: "POST", body: JSON.stringify(validSummary) }),
    env,
  );
  assert.equal(response.status, 401);
});

test("analysis rejects oversized streamed bodies without Content-Length", async () => {
  const oversized = JSON.stringify({ ...validSummary, checks: ["x".repeat(9000)] });
  const response = await worker.fetch(
    request("/v1/analyze", { method: "POST", body: oversized, token: env.TRACELESS_ACCESS_TOKEN }),
    env,
  );
  assert.equal(response.status, 413);
});

test("analysis rejects malformed JSON and invalid summaries", async () => {
  const malformed = await worker.fetch(
    request("/v1/analyze", { method: "POST", body: "{", token: env.TRACELESS_ACCESS_TOKEN }),
    env,
  );
  assert.equal(malformed.status, 400);

  const invalid = await worker.fetch(
    request("/v1/analyze", {
      method: "POST",
      body: JSON.stringify({ ...validSummary, good: 101 }),
      token: env.TRACELESS_ACCESS_TOKEN,
    }),
    env,
  );
  assert.equal(invalid.status, 400);
});

test("analysis forwards only the validated summary and returns provider text", async () => {
  let captured;
  globalThis.fetch = async (url, options) => {
    captured = { url, options };
    return new Response(JSON.stringify({
      output: [{ content: [{ type: "output_text", text: "Analyse de test." }] }],
    }), { status: 200 });
  };

  const response = await worker.fetch(
    request("/v1/analyze", {
      method: "POST",
      body: JSON.stringify(validSummary),
      token: env.TRACELESS_ACCESS_TOKEN,
    }),
    env,
  );

  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { analysis: "Analyse de test." });
  assert.equal(captured.url, "https://api.openai.com/v1/responses");
  assert.equal(captured.options.headers.authorization, `Bearer ${env.OPENAI_API_KEY}`);
  const upstreamBody = JSON.parse(captured.options.body);
  assert.equal(upstreamBody.store, false);
  assert.equal(upstreamBody.model, "gpt-4.1-mini");
  assert.equal(upstreamBody.input.includes(JSON.stringify(validSummary)), true);
});

test("provider failures are returned as 502", async () => {
  globalThis.fetch = async () => new Response("unavailable", { status: 503 });
  const response = await worker.fetch(
    request("/v1/analyze", {
      method: "POST",
      body: JSON.stringify(validSummary),
      token: env.TRACELESS_ACCESS_TOKEN,
    }),
    env,
  );
  assert.equal(response.status, 502);
});
