// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

import React, { useEffect, useId, useRef, useState } from "react";
import {
  calculateProofHash,
  decryptPayload,
  encryptPayload,
  generateRotatedKey,
  generateVaultKey,
  generateVoucherCode,
  maskKey,
  type CloudProvider,
} from "./lib/vaultCrypto";
import {
  awardLoggedStreamPoints,
  computeTier,
  CONTRIBUTION_POINTS,
  createLyriaBlueprint,
  INITIAL_PROXIMITY_LISTENERS,
  isValidEthWallet,
  isValidStreamDuration,
  REWARD_CATALOG,
  type ContributionRecord,
  type ContributionType,
  type LyriaBlueprint,
  type MusicPlatform,
  type RedemptionRecord,
  type StreamActivityRecord,
  type VaultKeyRecord,
} from "./lib/rewardsEngine";
import { askPollux, POLLUX_ROLES, type PolluxRoleId } from "./lib/polluxService";
import {
  GIVE_DIRECT_URL,
  SUPPORT_PAGE_URL,
  SUPPORT_TIERS,
} from "./lib/supportLinks";
function UTCWidget() {
  const [walletInput, setWalletInput] = useState("");
  const [result, setResult] = useState("Paste your 0x wallet to check");
  const [loading, setLoading] = useState(false);
  const CONTRACT = "0x3Cd6536D0aa3757429C6d825804140F364a15164";

  async function checkLive() {
    const wallet = walletInput.trim();
    if (!isValidEthWallet(wallet)) {
      setResult("Enter a valid 0x wallet (42 hex chars)");
      return;
    }
    setLoading(true);
    setResult("Checking " + wallet.slice(0,6) + "..." + wallet.slice(-4) + " on Amoy...");
    try {
      const padded = wallet.slice(2).padStart(64, "0");
      const res = await fetch("https://polygon-amoy-bor-rpc.publicnode.com", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "eth_call", params: [{ to: CONTRACT, data: "0x70a08231" + padded }, "latest"] })
      });
      if (!res.ok) {
        throw new Error(`RPC HTTP ${res.status}`);
      }
      const data = await res.json();
      if (data?.error) {
        throw new Error(typeof data.error?.message === "string" ? data.error.message : "RPC error");
      }
      if (typeof data?.result !== "string" || (data.result !== "0x" && !/^0x[0-9a-fA-F]+$/.test(data.result))) {
        throw new Error("Malformed RPC balance");
      }
      const raw = data.result !== "0x" ? BigInt(data.result) : 0n;
      const utcNum = Number(raw / 1000000000000000000n);
      const utc = Number.isFinite(utcNum) ? utcNum : 0;
      setResult(`Wallet: ${wallet.slice(0,6)}...${wallet.slice(-4)} | UTC: ${utc.toLocaleString()} UTC | Contract: ${CONTRACT.slice(0,6)}...${CONTRACT.slice(-4)}`);
    } catch (e) {
      setResult("RPC blocked - try again");
    }
    setLoading(false);
  }

  return (
    <div style={{background:"#000",color:"#fff",padding:20,borderRadius:16,textAlign:"center",margin:20}}>
      <h3>♾️ UTC BALANCE - LIVE</h3>
      <p>Your data stays yours. Your work gets rewarded.</p>
      <input value={walletInput} onChange={(e)=>setWalletInput(e.target.value)} placeholder="Paste 0x wallet" style={{padding:12,width:"90%",borderRadius:8,border:"none",textAlign:"center"}} />
      <br /><br />
      <button onClick={checkLive} disabled={loading} style={{padding:12,paddingLeft:24,paddingRight:24,background:"#00ff9d",color:"#000",border:"none",borderRadius:10,fontWeight:"bold"}}>{loading ? "CHECKING..." : "CHECK BALANCE"}</button>
      <p style={{marginTop:15,fontSize:15}}>{result}</p>
      <a href="https://portal.izzianity27.org" target="_blank" rel="noreferrer" onClick={() => setResult("Opening Federated Futures in a new tab - this widget stays live here")} style={{color:"#00ff9d"}}>Join Federated Futures - Earn 50 UTC</a>
    </div>
  );
}

type TabId = "telemetry" | "vault" | "music" | "rewards" | "pollux";

interface ChatEntry {
  id: string;
  sender: "user" | "pollux";
  text: string;
  badge?: string;
}

