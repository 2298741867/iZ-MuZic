// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
// Zero-dependency unit tests for iz-muzic-rewards Worker using Node 24's built-in node:sqlite and Web Crypto RS256.

import { test, before } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { DatabaseSync } from "node:sqlite";
import { handleRequest, resetAiRateLimits } from "../src/index.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SCHEMA_SQL = fs.readFileSync(path.join(__dirname, "../schema.sql"), "utf8");
const PROJECT_ID = "gen-lang-client-0106820800";
const KEY_ID = "test-kid-1";

function toBase64Url(input) {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : new Uint8Array(input);
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function createMockD1() {
  const sqlite = new DatabaseSync(":memory:");
  sqlite.exec(SCHEMA_SQL);

  function wrapStatement(sql, bound = []) {
    return {
      bind(...args) {
        return wrapStatement(sql, args);
      },
      async first() {
        return sqlite.prepare(sql).get(...bound) ?? null;
      },
      async all() {
        const results = sqlite.prepare(sql).all(...bound);
        return { results, meta: { changes: 0 } };
      },
      async run() {
        const info = sqlite.prepare(sql).run(...bound);
        return { success: true, meta: { changes: Number(info.changes) } };
      },
      _execSync() {
        const info = sqlite.prepare(sql).run(...bound);
        return { success: true, meta: { changes: Number(info.changes) } };
      },
    };
  }

  return {
    prepare(sql) {
      return wrapStatement(sql);
    },
    async batch(statements) {
      sqlite.exec("BEGIN IMMEDIATE");
      try {
        const results = statements.map((stmt) => stmt._execSync());
        sqlite.exec("COMMIT");
        return results;
      } catch (err) {
        sqlite.exec("ROLLBACK");
        throw err;
      }
    },
  };
}

let privateKey;
let publicJwk;
let jwksFetcher;

before(async () => {
  const keyPair = await crypto.subtle.generateKey(
    {
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-256",
    },
    true,
    ["sign", "verify"]
  );
  privateKey = keyPair.privateKey;
  publicJwk = { ...(await crypto.subtle.exportKey("jwk", keyPair.publicKey)), kid: KEY_ID };
  jwksFetcher = async () =>
    new Response(JSON.stringify({ keys: [publicJwk] }), {
      status: 200,
      headers: { "Content-Type": "application/json", "Cache-Control": "max-age=3600" },
    });
});

async function signJwt(overrides = {}, kid = KEY_ID) {
  const nowSec = Math.floor(Date.now() / 1000);
  const header = toBase64Url(JSON.stringify({ alg: "RS256", typ: "JWT", kid }));
  const payload = toBase64Url(
    JSON.stringify({
      iss: `https://securetoken.google.com/${PROJECT_ID}`,
      aud: PROJECT_ID,
      sub: "alice_uid_123",
      email: "alice@example.com",
      iat: nowSec - 10,
      exp: nowSec + 3600,
      ...overrides,
    })
  );
  const data = new TextEncoder().encode(`${header}.${payload}`);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", privateKey, data);
  return `${header}.${payload}.${toBase64Url(sig)}`;
}

test("GET /health returns 200 without auth", async () => {
  const rootRes = await handleRequest(new Request("https://rewards.example/"), {});
  assert.equal(rootRes.status, 200);
  const rootBody = await rootRes.json();
  assert.equal(rootBody.ok, true);
  assert.ok(Array.isArray(rootBody.endpoints));

  const res = await handleRequest(new Request("https://rewards.example/health"), {});
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.equal(body.tier, "cloudflare-workers-d1-free");
});

test("rejects missing, expired, wrong-audience, and tampered tokens", async () => {
  const env = { DB: createMockD1(), FIREBASE_PROJECT_ID: PROJECT_ID };

  const missing = await handleRequest(new Request("https://rewards.example/api/rewards/state"), env, { jwksFetcher });
  assert.equal(missing.status, 401);

  const expiredToken = await signJwt({ exp: Math.floor(Date.now() / 1000) - 5 });
  const expired = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${expiredToken}` },
    }),
    env,
    { jwksFetcher }
  );
  assert.equal(expired.status, 401);

  const wrongAudToken = await signJwt({ aud: "other-project", iss: "https://securetoken.google.com/other-project" });
  const wrongAud = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${wrongAudToken}` },
    }),
    env,
    { jwksFetcher }
  );
  assert.equal(wrongAud.status, 401);

  // Comma-separated FIREBASE_PROJECT_ID allowlist accepts configured projects only
  const multiEnv = { DB: createMockD1(), FIREBASE_PROJECT_ID: `tryagain-5d7c2,${PROJECT_ID}` };
  const tryagainToken = await signJwt({
    aud: "tryagain-5d7c2",
    iss: "https://securetoken.google.com/tryagain-5d7c2",
  });
  const okMulti = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${tryagainToken}` },
    }),
    multiEnv,
    { jwksFetcher }
  );
  assert.equal(okMulti.status, 200);

  const mismatchedIssToken = await signJwt({
    aud: "tryagain-5d7c2",
    iss: `https://securetoken.google.com/${PROJECT_ID}`,
  });
  const badMultiIss = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${mismatchedIssToken}` },
    }),
    multiEnv,
    { jwksFetcher }
  );
  assert.equal(badMultiIss.status, 401);

  const goodToken = await signJwt();
  const tamperedToken = `${goodToken.slice(0, -4)}AAAA`;
  const tampered = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${tamperedToken}` },
    }),
    env,
    { jwksFetcher }
  );
  assert.equal(tampered.status, 401);
});

