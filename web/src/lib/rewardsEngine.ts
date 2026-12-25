// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
// Unified iZ-MuZic × SynchroStream Rewards, Streaming & Proximity Engine

import type { CloudProvider, VoucherService } from "./vaultCrypto";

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

export const REWARD_CATALOG: Array<{
  id: string;
  title: string;
  serviceName: VoucherService;
  pointsCost: number;
  description: string;
}> = [
  {
    id: "cat_spotify",
    title: "Spotify Premium Pass",
    serviceName: "SPOTIFY_PREMIUM",
    pointsCost: 250,
    description: "1-month ad-free proximity jam pass",
  },
  {
    id: "cat_ytm",
    title: "YouTube Music Premium",
    serviceName: "YOUTUBE_PREMIUM",
    pointsCost: 250,
    description: "Background audio + live AI track sync",
  },
  {
    id: "cat_amzn",
    title: "Amazon Music Unlimited",
    serviceName: "AMAZON_MUSIC_UNLIMITED",
    pointsCost: 275,
    description: "Spatial HD stream tier voucher",
  },
  {
    id: "cat_cloud",
    title: "Multi-Cloud Relay Credits",
    serviceName: "CLOUD_CREDITS",
    pointsCost: 400,
    description: "WARP+ & Federated Covenant compute quota",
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
  if (totalEarned >= 2500) return "PLATINUM";
  if (totalEarned >= 1000) return "GOLD";
  if (totalEarned >= 400) return "SILVER";
  return "BRONZE";
}

export function calculateStreamPoints(durationSeconds: number, warpActive: boolean): number {
  const safeDuration = Number.isFinite(durationSeconds) ? durationSeconds : 0;
  const clamped = Math.max(0, Math.min(86400, Math.floor(safeDuration)));
  const base = Math.max(5, Math.round(clamped / 15));
  return warpActive ? Math.round(base * 1.25) : base;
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
