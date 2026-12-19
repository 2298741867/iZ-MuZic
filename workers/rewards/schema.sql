-- SPDX-License-Identifier: Apache-2.0
-- Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
-- Cloudflare D1 (SQLite) schema for iZ-MuZic x SynchroStream server-authoritative rewards ($0 free tier)

CREATE TABLE IF NOT EXISTS reward_summaries (
  user_id TEXT PRIMARY KEY,
  points_balance INTEGER NOT NULL DEFAULT 0 CHECK (points_balance >= 0),
  tier TEXT NOT NULL DEFAULT 'BRONZE' CHECK (tier IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM')),
  total_earned INTEGER NOT NULL DEFAULT 0 CHECK (total_earned >= 0),
  total_redeemed INTEGER NOT NULL DEFAULT 0 CHECK (total_redeemed >= 0),
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS contributions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  contribution_type TEXT NOT NULL CHECK (
    contribution_type IN (
      'KEY_ROTATION_AUDIT',
      'CROSS_CLOUD_SYNC',
      'PLAYLIST_CURATION',
      'STREAM_NODE_VERIFY'
    )
  ),
  details TEXT NOT NULL,
  proof_hash TEXT NOT NULL,
  points_awarded INTEGER NOT NULL CHECK (points_awarded > 0),
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_contributions_user_created
  ON contributions (user_id, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS redemptions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  subscription_title TEXT NOT NULL,
  service_name TEXT NOT NULL,
  points_cost INTEGER NOT NULL CHECK (points_cost > 0),
  voucher_code TEXT NOT NULL UNIQUE,
  status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REDEEMED')),
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_redemptions_user_created
  ON redemptions (user_id, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS stream_events (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  platform TEXT NOT NULL CHECK (platform IN ('SPOTIFY', 'YOUTUBE_MUSIC', 'AMAZON_MUSIC')),
  track_title TEXT NOT NULL,
  artist_name TEXT NOT NULL,
  playlist_name TEXT NOT NULL DEFAULT '',
  duration_seconds INTEGER NOT NULL CHECK (duration_seconds >= 1 AND duration_seconds <= 86400),
  points_earned INTEGER NOT NULL CHECK (points_earned >= 0),
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_stream_events_user_created
  ON stream_events (user_id, created_at_ms DESC);

-- Cloned encrypted API key metadata & AES-256-GCM ciphertext only (raw keys never leave the device).
CREATE TABLE IF NOT EXISTS api_keys (
  id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  key_name TEXT NOT NULL CHECK (length(key_name) BETWEEN 1 AND 100),
  cloud_provider TEXT NOT NULL CHECK (
    cloud_provider IN ('AWS', 'GCP', 'AZURE', 'CLOUDFLARE', 'ORACLE', 'OTHER')
  ),
  masked_key TEXT NOT NULL CHECK (length(masked_key) BETWEEN 1 AND 100),
  encrypted_key_payload TEXT NOT NULL CHECK (length(encrypted_key_payload) BETWEEN 1 AND 5000),
  access_policy TEXT NOT NULL DEFAULT 'READ_WRITE' CHECK (length(access_policy) BETWEEN 1 AND 1000),
  status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ROTATED', 'EXPIRED', 'REVOKED')),
  rotation_days INTEGER NOT NULL DEFAULT 30 CHECK (rotation_days BETWEEN 1 AND 3650),
  last_rotated_at_ms INTEGER NOT NULL DEFAULT 0,
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL,
  PRIMARY KEY (user_id, id)
);

CREATE INDEX IF NOT EXISTS idx_api_keys_user_created
  ON api_keys (user_id, created_at_ms DESC);
