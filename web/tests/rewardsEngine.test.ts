// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import { describe, expect, it } from "vitest";
import {
  awardLoggedStreamPoints,
  calculateStreamPoints,
  computeTier,
  CONTRIBUTION_POINTS,
  createLyriaBlueprint,
  isValidEthWallet,
  isValidStreamDuration,
  REWARD_CATALOG,
  TIER_THRESHOLDS,
} from "../src/lib/rewardsEngine";
import { askPollux, POLLUX_ROLES } from "../src/lib/polluxService";

describe("rewardsEngine & polluxService", () => {
  it("computes reward tiers accurately", () => {
    expect(computeTier(0)).toBe("BRONZE");
    expect(computeTier(TIER_THRESHOLDS.SILVER - 1)).toBe("BRONZE");
    expect(computeTier(TIER_THRESHOLDS.SILVER)).toBe("SILVER");
    expect(computeTier(TIER_THRESHOLDS.GOLD - 1)).toBe("SILVER");
    expect(computeTier(TIER_THRESHOLDS.GOLD)).toBe("GOLD");
    expect(computeTier(TIER_THRESHOLDS.PLATINUM - 1)).toBe("GOLD");
    expect(computeTier(TIER_THRESHOLDS.PLATINUM)).toBe("PLATINUM");
  });

  it("matches server-authoritative Worker catalog, tiers, and contribution points", () => {
    expect(TIER_THRESHOLDS).toEqual({ SILVER: 750, GOLD: 2000, PLATINUM: 5000 });
    expect(CONTRIBUTION_POINTS).toEqual({
      KEY_ROTATION_AUDIT: 50,
      CROSS_CLOUD_SYNC: 75,
      PLAYLIST_CURATION: 30,
      STREAM_NODE_VERIFY: 5,
    });
    expect(
      Object.fromEntries(REWARD_CATALOG.map((item) => [item.serviceName, item.pointsCost]))
    ).toEqual({
      SPOTIFY_PREMIUM: 300,
      YOUTUBE_PREMIUM: 350,
      AMAZON_MUSIC_UNLIMITED: 300,
      CLOUD_CREDITS: 200,
      NETFLIX: 500,
    });
  });

  it("applies 1.25x WARP+ multiplier to stream points", () => {
    const base = calculateStreamPoints(240, false);
    const boosted = calculateStreamPoints(240, true);
    expect(base).toBe(16);
    expect(boosted).toBe(20);
    expect(calculateStreamPoints(-10, false)).toBe(5);
  });

  it("awards logged-stream points with the 15s floor and WARP+ boost", () => {
    expect(awardLoggedStreamPoints(5, true)).toBe(0);
    expect(awardLoggedStreamPoints(14, false)).toBe(0);
    expect(awardLoggedStreamPoints(240, false)).toBe(16);
    expect(awardLoggedStreamPoints(240, true)).toBe(20);
    expect(awardLoggedStreamPoints(243, true)).toBe(20);
    expect(isValidStreamDuration(210)).toBe(true);
    expect(isValidStreamDuration(0)).toBe(false);
    expect(isValidStreamDuration(15.5)).toBe(false);
    expect(isValidStreamDuration(86401)).toBe(false);
  });

  it("accepts only 0x-prefixed 20-byte hex wallets", () => {
    expect(isValidEthWallet("0x0000000000000000000000000000000000000000")).toBe(true);
    expect(isValidEthWallet("0x3Cd6536D0aa3757429C6d825804140F364a15164")).toBe(true);
    expect(isValidEthWallet("0xZZZ0000000000000000000000000000000000000")).toBe(false);
    expect(isValidEthWallet("hello")).toBe(false);
    expect(isValidEthWallet("0x1234")).toBe(false);
  });

  it("creates Lyria blueprints for clip and pro modes", () => {
    const clip = createLyriaBlueprint("Chill ambient waves", "lyria-3-clip-preview");
    expect(clip.durationSeconds).toBe(30);
    expect(clip.genre).toBe("Ambient Lo-Fi");

    const pro = createLyriaBlueprint("Late night jazz harmony", "lyria-3-pro-preview");
    expect(pro.durationSeconds).toBe(180);
    expect(pro.genre).toBe("Neo-Soul Jazz");
  });

  it("provides deterministic offline Pollux replies when no API key is configured", async () => {
    const res = await askPollux({
      prompt: "How is my AES-256 vault encrypted?",
      role: POLLUX_ROLES[1],
      model: "gemini-2.5-flash",
      apiKey: "",
      context: {
        warpConnected: true,
        pointsBalance: 500,
        tier: "SILVER",
        vaultKeyCount: 2,
        streamCount: 3,
      },
    });
    expect(res.mode).toBe("local-fallback");
    expect(res.text).toContain("AES-256-GCM");
  });

  it("answers WARP+ questions in offline Pollux mode", async () => {
    const res = await askPollux({
      prompt: "What is WARP+?",
      role: POLLUX_ROLES[0],
      model: "gemini-2.5-flash",
      apiKey: "",
      context: {
        warpConnected: true,
        pointsBalance: 480,
        tier: "BRONZE",
        vaultKeyCount: 1,
        streamCount: 1,
      },
    });
    expect(res.mode).toBe("local-fallback");
    expect(res.text).toMatch(/WARP\+/);
    expect(res.text).toMatch(/1\.25x/);
  });
});
