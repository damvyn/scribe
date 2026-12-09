# Scribe

[![Tests](https://github.com/damvyn/scribe/actions/workflows/ci.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/ci.yml)
[![Security](https://github.com/damvyn/scribe/actions/workflows/security.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/security.yml)
[![Release APK](https://github.com/damvyn/scribe/actions/workflows/release.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/release.yml)

An Android app that turns photos of documents (from the camera or the photo gallery) into a single PDF.

[⏬ Download the latest APK from here](https://github.com/damvyn/scribe/releases/latest)

## Features

- **Scan with the camera.** On phones with Google Play services, Google's document scanner finds, crops and straightens each page. On other phones, the app's own camera does this with OpenCV.
- **Pick from the gallery** with the system photo picker (no storage permission needed). Pages in gallery photos are found and cropped automatically, too.
- **Pages screen.** Reorder pages by long-press and drag, delete them (with undo), add more, and tap a page to adjust its corners.
- **Save options.**
  - File name.
  - Page size: A4, Letter or Fit to image.
  - Color: Original, or scanner-style Black & White.
  - Quality: Small, Balanced or Best, with a size estimate.
  - White margins on or off.
  - A preview of page 1 as it will print.
- **Saving.** PDFs go to `Downloads/Scribe`, or anywhere you choose. You can open or share them afterwards. Home lists your recent PDFs; long-press one to rename, delete, or remove it from the list.

- **Languages:** English and Ukrainian (follows the phone's language).

Requires **Android 13 (API 33)** or newer.

## Install

Download `scribe-<version>.apk` from [Releases](https://github.com/damvyn/scribe/releases) on your phone and open it. Android asks once to allow installing apps from your browser or Files app.

## Tech

- Kotlin and Jetpack Compose, single activity, dark "Camera first" theme.
- CameraX for the built-in camera, and the ML Kit Document Scanner.
- OpenCV 5.1 for page detection and black & white conversion.
- An app-owned minimal PDF writer: JPEG pages for color, 1-bit pages for black & white. There is no PDF library.

See [CLAUDE.md](CLAUDE.md) for architecture notes and conventions.

## Build locally (Windows)

1. Install [Android Studio](https://developer.android.com/studio). It includes the JDK and Android SDK.
2. Open this folder in Android Studio and press **Run**. Or use the command line:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew.bat assembleDebug
```

```powershell
.\gradlew.bat testDebugUnitTest
```

```powershell
.\gradlew.bat lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

| Workflow | When | What |
|---|---|---|
| [Tests](.github/workflows/ci.yml) | Every push to `main`, every pull request | Unit tests and Android lint; reports are uploaded as artifacts |
| [Security](.github/workflows/security.yml) | Every push to `main`, every pull request, and Mondays | See the list below |
| [Release APK](.github/workflows/release.yml) | Pushing a `v*` tag, or **Run workflow** | Builds and signs the release APK and attaches it to a GitHub Release |

The Security workflow runs:

- gitleaks: scans the whole git history for secrets.
- mobsfscan: Android security rules for the sources and manifest.
- lint: the security checks in `app/lint.xml` are errors.
- Dependency graph submission, which powers Dependabot alerts. Dependabot also opens weekly update pull requests (`.github/dependabot.yml`).

### Making a release

```powershell
git tag v0.2
```

```powershell
git push origin v0.2
```

The workflow uses `0.2` as the version name and the run number as the version code. The signed `scribe-0.2.apk` and its SHA-256 checksum appear under **Releases**. Builds started with **Run workflow** without a tag only upload the APK as a workflow artifact.

### Signing

The release key is **not** in this repository. GitHub Actions reads it from these repository secrets:

| Secret | Content |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The keystore file, base64-encoded |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Key alias |
| `RELEASE_KEY_PASSWORD` | Key password |

Keep a backup of the keystore and its password outside GitHub. Android only installs an update over an existing install if the update is signed with the same key. A local `assembleRelease` without these environment variables builds an unsigned APK.
