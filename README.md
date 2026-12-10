# Scribe

[![Tests](https://github.com/damvyn/scribe/actions/workflows/ci.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/ci.yml)
[![Security](https://github.com/damvyn/scribe/actions/workflows/security.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/security.yml)
[![Release APK](https://github.com/damvyn/scribe/actions/workflows/release.yml/badge.svg)](https://github.com/damvyn/scribe/actions/workflows/release.yml)

An Android app that turns photos of documents (from the camera or the photo gallery) into a single PDF.

[⏬ Download the latest APK from here](https://github.com/damvyn/scribe/releases/latest)

<p>
  <img src="docs/screenshots/home.jpg" width="200" alt="Home: PDFs in progress as folders, recent PDFs, camera and gallery buttons">
  <img src="docs/screenshots/editor-page.jpg" width="200" alt="Editor: preview and the Page tab">
  <img src="docs/screenshots/editor-file.jpg" width="200" alt="Editor: the Save to tab with Recognize text">
  <img src="docs/screenshots/settings.jpg" width="200" alt="Settings: appearance, camera and defaults for new PDFs">
</p>

## How to use

1. **Add pages.** On Home, tap the big round button to photograph pages, or the Gallery button to pick photos. Scribe finds each page's edges, crops and straightens it.
2. **Check the pages.** The editor shows the PDF as it will look. Tap a page to select it (blue outline); the buttons on the right rotate it, adjust its edges, retake it (new photo or from the gallery) or delete it (after asking). Pinch or double-tap to zoom.
3. **Arrange them** in the **Page** tab: tap a thumbnail to jump to it, hold and drag to change the order, and use Camera / Gallery to add more pages.
4. **Choose the look** in **Page setup** (margins, A4 / Letter / Fit to image, Original / Grayscale / B&W) and **Adjust** (Enhance, brightness, contrast, sharpness, for this page or all pages).
5. **Save** in the **Save to** tab: name the file, turn on **Recognize text** for a searchable PDF, pick the quality, and tap **Save** (top right). PDFs go to `Downloads/Scribe`; the folder button saves somewhere else. Then open or share it, or go back to fix a page and save again.

You can also select images in your gallery or file manager and tap **Share → Scribe**: they open as a new PDF (other files are skipped, with a note). Pages you haven't made into a PDF yet stay on Home as a folder under **In progress**, even after closing the app; tap it to carry on. Long-press a PDF to rename, delete or remove it from the list, or a folder to rename or delete it. The **?** button opens Help: version, permissions and why, installed languages, and where to report a problem.

<p>
  <img src="docs/screenshots/editor-setup.jpg" width="200" alt="Page setup tab">
  <img src="docs/screenshots/editor-adjust.jpg" width="200" alt="Adjust tab">
  <img src="docs/screenshots/share.jpg" width="200" alt="Shared from the Files app: images added, a note says one file was not an image">
  <img src="docs/screenshots/help.jpg" width="200" alt="Help screen">
</p>

## Features

- **Scan with the camera.** Scribe's own camera finds, crops and straightens each page with OpenCV, and has a flashlight button for dim rooms. On phones with Google Play services you can switch to Google's document scanner in Settings.
- **Pick from the gallery** with the system photo picker (no storage permission needed). Photos of paper on a background are cropped to the page automatically; flat scans are left as they are.
- **Unfinished PDFs are kept.** Pages you haven't saved as a PDF yet stay on Home as a folder under **In progress**, even after closing the app. Tap it to carry on; long-press to rename or delete it. Finish removes it.
- **Share to Scribe.** Select images in your gallery or file manager and tap **Share → Scribe**: they open as a new PDF. Other files in the selection are skipped, with a note.
- **One editor screen**: a full preview at the PDF's own resolution, with Rotate, Edit edges, Retake and Delete for the selected page, and four tabs: Page, Page setup, Adjust and Save to.
- **Searchable PDFs (text recognition).** Tesseract 5 reads the text on the phone, in the background while you edit, and Scribe adds it as an invisible layer: you can search and copy text in any PDF viewer, and the pages look exactly the same. English, Ukrainian, German and Polish are built in; 24 more languages can be downloaded in Settings. Off by default.
- **Offline by default.** The internet permission is used only to download languages, and only while **Allow language downloads** is on in Settings (off by default). Photos and PDFs never leave the phone. Downloaded languages are checked against a pinned size and hash before use.
- **Saving.** PDFs go to `Downloads/Scribe`, or anywhere you choose. Home lists your recent PDFs; Delete and Remove from list ask first, and Remove from list says which folder the file stays in.
- **Settings** (gear on Home): light / dark / system theme, which camera to use, defaults for new PDFs, and text recognition languages.
- **Help** (? on Home): how to use, version, permissions, languages, and where to [report a problem](https://github.com/damvyn/scribe/issues).
- **App languages:** English and Ukrainian (follows the phone's language).

Requires **Android 10 (API 29)** or newer.

## Install

Download `scribe-<version>.apk` from [Releases](https://github.com/damvyn/scribe/releases) on your phone and open it. Android asks once to allow installing apps from your browser or Files app.

## Tech

- Kotlin and Jetpack Compose, single activity, "Camera first" design with light and dark themes.
- CameraX for the built-in camera, and the ML Kit Document Scanner.
- OpenCV 5.1 for page detection and black & white conversion.
- Tesseract 5 ([Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android)) with [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) language packs for text recognition.
- An app-owned minimal PDF writer: JPEG pages for color, 1-bit pages for black & white, and an invisible text layer for searchable PDFs. There is no PDF library.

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
