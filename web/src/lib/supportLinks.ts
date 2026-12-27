// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
// Verified voluntary support links published on the owner's public sites.

export const PUBLIC_SITE_URL = "https://2298741867.github.io/iZ-MuZic/";
export const SUPPORT_PAGE_URL = "https://izzianity27.org/donate";
export const GIVE_DIRECT_URL = "https://music.izzianity27.org/give";
export const FLEXIBLE_SUPPORT_URL = "https://donate.stripe.com/dRm8wP6y35Zpdps8p2eME0b";

export const SUPPORT_TIERS = [
  {
    id: "flexible",
    amountLabel: "Choose amount",
    title: "Voluntary support — choose your amount",
    href: FLEXIBLE_SUPPORT_URL,
  },
  {
    id: "monthly127",
    amountLabel: "$1.27 / month",
    title: "$1.27/Month Community Steward",
    href: "https://buy.stripe.com/4gM5kD5tZ2Nd1GK7kYeME0a",
  },
  {
    id: "monthly527",
    amountLabel: "$5.27 / month",
    title: "$5.27/Month Supporter",
    href: "https://buy.stripe.com/00weVd6y35Zp3OS0WAeME06",
  },
  {
    id: "monthly1027",
    amountLabel: "$10.27 / month",
    title: "$10.27/Month Builder Patron",
    href: "https://buy.stripe.com/00waEX09FgE32KO9t6eME08",
  },
  {
    id: "oneTime2727",
    amountLabel: "$27.27 one-time",
    title: "One-Time $27.27 Gift",
    href: "https://buy.stripe.com/cNieVdbSn9bB0CGcFieME09",
  },
] as const;
