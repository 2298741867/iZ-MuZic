// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import {
  FLEXIBLE_SUPPORT_URL,
  GIVE_DIRECT_URL,
  PUBLIC_SITE_URL,
  SUPPORT_PAGE_URL,
  SUPPORT_TIERS,
} from "../src/lib/supportLinks";

const MONTHLY_127_URL = "https://buy.stripe.com/4gM5kD5tZ2Nd1GK7kYeME0a";

describe("verified support links", () => {
  it("keeps the public GitHub Pages URL and existing support destinations", () => {
    expect(PUBLIC_SITE_URL).toBe("https://2298741867.github.io/iZ-MuZic/");
    expect(SUPPORT_PAGE_URL).toBe("https://izzianity27.org/donate");
    expect(GIVE_DIRECT_URL).toBe("https://music.izzianity27.org/give");
    expect(FLEXIBLE_SUPPORT_URL).toBe("https://donate.stripe.com/dRm8wP6y35Zpdps8p2eME0b");
  });

  it("offers flexible voluntary support plus the verified Stripe links including $1.27/month", () => {
    expect(SUPPORT_TIERS.map((tier) => [tier.amountLabel, tier.href])).toEqual([
      ["Choose amount", "https://donate.stripe.com/dRm8wP6y35Zpdps8p2eME0b"],
      ["$1.27 / month", MONTHLY_127_URL],
      ["$5.27 / month", "https://buy.stripe.com/00weVd6y35Zp3OS0WAeME06"],
      ["$10.27 / month", "https://buy.stripe.com/00waEX09FgE32KO9t6eME08"],
      ["$27.27 one-time", "https://buy.stripe.com/cNieVdbSn9bB0CGcFieME09"],
    ]);
    expect(SUPPORT_TIERS[0]?.title).toMatch(/choose your amount/i);
    expect(SUPPORT_TIERS[1]?.title).toMatch(/\$1\.27\/month/i);
    const hrefs = SUPPORT_TIERS.map((tier) => tier.href);
    expect(new Set(hrefs).size).toBe(hrefs.length);
    for (const tier of SUPPORT_TIERS) {
      expect(tier.href === FLEXIBLE_SUPPORT_URL || tier.href.startsWith("https://buy.stripe.com/")).toBe(
        true
      );
    }
  });

  it("publishes a labeled $1.27/month option on the static support page", () => {
    const html = readFileSync(new URL("../public/support.html", import.meta.url), "utf8");
    expect(html).toContain(FLEXIBLE_SUPPORT_URL);
    expect(html).toMatch(/choose (your|the) amount/i);
    expect(html).toContain("$1.27 / month");
    expect(html).toContain(MONTHLY_127_URL);
    expect(html).toContain("Support $1.27 / month");
    expect(html).toContain(GIVE_DIRECT_URL);
    expect(html.match(new RegExp(MONTHLY_127_URL.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "g"))).toHaveLength(
      1
    );
    expect(html.match(/class="btn"/g)).toHaveLength(5);
  });
});