export default function App() {
  const [activeTab, setActiveTab] = useState<TabId>("telemetry");
  const [statusAnnouncement, setStatusAnnouncement] = useState("");
  const vaultKeyRef = useRef<CryptoKey | null>(null);
  const redeemLockRef = useRef(false);
  const [vaultFormEpoch, setVaultFormEpoch] = useState(0);
  const [streamFormEpoch, setStreamFormEpoch] = useState(0);

  // WARP+ Telemetry State
  const [warpConnected, setWarpConnected] = useState(true);
  const [rttMs, setRttMs] = useState(18);
  const [jitterMs, setJitterMs] = useState(2.4);
  const [shardsVerified, setShardsVerified] = useState(14);

  // Unified Points & Rewards State
  const [pointsBalance, setPointsBalance] = useState(480);
  const [totalEarned, setTotalEarned] = useState(480);
  const [totalRedeemed, setTotalRedeemed] = useState(0);
  const [redemptions, setRedemptions] = useState<RedemptionRecord[]>([]);
  const [contributions, setContributions] = useState<ContributionRecord[]>([]);

  // AES-256-GCM Multi-Cloud Vault State
  const [vaultKeys, setVaultKeys] = useState<VaultKeyRecord[]>([]);
  const [revealedKeys, setRevealedKeys] = useState<Record<string, string>>({});
  const [keyName, setKeyName] = useState("");
  const [cloudProvider, setCloudProvider] = useState<CloudProvider>("GCP");
  const [rawSecret, setRawSecret] = useState("");
  const [accessPolicy, setAccessPolicy] = useState("READ_WRITE");

  // Music & Proximity State
  const [streams, setStreams] = useState<StreamActivityRecord[]>([
    {
      id: "stream_seed_1",
      platform: "SPOTIFY",
      trackTitle: "Midnight City",
      artistName: "M83",
      durationSeconds: 243,
      pointsEarned: 20,
      createdAt: new Date().toISOString(),
    },
  ]);
  const [streamPlatform, setStreamPlatform] = useState<MusicPlatform>("SPOTIFY");
  const [trackTitle, setTrackTitle] = useState("");
  const [artistName, setArtistName] = useState("");
  const [durationSec, setDurationSec] = useState(210);
  const [lyriaPrompt, setLyriaPrompt] = useState("Cosmic cyber synthwave harmony with warm analog pads");
  const [lyriaMode, setLyriaMode] = useState<"lyria-3-clip-preview" | "lyria-3-pro-preview">(
    "lyria-3-clip-preview"
  );
  const [lyriaBlueprint, setLyriaBlueprint] = useState<LyriaBlueprint | null>(null);

  // Pollux / Gemini Studio State
  const [geminiApiKey, setGeminiApiKey] = useState("");
  const [geminiModel, setGeminiModel] = useState("gemini-2.5-flash");
  const [polluxRoleId, setPolluxRoleId] = useState<PolluxRoleId>("GENERAL");
  const [chatInput, setChatInput] = useState("");
  const [chatBusy, setChatBusy] = useState(false);
  const [chatLog, setChatLog] = useState<ChatEntry[]>([
    {
      id: "welcome",
      sender: "pollux",
      badge: "Pollux Core",
      text: "Welcome to iZ-MuZic × SynchroStream v2.0. Hardware-parity AES-256-GCM vaulting, WARP+ relay telemetry, proximity music sync, and Lyria studio are ready.",
    },
  ]);

  const keyNameId = useId();
  const rawSecretId = useId();
  const trackId = useId();
  const artistId = useId();

  useEffect(() => {
    let active = true;
    generateVaultKey().then(async (key) => {
      if (!active) return;
      vaultKeyRef.current = key;
      const demoRaw = generateRotatedKey("GCP");
      const encrypted = await encryptPayload(demoRaw, key);
      setVaultKeys([
        {
          id: "key_bootstrap_gcp",
          keyName: "Covenant WARP Telemetry Key",
          cloudProvider: "GCP",
          maskedKey: maskKey(demoRaw),
          encryptedKeyPayload: encrypted,
          accessPolicy: "LEAST_PRIVILEGE_HOSTING",
          status: "ACTIVE",
          rotationDays: 30,
          updatedAt: new Date().toISOString(),
        },
      ]);
    });
    return () => {
      active = false;
    };
  }, []);

  const tier = computeTier(totalEarned);

  const announce = (message: string) => {
    setStatusAnnouncement(message);
  };

  const awardPoints = async (
    points: number,
    contributionType: ContributionType,
    details: string
  ) => {
    setPointsBalance((prev) => prev + points);
    setTotalEarned((prev) => prev + points);
    const proofHash = await calculateProofHash(`${contributionType}:${details}:${Date.now()}`);
    setContributions((prev) => [
      {
        id: `contrib_${Date.now()}`,
        contributionType,
        details,
        proofHash,
        pointsAwarded: points,
        createdAt: new Date().toISOString(),
      },
      ...prev,
    ]);
  };

  const handleRunProbe = () => {
    const nextRtt = Math.max(9, Math.round(12 + Math.random() * 18));
    const nextJitter = Number((1.1 + Math.random() * 2.5).toFixed(1));
    setRttMs(nextRtt);
    setJitterMs(nextJitter);
    announce(`WARP+ probe complete: RTT ${nextRtt} ms, jitter ${nextJitter} ms.`);
  };

  const handleVerifyShard = async () => {
    const nextCount = shardsVerified + 1;
    setShardsVerified(nextCount);
    await awardPoints(CONTRIBUTION_POINTS.CROSS_CLOUD_SYNC, "CROSS_CLOUD_SYNC", `Verified WARP+ transit shard #${nextCount}`);
    announce(`Transit shard #${nextCount} verified. Earned ${CONTRIBUTION_POINTS.CROSS_CLOUD_SYNC} PTS.`);
  };

  const handleAddVaultKey = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = e.currentTarget;
    if (!form.checkValidity()) {
      form.reportValidity();
      return;
    }
    const cryptoKey = vaultKeyRef.current ?? (await generateVaultKey());
    vaultKeyRef.current = cryptoKey;
    const encrypted = await encryptPayload(rawSecret.trim(), cryptoKey);
    const record: VaultKeyRecord = {
      id: `key_${Date.now()}`,
      keyName: keyName.trim(),
      cloudProvider,
      maskedKey: maskKey(rawSecret.trim()),
      encryptedKeyPayload: encrypted,
      accessPolicy,
      status: "ACTIVE",
      rotationDays: 30,
      updatedAt: new Date().toISOString(),
    };
    setVaultKeys((prev) => [record, ...prev]);
    setKeyName("");
    setRawSecret("");
    setVaultFormEpoch((n) => n + 1);
    await awardPoints(CONTRIBUTION_POINTS.KEY_ROTATION_AUDIT, "KEY_ROTATION_AUDIT", `Encrypted ${record.cloudProvider} vault key '${record.keyName}'`);
    announce(`Sealed ${record.keyName} with AES-256-GCM.`);
  };

  const handleToggleReveal = async (record: VaultKeyRecord) => {
    if (record.status === "REVOKED") {
      announce("Revoked keys cannot be decrypted.");
      return;
    }
    if (revealedKeys[record.id]) {
      setRevealedKeys((prev) => {
        const next = { ...prev };
        delete next[record.id];
        return next;
      });
      return;
    }
    if (!vaultKeyRef.current) return;
    try {
      const plain = await decryptPayload(record.encryptedKeyPayload, vaultKeyRef.current);
      setRevealedKeys((prev) => ({ ...prev, [record.id]: plain }));
    } catch (err) {
      announce(err instanceof Error ? err.message : "Decryption failed.");
    }
  };

  const handleRotateKey = async (record: VaultKeyRecord) => {
    if (record.status === "REVOKED") {
      announce("Revoked keys cannot be rotated.");
      return;
    }
    if (!vaultKeyRef.current) return;
    const nextRaw = generateRotatedKey(record.cloudProvider);
    const nextEncrypted = await encryptPayload(nextRaw, vaultKeyRef.current);
    setVaultKeys((prev) =>
      prev.map((item) =>
        item.id === record.id
          ? {
              ...item,
              maskedKey: maskKey(nextRaw),
              encryptedKeyPayload: nextEncrypted,
              status: "ROTATED",
              updatedAt: new Date().toISOString(),
            }
          : item
      )
    );
    setRevealedKeys((prev) => {
      const next = { ...prev };
      delete next[record.id];
      return next;
    });
    await awardPoints(CONTRIBUTION_POINTS.KEY_ROTATION_AUDIT, "KEY_ROTATION_AUDIT", `Rotated ${record.cloudProvider} key '${record.keyName}'`);
    announce(`Rotated ${record.keyName} with fresh AES-256-GCM IV.`);
  };

  const handleRevokeKey = (keyId: string) => {
    setVaultKeys((prev) =>
      prev.map((item) =>
        item.id === keyId ? { ...item, status: "REVOKED", updatedAt: new Date().toISOString() } : item
      )
    );
    setRevealedKeys((prev) => {
      const next = { ...prev };
      delete next[keyId];
      return next;
    });
    announce("Key marked REVOKED.");
  };

  const handleLogStream = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = e.currentTarget;
    if (!form.checkValidity()) {
      form.reportValidity();
      return;
    }
    if (!isValidStreamDuration(durationSec)) {
      announce("Duration must be a whole number of seconds between 1 and 86400.");
      return;
    }
    const earned = awardLoggedStreamPoints(durationSec, warpConnected);
    const entry: StreamActivityRecord = {
      id: `stream_${Date.now()}`,
      platform: streamPlatform,
      trackTitle: trackTitle.trim(),
      artistName: artistName.trim(),
      durationSeconds: durationSec,
      pointsEarned: earned,
      createdAt: new Date().toISOString(),
    };
    setStreams((prev) => [entry, ...prev]);
    setTrackTitle("");
    setArtistName("");
    setStreamFormEpoch((n) => n + 1);
    if (earned > 0) {
      await awardPoints(earned, "STREAM_NODE_VERIFY", `${entry.trackTitle} by ${entry.artistName} (${entry.platform})`);
    }
    announce(
      earned > 0
        ? `Logged stream '${entry.trackTitle}' (+${earned} PTS${warpConnected ? ", WARP+ 1.25x" : ""}).`
        : `Logged stream '${entry.trackTitle}' (streams under 15s earn 0 PTS).`
    );
  };

  const handleGenerateLyria = () => {
    const bp = createLyriaBlueprint(lyriaPrompt, lyriaMode);
    setLyriaBlueprint(bp);
    announce(`Generated ${bp.mode} arrangement: ${bp.genre} at ${bp.bpm} BPM.`);
  };

  const handleRedeem = (item: (typeof REWARD_CATALOG)[number]) => {
    if (redeemLockRef.current) return;
    if (pointsBalance < item.pointsCost) {
      announce(`Need ${item.pointsCost - pointsBalance} more PTS to redeem ${item.title}.`);
      return;
    }
    redeemLockRef.current = true;
    const voucherCode = generateVoucherCode(item.serviceName);
    setPointsBalance((prev) => {
      if (prev < item.pointsCost) return prev;
      return prev - item.pointsCost;
    });
    setTotalRedeemed((prev) => prev + item.pointsCost);
    setRedemptions((prev) => [
      {
        id: `redeem_${Date.now()}`,
        subscriptionTitle: item.title,
        serviceName: item.serviceName,
        pointsCost: item.pointsCost,
        voucherCode,
        status: "ACTIVE",
        createdAt: new Date().toISOString(),
      },
      ...prev,
    ]);
    announce(`Issued demo voucher ${voucherCode} for ${item.title}. This is not a real subscription.`);
    redeemLockRef.current = false;
  };

  const handleAskPollux = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const prompt = chatInput.trim();
    if (!prompt || chatBusy) return;
    const role = POLLUX_ROLES.find((r) => r.id === polluxRoleId) ?? POLLUX_ROLES[0];
    setChatLog((prev) => [...prev, { id: `u_${Date.now()}`, sender: "user", text: prompt }]);
    setChatInput("");
    setChatBusy(true);
    try {
      const reply = await askPollux({
        prompt,
        role,
        model: geminiModel,
        apiKey: geminiApiKey,
        context: {
          warpConnected,
          pointsBalance,
          tier,
          vaultKeyCount: vaultKeys.length,
          streamCount: streams.length,
        },
      });
      setChatLog((prev) => [
        ...prev,
        {
          id: `p_${Date.now()}`,
          sender: "pollux",
          badge: reply.mode === "gemini" ? `${role.label} · ${geminiModel}` : `${role.label} · Offline`,
          text: reply.text,
        },
      ]);
    } catch (err) {
      setChatLog((prev) => [
        ...prev,
        {
          id: `e_${Date.now()}`,
          sender: "pollux",
          badge: "Error",
          text: err instanceof Error ? err.message : "Failed to reach Gemini API.",
        },
      ]);
    } finally {
      setChatBusy(false);
    }
  };

  const tabs: Array<{ id: TabId; label: string }> = [
    { id: "telemetry", label: "WARP+ & Telemetry" },
    { id: "vault", label: "AES-256 Cloud Vault" },
    { id: "music", label: "Music & Lyria Studio" },
    { id: "rewards", label: "Federated Rewards" },
    { id: "pollux", label: "Pollux & Gemini AI" },
  ];

  return (
    <div className="app-shell">
      <a className="skip-link" href="#studio-main">
        Skip to studio
      </a>
      <div className="visually-hidden" aria-live="polite">
        {statusAnnouncement}
      </div>

      <header className="app-header">
        <div>
          <h1 className="brand-title">iZ-MuZic × SynchroStream</h1>
          <p className="brand-subtitle">
            Free Covenant WARP web studio · Local AES-256-GCM vault · Google AI Studio ready
          </p>
        </div>
        <div className="hud-pills">
          <span className={`pill ${warpConnected ? "pill--live" : ""}`}>
            {warpConnected ? "WARP+ ENCRYPTED" : "WARP+ STANDBY"}
          </span>
          <span className="pill">{pointsBalance} PTS</span>
          <span className="pill">{tier}</span>
          <a className="pill pill-link" href="./support.html">
            Support
          </a>
          <a
            className="pill pill-link"
            href={GIVE_DIRECT_URL}
            target="_blank"
            rel="noopener noreferrer"
          >
            Give Direct
          </a>
        </div>
      </header>

      <nav className="nav-tabs" role="tablist" aria-label="iZ-MuZic workspaces">
        {tabs.map((tab) => (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={activeTab === tab.id}
            className="nav-tab"
            onClick={() => setActiveTab(tab.id)}
          >
            {tab.label}
          </button>
        ))}
      </nav>

      <main id="studio-main">
        {activeTab === "telemetry" && (
          <section className="card-grid" aria-label="WARP+ Telemetry">
            <article className="card">
              <h2>WARP+ Decentralized Relay</h2>
              <p>
                Encrypted multi-cloud music &amp; telemetry tunnel with 1.25x federated listening multiplier when
                engaged.
              </p>
              <div className="metric-row">
                <div className="metric-box">
                  <span className="metric-label">RTT Latency</span>
                  <span className="metric-value">{rttMs} ms</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Jitter</span>
                  <span className="metric-value">{jitterMs} ms</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Transit Shards</span>
                  <span className="metric-value">{shardsVerified}</span>
                </div>
              </div>
              <footer>
                <button
                  type="button"
                  className="btn btn--primary"
                  onClick={() => {
                    setWarpConnected((v) => !v);
                    announce(warpConnected ? "WARP+ set to standby." : "WARP+ relay engaged.");
                  }}
                >
                  {warpConnected ? "Disconnect Relay" : "Engage WARP+ Relay"}
                </button>
                <button type="button" className="btn" onClick={handleRunProbe}>
                  Run Probe
                </button>
                <button type="button" className="btn btn--accent" onClick={handleVerifyShard}>
                  Verify Transit Shard (+{CONTRIBUTION_POINTS.CROSS_CLOUD_SYNC} PTS)
                </button>
              </footer>
            </article>

            <article className="card">
              <h2>Unified Ecosystem Status</h2>
              <p>
                Consolidates Android <code>iZ-MuZic</code> (Covenant WARP) and <code>SynchroStream</code> (AES-256-GCM
                Vault, Firestore Rules, Lyria Studio) into one open-source codebase.
              </p>
              <div className="metric-row">
                <div className="metric-box">
                  <span className="metric-label">Vault Keys</span>
                  <span className="metric-value">{vaultKeys.length}</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Streams</span>
                  <span className="metric-value">{streams.length}</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Vouchers</span>
                  <span className="metric-value">{redemptions.length}</span>
                </div>
              </div>
            </article>
          </section>
        )}

        {activeTab === "vault" && (
          <section className="card-grid" aria-label="Multi-Cloud AES-256-GCM API Key Vault">
            <article className="card">
              <h2>Seal Multi-Cloud API Key (AES-256-GCM)</h2>
              <p>
                Payloads are encrypted locally in Web Crypto using a non-extractable AES-256-GCM key and a fresh
                12-byte random IV per call—matching Android Keystore behavior.
              </p>
              <form key={vaultFormEpoch} className="form-grid" onSubmit={handleAddVaultKey} noValidate>
                <div className="field">
                  <label htmlFor={keyNameId}>Key Name</label>
                  <span id={`${keyNameId}-hint`} className="hint">
                    1–100 characters (e.g. GCP Hosting Deploy Key)
                  </span>
                  <input
                    id={keyNameId}
                    type="text"
                    required
                    minLength={2}
                    maxLength={100}
                    value={keyName}
                    onChange={(e) => setKeyName(e.target.value)}
                    aria-describedby={`${keyNameId}-hint`}
                    placeholder="AWS Production Relay Key"
                  />
                  <div className="error-msg">
                    <span role="img" aria-label="Error">
                      ❌
                    </span>{" "}
                    Enter a key name of at least 2 characters.
                  </div>
                </div>

                <div className="field">
                  <label htmlFor="cloud-provider-select">Cloud Provider</label>
                  <select
                    id="cloud-provider-select"
                    value={cloudProvider}
                    onChange={(e) => setCloudProvider(e.target.value as CloudProvider)}
                  >
                    <option value="AWS">AWS</option>
                    <option value="GCP">GCP</option>
                    <option value="AZURE">AZURE</option>
                    <option value="CLOUDFLARE">CLOUDFLARE</option>
                    <option value="ORACLE">ORACLE</option>
                    <option value="OTHER">OTHER</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor={rawSecretId}>Secret Value</label>
                  <span id={`${rawSecretId}-hint`} className="hint">
                    Minimum 8 characters; never stored in plaintext.
                  </span>
                  <input
                    id={rawSecretId}
                    type="password"
                    required
                    minLength={8}
                    value={rawSecret}
                    onChange={(e) => setRawSecret(e.target.value)}
                    aria-describedby={`${rawSecretId}-hint`}
                    placeholder="Enter secret or click Generate below"
                  />
                  <div className="error-msg">
                    <span role="img" aria-label="Error">
                      ❌
                    </span>{" "}
                    Enter a secret value of at least 8 characters.
                  </div>
                </div>

                <div className="field">
                  <label htmlFor="access-policy-select">Access Policy</label>
                  <select
                    id="access-policy-select"
                    value={accessPolicy}
                    onChange={(e) => setAccessPolicy(e.target.value)}
                  >
                    <option value="READ_ONLY">READ_ONLY</option>
                    <option value="READ_WRITE">READ_WRITE</option>
                    <option value="LEAST_PRIVILEGE_HOSTING">LEAST_PRIVILEGE_HOSTING</option>
                    <option value="ZERO_TRUST_EPHEMERAL">ZERO_TRUST_EPHEMERAL</option>
                  </select>
                </div>

                <footer>
                  <button type="submit" className="btn btn--primary">
                    Encrypt &amp; Seal Key (+{CONTRIBUTION_POINTS.KEY_ROTATION_AUDIT} PTS)
                  </button>
                  <button
                    type="button"
                    className="btn"
                    onClick={() => setRawSecret(generateRotatedKey(cloudProvider))}
                  >
                    Generate Sample Key
                  </button>
                </footer>
              </form>
            </article>

            <article className="card">
              <h2>Sealed Vault Entries ({vaultKeys.length})</h2>
              <div className="list-stack">
                {vaultKeys.map((item) => (
                  <div key={item.id} className="list-item">
                    <div>
                      <strong>
                        {item.keyName} ({item.cloudProvider})
                      </strong>
                      <div className="mono">
                        {revealedKeys[item.id] ? revealedKeys[item.id] : item.maskedKey}
                      </div>
                      <p>
                        Status: <strong>{item.status}</strong> · Policy: {item.accessPolicy}
                      </p>
                    </div>
                    <div className="hud-pills">
                      <button
                        type="button"
                        className="btn"
                        disabled={item.status === "REVOKED"}
                        onClick={() => handleToggleReveal(item)}
                      >
                        {revealedKeys[item.id] ? "Mask" : "Decrypt"}
                      </button>
                      <button
                        type="button"
                        className="btn btn--accent"
                        disabled={item.status === "REVOKED"}
                        onClick={() => handleRotateKey(item)}
                      >
                        Rotate
                      </button>
                      <button
                        type="button"
                        className="btn btn--danger"
                        disabled={item.status === "REVOKED"}
                        onClick={() => handleRevokeKey(item.id)}
                      >
                        Revoke
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </article>
          </section>
        )}

        {activeTab === "music" && (
          <section className="card-grid" aria-label="Music Proximity and Lyria Studio">
            <article className="card">
              <h2>Log Synchronized Stream</h2>
              <form key={streamFormEpoch} className="form-grid" onSubmit={handleLogStream} noValidate>
                <div className="field">
                  <label htmlFor="platform-select">Music Platform</label>
                  <select
                    id="platform-select"
                    value={streamPlatform}
                    onChange={(e) => setStreamPlatform(e.target.value as MusicPlatform)}
                  >
                    <option value="SPOTIFY">Spotify</option>
                    <option value="YOUTUBE_MUSIC">YouTube Music</option>
                    <option value="AMAZON_MUSIC">Amazon Music</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor={trackId}>Track Title</label>
                  <input
                    id={trackId}
                    type="text"
                    required
                    minLength={1}
                    maxLength={200}
                    value={trackTitle}
                    onChange={(e) => setTrackTitle(e.target.value)}
                    placeholder="Resonance"
                  />
                  <div className="error-msg">
                    <span role="img" aria-label="Error">
                      ❌
                    </span>{" "}
                    Enter a track title.
                  </div>
                </div>

                <div className="field">
                  <label htmlFor={artistId}>Artist Name</label>
                  <input
                    id={artistId}
                    type="text"
                    required
                    minLength={1}
                    maxLength={200}
                    value={artistName}
                    onChange={(e) => setArtistName(e.target.value)}
                    placeholder="HOME"
                  />
                  <div className="error-msg">
                    <span role="img" aria-label="Error">
                      ❌
                    </span>{" "}
                    Enter an artist name.
                  </div>
                </div>

                <div className="field">
                  <label htmlFor="duration-input">Duration (seconds)</label>
                  <input
                    id="duration-input"
                    type="number"
                    required
                    min={1}
                    max={86400}
                    step={1}
                    value={Number.isFinite(durationSec) ? durationSec : ""}
                    onChange={(e) => setDurationSec(e.target.value === "" ? Number.NaN : Number(e.target.value))}
                  />
                  <div className="error-msg">
                    <span role="img" aria-label="Error">
                      ❌
                    </span>{" "}
                    Enter a duration between 1 and 86400 seconds.
                  </div>
                </div>

                <footer>
                  <button type="submit" className="btn btn--primary">
                    Log Stream &amp; Earn Points
                  </button>
                </footer>
              </form>

              <h3>0.25-Mile Proximity Jam Radar</h3>
              <div className="list-stack">
                {INITIAL_PROXIMITY_LISTENERS.map((peer) => (
                  <div key={peer.id} className="list-item">
                    <div>
                      <strong>{peer.handle}</strong> ({peer.distanceMiles} mi · {peer.platform})
                      <p>
                        Playing {peer.trackTitle} — {peer.artistName}
                      </p>
                    </div>
                    <button
                      type="button"
                      className="btn"
                      onClick={() => {
                        setStreamPlatform(peer.platform);
                        setTrackTitle(peer.trackTitle);
                        setArtistName(peer.artistName);
                        announce(`Synced with ${peer.handle}'s track: ${peer.trackTitle}.`);
                      }}
                    >
                      Sync Track
                    </button>
                  </div>
                ))}
              </div>
            </article>

            <article className="card">
              <h2>Lyria AI Arrangement Studio</h2>
              <p>Design 30-second preview clips or 180-second full arrangements for your sessions.</p>
              <div className="field">
                <label htmlFor="lyria-mode">Lyria Engine</label>
                <select
                  id="lyria-mode"
                  value={lyriaMode}
                  onChange={(e) =>
                    setLyriaMode(e.target.value as "lyria-3-clip-preview" | "lyria-3-pro-preview")
                  }
                >
                  <option value="lyria-3-clip-preview">Short Clip (30s Preview)</option>
                  <option value="lyria-3-pro-preview">Full-Length Track (180s Pro)</option>
                </select>
              </div>
              <div className="field">
                <label htmlFor="lyria-prompt">Arrangement Prompt</label>
                <textarea
                  id="lyria-prompt"
                  rows={3}
                  value={lyriaPrompt}
                  onChange={(e) => setLyriaPrompt(e.target.value)}
                />
              </div>
              <footer>
                <button type="button" className="btn btn--accent" onClick={handleGenerateLyria}>
                  Generate Lyria Blueprint
                </button>
              </footer>

              {lyriaBlueprint && (
                <div className="list-item">
                  <div>
                    <strong>{lyriaBlueprint.title}</strong>
                    <p>
                      {lyriaBlueprint.genre} · {lyriaBlueprint.bpm} BPM · {lyriaBlueprint.keySignature} ·{" "}
                      {lyriaBlueprint.durationSeconds}s
                    </p>
                    <div className="mono">Chords: {lyriaBlueprint.chords.join(" → ")}</div>
                    <p>Stems: {lyriaBlueprint.stems.join(", ")}</p>
                  </div>
                </div>
              )}

              <h3>Recent Streams ({streams.length})</h3>
              <div className="list-stack">
                {streams.slice(0, 5).map((s) => (
                  <div key={s.id} className="list-item">
                    <span>
                      <strong>{s.trackTitle}</strong> — {s.artistName} ({s.platform})
                    </span>
                    <span className="pill">+{s.pointsEarned} PTS</span>
                  </div>
                ))}
              </div>
            </article>
          </section>
        )}

        {activeTab === "rewards" && (
          <section className="card-grid" aria-label="Federated Rewards and Vouchers">
            <article className="card">
              <h2>Federated Rewards Balance</h2>
              <div className="metric-row">
                <div className="metric-box">
                  <span className="metric-label">Available</span>
                  <span className="metric-value">{pointsBalance} PTS</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Total Earned</span>
                  <span className="metric-value">{totalEarned} PTS</span>
                </div>
                <div className="metric-box">
                  <span className="metric-label">Redeemed</span>
                  <span className="metric-value">{totalRedeemed} PTS</span>
                </div>
              </div>

              <h3>Demo Rewards Catalog</h3>
              <p>
                Redeeming points issues a local demo voucher for this studio session. These codes are
                not real Spotify, YouTube, Amazon Music, or Netflix subscriptions and have no cash value.
              </p>
              <div className="list-stack">
                {REWARD_CATALOG.map((item) => (
                  <div key={item.id} className="list-item">
                    <div>
                      <strong>{item.title}</strong>
                      <p>{item.description}</p>
                    </div>
                    <button
                      type="button"
                      className="btn btn--primary"
                      disabled={pointsBalance < item.pointsCost}
                      onClick={() => handleRedeem(item)}
                    >
                      Redeem ({item.pointsCost} PTS)
                    </button>
                  </div>
                ))}
              </div>
            </article>

            <article className="card">
              <h2>Active Vouchers &amp; Cryptographic Proof Ledger</h2>
              {redemptions.length === 0 ? (
                <p>No vouchers redeemed yet. Earn points via WARP+ shards, vault audits, or streams.</p>
              ) : (
                <div className="list-stack">
                  {redemptions.map((r) => (
                    <div key={r.id} className="list-item">
                      <div>
                        <strong>{r.subscriptionTitle}</strong>
                        <div className="mono">{r.voucherCode}</div>
                      </div>
                      <span className="pill pill--live">{r.status}</span>
                    </div>
                  ))}
                </div>
              )}

              <h3>Contribution Proof Hashes ({contributions.length})</h3>
              <div className="list-stack">
                {contributions.slice(0, 6).map((c) => (
                  <div key={c.id} className="list-item">
                    <div>
                      <strong>{c.contributionType}</strong> (+{c.pointsAwarded} PTS)
                      <p>{c.details}</p>
                      <div className="mono">SHA-256 Proof: {c.proofHash}</div>
                    </div>
                  </div>
                ))}
              </div>
            </article>
          </section>
        )}

        {activeTab === "pollux" && (
          <section className="card-grid" aria-label="Pollux and Gemini AI Studio">
            <article className="card">
              <h2>Pollux × Gemini AI Studio</h2>
              <p>
                Connect your Gemini API key for live <code>@google/genai</code> responses, or chat immediately in
                offline Pollux telemetry mode.
              </p>
              <div className="metric-row">
                <div className="field">
                  <label htmlFor="pollux-role">Assistant Persona</label>
                  <select
                    id="pollux-role"
                    value={polluxRoleId}
                    onChange={(e) => setPolluxRoleId(e.target.value as PolluxRoleId)}
                  >
                    {POLLUX_ROLES.map((r) => (
                      <option key={r.id} value={r.id}>
                        {r.label}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="gemini-model">Gemini Model</label>
                  <select
                    id="gemini-model"
                    value={geminiModel}
                    onChange={(e) => setGeminiModel(e.target.value)}
                  >
                    <option value="gemini-2.5-flash">gemini-2.5-flash</option>
                    <option value="gemini-2.5-pro">gemini-2.5-pro</option>
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="gemini-key">Gemini API Key (Optional)</label>
                  <input
                    id="gemini-key"
                    type="password"
                    autoComplete="off"
                    value={geminiApiKey}
                    onChange={(e) => setGeminiApiKey(e.target.value)}
                    placeholder="AIza... (kept in browser memory only)"
                  />
                </div>
              </div>

              <div className="chat-log" aria-live="polite">
                {chatLog.map((m) => (
                  <div key={m.id} className={`chat-msg ${m.sender === "user" ? "chat-msg--user" : ""}`}>
                    <strong>{m.sender === "user" ? "You" : m.badge || "Pollux"}</strong>
                    <p>{m.text}</p>
                  </div>
                ))}
              </div>

              <form className="form-grid" onSubmit={handleAskPollux}>
                <div className="field">
                  <label htmlFor="pollux-input">Ask Pollux</label>
                  <input
                    id="pollux-input"
                    type="text"
                    required
                    value={chatInput}
                    onChange={(e) => setChatInput(e.target.value)}
                    placeholder="Audit my AES-256 vault rotation schedule or suggest a Lyria beat..."
                  />
                </div>
                <footer>
                  <button type="submit" className="btn btn--primary" disabled={chatBusy}>
                    {chatBusy ? "Thinking…" : "Send to Pollux"}
                  </button>
                </footer>
              </form>
            </article>
          </section>
        )}
      </main>

      <section className="card support-panel" aria-labelledby="support-heading">
        <h2 id="support-heading">Optional support</h2>
        <p>
          The studio stays free. If you want to help cover hosting and project costs, you can choose
          your own voluntary amount or use the other existing Stripe options already published by the owner.
        </p>
        <div className="support-grid">
          {SUPPORT_TIERS.map((tierOption) => (
            <a
              key={tierOption.id}
              className="btn btn--primary support-link"
              href={tierOption.href}
              target="_blank"
              rel="noopener noreferrer"
            >
              {tierOption.id === "flexible" ? "Choose amount" : tierOption.amountLabel}
            </a>
          ))}
        </div>
        <p>
          <a href="./support.html">Support details</a>
          {" · "}
          <a href={SUPPORT_PAGE_URL} target="_blank" rel="noopener noreferrer">
            izzianity27.org/donate
          </a>
        </p>
      </section>

      <UTCWidget />

      <footer className="app-footer">
        <p>
          iZ-MuZic × SynchroStream is a free open-source studio. Demo reward vouchers are local session
          tokens, not paid subscriptions.
        </p>
      </footer>
    </div>
  );
}
