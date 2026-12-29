// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
// Zero-dependency $0 Cloudflare Workers + D1 backend for iZ-MuZic x SynchroStream
// Server-authoritative rewards, contributions, verified streams, vault, and Gemini AI proxy.

const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const ALLOWED_ORIGINS = new Set([
  "https://2298741867.github.io",
  "https://music.izzianity27.org",
  "http://127.0.0.1:5174",
  "http://localhost:5174",
]);

const CONTRIBUTION_POINTS = Object.freeze({
  KEY_ROTATION_AUDIT: 50,
  CROSS_CLOUD_SYNC: 75,
  PLAYLIST_CURATION: 30,
  STREAM_NODE_VERIFY: 5,
});

const REDEMPTION_CATALOG = Object.freeze({
  SPOTIFY_PREMIUM: Object.freeze({
    title: "Spotify Premium (1-Month Pass)",
    pointsCost: 300,
    prefix: "SPOT",
  }),
  YOUTUBE_PREMIUM: Object.freeze({
    title: "YouTube Premium (1-Month Pass)",
    pointsCost: 350,
    prefix: "YTP",
  }),
  AMAZON_MUSIC_UNLIMITED: Object.freeze({
    title: "Amazon Music Unlimited (1-Month)",
    pointsCost: 300,
    prefix: "AMZN",
  }),
  CLOUD_CREDITS: Object.freeze({
    title: "Cloud Compute Voucher ($10)",
    pointsCost: 200,
    prefix: "CLD",
  }),
  NETFLIX: Object.freeze({
    title: "Netflix Standard (1-Month Pass)",
    pointsCost: 500,
    prefix: "NFLX",
  }),
});

const ALLOWED_PLATFORMS = new Set(["SPOTIFY", "YOUTUBE_MUSIC", "AMAZON_MUSIC"]);
const ALLOWED_PROVIDERS = new Set(["AWS", "GCP", "AZURE", "CLOUDFLARE", "ORACLE", "OTHER"]);
const ALLOWED_KEY_STATUSES = new Set(["ACTIVE", "ROTATED", "EXPIRED", "REVOKED"]);
const KEY_ID_PATTERN = /^[a-zA-Z0-9_-]{1,128}$/;
const VOUCHER_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const STREAM_REWARD_MIN_SECONDS = 15;
const STREAM_REWARD_COOLDOWN_MS = 10_000;
const CONTRIBUTION_COOLDOWN_MS = 3_000;
const DEFAULT_MAX_BODY_BYTES = 16_384;
const AI_MAX_BODY_BYTES = 65_536;
const AI_MAX_MESSAGE_CHARS = 8_000;
const AI_MAX_SYSTEM_PROMPT_CHARS = 4_000;
const AI_MAX_HISTORY_ITEM_CHARS = 4_000;
const AI_MAX_HISTORY_ITEMS = 10;
const AI_RATE_LIMIT_WINDOW_MS = 60_000;
const AI_RATE_LIMIT_MAX_REQUESTS = 20;
const AI_MAX_RATE_BUCKETS = 2_000;
const DEFAULT_AI_MODEL = "gemini-3.5-flash-lite";
const ALLOWED_AI_MODELS = new Set([
  "gemini-3.5-flash-lite",
  "gemini-3.8-flash",
  "gemini-4-argon",
  "gemini-flash-latest",
]);
const aiRateBuckets = new Map();

function checkAiRateLimit(uid, nowMs) {
  let bucket = aiRateBuckets.get(uid);
  if (!bucket || nowMs >= bucket.resetAt) {
    bucket = { count: 0, resetAt: nowMs + AI_RATE_LIMIT_WINDOW_MS };
  }
  bucket.count += 1;
  aiRateBuckets.set(uid, bucket);

  if (aiRateBuckets.size > AI_MAX_RATE_BUCKETS) {
    for (const [k, v] of aiRateBuckets) {
      if (nowMs >= v.resetAt) aiRateBuckets.delete(k);
    }
    if (aiRateBuckets.size > AI_MAX_RATE_BUCKETS) {
      for (const k of aiRateBuckets.keys()) {
        if (aiRateBuckets.size <= AI_MAX_RATE_BUCKETS) break;
        if (k !== uid) aiRateBuckets.delete(k);
      }
    }
  }

  return {
    allowed: bucket.count <= AI_RATE_LIMIT_MAX_REQUESTS,
    remaining: Math.max(0, AI_RATE_LIMIT_MAX_REQUESTS - bucket.count),
    retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - nowMs) / 1000)),
  };
}

export function resetAiRateLimits() {
  aiRateBuckets.clear();
}

const JWKS_MIN_REFRESH_INTERVAL_MS = 60_000;

const jwksCache = {
  keys: null,
  expiresAtMs: 0,
  lastRefreshMs: 0,
};

export function calculateTier(totalEarned) {
  if (totalEarned >= 5000) return "PLATINUM";
  if (totalEarned >= 2000) return "GOLD";
  if (totalEarned >= 750) return "SILVER";
  return "BRONZE";
}

function buildCorsHeaders(request) {
  const origin = request.headers.get("Origin");
  const headers = {
    "Access-Control-Allow-Methods": "GET, POST, PUT, PATCH, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Max-Age": "86400",
    "Vary": "Origin",
  };
  if (origin && ALLOWED_ORIGINS.has(origin)) {
    headers["Access-Control-Allow-Origin"] = origin;
  }
  return headers;
}

