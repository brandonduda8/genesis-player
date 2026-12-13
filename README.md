# Aurum

[![player-gate](https://github.com/brandonduda8/genesis-player/actions/workflows/gate.yml/badge.svg?branch=main)](https://github.com/brandonduda8/genesis-player/actions/workflows/gate.yml)
[![catalog-validate](https://github.com/brandonduda8/genesis-player/actions/workflows/catalog-validate.yml/badge.svg?branch=main)](https://github.com/brandonduda8/genesis-player/actions/workflows/catalog-validate.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

A native Android music player in Kotlin and Jetpack Compose: always-on
foreground playback with genuine system DSP (BassBoost, multi-band Equalizer,
LoudnessEnhancer) and Apollo recommendations. A personal project, built for
its author's own listening. Ember/Genesis palette: ash black, ember
orange, phoenix gold.

The app ships as **Aurum**; the repository and package
(`com.apexforge.genesisplayer`) keep the original Genesis Player name.

## What it is

- **Media3 ExoPlayer + MediaSessionService** — playback continues with the app
  backgrounded and the screen off (foreground `mediaPlayback` service).
- **Real audio effects** — `android.media.audiofx` BassBoost, Equalizer (with
  device presets + per-band control), and LoudnessEnhancer attached to the
  player's live audio session. Persisted across restarts.
- **Library** — 443 tracks across 14 playlists in the bundled catalog (counted
  2026-11-05 from `android/app/src/main/assets/tracks.json`): 381 with a direct
  Audius stream URL and 62 SoundCloud tracks (ids start with `sc_`) resolved to
  signed streams at play time via the SoundCloud adapter (stream-only, nothing
  ripped or stored; see SOUNDCLOUD_ADAPTER.md). Stream availability varies and is not asserted
  here; the remote catalog carries a `verified_206` flag, and `tools/catalog_validate.py` checks the catalog's
  structure.
- **For You (Apollo v1)** — 8 curated underground picks, each with a
  plain-language why-reason. On-device play/skip/completion counters are
  recorded; the full learning re-rank loop is v2.
- **Controls** — queue, shuffle, repeat (off/all/one), next/previous with
  skip bookkeeping, seek, notification + lock-screen + headset controls,
  audio-focus handling (pauses on calls), noisy-output handling.

## Verification gate

`.github/workflows/gate.yml` runs on every push to `main`. The hard gate:

1. APK builds and installs on an API-34 emulator
2. Headless playback starts via the DEBUG-only test hook
   (`am start ... -a com.apexforge.genesisplayer.TEST_PLAY`)
3. MediaSession reaches PLAYING and **position advances** (audio pipeline
   proven rendering through a live Audius stream)
4. BassBoost + Equalizer attach (log proof)
5. App backgrounded + screen off — position **keeps advancing**
6. No crash / no ANR

The test hook is DEBUG-only and activity-driven (API-34 foreground-service
exemption safe). Release builds ignore it.

**Stack:** Kotlin, Jetpack Compose (BOM 2024.10), Media3 ExoPlayer +
MediaSessionService, `android.media.audiofx`. minSdk 26, targetSdk 34.

## Apollo server TLS

The app talks to Apollo (chat, drops, history, and the ratings receiver) at
`https://zane-box-1.tail63e556.ts.net:18801` using Android's **default** TLS
trust store and hostname checks. There is no "accept any certificate" code, so
the server must present a publicly trusted certificate for its `*.ts.net` name.

Tailscale issues one for free (Let's Encrypt, trusted by Android):

1. In the Tailscale admin console, under DNS, turn on MagicDNS and HTTPS Certificates.
2. On the Apollo machine, run:
   `sudo tailscale cert zane-box-1.tail63e556.ts.net`
   and point the server at the `.crt` / `.key` it writes, **or** let Tailscale
   terminate TLS for you with `sudo tailscale serve --bg --https=18801 http://127.0.0.1:<apollo-port>`
   (serve fetches and renews the same Let's Encrypt cert automatically).
3. Always connect by the `https://<machine>.<tailnet>.ts.net` name, never a bare
   `100.x.y.z` address (the cert is issued for the name).

If the cert is missing or untrusted, calls fail closed: Apollo features fall
back to cached/public data, ratings stay queued on-device and retry later, and
logcat shows `TLS rejected ... server needs a trusted cert`. Nothing crashes.

For a server that cannot get a public cert, pin it instead of trusting
everything: add a `<domain-config>` with a `<pin-set>` (SHA-256 of the server's
public key) to `res/xml/network_security_config.xml`. Never reintroduce a custom
`X509TrustManager`; `NoTrustAllTlsTest` fails the build if one appears.

## Build

```bash
cd android
gradle assembleDebug --no-daemon
```

No Gradle wrapper is committed; CI downloads Gradle 8.7 and runs it with
`--no-daemon`. The author's own build sandbox cannot run the Gradle daemon
(loopback sockets are intercepted), so CI builds are the source of truth.

## Tests

| What | Where | Runs on |
|---|---|---|
| JVM unit tests (EQ math, queue planner, crossfade math, energy rules) | `android/app/src/test/` | `unit-tests.yml`: pull requests to `main` (`gradle testDebugUnitTest`) |
| Instrumented tests (7 classes: queue planning and tap pipeline, shuffle, tap latency, Apollo, golden screens, and more) | `android/app/src/androidTest/` | `android-tests.yml`: pull requests to `main` |
| End-to-end playback gate on an API-34 emulator | `.github/workflows/gate.yml` | every push to `main` |
| Catalog validator self-test + catalog check | `tools/catalog_validate.py` | `catalog-validate.yml`: catalog changes |

```bash
cd android && gradle testDebugUnitTest --no-daemon
```

The emulator gate tests against a pinned copy of the catalog, so changes to the live
catalog in `genesis-catalog` don't break the build.

## Catalog validation

`tools/catalog_validate.py` is a stdlib-only, deterministic checker for the bundled catalog (no network, no stream probes):

```
python3 tools/catalog_validate.py selftest
python3 tools/catalog_validate.py bundled android/app/src/main/assets/tracks.json
```

It checks for duplicate track ids, playlist references to missing tracks, malformed stream URLs, missing artist or title, and duplicate normalized artist+title pairs (optionally allowlisted with `--allowlist FILE`). The `catalog-validate` workflow runs the self-test as a hard gate and the catalog check in report-only mode until the duplicate cleanup lands.

## License

Code is released under the [MIT License](LICENSE). Tracks are streamed from
their original sources at play time; no audio is bundled in this repo.
