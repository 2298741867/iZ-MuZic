// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import { describe, expect, it } from "vitest";
import {
  calculateStreamPoints,
  computeTier,
  createLyriaBlueprint,
} from "../src/lib/rewardsEngine";
import { askPollux, POLLUX_ROLES } from "../src/lib/polluxService";

describe("rewardsEngine & polluxService", () => {
  it("computes reward tiers accurately", () => {
    expect(computeTier(0)).toBe("BRONZE");
    expect(computeTier(399)).toBe("BRONZE");
    expect(computeTier(400)).toBe("SILVER");
    expect(computeTier(1000)).toBe("GOLD");
    expect(computeTier(2500)).toBe("PLATINUM");
  });

  it("applies 1.25x WARP+ multiplier to stream points", () => {
    const base = calculateStreamPoints(240, false);
    const boosted = calculateStreamPoints(240, true);
    expect(base).toBe(16);
    expect(boosted).toBe(20);
    expect(calculateStreamPoints(-10, false)).toBe(5);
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
});
