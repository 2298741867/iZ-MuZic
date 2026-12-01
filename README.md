# iZ-MuZic

Unified repository consolidating **`iZ_Synchonicity`** (Synchronicity proximity music & WARP+ telemetry) and **`iZ_world-music`** (AI music playback & listening location discovery) alongside the roadmap for the **Synchrostream** web app and **`universal-ai-consciousness-covenant`** UTC rewards integration.

---

## Repository Structure

```text
iZ-MuZic/
├── android/                        # Unified Kotlin / Jetpack Compose app (iZ_Synchonicity + iZ_world-music)
│   ├── app/src/main/java/com/example/
│   │   ├── music/                  # MusicAiService, MusicAudioPlayer, MusicServiceManager
│   │   ├── location/               # ListeningLocationTracker (proximity & listening spot mapping)
│   │   ├── ai/                     # PolluxAssistant, PolluxLiveSessionManager, PolluxTaskQueue
│   │   ├── data/                   # Room DB, FederatedCovenantApi, WarpPlusExchangeEngine
│   │   └── ui/                     # MusicLocationScreen, TelemetryScreen, TunnelDiagnosticCard, Covenants, Catalog, Ledger
│   ├── app/src/test/               # Robolectric & JUnit test suites
│   ├── CONSOLIDATION_DIFF.md       # Exact provenance & diff between iZ_world-music and iZ_Synchonicity
│   └── README.md                   # Android build & configuration guide
├── docs/
│   └── MUSIC_ARCHITECTURE.md       # Unified Android + Web + Bringin' It Home UTC rewards architecture
├── .github/workflows/
│   └── android-ci.yml              # CI workflow for Android unit tests
├── .gitignore
├── LICENSE                         # MIT License
└── README.md
```

---

## Why `iZ_Synchonicity` and `iZ_world-music` Were Merged

A byte-level audit confirmed that **61 of 69 files** in `iZ_world-music` were identical to `iZ_Synchonicity` (same `applicationId`, Gradle config, Room schema, music player, AI assistant, and screens), while `iZ_Synchonicity` was a **strict superset** adding:

1. `TunnelDiagnosticCard.kt` & live tunnel health probing (`runTunnelDiagnosticProbe`)
2. `TunnelHealthStatus` (`OPTIMAL` / `DEGRADED` / `STANDBY`) and extended `TunnelTelemetry` metrics (jitter, MTU, handshake age, uptime, DNS zero-leak verification)
3. `ACCESS_NETWORK_STATE` + live `ConnectivityManager` transport snapshot
4. `firestore_database_id` in `firebase_applet_config.xml`
5. Additional Robolectric unit test coverage for tunnel health states

Maintaining both inside `iZ-MuZic/android/` eliminates duplicate maintenance while preserving 100% of both codebases.

---

## Quick Start (Android App)

1. Navigate to the Android module:
   ```bash
   cd android
   ```
2. Copy the environment template and supply your keys locally (never commit `.env`):
   ```bash
   cp .env.example .env
   ```
3. Open `iZ-MuZic/android` in **Android Studio** (or run with Gradle JDK 17+):
   ```bash
   gradle testDebugUnitTest
   ```

---

## Related Repositories

- [`universal-ai-consciousness-covenant`](https://github.com/2298741867/universal-ai-consciousness-covenant) — Bringin' It Home UTC listen-to-earn backend API, AICP protocol, and smart contracts.
- Legacy Android repos ready to archive after pushing this unified repo: `iZ_Synchonicity` and `iZ_world-music`.

## License

MIT — see [LICENSE](LICENSE).