function jsonResponse(body, status, request) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      "Cache-Control": "no-store",
      ...buildCorsHeaders(request),
    },
  });
}

function base64UrlToBytes(input) {
  if (typeof input !== "string" || !/^[A-Za-z0-9\-_]+$/.test(input)) {
    throw new Error("Invalid base64url segment");
  }
  const padded = input + "=".repeat((4 - (input.length % 4)) % 4);
  const base64 = padded.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJsonSegment(segment) {
  return JSON.parse(new TextDecoder().decode(base64UrlToBytes(segment)));
}

function parseMaxAgeMs(cacheControl) {
  if (!cacheControl) return 3_600_000;
  const match = /max-age=(\d+)/i.exec(cacheControl);
  if (!match) return 3_600_000;
  const seconds = Number(match[1]);
  return Number.isFinite(seconds) && seconds > 0 ? Math.min(seconds * 1000, 86_400_000) : 3_600_000;
}

async function fetchGoogleJwks(nowMs, jwksFetcher, forceRefresh = false) {
  if (!jwksFetcher && jwksCache.keys) {
    if (!forceRefresh && nowMs < jwksCache.expiresAtMs) {
      return jwksCache.keys;
    }
    if (forceRefresh && nowMs - jwksCache.lastRefreshMs < JWKS_MIN_REFRESH_INTERVAL_MS) {
      return jwksCache.keys;
    }
  }
  const res = await (jwksFetcher || fetch)(GOOGLE_JWKS_URL);
  if (!res.ok) {
    throw new Error(`Failed to load Firebase JWKS (HTTP ${res.status})`);
  }
  const payload = await res.json();
  if (!payload || !Array.isArray(payload.keys)) {
    throw new Error("Malformed Firebase JWKS response");
  }
  if (!jwksFetcher) {
    jwksCache.keys = payload.keys;
    jwksCache.lastRefreshMs = nowMs;
    jwksCache.expiresAtMs = nowMs + parseMaxAgeMs(res.headers.get("Cache-Control"));
  }
  return payload.keys;
}

export async function verifyFirebaseIdToken(token, projectId, options = {}) {
  const nowMs = options.nowMs ?? Date.now();
  const nowSec = Math.floor(nowMs / 1000);
  if (!projectId || typeof projectId !== "string") {
    throw new Error("FIREBASE_PROJECT_ID is not configured");
  }
  if (typeof token !== "string" || !token.trim()) {
    throw new Error("Missing bearer token");
  }
  const parts = token.trim().split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT");
  }

  const header = decodeJsonSegment(parts[0]);
  const payload = decodeJsonSegment(parts[1]);
  if (header?.alg !== "RS256" || typeof header?.kid !== "string" || !header.kid) {
    throw new Error("Unsupported JWT algorithm or missing key ID");
  }

  const allowedProjectIds = projectId
    .split(",")
    .map((id) => id.trim())
    .filter(Boolean);
  if (allowedProjectIds.length === 0) {
    throw new Error("FIREBASE_PROJECT_ID is not configured");
  }
  if (typeof payload?.aud !== "string" || !allowedProjectIds.includes(payload.aud)) {
    throw new Error("Invalid token audience");
  }
  const expectedIssuer = `https://securetoken.google.com/${payload.aud}`;
  if (payload?.iss !== expectedIssuer) {
    throw new Error("Invalid token issuer");
  }
  if (typeof payload?.sub !== "string" || payload.sub.length < 1 || payload.sub.length > 128) {
    throw new Error("Invalid token subject");
  }
  if (!Number.isFinite(payload?.exp) || payload.exp <= nowSec) {
    throw new Error("Token expired");
  }
  if (!Number.isFinite(payload?.iat) || payload.iat > nowSec + 60) {
    throw new Error("Token issued in the future");
  }

  let keys = await fetchGoogleJwks(nowMs, options.jwksFetcher, false);
  let jwk = keys.find((k) => k && k.kid === header.kid && k.kty === "RSA");
  if (!jwk && !options.jwksFetcher) {
    keys = await fetchGoogleJwks(nowMs, options.jwksFetcher, true);
    jwk = keys.find((k) => k && k.kid === header.kid && k.kty === "RSA");
  }
  if (!jwk) {
    throw new Error("Signing key not found in JWKS");
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const signatureBytes = base64UrlToBytes(parts[2]);
  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    signatureBytes,
    signingInput
  );
  if (!valid) {
    throw new Error("Invalid token signature");
  }

  return { uid: payload.sub, email: typeof payload.email === "string" ? payload.email : null };
}

function generateId(prefix) {
  const bytes = crypto.getRandomValues(new Uint8Array(6));
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
  return `${prefix}_${hex}`;
}

function generateVoucherCode(prefix) {
  const bytes = crypto.getRandomValues(new Uint8Array(8));
  let suffix = "";
  for (let i = 0; i < bytes.length; i++) {
    suffix += VOUCHER_ALPHABET[bytes[i] % VOUCHER_ALPHABET.length];
  }
  return `${prefix}-${suffix}`;
}

async function calculateProofHash(data) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(data));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0"))
    .join("")
    .slice(0, 16);
}

