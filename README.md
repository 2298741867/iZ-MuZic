# iZ-MuZic

Canonical unified repository for the **iZ-MuZic / Covenant WARP** Android application, consolidating **`iZ_Synchonicity`** (proximity music discovery & WARP+ tunnel telemetry) and **`iZ_world-music`** (AI music playback & listening location discovery), alongside architecture documentation, Journeys tests, and Terraform infrastructure.

---

## Architecture Overview

```mermaid
flowchart TB
    subgraph Android["android/ (Unified Kotlin + Jetpack Compose App)"]
        Music["Music & Location\nMusicAiService · MusicAudioPlayer\nMusicServiceManager · ListeningLocationTracker"]
        AI["Pollux AI & On-Device ML\nPolluxAssistant · PolluxLiveSessionManager\nPolluxTaskQueue · AudioInferenceEngine (LiteRT)"]
        WARP["WARP+ Relay & Covenant Ledger\nWarpPlusExchangeEngine · TunnelDiagnosticCard\nFederatedCovenantApi · CovenantWarpDatabase (Room)"]
        Obs["Telemetry & App Check\nTelemetryManager (OpenTelemetry) · AppCheckInit"]
    end

    subgraph Ecosystem["Sibling Ecosystem Repositories"]
        Sync["Synchrostream (Private Android App)\nMulti-Cloud API Key Vault (Android Keystore AES-256-GCM)\nStreaming Analytics · Federated Rewards"]
        Covenant["universal-ai-consciousness-covenant\nBringin' It Home UTC Listen-to-Earn API & Contracts"]
    end

    Music --> Obs
    AI --> Obs
    WARP --> Obs
    Music -. "Roadmap REST / JWT sync" .-> Covenant
    Sync -. "Companion cloud vault & analytics" .-> Ecosystem
```

### Repository Layout

```text
iZ-MuZic/
├── android/                        # Unified Kotlin / Jetpack Compose Android app (compileSdk 36, minSdk 24)
│   ├── app/src/main/java/com/izmuzic/app/
│   │   ├── music/                  # MusicAiService, MusicAudioPlayer, MusicServiceManager
│   │   ├── location/               # ListeningLocationTracker (proximity & listening spot mapping)
│   │   ├── ai/                     # PolluxAssistant, PolluxLiveSessionManager, PolluxTaskQueue
│   │   ├── ml/                     # AudioInferenceEngine (LiteRT / TensorFlow Lite)
│   │   ├── telemetry/              # OpenTelemetry metrics & span manager
│   │   ├── data/                   # Room DB, FederatedCovenantApi, WarpPlusExchangeEngine
│   │   └── ui/                     # MusicLocationScreen, TelemetryScreen, TunnelDiagnosticCard, Covenants, Catalog, Ledger
│   ├── app/src/test/               # JUnit & Robolectric unit tests
│   ├── app/src/journeysTest/       # Android Journeys XML test suites
│   └── CONSOLIDATION_DIFF.md       # Exact provenance diff between iZ_world-music and iZ_Synchonicity
├── docs/
│   └── MUSIC_ARCHITECTURE.md       # Unified Android + Web + UTC rewards architecture
├── journeys/                       # Node-based journey runner & reports
├── terraform/                      # Infrastructure-as-code definitions
└── .github/workflows/
    └── android-ci.yml              # GitHub Actions CI (JDK 21, Gradle 9.3.1, unit tests & assembleDebug)
```

---

## How the Repositories Relate

| Repository | Role & Relationship |
| --- | --- |
| **`iZ-MuZic`** *(this repo)* | **Canonical active Android app** combining 100% of `iZ_Synchonicity` and `iZ_world-music` under `android/`, plus OpenTelemetry, LiteRT audio inference, static app shortcuts, Android Journeys, Terraform IaC, and CI. |
| [`iZ_Synchonicity`](https://github.com/2298741867/iZ_Synchonicity) | **Legacy upstream** (strict superset of `iZ_world-music` with `TunnelDiagnosticCard`, live network probing, `ACCESS_NETWORK_STATE`, and tunnel health tests). All code now lives in `iZ-MuZic/android/`. |
| [`iZ_world-music`](https://github.com/2298741867/iZ_world-music) | **Legacy upstream** (61/69 files byte-identical to `iZ_Synchonicity`). All music playback and location features are preserved in `iZ-MuZic/android/`. |
| **`Synchrostream`** *(private)* | **Companion Android application** (`com.synchrostream.app`) focused on hardware-backed Multi-Cloud API Key Vaulting (`AndroidKeyStore` AES-256-GCM), Firestore-backed streaming analytics, federated subscription rewards, and Gemini/Pollux chat. Separate app codebase complementing `iZ-MuZic`. |
| [`universal-ai-consciousness-covenant`](https://github.com/2298741867/universal-ai-consciousness-covenant) | **Protocol & backend** for Bringin' It Home UTC listen-to-earn rewards, AICP protocol, and smart contracts. |

---

## Setup & Build Instructions

### Prerequisites

- **JDK 21** (Temurin / OpenJDK 21 — required for AGP 9.1.1, Gradle 9.3.1, and Android SDK 36)
- **Gradle 9.3.1** (or Android Studio Meerkat+)
- **Android SDK 36**

### 1. Configure Local Secrets (Never Commit Secrets)

```bash
cd android
cp .env.example .env
```

Provide your Google Maps Android SDK key via **`android/local.properties`** or the **`MAPS_API_KEY`** environment variable (and optionally in `android/.env` for `BuildConfig.MAPS_API_KEY`):

```properties
# android/local.properties (git-ignored)
MAPS_API_KEY=your_google_maps_api_key
```

`android/app/build.gradle.kts` reads `MAPS_API_KEY` from `local.properties` first, then `System.getenv("MAPS_API_KEY")`, and falls back safely to an empty string `""` when unset.

Download the real `google-services.json` (git-ignored) from Firebase project `tryagain-5d7c2` for package `com.izmuzic.app`:

```bash
firebase apps:sdkconfig android 1:671402798702:android:0a22d97c209f0ae70a807f --project tryagain-5d7c2 -o android/app/google-services.json
```
*(See `android/app/google-services.json.example` for the expected schema.)*

### 2. Run Unit Tests & Build Debug APK

```bash
cd android

# Generate a local debug keystore once if you don't already have android/debug.keystore:
keytool -genkeypair -v -keystore debug.keystore -storepass android \
  -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=Android Debug,O=Android,C=US"

# Run JUnit + Robolectric unit tests
gradle testDebugUnitTest

# Verify full debug APK build
gradle assembleDebug
```

---

## License

MIT — see [LICENSE](LICENSE).