test("contributions ignore client-supplied pointsAwarded and userId, update balance and tier atomically", async () => {
  const env = { DB: createMockD1(), FIREBASE_PROJECT_ID: PROJECT_ID };
  const token = await signJwt({ sub: "alice_uid_123" });
  const baseMs = Date.now();

  const res = await handleRequest(
    new Request("https://rewards.example/api/rewards/contributions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        userId: "victim_bob",
        contributionType: "KEY_ROTATION_AUDIT",
        details: "Verified key rotation",
        pointsAwarded: 999999,
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(res.status, 201);
  const body = await res.json();
  assert.equal(body.contribution.userId, "alice_uid_123");
  assert.equal(body.contribution.pointsAwarded, 50);
  assert.equal(body.summary.pointsBalance, 50);
  assert.equal(body.summary.tier, "BRONZE");

  // Cooldown rejects immediate duplicate farming
  const spam = await handleRequest(
    new Request("https://rewards.example/api/rewards/contributions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        contributionType: "KEY_ROTATION_AUDIT",
        details: "Spam retry",
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 500 }
  );
  assert.equal(spam.status, 429);
});

test("redemptions enforce server catalog cost and prevent overdraft/double-spend", async () => {
  const env = { DB: createMockD1(), FIREBASE_PROJECT_ID: PROJECT_ID };
  const token = await signJwt({ sub: "alice_uid_123" });
  const baseMs = Date.now();

  // Fail redemption at 0 balance (even if client sends pointsCost: 0)
  const failRes = await handleRequest(
    new Request("https://rewards.example/api/rewards/redemptions", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ serviceName: "CLOUD_CREDITS", pointsCost: 0, voucherCode: "FAKE-0000" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(failRes.status, 409);

  // Earn 225 points (3 x 75 CROSS_CLOUD_SYNC)
  for (let i = 0; i < 3; i++) {
    const r = await handleRequest(
      new Request("https://rewards.example/api/rewards/contributions", {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ contributionType: "CROSS_CLOUD_SYNC", details: `Node sync #${i}` }),
      }),
      env,
      { jwksFetcher, nowMs: baseMs + (i + 1) * 10_000 }
    );
    assert.equal(r.status, 201);
  }

  // Redeem CLOUD_CREDITS (200 pts server cost) -> leaves 25 pts
  const okRes = await handleRequest(
    new Request("https://rewards.example/api/rewards/redemptions", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ serviceName: "CLOUD_CREDITS", pointsCost: 1 }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 40_000 }
  );
  assert.equal(okRes.status, 201);
  const okBody = await okRes.json();
  assert.match(okBody.voucherCode, /^CLD-[2-9A-HJ-NP-Z]{8}$/);
  assert.equal(okBody.redemption.pointsCost, 200);
  assert.equal(okBody.summary.pointsBalance, 25);
  assert.equal(okBody.summary.totalRedeemed, 200);

  // Second redemption fails with 409 Conflict (balance only 25)
  const secondRes = await handleRequest(
    new Request("https://rewards.example/api/rewards/redemptions", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ serviceName: "CLOUD_CREDITS" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 41_000 }
  );
  assert.equal(secondRes.status, 409);

  // Cross-user isolation: Bob sees 0 points and no redemptions
  const bobToken = await signJwt({ sub: "bob_uid_456" });
  const bobState = await handleRequest(
    new Request("https://rewards.example/api/rewards/state", {
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 42_000 }
  );
  assert.equal(bobState.status, 200);
  const bobBody = await bobState.json();
  assert.equal(bobBody.summary.pointsBalance, 0);
  assert.equal(bobBody.redemptions.length, 0);
  assert.equal(bobBody.contributions.length, 0);
});

test("streams compute points server-side and enforce CORS allowlist", async () => {
  const env = { DB: createMockD1(), FIREBASE_PROJECT_ID: PROJECT_ID };
  const token = await signJwt({ sub: "alice_uid_123" });
  const baseMs = Date.now();

  const preflight = await handleRequest(
    new Request("https://rewards.example/api/rewards/streams", {
      method: "OPTIONS",
      headers: { Origin: "https://music.izzianity27.org" },
    }),
    env,
    { jwksFetcher }
  );
  assert.equal(preflight.status, 204);
  assert.equal(preflight.headers.get("Access-Control-Allow-Origin"), "https://music.izzianity27.org");

  const deniedOrigin = await handleRequest(
    new Request("https://rewards.example/health", {
      headers: { Origin: "https://evil.example" },
    }),
    env
  );
  assert.equal(deniedOrigin.headers.get("Access-Control-Allow-Origin"), null);

  const res = await handleRequest(
    new Request("https://rewards.example/api/rewards/streams", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        platform: "SPOTIFY",
        trackTitle: "Midnight Grid Resonance",
        artistName: "Neural Pulse",
        playlistName: "Cyber Sonic Waves",
        durationSeconds: 15,
        pointsEarned: 99999,
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(res.status, 201);
  const body = await res.json();
  assert.equal(body.pointsEarned, 5);
  assert.equal(body.summary.pointsBalance, 5);

  // Cooldown prevents instant repeat reward on stream spam
  const spam = await handleRequest(
    new Request("https://rewards.example/api/rewards/streams", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        platform: "SPOTIFY",
        trackTitle: "Midnight Grid Resonance",
        artistName: "Neural Pulse",
        durationSeconds: 15,
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 1_000 }
  );
  assert.equal(spam.status, 201);
  const spamBody = await spam.json();
  assert.equal(spamBody.pointsEarned, 0);
  assert.equal(spamBody.summary.pointsBalance, 5);

  const listStreams = await handleRequest(
    new Request("https://rewards.example/api/rewards/streams", {
      headers: { Authorization: `Bearer ${token}` },
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 2_000 }
  );
  assert.equal(listStreams.status, 200);
  const streamsBody = await listStreams.json();
  assert.equal(streamsBody.streams.length, 2);
});

test("vault API clones encrypted keys, enforces terminal REVOKED, and isolates users", async () => {
  const env = { DB: createMockD1(), FIREBASE_PROJECT_ID: PROJECT_ID };
  const aliceToken = await signJwt({ sub: "alice_uid_123" });
  const bobToken = await signJwt({ sub: "bob_uid_456" });
  const baseMs = Date.now();

  // Rejects unencrypted / empty payload
  const badRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_bad", {
      method: "PUT",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        keyName: "Empty Payload Key",
        cloudProvider: "AWS",
        maskedKey: "AKIA...1234",
        encryptedKeyPayload: "",
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(badRes.status, 400);

  // Clone encrypted key into D1
  const putRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "PUT",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        keyName: "AWS S3 Sync Vault",
        cloudProvider: "AWS",
        maskedKey: "AKIA••••••••ABCD",
        encryptedKeyPayload: "AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA=",
        accessPolicy: "READ_WRITE_STORAGE",
        status: "ACTIVE",
        rotationDays: 30,
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(putRes.status, 201);

  // Cross-user isolation: Bob cannot read or delete Alice's key
  const bobList = await handleRequest(
    new Request("https://rewards.example/api/vault/keys", {
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 1_000 }
  );
  assert.equal((await bobList.json()).keys.length, 0);

  const bobDel = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "DELETE",
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 1_000 }
  );
  assert.equal(bobDel.status, 404);

  // Rotate updates payload and sets lastRotatedAtMs
  const rotRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "PATCH",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        maskedKey: "AKIA••••••••WXYZ",
        encryptedKeyPayload: "ISIjJCUmJygpKissLS4vMDEyMzQ1Njc4OTo7PD0+P0A=",
        status: "ACTIVE",
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 5_000 }
  );
  assert.equal(rotRes.status, 200);
  const rotKey = (await rotRes.json()).key;
  assert.equal(rotKey.maskedKey, "AKIA••••••••WXYZ");
  assert.equal(rotKey.lastRotatedAtMs, baseMs + 5_000);

  // Revoke is terminal
  const revRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "PATCH",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ status: "REVOKED" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 6_000 }
  );
  assert.equal(revRes.status, 200);

  const reactivateRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "PATCH",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ status: "ACTIVE" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 7_000 }
  );
  assert.equal(reactivateRes.status, 409);

  // Delete cleans up owned key
  const delRes = await handleRequest(
    new Request("https://rewards.example/api/vault/keys/key_aws_1", {
      method: "DELETE",
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 8_000 }
  );
  assert.equal(delRes.status, 200);
});

