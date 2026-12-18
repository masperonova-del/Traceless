import { test } from "node:test";
import assert from "node:assert/strict";
import worker from "./src/index.js";

const env = {
  OPENAI_API_KEY: "test-openai-secret",
  TRACELESS_ACCESS_TOKEN: "test-access-secret",
};
const summary = { good: 3, warning: 1, unavailable: 2, checks: ["local check"] };

async function invoke(providerResponse) {
  const originalFetch = globalThis.fetch;
  const originalError = console.error;
  const logs = [];
  globalThis.fetch = async () => {
    if (providerResponse instanceof Error) throw providerResponse;
    return providerResponse;
  };
  console.error = (...args) => logs.push(args);
  try {
    const request = new Request("https://worker.test/v1/analyze", {
      method: "POST",
      headers: {
        authorization: `Bearer ${env.TRACELESS_ACCESS_TOKEN}`,
        "content-type": "application/json",
      },
      body: JSON.stringify(summary),
    });
    const response = await worker.fetch(request, env);
    return { response, body: await response.json(), logs };
  } finally {
    globalThis.fetch = originalFetch;
    console.error = originalError;
  }
}

for (const [status, code] of [
  [401, "AI_PROVIDER_AUTH_FAILED"],
  [403, "AI_PROVIDER_ACCESS_DENIED"],
  [429, "AI_PROVIDER_RATE_LIMITED"],
  [503, "AI_PROVIDER_UNAVAILABLE"],
]) {
  test(`maps provider HTTP ${status} to a safe diagnostic code`, async () => {
    const result = await invoke(new Response(JSON.stringify({
      error: { code: "sample_provider_error", message: "private upstream detail" },
    }), { status, headers: { "content-type": "application/json" } }));

    assert.equal(result.response.status, 502);
    assert.equal(result.body.code, code);
    assert.equal(result.body.provider_status, status);
    assert.equal(JSON.stringify(result).includes("private upstream detail"), false);
    assert.equal(JSON.stringify(result).includes(env.OPENAI_API_KEY), false);
    assert.equal(JSON.stringify(result).includes(env.TRACELESS_ACCESS_TOKEN), false);
    assert.equal(result.logs.length, 1);
  });
}

test("handles network failures without exposing exception messages", async () => {
  const result = await invoke(new TypeError("secret-bearing transport detail"));
  assert.equal(result.response.status, 502);
  assert.equal(result.body.code, "AI_PROVIDER_NETWORK_ERROR");
  assert.equal(JSON.stringify(result).includes("secret-bearing transport detail"), false);
});

test("keeps successful provider responses working", async () => {
  const result = await invoke(new Response(JSON.stringify({
    output: [{ content: [{ type: "output_text", text: "Analyse de test." }] }],
  }), { status: 200, headers: { "content-type": "application/json" } }));
  assert.equal(result.response.status, 200);
  assert.equal(result.body.analysis, "Analyse de test.");
});
