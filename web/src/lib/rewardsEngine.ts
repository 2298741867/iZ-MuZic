// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
// Unified iZ-MuZic × SynchroStream Rewards, Streaming & Proximity Engine

import type { CloudProvider, VoucherService } from "./vaultCrypto";

/** Server-authoritative rewards Worker (custom domain; workers.dev remains as fallback host). */
export const REWARDS_API_BASE_URL: string =
  import.meta.env.VITE_REWARDS_API_URL ?? "https://rewards.izzianity27.org";

export type RewardTier = "BRONZE" | "SILVER" | "GOLD" | "PLATINUM";
export type MusicPlatform = "SPOTIFY" | "YOUTUBE_MUSIC" | "AMAZON_MUSIC";
export type ContributionType =
  | "KEY_ROTATION_AUDIT"
  | "CROSS_CLOUD_SYNC"
  | "PLAYLIST_CURATION"
  | "STREAM_NODE_VERIFY";

export interface VaultKeyRecord {
  id: string;
  keyName: string;
  cloudProvider: CloudProvider;
  maskedKey: string;
  encryptedKeyPayload: string;
  accessPolicy: string;
  status: "ACTIVE" | "ROTATED" | "REVOKED";
  rotationDays: number;
  updatedAt: string;
}

export interface StreamActivityRecord {
  id: string;
  platform: MusicPlatform;
  trackTitle: string;
  artistName: string;
  durationSeconds: number;
  pointsEarned: number;
  createdAt: string;
}

export interface RedemptionRecord {
  id: string;
  subscriptionTitle: string;
  serviceName: VoucherService;
  pointsCost: number;
  voucherCode: string;
  status: "ACTIVE" | "REDEEMED";
  createdAt: string;
}

export interface ContributionRecord {
  id: string;
  contributionType: ContributionType;
  details: string;
  proofHash: string;
  pointsAwarded: number;
  createdAt: string;
}

export interface ProximityListener {
  id: string;
  handle: string;
  distanceMiles: number;
  platform: MusicPlatform;
  trackTitle: string;
  artistName: string;
}

export interface LyriaBlueprint {
  title: string;
  mode: "lyria-3-clip-preview" | "lyria-3-pro-preview";
  genre: string;
  bpm: number;
  keySignature: string;
  chords: string[];
  stems: string[];
  durationSeconds: number;
}

export const CONTRIBUTION_POINTS: Record<ContributionType, number> = {
  KEY_ROTATION_AUDIT: 50,
  CROSS_CLOUD_SYNC: 75,
  PLAYLIST_CURATION: 30,
  STREAM_NODE_VERIFY: 5,
};

export const TIER_THRESHOLDS = {
  SILVER: 750,
  GOLD: 2000,
  PLATINUM: 5000,
} as const;

export const REWARD_CATALOG: Array<{
  id: string;
  title: string;
  serviceName: VoucherService;
  pointsCost: number;
  description: string;
}> = [
  {
    id: "cat_spotify",
    title: "Spotify-style demo pass",
    serviceName: "SPOTIFY_PREMIUM",
    pointsCost: 300,
    description: "Local demo voucher for this studio session. Not a real Spotify subscription.",
  },
  {
    id: "cat_ytm",
    title: "YouTube-style demo pass",
    serviceName: "YOUTUBE_PREMIUM",
    pointsCost: 350,
    description: "Local demo voucher for this studio session. Not a real YouTube Premium subscription.",
  },
  {
    id: "cat_amzn",
    title: "Amazon Music-style demo pass",
    serviceName: "AMAZON_MUSIC_UNLIMITED",
    pointsCost: 300,
    description: "Local demo voucher for this studio session. Not a real Amazon Music subscription.",
  },
  {
    id: "cat_cloud",
    title: "Cloud compute demo voucher",
    serviceName: "CLOUD_CREDITS",
    pointsCost: 200,
    description: "Local demo voucher for this studio session. Not real AWS, GCP, or Cloudflare credit.",
  },
  {
    id: "cat_netflix",
    title: "Netflix-style demo pass",
    serviceName: "NETFLIX",
    pointsCost: 500,
    description: "Local demo voucher for this studio session. Not a real Netflix subscription.",
  },
];

