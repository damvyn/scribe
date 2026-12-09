# Scribe

[![Tests](https://github.com/damvyn/scribe/actions/workflows/ci.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/ci.yml)
[![Security](https://github.com/damvyn/scribe/actions/workflows/security.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/security.yml)
[![Release APK](https://github.com/damvyn/scribe/actions/workflows/release.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/release.yml)

An Android app that turns photos of documents (from the camera or the photo gallery) into a single PDF.

[⏬ Download the latest APK from here](https://github.com/damvyn/scribe/releases/latest)

## Features

- **Scan with the camera.** Scribe's own camera finds, crops and straightens each page with OpenCV. On phones with Google Play services you can switch to Google's document scanner in Settings.
- **Pick from the gallery** with the system photo picker (no storage permission needed). Photos of paper on a background are cropped to the page automatically; flat scans are left as they are.
- **Pages screen.** Reorder pages by long-press and drag, rotate or delete them, tap a page to adjust its corners, and add more with the Camera and Gallery buttons at the bottom.
- **Save screen.**
  - A full preview of every page as it will look in the PDF, with pinch and double-tap zoom. Tap a page to rotate it or edit its edges.
  - Page size: A4, Letter or Fit to image, with or without white margins.
  - Color: Original, Grayscale or scanner-style Black & White, with a lighter ↔ darker slider.
  - Enhance (on by default): white paper, no shadows and sharper text, with colours kept.
  - Quality: Small, Balanced or Best, with a size estimate.
  - File name and save location.
- **Saving.** PDFs go to `Downloads/Scribe`, or anywhere you choose. You can open or share them afterwards, or go back, fix a page and save again. Home lists your recent PDFs; long-press one to rename, delete, or remove it from the list.
- **Settings** (gear on Home): which camera to use, light / dark / system theme, and the default page, color and quality options for new PDFs.

- **Languages:** English and Ukrainian (follows the phone's language).

Requires **Android 13 (API 33)** or newer.

## Install

Download `scribe-<version>.apk` from [Releases](https://github.com/damvyn/scribe/releases) on your phone and open it. Android asks once to allow installing apps from your browser or Files app.

## Tech

- Kotlin and Jetpack Compose, single activity, "Camera first" design with light and dark themes.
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
