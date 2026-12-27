// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)
// Pollux & Gemini AI Service powered by @google/genai (lazy-loaded) with offline fallback

export type PolluxRoleId = "GENERAL" | "CLOUD_SECURITY" | "STREAMING_ANALYTICS" | "LYRIA_PRODUCER";

export interface PolluxRoleDef {
  id: PolluxRoleId;
  label: string;
  systemPrompt: string;
}

export const POLLUX_ROLES: PolluxRoleDef[] = [
  {
    id: "GENERAL",
    label: "Pollux Core",
    systemPrompt:
      "You are Pollux, AI systems architect for the unified iZ-MuZic × SynchroStream Covenant WARP platform. Help with WARP+ relay telemetry, proximity music sync, AES-256-GCM cloud key vaults, and federated rewards. Keep answers crisp and actionable.",
  },
  {
    id: "CLOUD_SECURITY",
    label: "Cloud Security",
    systemPrompt:
      "You are Pollux acting as a zero-trust multi-cloud security architect. Advise on AES-256-GCM encryption, Android Keystore, Firebase App Check, Firestore security rules, and key rotation across AWS, GCP, Azure, and Cloudflare.",
  },
  {
    id: "STREAMING_ANALYTICS",
    label: "Streaming Analytics",
    systemPrompt:
      "You are Pollux specializing in cross-platform streaming telemetry across Spotify, YouTube Music, and Amazon Music, 0.25-mile proximity jamming, and fair federated listening rewards.",
  },
  {
    id: "LYRIA_PRODUCER",
    label: "Lyria Producer",
    systemPrompt:
      "You are Pollux acting as a Lyria AI music producer. Propose concise chord progressions, BPM, key signatures, and stem arrangements.",
  },
];

export interface LiveContextSummary {
  warpConnected: boolean;
  pointsBalance: number;
  tier: string;
  vaultKeyCount: number;
  streamCount: number;
}

export async function askPollux(params: {
  prompt: string;
  role: PolluxRoleDef;
  model: string;
  apiKey: string;
  context: LiveContextSummary;
}): Promise<{ text: string; mode: "gemini" | "local-fallback" }> {
  const trimmedKey = params.apiKey.trim();
  const contextLine = `[Live Telemetry: WARP=${params.context.warpConnected ? "CONNECTED" : "STANDBY"}, Balance=${params.context.pointsBalance} PTS (${params.context.tier}), VaultKeys=${params.context.vaultKeyCount}, StreamsLogged=${params.context.streamCount}]`;

  if (trimmedKey) {
    const { GoogleGenAI } = await import("@google/genai");
    const ai = new GoogleGenAI({ apiKey: trimmedKey });
    const response = await ai.models.generateContent({
      model: params.model,
      contents: `${contextLine}\n\nUser request: ${params.prompt}`,
      config: {
        systemInstruction: params.role.systemPrompt,
      },
    });
    const text = response.text?.trim();
    if (text) {
      return { text, mode: "gemini" };
    }
  }

  // Deterministic local Pollux response when running without an API key
  const lower = params.prompt.toLowerCase();
  if (lower.includes("vault") || lower.includes("key") || lower.includes("encrypt")) {
    return {
      mode: "local-fallback",
      text: `Pollux (${params.role.label} · Offline Mode): You currently have ${params.context.vaultKeyCount} key(s) sealed with AES-256-GCM (12-byte random IV + 128-bit GCM auth tag). Rotate keys every 30 days and keep Firebase App Check enforced in production. Add a Gemini API key above for live ${params.model} reasoning.`,
    };
  }
  if (lower.includes("music") || lower.includes("lyria") || lower.includes("song")) {
    return {
      mode: "local-fallback",
      text: `Pollux (${params.role.label} · Offline Mode): ${params.context.streamCount} stream(s) logged with WARP+ ${params.context.warpConnected ? "boosting points by 1.25x" : "in standby (engage WARP+ for a 1.25x boost)"}. Try generating a 30s Lyria Clip or 180s Pro arrangement in the Music & Proximity tab.`,
    };
  }
  if (lower.includes("warp") || lower.includes("relay") || lower.includes("telemetry")) {
    return {
      mode: "local-fallback",
      text: `Pollux (${params.role.label} · Offline Mode): WARP+ is the studio relay toggle. It is currently ${params.context.warpConnected ? "engaged, so logged streams earn a 1.25x points multiplier" : "in standby"}. Use Run Probe for sample latency and Verify Transit Shard to record a local proof. Add a Gemini API key above for live ${params.model} reasoning.`,
    };
  }
  if (lower.includes("reward") || lower.includes("voucher") || lower.includes("point")) {
    return {
      mode: "local-fallback",
      text: `Pollux (${params.role.label} · Offline Mode): You have ${params.context.pointsBalance} PTS (${params.context.tier}). Catalog redemptions issue local demo voucher codes for this studio session. They are not real Spotify, YouTube, Amazon Music, or Netflix subscriptions.`,
    };
  }
  return {
    mode: "local-fallback",
    text: `Pollux (${params.role.label} · Offline Mode): ${contextLine}. Ready to assist with Covenant WARP relay tuning, AES-256-GCM vault audits, or Lyria studio sessions. Enter your Gemini API key in the studio panel to switch to live ${params.model}.`,
  };
}