async function readJsonBody(request) {
  const raw = await request.text();
  if (new TextEncoder().encode(raw).byteLength > DEFAULT_MAX_BODY_BYTES) {
    throw Object.assign(new Error("Request body too large"), { status: 413 });
  }
  if (!raw.trim()) {
    throw Object.assign(new Error("Request body must be valid JSON"), { status: 400 });
  }
  try {
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      throw new Error("JSON body must be an object");
    }
    return parsed;
  } catch {
    throw Object.assign(new Error("Request body must be valid JSON"), { status: 400 });
  }
}

function mapSummaryRow(userId, row) {
  if (!row) {
    return {
      id: "summary",
      userId,
      pointsBalance: 0,
      tier: "BRONZE",
      totalEarned: 0,
      totalRedeemed: 0,
      createdAtMs: 0,
      updatedAtMs: 0,
    };
  }
  return {
    id: "summary",
    userId: row.user_id,
    pointsBalance: row.points_balance,
    tier: row.tier,
    totalEarned: row.total_earned,
    totalRedeemed: row.total_redeemed,
    createdAtMs: row.created_at_ms,
    updatedAtMs: row.updated_at_ms,
  };
}

function mapContributionRow(row) {
  return {
    id: row.id,
    userId: row.user_id,
    contributionType: row.contribution_type,
    details: row.details,
    proofHash: row.proof_hash,
    pointsAwarded: row.points_awarded,
    createdAtMs: row.created_at_ms,
    updatedAtMs: row.updated_at_ms,
  };
}

function mapRedemptionRow(row) {
  return {
    id: row.id,
    userId: row.user_id,
    subscriptionTitle: row.subscription_title,
    serviceName: row.service_name,
    pointsCost: row.points_cost,
    voucherCode: row.voucher_code,
    status: row.status,
    createdAtMs: row.created_at_ms,
    updatedAtMs: row.updated_at_ms,
  };
}

function mapStreamRow(row) {
  return {
    id: row.id,
    userId: row.user_id,
    platform: row.platform,
    trackTitle: row.track_title,
    artistName: row.artist_name,
    playlistName: row.playlist_name,
    durationSeconds: row.duration_seconds,
    pointsEarned: row.points_earned,
    createdAtMs: row.created_at_ms,
  };
}

function mapApiKeyRow(row) {
  return {
    id: row.id,
    userId: row.user_id,
    keyName: row.key_name,
    cloudProvider: row.cloud_provider,
    maskedKey: row.masked_key,
    encryptedKeyPayload: row.encrypted_key_payload,
    accessPolicy: row.access_policy,
    status: row.status,
    rotationDays: row.rotation_days,
    lastRotatedAtMs: row.last_rotated_at_ms,
    createdAtMs: row.created_at_ms,
    updatedAtMs: row.updated_at_ms,
  };
}

async function handleGetStreams(db, userId, request) {
  const res = await db
    .prepare(
      `SELECT id, user_id, platform, track_title, artist_name, playlist_name, duration_seconds, points_earned, created_at_ms
       FROM stream_events
       WHERE user_id = ?
       ORDER BY created_at_ms DESC
       LIMIT 100`
    )
    .bind(userId)
    .all();
  return jsonResponse({ streams: (res.results || []).map(mapStreamRow) }, 200, request);
}

function validateApiKeyFields(body, { requireAll }) {
  const out = {};

  if (requireAll || "keyName" in body) {
    const keyName = typeof body.keyName === "string" ? body.keyName.trim() : "";
    if (keyName.length < 1 || keyName.length > 100) {
      return { error: "keyName must be between 1 and 100 characters" };
    }
    out.keyName = keyName;
  }

  if (requireAll || "cloudProvider" in body) {
    const cloudProvider =
      typeof body.cloudProvider === "string" ? body.cloudProvider.trim().toUpperCase() : "";
    if (!ALLOWED_PROVIDERS.has(cloudProvider)) {
      return { error: "Invalid cloudProvider" };
    }
    out.cloudProvider = cloudProvider;
  }

  if (requireAll || "maskedKey" in body) {
    const maskedKey = typeof body.maskedKey === "string" ? body.maskedKey.trim() : "";
    if (maskedKey.length < 1 || maskedKey.length > 100) {
      return { error: "maskedKey must be between 1 and 100 characters" };
    }
    out.maskedKey = maskedKey;
  }

  if (requireAll || "encryptedKeyPayload" in body) {
    const encryptedKeyPayload =
      typeof body.encryptedKeyPayload === "string" ? body.encryptedKeyPayload.trim() : "";
    if (encryptedKeyPayload.length < 1 || encryptedKeyPayload.length > 5000) {
      return { error: "encryptedKeyPayload must be a non-empty encrypted string (<= 5000 chars)" };
    }
    out.encryptedKeyPayload = encryptedKeyPayload;
  }

  if (requireAll || "accessPolicy" in body) {
    const accessPolicy =
      typeof body.accessPolicy === "string" ? body.accessPolicy.trim() : requireAll ? "READ_WRITE" : "";
    if (accessPolicy.length < 1 || accessPolicy.length > 1000) {
      return { error: "accessPolicy must be between 1 and 1000 characters" };
    }
    out.accessPolicy = accessPolicy;
  }

  if (requireAll || "status" in body) {
    const status =
      typeof body.status === "string" ? body.status.trim().toUpperCase() : requireAll ? "ACTIVE" : "";
    if (!ALLOWED_KEY_STATUSES.has(status)) {
      return { error: "Invalid status" };
    }
    out.status = status;
  }

  if (requireAll || "rotationDays" in body) {
    const rotationDays = requireAll && body.rotationDays === undefined ? 30 : body.rotationDays;
    if (!Number.isInteger(rotationDays) || rotationDays < 1 || rotationDays > 3650) {
      return { error: "rotationDays must be an integer between 1 and 3650" };
    }
    out.rotationDays = rotationDays;
  }

  if ("lastRotatedAtMs" in body && body.lastRotatedAtMs !== undefined) {
    if (!Number.isInteger(body.lastRotatedAtMs) || body.lastRotatedAtMs < 0) {
      return { error: "lastRotatedAtMs must be a non-negative integer" };
    }
    out.lastRotatedAtMs = body.lastRotatedAtMs;
  } else if (requireAll) {
    out.lastRotatedAtMs = 0;
  }

  return { value: out };
}

