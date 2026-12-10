# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

**Scribe** (earlier names: "PDF Maker", then "Pdfenko"; renamed to Scribe on 2026-12-09; package `com.damvyn.scribe`) is an Android app that takes several images (from the camera or the photo gallery) and combines them into a single PDF file.

- Kotlin + Jetpack Compose (single-activity). No XML layouts.
- `minSdk = 29` (Android 10, lowered from 33 on 2026-12-11). Lint's NewApi check must stay clean. Version branches so far: `setApplicationNightMode` only on Android 12+ (`AppViewModel.applyNightMode`), the system startup screen only in `values-v31/themes.xml`. Don't request storage or media permissions on any version.
- PDFs are written by the app's own small PDF writer (`pdf/PdfWriter.kt`, one full-page image per page: JPEG for Original, 1-bit Flate for Black & White, plus an optional invisible text layer from `pdf/PdfText.kt`). There is no PDF library dependency. Layout math (`placeImage`, `maxImageSide`) is in `pdf/PdfOptions.kt`. Both are unit-tested.

## UI style ("Camera first", chosen 2026-12-09)

- Theme follows the phone by default (Settings → Appearance: System / Light / Dark, chosen 2026-12-09). The app passes the choice to Android (`UiModeManager.setApplicationNightMode`), so the startup background (`values` / `values-night` colors) already matches. Light colors are in `ui/theme/Color.kt` (teal darkened to `#0F766E` for AA contrast with white text; selected chips are solid teal; `isLightTheme()` for the few light-only tweaks, e.g. `ic_scan_mark_light`). The camera stays black. Dark colors: background `#121212`, surfaces `#1E1E1E` / `#2A2A2A`, text `#F5F5F5`, secondary text `#A1A1AA`.
- Teal accent `#2DD4BF`, with `#042F2E` for content on the accent. Selected/soft state: `#134E4A` background, `#CCFBF1` text.
- Camera: black full-screen view with a 3:4 viewfinder, a page-count pill, the last page's thumbnail on the left, the teal shutter in the center, and a Done button on the right.
- Home: "In progress" folders (unfinished PDFs) above the "Recent PDFs" list, with a large round shutter button centered at the bottom and a Gallery button to its left.
- Flow: Home → camera/gallery → editor (Save PDF) → Done; the separate Pages screen was merged into the editor on 2026-12-10. No back arrows anywhere: Android's back gesture/button is used (requested 2026-12-09); back handling lives in `ScribeApp`.
- Editor Page tab (`ui/save/PageStrip.kt`, the first tab): a grid, five in a row, scrolling up and down: Camera and Gallery tiles that add pages, then a thumbnail per page (tap to show it and make it active, hold and drag to reorder, using `ui/pages/GridReorderState.kt`, whose `firstMovable` skips the two add tiles).
- Save PDF (redesigned 2026-12-09, no title bar): the preview takes most of the screen and shows the pages top to bottom like a document (small gap, edge to edge) at the PDF's own resolution and filter. Pinch/double-tap zoom (`ui/save/Zoom.kt`, unit-tested); zooming re-anchors on the page shown so it never jumps pages. Tap a page to make it active (vivid blue outline); the fixed page counter (top left) and the Rotate / Edit edges / Retake / Delete buttons (middle right) act on the active page only. Retake asks New photo or From gallery and puts one photo in the page's place (`PageList.replace`: crop and rotation reset, the page's adjustments stay). Delete asks "Delete page N?" first (no Undo; chosen 2026-12-10). Settings sit in four equal tabs below (2026-12-10): Page (the page strip, see below), Page setup ("Макет": Margins; Size A4 / Letter / Fit to image; Color Original / Grayscale / B&W, lighter↔darker slider for Gray and B&W), Adjust (`ui/save/AdjustPanel.kt`: This page / All pages, Enhance + strength for Original, brightness, contrast, sharpness, Reset; scrolls inside a fixed height so the preview stays large; a page's own settings are `Page.adjust`, the default is `PdfOptions.adjust`), File (name, folder button for another location, approximate size, Quality). The area under the tabs has one fixed height (`TAB_PANEL_HEIGHT`), so switching tabs or options never resizes the preview or the tabs. It is small on purpose: in Adjust the Brightness row is cut in half by the bottom edge, a hint to scroll up for more. The activity uses `adjustResize`, so the keyboard sits right under the File tab. Save (pill button with a dark 2dp border, top right over the preview; the page counter is top left). Keep labels short ("B&W", "Ч/Б", "За фото", "Сірий", "Середня") so each choice fits one row on a 360 dp screen.
- Done: Open / Share, Back to edit / Finish. Pages are kept until Finish, so a page can be fixed and the PDF saved again; system back = Back to edit. Finish deletes the draft folder.
- Controls (design "B", chosen 2026-12-10; `ui/save/Controls.kt`): one choice out of a few is a full-width row of rectangular segments (`Segmented`, 8dp corners, chosen segment in the selected colours); on/off settings are `SwitchRow`s (label, optional hint, switch). The editor tabs and Settings use the same controls (`PageSizeChoice`, `ColorChoice`, `QualityChoice`). Main action buttons (Save PDF, Home's shutter) stay pill-shaped; cards and sheets keep corners around 14dp.
- App icon "scan frame" (chosen 2026-12-09): a white page inside teal corner brackets on `#121212` (`drawable/ic_launcher_foreground.xml`, kept inside the 66dp safe zone; `ic_launcher_monochrome.xml` for themed icons; `ic_scan_mark.xml` is the same mark without padding, used in Home's empty state).
- Settings (gear, top right on Home; `ui/settings/SettingsScreen.kt`, added 2026-12-09): appearance, camera (Scribe camera default / Google scanner), and defaults for new PDFs (page size, margins, color, darkness, quality). Stored as text in SharedPreferences (`settings/AppSettings.kt` + `SettingsStore`, unit-tested). A PDF in progress keeps its own options; Finish/discard resets them to the defaults.
- Home: long-press a recent PDF for Rename, Remove from list, or Delete; a folder for Rename or Delete. Delete and Remove from list always ask first; Remove from list names the folder the file stays in (`PdfExporter.folderOf`).
- Drafts (added 2026-12-10): each PDF in progress is a folder `files/drafts/<id>/` with its photos and `draft.txt` (`pages/Draft.kt`, `DraftStore`, unit-tested): pages, options, file name, name. Every change is written at once, so it survives closing the app. Back from the editor goes Home without asking; the draft shows as a folder (empty drafts are removed). Gallery photos are copied into the folder (the picker's grant is temporary). Its name is the PDF's default file name.
- Help (? left of the gear on Home; `ui/help/HelpScreen.kt`, added 2026-12-10): how to use, app and Android version, permissions and why, installed text recognition languages, the issues link (`ISSUES_URL`), open-source credits.

## Sharing to Scribe (added 2026-12-11)

- Scribe is in the share list for images (`SEND`/`SEND_MULTIPLE` `image/*`) and for several files of mixed types (`SEND_MULTIPLE` `*/*`); not for a single PDF, text or link. No permission: the sharing app grants access to those files.
- `MainActivity` is `singleTask`, so a share reaches the open Scribe (`onNewIntent`) instead of starting a second one in the sharing app's task. `handleShare` splits the files with `pages/Shared.kt` (`splitShared`, unit-tested; SVG and unknown types in a `*/*` share are not images), then `AppViewModel.addShared` copies the images into a new folder and opens the editor; the open PDF stays as a folder. A share during Save waits until it ends.
- Skipped files: `ShareNoticeCard`, a dark card (same colours in both themes) in the middle of the screen; a tap closes it.
- To test with adb: open the Files app at the test folder (`am start -a android.intent.action.VIEW -t vnd.android.document/directory -d "content://com.android.externalstorage.documents/document/primary%3APictures%2FScribeTest"`), select files and tap Share → Scribe.

## Text recognition (added 2026-12-10)

- Tesseract 5 via `cz.adaptech.tesseract4android` (JitPack, limited to that group in `settings.gradle.kts`). Google ML Kit text recognition was rejected: it has no Cyrillic.
- Packs: `tessdata_fast` 4.1.0. English, Ukrainian, German and Polish are bundled in `assets/tessdata` (14 MB) and copied to `files/ocr/tessdata` on first use (`OcrEngine.installBundled`). Every offered pack is pinned in `ocr/OcrLanguages.kt` (`PACKS`: code, phone language, size, git blob SHA-1); a unit test checks the bundled files against their pins.
- Downloads (`ocr/PackDownloader.kt`, the only network code): HTTPS from the pinned tag, written as `.part`, used only if size and hash match. Only while Settings → "Allow language downloads" is on (off by default; turning it off cancels downloads). Android can't switch the INTERNET permission at runtime, so this switch is the "internet on demand".
- "Recognize text" (`PdfOptions.searchable`, off by default; Save to tab and Settings). Languages: `AppSettings.ocrLanguages`, empty = the phone's installed languages + English.
- `AppViewModel` recognises each ready page in the background (not while it is being cropped), at most two at a time, cached by page uri + rotation + languages (`textJobs`); Save awaits each page's text in turn. Input: `PdfExporter.ocrImage` (paper-normalised grayscale, 3000 px long side). About 4–5 s per page with ukr+eng on the first phone.
- Text layer: word boxes as fractions of the image (`OcrPage`), drawn with render mode 3 in a glyph-less Type0 font (Identity-H, UTF-16 codes, ToUnicode identity map). Check with `pdftotext -enc UTF-8` (its default encoding drops Cyrillic).

## Languages

- English (`values/strings.xml`) and Ukrainian (`values-uk/strings.xml`, added 2026-12-09). Every new string needs both; `StringsTranslationTest` fails on a missing translation or mismatched placeholders. Ukrainian plurals need `one`, `few`, `many` and `other`.
- No user-visible text in Kotlin code: use string resources and `pluralStringResource` for counts. Format file sizes with `android.text.format.Formatter.formatShortFileSize` (localized units).

## Commands (Windows)

Use the Gradle wrapper via `.\gradlew.bat` (or `./gradlew` from Git Bash):

- Build debug APK: `.\gradlew.bat assembleDebug`
- Unit tests: `.\gradlew.bat test`; a single class: `.\gradlew.bat testDebugUnitTest --tests "com.example.ClassName"`
- Lint: `.\gradlew.bat lint`
- Install on the connected phone: `.\gradlew.bat installDebug`
- No system Java is installed: set `JAVA_HOME` to Android Studio's bundled JDK first (`$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"`).
- From Git Bash, set `MSYS_NO_PATHCONV=1` before `adb shell`/`adb push` with phone paths such as `/sdcard/...`, or Git Bash rewrites them into Windows paths.
- `adb` is not on PATH: use `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`. To screenshot the phone, run `adb exec-out screencap -p > file.png`. If the image is black, the phone is locked; ask the user to unlock it.
- `compileSdk` must be API 37.2 (`release(37) { minorApiLevel = 2 }`): the current Compose libraries won't build against 37.0.
- Second test phone: Xiaomi Mi 10 (serial `7c5d4731`, Android 13, real Google Play services, 1080×2340). Use it to test Google's scanner path. When two phones are connected, pass `adb -s <serial>`. On Xiaomi, installing over USB needs Developer options → "Install via USB" turned on, plus tapping Install on the phone. Its automated taps (`input tap`) also need "USB debugging (Security settings)", and even with it on, they were still blocked, so ask the user to do the taps on that phone.
- First test phone: serial `R9HRB07AGFT` (LineageOS GSI with microG), Android 13 (API 33), at 720×1600. Its system UI is in Ukrainian, so the photo picker's buttons and the app itself are in Ukrainian. In the picker, only the first two rows (6 images) are test images.
- README screenshots (`docs/screenshots/`, 360×800 JPEG) are taken in English: `adb shell cmd locale set-app-locales com.damvyn.scribe --locales en-US`, and reset afterwards with `--locales ""`.
- Testing on the phone with adb: debug builds take about 5 s to start, so wait before tapping. Test images are in `/sdcard/Pictures/ScribeTest/ (num_1–num_6.jpg)` and show first in the picker; the other photos are the user's own, so don't select them. `input draganddrop x1 y1 x2 y2 1500` does a long-press drag, while `input swipe` and `input motionevent` don't trigger a long press.
- The test phone's camera app (LineageOS Aperture) doesn't draw the Cancel/Confirm buttons on its review screen. This is why the app has its own camera. To list the app's saved camera photos, run `adb shell run-as com.damvyn.scribe ls files/pages`.

## Media and camera

- Gallery: use the system Photo Picker (`ActivityResultContracts.PickMultipleVisualMedia`). It needs **no** runtime permission on any version. Don't request `READ_MEDIA_IMAGES` or `READ_EXTERNAL_STORAGE`. On Android 10–12 the manifest's `ModuleDependencies` service asks Google Play services to install the same picker; without Play services AndroidX falls back to the Files app picker.
- Camera button: opens the camera chosen in Settings. Default is Scribe's own camera; the user can switch to Google's ML Kit Document Scanner (`ui/scan/DocumentScanner.kt`), whose layout we can't change. It finds the page edges, crops and straightens each page, and supports several pages in a row. It runs in Google Play services, so it needs no `CAMERA` permission of our own. Its JPEGs are copied into `files/pages/` (`PageStore.import`).
- If Google's scanner is chosen but can't start, the app falls back to its own CameraX camera (`ui/camera/CameraScreen.kt`). This happens with no Play services, and also with microG, which the user's test phone has. That camera requests `CAMERA` at runtime and binds with the PreviewView viewport, so photos match the viewfinder. It captures with `CAPTURE_MODE_MAXIMIZE_QUALITY` (JPEG 95), and crops keep up to 4000 px, so small print stays readable.
- Flashlight (added 2026-12-11): a round button top right of the viewfinder, only if the camera has a flash unit (`TorchButton`, `enableTorch`). The button follows the camera's `torchState`; the torch is off each time the camera opens, and Android turns it off when the camera closes (Done, Close, editor, background). To check it without viewing the camera, use `uiautomator dump` for the button and `dumpsys media.camera` ("Active Camera Clients").
- Page detection for our own camera uses OpenCV 5.1 (`pages/DocumentDetector.kt`); the user accepted its ~33 MB size. Contour functions such as `approxPolyDP` and `contourArea` are in `org.opencv.geometry.Geometry` in OpenCV 5, not in `Imgproc`. The straightening is done with Android `Matrix.setPolyToPoly` (`PageProcessor`). The pure corner math is in `pages/Quad.kt` and is unit-tested.
- `abiFilters` keeps only `arm64-v8a` and `armeabi-v7a`; debug builds also get `x86_64` for the emulator, release builds don't.
- App state (the page list and background crop jobs) lives in `ui/AppViewModel.kt` with a `SavedStateHandle`. A `Page` keeps `uri` (shown and used), `source` (the original photo) and `corners` (the crop applied, as normalized `Quad` coordinates), so pages can be re-cropped from the original.
- Gallery photos and our own camera's photos are auto-cropped in the background (`AppViewModel.addAndAutoCrop`, at most two at a time); a photo with no clear page stays as it is. Gallery images are cropped only if every visible edge of the found outline is clearly brighter inside than just outside (`edgeContrasts` / `looksLikePaperEdges` in `pages/Quad.kt`): flat scans and pages filling the frame must not be tilted or cut by a box inside the page.
- Pages can be rotated (`Page.rotation`, applied after the crop when drawing thumbnails, previews and the PDF).
- App-owned photos are referenced as `FileProvider` `content://` URIs (`PageStore`) and kept in the draft's folder and deleted with it (Finish or Delete). The old `files/pages` folder is removed on start.
- PDFs are saved to `Downloads/Scribe` through `MediaStore` (`pdf/PdfExporter.kt`), or to a place the user picks with `CreateDocument`. Don't use raw file paths on shared storage. Saved PDFs are remembered in SharedPreferences (`pdf/RecentStore.kt`) for Home's "Recent PDFs".
- Black & White (`pdf/BlackWhite.kt`) estimates the paper's brightness on a 500 px copy (dilate + median), then marks a pixel as ink when it is below a share of the paper (`thresholdAgainstPaper`): 70% by default, raised per page by `autoInkRatio` (Otsu, capped at 0.88) when the ink is faint, and moved by the darkness slider. Grayscale (`grayAgainstPaper`) uses the same paper estimate. Don't use a small-window adaptive threshold: it turns bold text into hollow outlines.
- Enhance (`pdf/Enhance.kt`, on by default, Original colour only; added 2026-12-09, reworked 2026-12-10; inspired by OSS Document Scanner, MIT): each colour channel divided by the paper estimate (same as Grayscale), one contrast stretch (darkest 3% to black, capped at 50%; above `enhanceWhite` = 0.95−0.10×strength of the paper to white), a brightness curve (`enhanceGamma`) applied through luma only (`withLuma`) so hue and saturation stay, then a thresholded unsharp mask on luma (`sharpenEdges`, only differences > 8/255). Don't use `detailEnhance` or a difference-of-Gaussians here: on thin paper they boost show-through from the back of the page into grey "clouds", and DoG hollows out bold text. Enhanced colour pages use `scanDpi`.
- Decode images downsampled and rotate them by their EXIF orientation before drawing them onto PDF pages, so large camera photos don't cause out-of-memory errors.

## GitHub and CI

- Repo: `damvyn/scribe` (private), branch `main`. Workflows: `.github/workflows/ci.yml` (unit tests + lint), `security.yml` (gitleaks, mobsfscan, lint security rules from `app/lint.xml`, dependency graph for Dependabot), `release.yml` (signed APK on `v*` tags or manual run, published as a GitHub Release).
- Release signing reads `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` from the environment (`app/build.gradle.kts`); without them, the release APK is unsigned. The keystore lives outside the repo, in the user's `Keys\pdf-maker` folder, and is stored as GitHub secrets. Never commit `*.jks` files.
- `VERSION_NAME` and `VERSION_CODE` environment variables override the version (CI sets them from the tag).
- `android:allowBackup="false"` (and `fullBackupContent="false"` for Android 10/11), so scanned documents are not copied into cloud backups.

## Working conventions

- Before any non-trivial change, propose a short plan and wait for approval.
- Don't add manifest permissions or third-party dependencies without asking first. Permissions today: CAMERA, and INTERNET (language downloads only; keep it that way).
- Add or update unit tests along with code changes.
