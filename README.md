# Apup — Application Updater for Amlogic p291

Apup is a small updater app for **one machine only**: the Amlogic p291 TV box.
It is the companion updater for the [youtv](https://github.com/patrickbuhagiar24/youtv)
project (Youtv) and the [moko](https://github.com/patrickbuhagiar24/moko)
project (modified Kodi), both built for this device. Neither app updates
itself, so Apup does that job from the outside: it checks each nightly
release, downloads the new APK, verifies it, then opens the Android
installer automatically. Apup can also update itself from this
repository's nightly release.

This project is intentionally **English only**.

## The machine

| Item | Value |
| --- | --- |
| Manufacturer / Model / Device / Board | Amlogic / p291 / p291 / p291 |
| SoC | Amlogic S905 series, Cortex-A53 (4 cores) |
| Android | 9 (API 28) |
| ABI | `armeabi-v7a` (32-bit; no arm64 on this box) |
| RAM / Flash | 1 GB / 8 GB |
| Screen | 720x1280, modes up to 1280x720@60 |

Because of those limits the whole project is built for this device and nothing
else:

- `minSdk 28` / `targetSdk 28` (API 28 is intentional, like in youtv),
  a single `armeabi-v7a` APK, no splits, no Google services.
- A runtime device gate (`DeviceGate`) refuses the update flow unless the
  device reports model/device/board `p291` and the `armeabi-v7a` ABI.
- Plain Java 8, one activity, no AppCompat and no Kotlin. The only AndroidX
  dependency is `androidx.core:core:1.9.0` for `FileProvider` (the same
  version youtv pins), so the APK stays tiny and fast on 1 GB of RAM.
- The UI is made for a TV remote: large text, tall buttons, and a clear
  focused state.

## What it updates

| Card | Application ID | Update source |
| --- | --- | --- |
| Youtv | `org.smarttube.stable` | `patrickbuhagiar24/youtv` release `nightly` |
| Moko | `org.xbmc.kodi` | `patrickbuhagiar24/moko` release `nightly` |
| Apup (this app) | `com.patrickbuhagiar24.apup` | `patrickbuhagiar24/apup` release `nightly` |

## The update pattern

1. **Nightly release as the update source.** Every CI build on the default
   branch rewrites a rolling GitHub release called `nightly`. It holds one
   APK plus a 2-field `update.json` manifest (`versionCode`, `sha256`).
   Everything else is fixed per target in Apup (applicationId, APK file
   name) or read from the downloaded APK itself (package, minSdk, ABIs).
   Older nightly manifests with extra fields are still accepted: the
   extra fields are ignored, except an optional `versionName` that is
   used only for display when present.
2. **Monotonic versionCode.** youtv CI builds `2492 + run_number`, this
   project builds `1000 + run_number`, so a new build can always be
   installed over the previous one. The version name gets a
   `-nightly-<run_number>` suffix.
3. **Check.** Apup fetches `update.json` from the nightly release, validates
   it (positive `versionCode`, 64-char hex SHA-256), then
   compares its `versionCode` with the installed app (read through the
   package manager). Newer means "update available"; equal or older means
   "you are up to date". If Youtv is not installed at all, Apup offers
   a fresh download instead.
4. **Download.** The APK streams to `cacheDir/updates` through a temporary
   file (a free-space margin is checked first; the manifest carries no
   size, so progress uses the HTTP content length). Progress is shown as
   a percentage. Only one download runs at a time.
5. **Verify before install.** SHA-256 against the manifest, package name
   (the target's fixed applicationId) and exact `versionCode` match
   (read from the APK itself), the APK's own `minSdk`, and no native
   libraries for any
   architecture other than `armeabi-v7a`. A file
   that fails any check is deleted and never reaches the installer.
6. **Install.** As soon as a download finishes and verifies, the system
   installer opens automatically. The verified APK is served through a
   `FileProvider` (`<applicationId>.update_provider`) with an
   `ACTION_VIEW` intent for `application/vnd.android.package-archive` —
   the same flow the original SmartTube updater used. Once the installed
   version reaches the downloaded build, Apup deletes the downloaded APK
   from its cache; if the install is cancelled, the verified file is kept
   so Install can be pressed again without downloading. On Android 8+ the
   user must allow "install unknown apps" for Apup once; Apup opens that
   Settings page when needed.

Note: installing over an existing Youtv requires the same signing key
as the youtv CI builds. That is enforced by Android, not by Apup. If Apup
reports that the installed app was signed with a different key (for
example an older official build), uninstall Youtv once, then download
and install the nightly build as a fresh install.

## Usage

1. Install `Apup-armeabi-v7a.apk` once (from the nightly release or a CI
   artifact; allow installs for Apup when Android asks).
2. Open Apup. Every card checks its target automatically and tells you
   whether an update is available. Press **Check for updates** (top right,
   next to the title) to check again at any time.
3. If an update is available, its card button (middle-right of the card)
   reads **Update**: press it
   to download and verify the new APK; the system installer then opens
   automatically so you only have to confirm there. If you cancel the
   installer, the button reads **Install** and can be pressed to retry
   without downloading again. A card whose app is not installed yet reads
   **Install** from the start and follows the same flow.

Internet access is required. A Youtv download is roughly 57 MB and a
Moko download roughly 73 MB, so a
working Wi-Fi connection (the box reports about 130 Mbps) makes this take
well under a minute.

## Build

Requirements: JDK 17 (the CI uses Temurin 17) and the Android SDK
(compileSdk 34, build-tools 33.0.2). CI release builds are signed only
from the repository secrets below; without them the release APK is
unsigned.

```bash
./gradlew testReleaseUnitTest lintRelease assembleRelease
```

Signing uses only the repository secrets below. CI decodes
`BASE64_PKCS12_KEYSTORE` into `key.p12` and generates
`keystore.properties` from `PASSWORD_KEYSTORE` and `ALIAS_KEYSTORE` — a
PKCS12 keystore uses one password for both the store and the key, so
`PASSWORD_KEYSTORE` feeds both password properties. There is no other
signing path in CI: no committed keystore and no cached debug fallback.
Without the secrets, CI release builds are unsigned. For a local build,
create a `keystore.properties` + `.p12` keystore in the root folder
(both are git-ignored):

| Secret | Meaning |
| --- | --- |
| `BASE64_PKCS12_KEYSTORE` | Base64-encoded PKCS12 keystore (`.p12`) |
| `PASSWORD_KEYSTORE` | Keystore password (used for both store and key) |
| `ALIAS_KEYSTORE` | Key alias |

CI (`.github/workflows/CI.yml`) runs the unit tests, lint, and the release
build on every push to `main` and on pull requests, uploads the APK as an
artifact, and — on pushes or manual runs on `main` only — publishes the `nightly` release
described above.

## Project layout

```
app/src/main/java/com/patrickbuhagiar24/apup/
  MainActivity.java   Single screen: one card per target, global check, shared progress
  Updater.java        Per-target state machine: check -> download -> verify -> auto-install
  UpdateClient.java   Manifest fetch + APK download (HttpURLConnection, streaming)
  UpdateManifest.java 2-field update.json parsing and validation (legacy extras ignored)
  UpdateTarget.java   Fixed targets: applicationId, APK file name, nightly URLs
  ApkVerifier.java    SHA-256 / package / versionCode / minSdk / ABI checks before install
  ApkInstaller.java   FileProvider intent + "install unknown apps" handling
  Sha256.java         Streaming SHA-256 helpers
  DeviceGate.java     Amlogic p291 + armeabi-v7a runtime gate
app/src/test/...      JVM unit tests for the logic above
```

## Limitations

- Amlogic p291 only, by design. Other devices are rejected at build time
  (API 28, armeabi-v7a) and again at runtime (`DeviceGate`).
- English only, by design.
- Updates come from the `nightly` releases listed above; there is no
  manual URL entry and no unofficial mirror.