async function getApiKey(db, userId, keyId) {
  const row = await db
    .prepare(
      `SELECT id, user_id, key_name, cloud_provider, masked_key, encrypted_key_payload,
              access_policy, status, rotation_days, last_rotated_at_ms, created_at_ms, updated_at_ms
       FROM api_keys
       WHERE user_id = ? AND id = ?`
    )
    .bind(userId, keyId)
    .first();
  return row ? mapApiKeyRow(row) : null;
}

async function handleListApiKeys(db, userId, request) {
  const res = await db
    .prepare(
      `SELECT id, user_id, key_name, cloud_provider, masked_key, encrypted_key_payload,
              access_policy, status, rotation_days, last_rotated_at_ms, created_at_ms, updated_at_ms
       FROM api_keys
       WHERE user_id = ?
       ORDER BY created_at_ms DESC
       LIMIT 200`
    )
    .bind(userId)
    .all();
  return jsonResponse({ keys: (res.results || []).map(mapApiKeyRow) }, 200, request);
}

async function handlePutApiKey(db, userId, keyId, request, nowMs) {
  if (!KEY_ID_PATTERN.test(keyId)) {
    return jsonResponse({ error: "Invalid keyId format" }, 400, request);
  }
  const body = await readJsonBody(request);
  const { value, error } = validateApiKeyFields(body, { requireAll: true });
  if (error) {
    return jsonResponse({ error }, 400, request);
  }

  const existing = await getApiKey(db, userId, keyId);
  if (existing) {
    if (existing.status === "REVOKED") {
      if (value.status === "REVOKED" && value.encryptedKeyPayload === existing.encryptedKeyPayload) {
        return jsonResponse({ id: keyId, key: existing }, 200, request);
      }
      return jsonResponse({ error: "Revoked API keys are terminal and cannot be modified." }, 409, request);
    }

    const lastRotatedAtMs =
      value.lastRotatedAtMs > 0 && value.lastRotatedAtMs <= nowMs
        ? value.lastRotatedAtMs
        : existing.lastRotatedAtMs;
    await db
      .prepare(
        `UPDATE api_keys
         SET key_name = ?,
             cloud_provider = ?,
             masked_key = ?,
             encrypted_key_payload = ?,
             access_policy = ?,
             status = ?,
             rotation_days = ?,
             last_rotated_at_ms = ?,
             updated_at_ms = ?
         WHERE user_id = ? AND id = ? AND status != 'REVOKED'`
      )
      .bind(
        value.keyName,
        value.cloudProvider,
        value.maskedKey,
        value.encryptedKeyPayload,
        value.accessPolicy,
        value.status,
        value.rotationDays,
        lastRotatedAtMs,
        nowMs,
        userId,
        keyId
      )
      .run();

    const updated = await getApiKey(db, userId, keyId);
    return jsonResponse({ id: keyId, key: updated }, 200, request);
  }

  if (value.status !== "ACTIVE" && value.status !== "REVOKED") {
    return jsonResponse({ error: "New API keys must be created with status ACTIVE (or REVOKED when cloning a revoked backup)." }, 400, request);
  }

  const lastRotatedAtMs =
    value.lastRotatedAtMs > 0 && value.lastRotatedAtMs <= nowMs ? value.lastRotatedAtMs : 0;
  await db
    .prepare(
      `INSERT INTO api_keys
        (id, user_id, key_name, cloud_provider, masked_key, encrypted_key_payload,
         access_policy, status, rotation_days, last_rotated_at_ms, created_at_ms, updated_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .bind(
      keyId,
      userId,
      value.keyName,
      value.cloudProvider,
      value.maskedKey,
      value.encryptedKeyPayload,
      value.accessPolicy,
      value.status,
      value.rotationDays,
      lastRotatedAtMs,
      nowMs,
      nowMs
    )
    .run();

  const created = await getApiKey(db, userId, keyId);
  return jsonResponse({ id: keyId, key: created }, 201, request);
}

async function handlePatchApiKey(db, userId, keyId, request, nowMs) {
  if (!KEY_ID_PATTERN.test(keyId)) {
    return jsonResponse({ error: "Invalid keyId format" }, 400, request);
  }
  const existing = await getApiKey(db, userId, keyId);
  if (!existing) {
    return jsonResponse({ error: "API key not found" }, 404, request);
  }
  if (existing.status === "REVOKED") {
    return jsonResponse({ error: "Revoked API keys are terminal and cannot be modified." }, 409, request);
  }

  const body = await readJsonBody(request);
  const { value, error } = validateApiKeyFields(body, { requireAll: false });
  if (error) {
    return jsonResponse({ error }, 400, request);
  }

  const nextKeyName = value.keyName ?? existing.keyName;
  const nextProvider = value.cloudProvider ?? existing.cloudProvider;
  const nextMasked = value.maskedKey ?? existing.maskedKey;
  const nextEncrypted = value.encryptedKeyPayload ?? existing.encryptedKeyPayload;
  const nextPolicy = value.accessPolicy ?? existing.accessPolicy;
  const nextStatus = value.status ?? existing.status;
  const nextRotationDays = value.rotationDays ?? existing.rotationDays;
  const nextLastRotatedAtMs =
    value.lastRotatedAtMs !== undefined && value.lastRotatedAtMs <= nowMs
      ? value.lastRotatedAtMs
      : value.encryptedKeyPayload !== undefined && nextStatus !== "REVOKED"
        ? nowMs
        : existing.lastRotatedAtMs;

  await db
    .prepare(
      `UPDATE api_keys
       SET key_name = ?,
           cloud_provider = ?,
           masked_key = ?,
           encrypted_key_payload = ?,
           access_policy = ?,
           status = ?,
           rotation_days = ?,
           last_rotated_at_ms = ?,
           updated_at_ms = ?
       WHERE user_id = ? AND id = ? AND status != 'REVOKED'`
    )
    .bind(
      nextKeyName,
      nextProvider,
      nextMasked,
      nextEncrypted,
      nextPolicy,
      nextStatus,
      nextRotationDays,
      nextLastRotatedAtMs,
      nowMs,
      userId,
      keyId
    )
    .run();

  const updated = await getApiKey(db, userId, keyId);
  return jsonResponse({ id: keyId, key: updated }, 200, request);
}

async function handleDeleteApiKey(db, userId, keyId, request) {
  if (!KEY_ID_PATTERN.test(keyId)) {
    return jsonResponse({ error: "Invalid keyId format" }, 400, request);
  }
  const result = await db
    .prepare("DELETE FROM api_keys WHERE user_id = ? AND id = ?")
    .bind(userId, keyId)
    .run();
  if ((result.meta?.changes ?? 0) === 0) {
    return jsonResponse({ error: "API key not found" }, 404, request);
  }
  return jsonResponse({ deleted: true, id: keyId }, 200, request);
}

async function getSummary(db, userId) {
  const row = await db
    .prepare(
      "SELECT user_id, points_balance, tier, total_earned, total_redeemed, created_at_ms, updated_at_ms FROM reward_summaries WHERE user_id = ?"
    )
    .bind(userId)
    .first();
  return mapSummaryRow(userId, row);
}

async function creditUserPoints(db, userId, contributionType, details, pointsAwarded, nowMs) {
  const id = generateId("contrib");
  const proofHash = await calculateProofHash(`${userId}|${contributionType}|${id}|${nowMs}`);

  // Atomic batch: insert contribution and upsert reward summary with server-computed tier.
  await db.batch([
    db
      .prepare(
        `INSERT INTO contributions
          (id, user_id, contribution_type, details, proof_hash, points_awarded, created_at_ms, updated_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .bind(id, userId, contributionType, details, proofHash, pointsAwarded, nowMs, nowMs),
    db
      .prepare(
        `INSERT INTO reward_summaries
          (user_id, points_balance, tier, total_earned, total_redeemed, created_at_ms, updated_at_ms)
         VALUES (?, ?, ?, ?, 0, ?, ?)
         ON CONFLICT(user_id) DO UPDATE SET
           points_balance = reward_summaries.points_balance + excluded.points_balance,
           total_earned = reward_summaries.total_earned + excluded.total_earned,
           tier = CASE
             WHEN (reward_summaries.total_earned + excluded.total_earned) >= 5000 THEN 'PLATINUM'
             WHEN (reward_summaries.total_earned + excluded.total_earned) >= 2000 THEN 'GOLD'
             WHEN (reward_summaries.total_earned + excluded.total_earned) >= 750 THEN 'SILVER'
             ELSE 'BRONZE'
           END,
           updated_at_ms = excluded.updated_at_ms`
      )
      .bind(userId, pointsAwarded, calculateTier(pointsAwarded), pointsAwarded, nowMs, nowMs),
  ]);

  const summary = await getSummary(db, userId);
  return {
    contribution: {
      id,
      userId,
      contributionType,
      details,
      proofHash,
      pointsAwarded,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    },
    summary,
  };
}