test("POST /api/ai/chat verifies auth, validates inputs, enforces rate limit, and proxies Gemini", async () => {
  resetAiRateLimits();
  const baseMs = Date.now();
  const env = { FIREBASE_PROJECT_ID: `tryagain-5d7c2,${PROJECT_ID}`, GEMINI_API_KEY: "test-gemini-key" };
  const token = await signJwt({
    sub: "ai_user_1",
    aud: "tryagain-5d7c2",
    iss: "https://securetoken.google.com/tryagain-5d7c2",
  });

  // Missing auth rejected
  const unauth = await handleRequest(
    new Request("https://rewards.example/api/ai/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ message: "Hi" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(unauth.status, 401);

  // Missing GEMINI_API_KEY returns 503
  const noKey = await handleRequest(
    new Request("https://rewards.example/api/ai/chat", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: "Hi" }),
    }),
    { FIREBASE_PROJECT_ID: env.FIREBASE_PROJECT_ID },
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(noKey.status, 503);

  // Unsupported model rejected
  const badModel = await handleRequest(
    new Request("https://rewards.example/api/ai/chat", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: "Hi", model: "evil-model-99" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs }
  );
  assert.equal(badModel.status, 400);

  // Valid request forwards history + systemInstruction + x-goog-api-key and strips thought parts
  let capturedUrl = "";
  let capturedHeaders = null;
  let capturedBody = null;
  const mockAiFetcher = async (url, init) => {
    capturedUrl = String(url);
    capturedHeaders = init.headers;
    capturedBody = JSON.parse(init.body);
    return new Response(
      JSON.stringify({
        candidates: [
          {
            content: {
              parts: [
                { thought: true, text: "internal reasoning" },
                { text: "Hello from Cloudflare Gemini proxy!" },
              ],
            },
          },
        ],
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  };

  const okRes = await handleRequest(
    new Request("https://rewards.example/api/ai/chat", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: "Explain key rotation",
        model: "gemini-3.5-flash-lite",
        systemPrompt: "Be concise.",
        history: [
          { role: "user", text: "Hello" },
          { role: "model", text: "Hi!" },
          { role: "system", text: "should be ignored" },
        ],
      }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs, aiFetcher: mockAiFetcher }
  );
  assert.equal(okRes.status, 200);
  const okBody = await okRes.json();
  assert.equal(okBody.reply, "Hello from Cloudflare Gemini proxy!");
  assert.equal(okBody.model, "gemini-3.5-flash-lite");
  assert.ok(capturedUrl.includes("gemini-3.5-flash-lite:generateContent"));
  assert.equal(capturedHeaders["x-goog-api-key"], "test-gemini-key");
  assert.equal(capturedBody.systemInstruction.parts[0].text, "Be concise.");
  assert.equal(capturedBody.contents.length, 3);

  // Per-user rate limit returns 429 on request #21 within 60s window
  for (let i = 0; i < 18; i++) {
    const r = await handleRequest(
      new Request("https://rewards.example/api/ai/chat", {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ message: `Ping ${i}` }),
      }),
      env,
      { jwksFetcher, nowMs: baseMs + 1000, aiFetcher: mockAiFetcher }
    );
    assert.equal(r.status, 200);
  }
  const limited = await handleRequest(
    new Request("https://rewards.example/api/ai/chat", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: "One too many" }),
    }),
    env,
    { jwksFetcher, nowMs: baseMs + 2000, aiFetcher: mockAiFetcher }
  );
  assert.equal(limited.status, 429);
  assert.ok(limited.headers.get("Retry-After"));
});
