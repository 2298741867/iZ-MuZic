// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import { describe, expect, it } from "vitest";
import {
  calculateProofHash,
  decryptPayload,
  encryptPayload,
  generateRotatedKey,
  generateVaultKey,
  generateVoucherCode,
  maskKey,
} from "../src/lib/vaultCrypto";

describe("vaultCrypto (AES-256-GCM parity with Android CryptoUtils)", () => {
  it("round-trips plaintext across ASCII, symbols, and Unicode", async () => {
    const key = await generateVaultKey();
    const samples = [
      "AKIA1234567890ABCDEF",
      "AIzaSy-test-token_!@#$%^&*()",
      "unicode-secret-鍵-🔐-izmuzic",
      "x".repeat(2048),
      "",
    ];
    for (const sample of samples) {
      const encrypted = await encryptPayload(sample, key);
      expect(encrypted).not.toContain(sample || "NON_EMPTY_SENTINEL");
      const decrypted = await decryptPayload(encrypted, key);
      expect(decrypted).toBe(sample);
    }
  });

  it("uses a unique 12-byte IV on every encryption call", async () => {
    const key = await generateVaultKey();
    const ciphertexts = new Set<string>();
    for (let i = 0; i < 15; i++) {
      ciphertexts.add(await encryptPayload("AKIA-SAME-SECRET", key));
    }
    expect(ciphertexts.size).toBe(15);
  });

  it("fails closed on tampered ciphertext or wrong key", async () => {
    const keyA = await generateVaultKey();
    const keyB = await generateVaultKey();
    const encrypted = await encryptPayload("top-secret-key", keyA);

    await expect(decryptPayload(encrypted, keyB)).rejects.toThrow(/authentication tag/i);
    await expect(decryptPayload("", keyA)).rejects.toThrow(/blank/i);
    await expect(decryptPayload("AAAA", keyA)).rejects.toThrow(/truncated/i);

    const raw = Buffer.from(encrypted, "base64");
    raw[raw.length - 1] ^= 0xff;
    await expect(decryptPayload(raw.toString("base64"), keyA)).rejects.toThrow(/authentication tag/i);
  });

  it("masks keys and generates provider-prefixed rotated keys and vouchers", async () => {
    expect(maskKey("12345678")).toBe("••••••••");
    expect(maskKey("AKIA1234567890ABCD")).toBe("AKIA••••••••ABCD");

    expect(generateRotatedKey("AWS")).toMatch(/^AKIA[0-9A-F]{16}$/);
    expect(generateRotatedKey("GCP")).toMatch(/^AIzaSy[0-9A-F]{16}$/);
    expect(generateRotatedKey("AZURE")).toMatch(/^az-sec-[0-9A-F]{16}$/);
    expect(generateRotatedKey("CLOUDFLARE")).toMatch(/^cf-token-[0-9A-F]{16}$/);

    expect(generateVoucherCode("SPOTIFY_PREMIUM")).toMatch(/^SPOT-[2-9A-HJ-NP-Z]{8}$/);
    expect(generateVoucherCode("CLOUD_CREDITS")).toMatch(/^CLD-[2-9A-HJ-NP-Z]{8}$/);

    const h1 = await calculateProofHash("iz-muzic-proof");
    const h2 = await calculateProofHash("iz-muzic-proof");
    expect(h1).toHaveLength(16);
    expect(h1).toBe(h2);
  });
});