async function handleGetState(db, userId, request) {
  const [summaryRow, redemptionsRes, contributionsRes] = await Promise.all([
    db
      .prepare(
        "SELECT user_id, points_balance, tier, total_earned, total_redeemed, created_at_ms, updated_at_ms FROM reward_summaries WHERE user_id = ?"
      )
      .bind(userId)
      .first(),
    db
      .prepare(
        "SELECT id, user_id, subscription_title, service_name, points_cost, voucher_code, status, created_at_ms, updated_at_ms FROM redemptions WHERE user_id = ? ORDER BY created_at_ms DESC LIMIT 50"
      )
      .bind(userId)
      .all(),
    db
      .prepare(
        "SELECT id, user_id, contribution_type, details, proof_hash, points_awarded, created_at_ms, updated_at_ms FROM contributions WHERE user_id = ? ORDER BY created_at_ms DESC LIMIT 50"
      )
      .bind(userId)
      .all(),
  ]);

  return jsonResponse(
    {
      summary: mapSummaryRow(userId, summaryRow),
      redemptions: (redemptionsRes.results || []).map(mapRedemptionRow),
      contributions: (contributionsRes.results || []).map(mapContributionRow),
    },
    200,
    request
  );
}

async function handleContribution(db, userId, request, nowMs) {
  const body = await readJsonBody(request);
  const contributionType =
    typeof body.contributionType === "string" ? body.contributionType.trim().toUpperCase() : "";
  const pointsAwarded = CONTRIBUTION_POINTS[contributionType];
  if (!pointsAwarded) {
    return jsonResponse({ error: "Unsupported contributionType" }, 400, request);
  }
  const details = typeof body.details === "string" ? body.details.trim() : "";
  if (details.length < 1 || details.length > 500) {
    return jsonResponse({ error: "details must be between 1 and 500 characters" }, 400, request);
  }

  // Basic per-user cooldown to prevent rapid automated farming on free tier.
  const latest = await db
    .prepare(
      "SELECT created_at_ms FROM contributions WHERE user_id = ? AND contribution_type = ? ORDER BY created_at_ms DESC LIMIT 1"
    )
    .bind(userId, contributionType)
    .first();
  if (latest && nowMs - latest.created_at_ms < CONTRIBUTION_COOLDOWN_MS) {
    return jsonResponse(
      { error: "Please wait a moment before recording another identical contribution." },
      429,
      request
    );
  }

  const result = await creditUserPoints(db, userId, contributionType, details, pointsAwarded, nowMs);
  return jsonResponse(
    {
      id: result.contribution.id,
      contribution: result.contribution,
      summary: result.summary,
    },
    201,
    request
  );
}