export const INITIAL_PROXIMITY_LISTENERS: ProximityListener[] = [
  {
    id: "peer_1",
    handle: "node-77-echo",
    distanceMiles: 0.08,
    platform: "SPOTIFY",
    trackTitle: "Midnight City",
    artistName: "M83",
  },
  {
    id: "peer_2",
    handle: "covenant-pulse",
    distanceMiles: 0.14,
    platform: "YOUTUBE_MUSIC",
    trackTitle: "Resonance",
    artistName: "HOME",
  },
  {
    id: "peer_3",
    handle: "warp-melody",
    distanceMiles: 0.22,
    platform: "AMAZON_MUSIC",
    trackTitle: "Genesis",
    artistName: "Grimes",
  },
];

export function computeTier(totalEarned: number): RewardTier {
  if (totalEarned >= TIER_THRESHOLDS.PLATINUM) return "PLATINUM";
  if (totalEarned >= TIER_THRESHOLDS.GOLD) return "GOLD";
  if (totalEarned >= TIER_THRESHOLDS.SILVER) return "SILVER";
  return "BRONZE";
}

export function calculateStreamPoints(durationSeconds: number, warpActive: boolean): number {
  const safeDuration = Number.isFinite(durationSeconds) ? durationSeconds : 0;
  const clamped = Math.max(0, Math.min(86400, Math.floor(safeDuration)));
  const base = Math.max(5, Math.round(clamped / 15));
  return warpActive ? Math.round(base * 1.25) : base;
}

/** Streams under 15s earn nothing; longer sessions use duration-based points and the WARP+ 1.25x boost. */
export function awardLoggedStreamPoints(durationSeconds: number, warpActive: boolean): number {
  if (!Number.isFinite(durationSeconds) || durationSeconds < 15) return 0;
  return calculateStreamPoints(durationSeconds, warpActive);
}

export function isValidStreamDuration(durationSeconds: number): boolean {
  return Number.isInteger(durationSeconds) && durationSeconds >= 1 && durationSeconds <= 86400;
}

export function isValidEthWallet(wallet: string): boolean {
  return /^0x[a-fA-F0-9]{40}$/.test(wallet.trim());
}

export function createLyriaBlueprint(
  prompt: string,
  mode: "lyria-3-clip-preview" | "lyria-3-pro-preview"
): LyriaBlueprint {
  const normalized = prompt.trim() || "Cosmic synthwave harmony for Covenant WARP";
  const lower = normalized.toLowerCase();
  const genre = lower.includes("jazz")
    ? "Neo-Soul Jazz"
    : lower.includes("hip") || lower.includes("trap")
      ? "Atmospheric Hip-Hop"
      : lower.includes("ambient") || lower.includes("chill")
        ? "Ambient Lo-Fi"
        : "Cyber Synthwave";
  const bpm = genre === "Ambient Lo-Fi" ? 84 : genre === "Neo-Soul Jazz" ? 96 : 118;
  const keySignature = genre === "Neo-Soul Jazz" ? "D Minor" : "F# Minor";
  const chords =
    genre === "Neo-Soul Jazz"
      ? ["Dm9", "G13", "Cmaj9", "A7alt"]
      : ["F#m7", "Dmaj7", "Aadd9", "E6"];
  return {
    title: `${normalized.slice(0, 34)}${normalized.length > 34 ? "…" : ""}`,
    mode,
    genre,
    bpm,
    keySignature,
    chords,
    stems: ["Sub Bass", "Warm Analog Pad", "Sync Percussion", "Harmonic Lead"],
    durationSeconds: mode === "lyria-3-clip-preview" ? 30 : 180,
  };
}
