// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
// Web Crypto AES-256-GCM parity layer mirroring Android SynchroStream CryptoUtils.kt

const GCM_IV_LENGTH = 12;
const GCM_TAG_LENGTH_BITS = 128;
const GCM_MIN_BYTES = GCM_IV_LENGTH + GCM_TAG_LENGTH_BITS / 8;

function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function fromBase64(base64: string): Uint8Array {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

export async function generateVaultKey(): Promise<CryptoKey> {
  return crypto.subtle.generateKey(
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"]
  );
}

export function maskKey(rawKey: string): string {
  if (rawKey.length <= 8) return "••••••••";
  return `${rawKey.slice(0, 4)}••••••••${rawKey.slice(-4)}`;
}

export async function encryptPayload(plainText: string, key: CryptoKey): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(GCM_IV_LENGTH));
  const encoded = new TextEncoder().encode(plainText);
  const cipherBuffer = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, tagLength: GCM_TAG_LENGTH_BITS },
    key,
    encoded
  );
  const cipherBytes = new Uint8Array(cipherBuffer);
  const combined = new Uint8Array(iv.length + cipherBytes.length);
  combined.set(iv, 0);
  combined.set(cipherBytes, iv.length);
  return toBase64(combined);
}

export async function decryptPayload(encryptedBase64: string, key: CryptoKey): Promise<string> {
  if (!encryptedBase64.trim()) {
    throw new Error("Encrypted payload must not be blank");
  }
  let combined: Uint8Array;
  try {
    combined = fromBase64(encryptedBase64);
  } catch {
    throw new Error("Encrypted payload is not valid Base64");
  }
  if (combined.length < GCM_MIN_BYTES) {
    throw new Error(`Encrypted payload is truncated (${combined.length} bytes; minimum ${GCM_MIN_BYTES})`);
  }
  const iv = combined.slice(0, GCM_IV_LENGTH);
  const cipherBytes = combined.slice(GCM_IV_LENGTH);
  try {
    const plainBuffer = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, tagLength: GCM_TAG_LENGTH_BITS },
      key,
      cipherBytes
    );
    return new TextDecoder().decode(plainBuffer);
  } catch {
    throw new Error("Decryption failed: authentication tag verification failed (tampered payload or wrong key)");
  }
}

export type CloudProvider = "AWS" | "GCP" | "AZURE" | "CLOUDFLARE" | "ORACLE" | "OTHER";

export function generateRotatedKey(provider: string): string {
  const hexChars = "0123456789ABCDEF";
  const randomBytes = crypto.getRandomValues(new Uint8Array(16));
  let randomHex = "";
  for (let i = 0; i < randomBytes.length; i++) {
    randomHex += hexChars[randomBytes[i] % hexChars.length];
  }
  switch (provider.toUpperCase()) {
    case "AWS":
      return `AKIA${randomHex}`;
    case "GCP":
      return `AIzaSy${randomHex}`;
    case "AZURE":
      return `az-sec-${randomHex}`;
    case "CLOUDFLARE":
      return `cf-token-${randomHex}`;
    default:
      return `key-${randomHex}`;
  }
}

export async function calculateProofHash(data: string): Promise<string> {
  const encoded = new TextEncoder().encode(data);
  const digest = await crypto.subtle.digest("SHA-256", encoded);
  const hex = Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  return hex.slice(0, 16);
}

export type VoucherService =
  | "SPOTIFY_PREMIUM"
  | "YOUTUBE_PREMIUM"
  | "AMAZON_MUSIC_UNLIMITED"
  | "CLOUD_CREDITS"
  | "NETFLIX"
  | "CUSTOM_SUB";

export function generateVoucherCode(serviceName: string): string {
  let prefix: string;
  switch (serviceName.toUpperCase()) {
    case "SPOTIFY_PREMIUM":
      prefix = "SPOT";
      break;
    case "YOUTUBE_PREMIUM":
      prefix = "YTP";
      break;
    case "AMAZON_MUSIC_UNLIMITED":
      prefix = "AMZN";
      break;
    case "CLOUD_CREDITS":
      prefix = "CLD";
      break;
    case "NETFLIX":
      prefix = "NFLX";
      break;
    default:
      prefix = "PASS";
  }
  const chars = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
  const randomBytes = crypto.getRandomValues(new Uint8Array(8));
  let suffix = "";
  for (let i = 0; i < randomBytes.length; i++) {
    suffix += chars[randomBytes[i] % chars.length];
  }
  return `${prefix}-${suffix}`;
}
