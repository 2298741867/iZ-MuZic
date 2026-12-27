// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import { describe, expect, it } from "vitest";
import {
  GIVE_DIRECT_URL,
  LIGHTS_ON_STRIPE_URL,
  PUBLIC_SITE_URL,
  SUPPORT_PAGE_URL,
  SUPPORT_TIERS,
} from "../src/lib/supportLinks";

describe("verified support links", () => {
  it("keeps the public GitHub Pages URL and existing support destinations", () => {
    expect(PUBLIC_SITE_URL).toBe("https://2298741867.github.io/iZ-MuZic/");
    expect(SUPPORT_PAGE_URL).toBe("https://izzianity27.org/donate");
    expect(GIVE_DIRECT_URL).toBe("https://music.izzianity27.org/give");
    expect(LIGHTS_ON_STRIPE_URL).toBe("https://donate.stripe.com/dRm8wP6y35Zpdps8p2eME0b");
  });

  it("lists only the verified Stripe payment links and published amounts", () => {
    expect(SUPPORT_TIERS.map((tier) => [tier.amountLabel, tier.href])).toEqual([
      ["$1.27 / month", "https://buy.stripe.com/4gM5kD5tZ2Nd1GK7kYeME0a"],
      ["$5.27 / month", "https://buy.stripe.com/00weVd6y35Zp3OS0WAeME06"],
      ["$10.27 / month", "https://buy.stripe.com/00waEX09FgE32KO9t6eME08"],
      ["$27.27 one-time", "https://buy.stripe.com/cNieVdbSn9bB0CGcFieME09"],
    ]);
    for (const tier of SUPPORT_TIERS) {
      expect(tier.href.startsWith("https://buy.stripe.com/")).toBe(true);
    }
  });
});
