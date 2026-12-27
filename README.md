# iZ-MuZic × SynchroStream (v2.0)

Canonical public unified repository for **iZ-MuZic / Covenant WARP** and **SynchroStream** — combining proximity music discovery, WARP+ tunnel telemetry, hardware-backed Multi-Cloud AES-256-GCM API Key Vaulting (`AndroidKeyStore`), Firestore-backed streaming analytics, federated subscription rewards, Lyria AI music studio, Pollux & Gemini AI assistants, and a **Google AI Studio-ready React + TypeScript Web Companion (`web/`)**.

---

## Architecture Overview

```mermaid
flowchart TB
    subgraph Android["android/ (Unified Kotlin + Jetpack Compose App v2.0.0)"]
        Music["Music & Location\nMusicAiService · MusicAudioPlayer\nMusicServiceManager · ListeningLocationTracker"]
        Synchro["SynchroStream Hub (com.synchrostream.app)\nCryptoUtils (AES-256-GCM AndroidKeyStore) · CloudVaultScreen\nStreamingAnalyticsScreen · FederatedRewardsScreen · MusicStudioScreen (Lyria)\nGeminiChatScreen · PolluxChatScreen"]
        AI["Pollux AI & On-Device ML\nPolluxAssistant · PolluxLiveSessionManager\nPolluxTaskQueue · AudioInferenceEngine (LiteRT)"]
        WARP["WARP+ Relay & Covenant Ledger\nWarpPlusExchangeEngine · TunnelDiagnosticCard\nFederatedCovenantApi · CovenantWarpDatabase (Room)"]
        Obs["Telemetry & App Check\nTelemetryManager (OpenTelemetry) · AppCheckInit"]
    end

    subgraph Web["web/ (Google AI Studio Web Companion)"]
        WebApp["React 19 + Vite + TypeScript + @google/genai\nWeb Crypto AES-256-GCM Vault · WARP+ Relay\n0.25-mi Proximity Radar · Lyria Studio · Pollux AI"]
    end

    subgraph Cloud["Firebase & Terraform"]
        Rules["firestore.rules + firestore.test.js\nOwner-Scoped Zero-Trust Schema Validation"]
        TF["terraform/ · firebase.json"]
    end

    Music --> Obs
    Synchro --> Rules
    AI --> Obs
    WARP --> Obs
    WebApp --> Rules
```

### Repository Layout

```text
iZ-MuZic/
├── android/                        # Unified Kotlin / Jetpack Compose Android app v2.0.0 (compileSdk 36, minSdk 24)
│   ├── app/src/main/java/
│   │   ├── com/izmuzic/app/        # Covenant WARP, Music/Location, Pollux Live, LiteRT, OpenTelemetry, Room DB
│   │   └── com/synchrostream/app/  # AES-256-GCM Keystore Vault, Streaming Analytics, Federated Rewards, Lyria & Gemini Chat
│   ├── app/src/test/               # JUnit, Robolectric, CryptoUtilsTest, VaultAndVoucherUnitTest, ApiKeyRepositoryRuleTest
│   └── app/src/journeysTest/       # Android Journeys XML test suites
├── web/                            # Google AI Studio-ready React 19 + Vite + TypeScript + @google/genai Web Studio
│   ├── src/lib/                    # Web Crypto AES-256-GCM vaultCrypto.ts, rewardsEngine.ts, polluxService.ts
│   ├── tests/                      # Vitest unit tests (AES-256-GCM parity, rewards, Lyria, Pollux)
│   └── metadata.json               # AI Studio applet metadata
├── AI_STUDIO_PROMPT.md             # One-paste Google AI Studio Build prompt
├── firestore.rules                 # Zero-trust owner-scoped Firestore security rules
├── firestore.test.js               # Node rules unit test suite
├── firebase.json                   # Unified Firestore + Web Hosting + Emulators config
├── journeys/                       # Node-based journey verifier & OTLP report
├── terraform/                      # Infrastructure-as-code definitions
└── .github/workflows/
    └── android-ci.yml              # Unified CI: Android Build & Tests + Web Build & Vitest + Journeys + Terraform
```

---

## Consolidated Upstream Projects

| Repository | Status |
| --- | --- |
| **`iZ-MuZic`** *(this repo, public)* | **Canonical unified Android + Web repository** containing 100% of `iZ_Synchonicity`, `iZ_world-music`, and `Synchrostream`, plus the AI Studio web companion (`web/`). |
| `Synchrostream` | Consolidated into `android/app/src/main/java/com/synchrostream/app/`, `android/app/src/test/java/com/synchrostream/app/`, `firestore.rules`, and `web/`. |
| [`iZ_Synchonicity`](https://github.com/2298741867/iZ_Synchonicity) | Archived — consolidated into `android/`. |
| [`iZ_world-music`](https://github.com/2298741867/iZ_world-music) | Archived — consolidated into `android/`. |
| [`universal-ai-consciousness-covenant`](https://github.com/2298741867/universal-ai-consciousness-covenant) | Sibling protocol & smart-contract monorepo (`$UTC` & AICP). |

---

## Quick Start

### 1. Web Companion Studio (Local or Google AI Studio)

```bash
cd web
npm install
npm run build
npm test
npm run dev
```

To open or remix in **Google AI Studio Build** (`https://aistudio.google.com/apps`), import `web/` or paste [AI_STUDIO_PROMPT.md](AI_STUDIO_PROMPT.md).

Public studio: [https://2298741867.github.io/iZ-MuZic/](https://2298741867.github.io/iZ-MuZic/). Optional voluntary support links are listed at [support.html](https://2298741867.github.io/iZ-MuZic/support.html) and [izzianity27.org/donate](https://izzianity27.org/donate).

### 2. Android App (JDK 21 + Gradle 9.3.1 + Android SDK 36)

```bash
cd android
cp .env.example .env

# Generate a local debug keystore once if needed:
keytool -genkeypair -v -keystore debug.keystore -storepass android \
  -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=Android Debug,O=Android,C=US"

gradle testDebugUnitTest assembleDebug
```

### 3. Journeys & Terraform Checks

```bash
node journeys/run-journeys.mjs
terraform fmt -check -recursive terraform
```

---

## License

MIT — see [LICENSE](LICENSE).
