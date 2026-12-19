# iZ-MuZic Rewards & Encrypted Vault Worker ($0 Cloudflare Free Tier)

Server-authoritative backend for `rewards`, `contributions`, `redemptions`, verified listening `streams`, and cloned AES-256-GCM encrypted `api_keys` (Firestore remains a backup mirror) using **Cloudflare Workers + D1 (SQLite)** — **$0/month free tier**, no Firebase Blaze billing or Cloud Functions required.

## Endpoints

All `/api/rewards/*` and `/api/vault/*` routes require `Authorization: Bearer <Firebase ID token>` (RS256 verified via Web Crypto against Google's public JWKS).

- `GET /health` — liveness check (no auth)
- `GET /api/rewards/state` — returns `{ summary, redemptions, contributions }` for the verified UID
- `POST /api/rewards/contributions` — `{ contributionType, details }` (server assigns points & tier atomically)
- `POST /api/rewards/redemptions` — `{ serviceName }` (server checks catalog cost, generates CSPRNG voucher, and atomically debits balance)
- `GET /api/rewards/streams` — lists recent verified stream events for the verified UID
- `POST /api/rewards/streams` — `{ platform, trackTitle, artistName, playlistName?, durationSeconds }` (server computes `pointsEarned`)
- `GET /api/vault/keys` — lists cloned encrypted API key entries for the verified UID
- `PUT /api/vault/keys/:keyId` — creates or idempotently clones/updates an encrypted API key (`REVOKED` is terminal)
- `PATCH /api/vault/keys/:keyId` — rotates or revokes an owned key (`REVOKED` is terminal)
- `DELETE /api/vault/keys/:keyId` — deletes an owned key

Raw API keys never leave the device: only the AES-256-GCM ciphertext (`encryptedKeyPayload`) and masked display value (`maskedKey`) are stored.

## Local Tests (Zero Dependencies)

```bash
node --test workers/rewards/test/rewards-worker.test.mjs
```

## Deploy ($0 Cloudflare Free Tier)

```bash
cd workers/rewards
npx wrangler d1 create iz-muzic-rewards-db
# Put the returned database_id into wrangler.jsonc
npx wrangler d1 execute iz-muzic-rewards-db --remote --file=./schema.sql
npx wrangler deploy
```

Then set the deployed HTTPS URL in `android/.env`:

```env
REWARDS_BACKEND_URL=https://iz-muzic-rewards.<your-subdomain>.workers.dev
```