async function handleStream(db, userId, request, nowMs) {
  const body = await readJsonBody(request);
  const platform = typeof body.platform === "string" ? body.platform.trim().toUpperCase() : "";
  if (!ALLOWED_PLATFORMS.has(platform)) {
    return jsonResponse({ error: "Invalid platform" }, 400, request);
  }
  const trackTitle = typeof body.trackTitle === "string" ? body.trackTitle.trim() : "";
  const artistName = typeof body.artistName === "string" ? body.artistName.trim() : "";
  const playlistName = typeof body.playlistName === "string" ? body.playlistName.trim() : "";
  const durationSeconds = body.durationSeconds;

  if (trackTitle.length < 1 || trackTitle.length > 200) {
    return jsonResponse({ error: "trackTitle must be 1..200 characters" }, 400, request);
  }
  if (artistName.length < 1 || artistName.length > 200) {
    return jsonResponse({ error: "artistName must be 1..200 characters" }, 400, request);
  }
  if (playlistName.length > 200) {
    return jsonResponse({ error: "playlistName must be <= 200 characters" }, 400, request);
  }
  if (!Number.isInteger(durationSeconds) || durationSeconds < 1 || durationSeconds > 86400) {
    return jsonResponse({ error: "durationSeconds must be an integer between 1 and 86400" }, 400, request);
  }

  let pointsEarned = 0;
  if (durationSeconds >= STREAM_REWARD_MIN_SECONDS) {
    const latest = await db
      .prepare(
        "SELECT created_at_ms FROM stream_events WHERE user_id = ? AND points_earned > 0 ORDER BY created_at_ms DESC LIMIT 1"
      )
      .bind(userId)
      .first();
    if (!latest || nowMs - latest.created_at_ms >= STREAM_REWARD_COOLDOWN_MS) {
      pointsEarned = CONTRIBUTION_POINTS.STREAM_NODE_VERIFY;
    }
  }

  const streamId = generateId("stream");
  const streamInsert = db
    .prepare(
      `INSERT INTO stream_events
        (id, user_id, platform, track_title, artist_name, playlist_name, duration_seconds, points_earned, created_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .bind(
      streamId,
      userId,
      platform,
      trackTitle,
      artistName,
      playlistName,
      durationSeconds,
      pointsEarned,
      nowMs
    );

  if (pointsEarned > 0) {
    const contribId = generateId("contrib");
    const details = `Verified stream proof on ${platform}: ${trackTitle}`.slice(0, 500);
    const proofHash = await calculateProofHash(`${userId}|STREAM_NODE_VERIFY|${contribId}|${nowMs}`);
    await db.batch([
      streamInsert,
      db
        .prepare(
          `INSERT INTO contributions
            (id, user_id, contribution_type, details, proof_hash, points_awarded, created_at_ms, updated_at_ms)
           VALUES (?, ?, 'STREAM_NODE_VERIFY', ?, ?, ?, ?, ?)`
        )
        .bind(contribId, userId, details, proofHash, pointsEarned, nowMs, nowMs),
      db
        .prepare(
          `INSERT INTO reward_summaries
            (user_id, points_balance, tier, total_earned, total_redeemed, created_at_ms, updated_at_ms)
           VALUES (?, ?, ?, ?, 0, ?, ?)
           ON CONFLICT(user_id) DO UPDATE SET
             points_balance = reward_summaries.points_balance + excluded.points_balance,
             total_earned = reward_summaries.total_earned + excluded.total_earned,
             tier = CASE
               WHEN (reward_summaries.total_earned + excluded.total_earned) >= 5000 THEN 'PLATINUM'
               WHEN (reward_summaries.total_earned + excluded.total_earned) >= 2000 THEN 'GOLD'
               WHEN (reward_summaries.total_earned + excluded.total_earned) >= 750 THEN 'SILVER'
               ELSE 'BRONZE'
             END,
             updated_at_ms = excluded.updated_at_ms`
        )
        .bind(userId, pointsEarned, calculateTier(pointsEarned), pointsEarned, nowMs, nowMs),
    ]);
  } else {
    await streamInsert.run();
  }

  const summary = await getSummary(db, userId);
  return jsonResponse({ id: streamId, pointsEarned, summary }, 201, request);
}

async function handleRedemption(db, userId, request, nowMs) {
  const body = await readJsonBody(request);
  const serviceName =
    typeof body.serviceName === "string" ? body.serviceName.trim().toUpperCase() : "";
  const catalogEntry = REDEMPTION_CATALOG[serviceName];
  if (!catalogEntry) {
    return jsonResponse({ error: "Unsupported serviceName" }, 400, request);
  }

  const redemptionId = generateId("red");
  const voucherCode = generateVoucherCode(catalogEntry.prefix);

  // Atomic debit + guarded redemption insert prevents concurrent double-spend.
  const [, insertResult] = await db.batch([
    db
      .prepare(
        `UPDATE reward_summaries
         SET points_balance = points_balance - ?,
             total_redeemed = total_redeemed + ?,
             updated_at_ms = ?
         WHERE user_id = ? AND points_balance >= ?`
      )
      .bind(catalogEntry.pointsCost, catalogEntry.pointsCost, nowMs, userId, catalogEntry.pointsCost),
    db
      .prepare(
        `INSERT INTO redemptions
          (id, user_id, subscription_title, service_name, points_cost, voucher_code, status, created_at_ms, updated_at_ms)
         SELECT ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?
         WHERE changes() = 1`
      )
      .bind(
        redemptionId,
        userId,
        catalogEntry.title,
        serviceName,
        catalogEntry.pointsCost,
        voucherCode,
        nowMs,
        nowMs
      ),
  ]);

  if (!insertResult || (insertResult.meta?.changes ?? 0) !== 1) {
    const summary = await getSummary(db, userId);
    return jsonResponse(
      {
        error: `Insufficient points balance. Needed: ${catalogEntry.pointsCost}, Available: ${summary.pointsBalance}`,
      },
      409,
      request
    );
  }

  const summary = await getSummary(db, userId);
  return jsonResponse(
    {
      id: redemptionId,
      voucherCode,
      redemption: {
        id: redemptionId,
        userId,
        subscriptionTitle: catalogEntry.title,
        serviceName,
        pointsCost: catalogEntry.pointsCost,
        voucherCode,
        status: "ACTIVE",
        createdAtMs: nowMs,
        updatedAtMs: nowMs,
      },
      summary,
    },
    201,
    request
  );
}

async function handleAiChat(env, userId, request, nowMs, aiFetcher = fetch) {
  const apiKey = typeof env?.GEMINI_API_KEY === "string" ? env.GEMINI_API_KEY.trim() : "";
  if (!apiKey) {
    return jsonResponse(
      { error: "GEMINI_API_KEY secret is not configured on the rewards Worker." },
      503,
      request
    );
  }

  const rate = checkAiRateLimit(userId, nowMs);
  if (!rate.allowed) {
    const res = jsonResponse(
      { error: "AI rate limit exceeded. Please wait a moment and try again." },
      429,
      request
    );
    res.headers.set("Retry-After", String(rate.retryAfterSec));
    return res;
  }

  const body = await readJsonBody(request, AI_MAX_BODY_BYTES);
  const message =
    typeof body.message === "string" ? body.message.trim().slice(0, AI_MAX_MESSAGE_CHARS) : "";
  if (!message) {
    return jsonResponse({ error: "message must be a non-empty string" }, 400, request);
  }

  const requestedModel = typeof body.model === "string" ? body.model.trim() : "";
  const model = requestedModel
    ? ALLOWED_AI_MODELS.has(requestedModel)
      ? requestedModel
      : null
    : DEFAULT_AI_MODEL;
  if (!model) {
    return jsonResponse({ error: "Unsupported AI model" }, 400, request);
  }

  const systemPrompt =
    typeof body.systemPrompt === "string"
      ? body.systemPrompt.trim().slice(0, AI_MAX_SYSTEM_PROMPT_CHARS)
      : "";

  const contents = [];
  if (Array.isArray(body.history)) {
    for (const item of body.history.slice(-AI_MAX_HISTORY_ITEMS)) {
      if (
        (item?.role === "user" || item?.role === "model") &&
        typeof item?.text === "string" &&
        item.text.trim()
      ) {
        contents.push({
          role: item.role,
          parts: [{ text: item.text.trim().slice(0, AI_MAX_HISTORY_ITEM_CHARS) }],
        });
      }
    }
  }
  contents.push({ role: "user", parts: [{ text: message }] });

  const upstreamPayload = {
    contents,
    generationConfig: {
      temperature: 0.7,
      maxOutputTokens: 1024,
    },
  };
  if (systemPrompt) {
    upstreamPayload.systemInstruction = { parts: [{ text: systemPrompt }] };
  }

  const geminiUrl = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
  let geminiRes;
  try {
    geminiRes = await aiFetcher(geminiUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify(upstreamPayload),
      signal: AbortSignal.timeout(30_000),
    });
  } catch (err) {
    const isTimeout = err?.name === "TimeoutError" || err?.name === "AbortError";
    return jsonResponse(
      { error: isTimeout ? "AI request timed out." : "Unable to reach Gemini upstream." },
      isTimeout ? 504 : 502,
      request
    );
  }

  if (!geminiRes.ok) {
    return jsonResponse(
      { error: `Gemini upstream error (HTTP ${geminiRes.status})` },
      502,
      request
    );
  }

  const data = await geminiRes.json();
  const reply =
    data?.candidates?.[0]?.content?.parts
      ?.filter((p) => !p?.thought)
      ?.map((p) => p?.text || "")
      .join("")
      .trim() || "";
  if (!reply) {
    return jsonResponse({ error: "Gemini returned an empty response." }, 502, request);
  }

  return jsonResponse({ reply, model, remainingRequests: rate.remaining }, 200, request);
}

export async function handleRequest(request, env, options = {}) {
  const url = new URL(request.url);
  const nowMs = options.nowMs ?? Date.now();

  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: buildCorsHeaders(request) });
  }

  if ((request.method === "GET" || request.method === "HEAD") && url.pathname === "/") {
    return jsonResponse(
      {
        ok: true,
        service: "iz-muzic-rewards",
        tier: "cloudflare-workers-d1-free",
        endpoints: [
          "GET /health",
          "GET /api/rewards/state",
          "POST /api/rewards/contributions",
          "POST /api/rewards/redemptions",
          "GET /api/rewards/streams",
          "POST /api/rewards/streams",
          "GET /api/vault/keys",
          "PUT|PATCH|DELETE /api/vault/keys/:keyId",
          "POST /api/ai/chat",
        ],
        auth: "Authorization: Bearer <Firebase ID token>",
      },
      200,
      request
    );
  }

  if ((request.method === "GET" || request.method === "HEAD") && url.pathname === "/health") {
    return jsonResponse(
      {
        ok: true,
        service: "iz-muzic-rewards",
        tier: "cloudflare-workers-d1-free",
        aiConfigured: Boolean(typeof env?.GEMINI_API_KEY === "string" && env.GEMINI_API_KEY.trim()),
      },
      200,
      request
    );
  }

  const isAiRoute = url.pathname === "/api/ai/chat";
  const isDataRoute = url.pathname.startsWith("/api/rewards/") || url.pathname.startsWith("/api/vault/");
  if (!isAiRoute && !isDataRoute) {
    return jsonResponse({ error: "Not found" }, 404, request);
  }

  if (isDataRoute && !env?.DB) {
    return jsonResponse({ error: "D1 database binding DB is not configured" }, 503, request);
  }

  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ error: "Missing Authorization: Bearer <Firebase ID token>" }, 401, request);
  }

  let user;
  try {
    user = await verifyFirebaseIdToken(
      authHeader.slice("Bearer ".length),
      env.FIREBASE_PROJECT_ID,
      { nowMs, jwksFetcher: options.jwksFetcher }
    );
  } catch (err) {
    return jsonResponse({ error: `Unauthorized: ${err.message}` }, 401, request);
  }

  try {
    if (isAiRoute) {
      if (request.method !== "POST") {
        return jsonResponse({ error: "Use POST for /api/ai/chat" }, 405, request);
      }
      return await handleAiChat(env, user.uid, request, nowMs, options.aiFetcher);
    }
    if (request.method === "GET" && url.pathname === "/api/rewards/state") {
      return await handleGetState(env.DB, user.uid, request);
    }
    if (request.method === "POST" && url.pathname === "/api/rewards/contributions") {
      return await handleContribution(env.DB, user.uid, request, nowMs);
    }
    if (request.method === "POST" && url.pathname === "/api/rewards/redemptions") {
      return await handleRedemption(env.DB, user.uid, request, nowMs);
    }
    if (request.method === "GET" && url.pathname === "/api/rewards/streams") {
      return await handleGetStreams(env.DB, user.uid, request);
    }
    if (request.method === "POST" && url.pathname === "/api/rewards/streams") {
      return await handleStream(env.DB, user.uid, request, nowMs);
    }
    if (request.method === "GET" && url.pathname === "/api/vault/keys") {
      return await handleListApiKeys(env.DB, user.uid, request);
    }
    if (url.pathname.startsWith("/api/vault/keys/")) {
      let keyId;
      try {
        keyId = decodeURIComponent(url.pathname.slice("/api/vault/keys/".length));
      } catch {
        return jsonResponse({ error: "Invalid key ID encoding" }, 400, request);
      }
      if (request.method === "PUT") {
        return await handlePutApiKey(env.DB, user.uid, keyId, request, nowMs);
      }
      if (request.method === "PATCH") {
        return await handlePatchApiKey(env.DB, user.uid, keyId, request, nowMs);
      }
      if (request.method === "DELETE") {
        return await handleDeleteApiKey(env.DB, user.uid, keyId, request);
      }
    }
    return jsonResponse({ error: "Method or route not found" }, 404, request);
  } catch (err) {
    const status = err && Number.isInteger(err.status) ? err.status : 500;
    const message = status >= 500 ? "Internal server error" : err.message;
    return jsonResponse({ error: message }, status, request);
  }
}

export default {
  fetch(request, env) {
    return handleRequest(request, env);
  },
};
