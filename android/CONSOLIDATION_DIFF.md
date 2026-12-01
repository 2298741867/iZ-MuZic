# Consolidation Provenance: `iZ_world-music` + `iZ_Synchonicity` → `iZ-MuZic/android`

This document records the verified file-by-file comparison performed on **2026-12-01** when merging `2298741867/iZ_world-music` (69 files) and `2298741867/iZ_Synchonicity` (70 files) into `iZ-MuZic/android/`.

## Summary

- **Identical files across both repos:** 61 / 69 files (100% byte-for-byte identical, including all music modules: `MusicAiService.kt`, `MusicAudioPlayer.kt`, `MusicServiceManager.kt`, `ListeningLocationTracker.kt`, `MusicLocationScreen.kt`, and all Pollux AI / Covenant / Room DB files).
- **Files unique to `iZ_world-music`:** 0 files.
- **Files unique to `iZ_Synchonicity` (1 file, included):**
  - `app/src/main/java/com/example/ui/components/TunnelDiagnosticCard.kt`
- **Modified files in `iZ_Synchonicity` (8 files, all strictly additive over `iZ_world-music`, all included):**
  1. `app/src/main/AndroidManifest.xml` — adds `android.permission.ACCESS_NETWORK_STATE`
  2. `app/src/main/java/com/example/MainActivity.kt` — wires `onRunTunnelDiagnostic = viewModel::runTunnelDiagnosticProbe`
  3. `app/src/main/java/com/example/data/model/ProtocolModels.kt` — adds `TunnelHealthStatus` enum and extended `TunnelTelemetry` properties (`jitterMs`, `handshakeAgeSec`, `sessionUptimeSec`, `mtuBytes`, `transportLabel`, `hasValidatedNetwork`, `dnsZeroLeakVerified`, `lastProbeTimestampMs`, `isProbing`, `healthStatus`)
  4. `app/src/main/java/com/example/ui/ProtocolViewModel.kt` — adds `readNetworkTransportSnapshot()` and `runTunnelDiagnosticProbe()`
  5. `app/src/main/java/com/example/ui/screens/TelemetryScreen.kt` — renders `TunnelDiagnosticCard`
  6. `app/src/main/res/values/firebase_applet_config.xml` — adds `firestore_database_id`
  7. `app/src/main/res/values/strings.xml` — adds 9 `diagnostic_*` UI string resources
  8. `app/src/test/java/com/example/ExampleRobolectricTest.kt` — adds unit test for `TunnelHealthStatus` (`OPTIMAL` / `DEGRADED` / `STANDBY`)

## Result

Zero code from `iZ_world-music` was dropped, and all enhancements from `iZ_Synchonicity` are preserved in one canonical Android module. Both legacy repositories can safely be archived with a pointer to `2298741867/iZ-MuZic`.
