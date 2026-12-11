# iZ-MuZic Unified Architecture

`iZ-MuZic` brings together three layers into a single coordinated ecosystem:

```mermaid
flowchart TB
    A["android/ (Kotlin + Jetpack Compose)\nMerged iZ_Synchonicity + iZ_world-music"] --> B["Music & Location Layer\nMusicAiService, MusicAudioPlayer,\nMusicServiceManager, ListeningLocationTracker"]
    A --> C["AI & Telemetry Layer\nPolluxAssistant, PolluxLiveSessionManager,\nTunnelDiagnosticCard, WarpPlusExchangeEngine"]
    D["web/ (Planned Synchrostream Web Client)"] --> E["universal-ai-consciousness-covenant\nBringin' It Home API (/tracks, /listen/*, /me/ledger)"]
    B -. "Future REST / JWT integration" .-> E
```

## Module Breakdown

1. **`android/` (Unified Mobile Client — Available Now)**
   - **Music AI & Playback:** `MusicAiService.kt`, `MusicAudioPlayer.kt`, `MusicServiceManager.kt`
   - **Proximity & Location Discovery:** `ListeningLocationTracker.kt`, `MusicLocationScreen.kt`
   - **Voice & Multimodal AI Copilot:** `PolluxAssistant.kt`, `PolluxLiveSessionManager.kt`, `PolluxTaskQueue.kt`
   - **WARP+ Relay & Covenant Ledger:** `WarpPlusExchangeEngine.kt`, `TunnelDiagnosticCard.kt`, `FederatedCovenantApi.kt`, `CovenantWarpDatabase.kt`
2. **`web/` (Next Milestone — Synchrostream Web App)**
   - Planned shared web UI consuming the Bringin' It Home API (`/auth/*`, `/tracks`, `/tracks/:id/listen/*`, `/me/balance`, `/me/ledger`) from `universal-ai-consciousness-covenant`.
3. **Recommended Next Android Cleanup**
   - Migrate `namespace = "com.izmuzic.app"` in `android/app/build.gradle.kts` to a dedicated package namespace (e.g., `com.izzianity.izmuzic`) once ready to publish on Google Play.
   - Replace placeholder `MAPS_API_KEY` via `.env` / Secrets Gradle Plugin rather than default manifest placeholders.
