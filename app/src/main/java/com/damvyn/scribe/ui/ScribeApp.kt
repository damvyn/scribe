package com.damvyn.scribe.ui

import androidx.core.net.toUri
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.CameraExit
import com.damvyn.scribe.pages.cameraExit
import com.damvyn.scribe.ui.adjust.AdjustScreen
import com.damvyn.scribe.ui.camera.CameraScreen
import com.damvyn.scribe.ui.done.DoneScreen
import com.damvyn.scribe.ui.home.HomeScreen
import com.damvyn.scribe.ui.save.SaveScreen
import com.damvyn.scribe.ui.scan.rememberDocumentScanner
import com.damvyn.scribe.settings.CameraChoice
import com.damvyn.scribe.settings.ThemeChoice
import com.damvyn.scribe.ui.help.HelpScreen
import com.damvyn.scribe.ui.settings.SettingsScreen
import com.damvyn.scribe.ui.theme.ScribeTheme

/** Save is the editor: every page, its settings and Save PDF on one screen. */
private enum class Screen { Home, Camera, Adjust, Save, Done, Settings, Help }

private fun pdfExists(context: android.content.Context, uri: String) =
    com.damvyn.scribe.pdf.PdfExporter(context).exists(uri.toUri())

/** Top-level screen switching. The app is small enough not to need a navigation library. */
@Composable
fun ScribeApp(vm: AppViewModel = viewModel()) {
    val screenState = rememberSaveable { mutableStateOf(Screen.Home) }
    val screen by screenState
    val dark = when (vm.settings.theme) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    // The camera is always black, whatever the theme.
    val darkScreen = dark || screen == Screen.Camera
    val window = (LocalContext.current.findActivity() as? ComponentActivity)?.window
    val view = LocalView.current
    // Bar icons: light on dark screens, dark on light ones. Set on every recomposition (not once
    // through enableEdgeToEdge), so nothing Android re-applies later can leave them the wrong color.
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkScreen
                isAppearanceLightNavigationBars = !darkScreen
            }
        }
    }
    ScribeTheme(dark = darkScreen) { ScribeScreens(vm, screenState) }
}

@Composable
private fun ScribeScreens(vm: AppViewModel, screenState: MutableState<Screen>) {
    val context = LocalContext.current
    val pages = vm.pages
    var screen by screenState
    var adjustId by rememberSaveable { mutableLongStateOf(-1L) }
    var previewPage by rememberSaveable { mutableIntStateOf(0) }
    // Retake: the page whose photo the next camera shot, scan or gallery pick replaces (-1: none).
    var retakeId by rememberSaveable { mutableLongStateOf(-1L) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    vm.message?.let { msg ->
        LaunchedEffect(msg) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }

    // System photo picker: no storage permission needed (see CLAUDE.md).
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            vm.addGalleryImages(uris.map(Uri::toString))
            screen = Screen.Save
        }
    }
    val openGallery = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    val retakePicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri: Uri? ->
        if (uri != null && retakeId >= 0) vm.replacePage(retakeId, uri.toString(), fromGallery = true)
        retakeId = -1L
    }

    // Camera button: the camera chosen in Settings. Scribe's own camera (CameraX + OpenCV) by
    // default; Google's document scanner if chosen, falling back to ours without Play services.
    val openScanner = rememberDocumentScanner(
        onPages = { scanned ->
            if (retakeId >= 0) {
                // Retake keeps one page: the first one scanned.
                scanned.firstOrNull()?.let { vm.replaceWithScanned(retakeId, it) }
                retakeId = -1L
            } else {
                vm.addScannedPages(scanned)
            }
            screen = Screen.Save
        },
        onUnavailable = { screen = Screen.Camera },
    )
    val openCamera = {
        if (vm.settings.camera == CameraChoice.Google) openScanner() else screen = Screen.Camera
    }

    fun leaveCamera() {
        retakeId = -1L
        // vm.pages, not `pages`: `::leaveCamera` is remembered from when the camera opened.
        screen = when (cameraExit(vm.pages.size)) {
            CameraExit.Editor -> Screen.Save
            CameraExit.Home -> Screen.Home
        }
    }
    fun retake(id: Long, fromGallery: Boolean) {
        retakeId = id
        when {
            fromGallery -> retakePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            vm.settings.camera == CameraChoice.Google -> openScanner()
            else -> screen = Screen.Camera
        }
    }
    fun leaveEditor() {
        if (pages.isEmpty()) {
            // Nothing to lose, but reset the Save options and file name for the next PDF.
            vm.discard()
            screen = Screen.Home
        } else {
            confirmDiscard = true
        }
    }
    BackHandler(enabled = screen == Screen.Settings || screen == Screen.Help) { screen = Screen.Home }
    BackHandler(enabled = screen == Screen.Camera) { leaveCamera() }
    BackHandler(enabled = screen == Screen.Adjust) { screen = Screen.Save }
    BackHandler(enabled = screen == Screen.Save) {
        if (vm.export !is ExportState.Working) leaveEditor()
    }
    // Back from Done keeps the pages (like Back to edit); only Finish lets them go.
    BackHandler(enabled = screen == Screen.Done) {
        vm.exportFinished()
        screen = Screen.Save
    }

    // Saving finished: show the Done screen.
    val export = vm.export
    if (export is ExportState.Done && screen == Screen.Save) {
        LaunchedEffect(export) { screen = Screen.Done }
    }

    when (screen) {
        Screen.Home -> HomeScreen(
            recents = vm.recents,
            onCamera = openCamera,
            onGallery = openGallery,
            onOpenPdf = { pdf ->
                if (pdfExists(context, pdf.uri)) openPdf(context, pdf.uri.toUri())
                else {
                    Toast.makeText(context, R.string.pdf_missing, Toast.LENGTH_SHORT).show()
                    vm.forgetRecent(pdf.uri)
                }
            },
            onSharePdf = { pdf -> sharePdf(context, pdf.uri.toUri()) },
            onRenamePdf = { pdf, name -> vm.renameRecent(pdf.uri, name) },
            onDeletePdf = { pdf -> vm.deleteRecent(pdf.uri) },
            onRemovePdf = { pdf -> vm.forgetRecent(pdf.uri) },
            onSettings = { screen = Screen.Settings },
            onHelp = { screen = Screen.Help },
        )
        Screen.Help -> HelpScreen(vm.ocrInstalled, vm.ocrLanguages(), vm.settings.allowDownloads)
        Screen.Settings -> SettingsScreen(
            vm.settings,
            vm::updateSettings,
            ocrInstalled = vm.ocrInstalled,
            ocrActive = vm.ocrLanguages(),
            downloads = vm.downloads,
            onDownload = vm::downloadLanguage,
            onDeleteLanguage = vm::deleteLanguage,
        )
        Screen.Camera -> CameraScreen(
            store = vm.store,
            pageCount = pages.size,
            lastPhoto = pages.pages.lastOrNull()?.uri,
            onPhoto = { uri ->
                if (retakeId >= 0) {
                    // Retake is one photo: back to the editor with it.
                    vm.replacePage(retakeId, uri, fromGallery = false)
                    retakeId = -1L
                    screen = Screen.Save
                } else {
                    vm.addCameraPhoto(uri)
                }
            },
            onDone = ::leaveCamera,
        )
        Screen.Adjust -> {
            val page = pages.find(adjustId)
            if (page == null) {
                LaunchedEffect(Unit) { screen = Screen.Save }
            } else {
                AdjustScreen(
                    page = page,
                    detect = vm::detect,
                    onApply = { corners ->
                        vm.applyCorners(page.id, corners)
                        screen = Screen.Save
                    },
                )
            }
        }
        Screen.Save -> SaveScreen(
            pages = pages.pages,
            options = vm.options,
            onOptionsChange = { vm.options = it },
            fileName = vm.fileName,
            onFileNameChange = { vm.fileName = it },
            export = export,
            onSave = vm::savePdf,
            onOpenPage = { id ->
                adjustId = id
                screen = Screen.Adjust
            },
            onRotatePage = vm::rotatePage,
            onAdjustPage = vm::adjustPage,
            onAdjustAll = vm::adjustAllPages,
            processing = vm.processing,
            onMovePage = { from, to -> vm.updatePages(vm.pages.move(from, to)) },
            onRemovePage = { id -> vm.updatePages(vm.pages.remove(id)) },
            onRestorePage = { page, index -> vm.updatePages(vm.pages.restore(page, index)) },
            onRetakePage = ::retake,
            onCamera = openCamera,
            onGallery = openGallery,
            previewPage = previewPage,
            onPreviewPageChange = { previewPage = it },
            textPending = vm.textPending,
        )
        Screen.Done -> {
            if (export is ExportState.Done) {
                DoneScreen(
                    export.pdf,
                    export.inDownloads,
                    onBackToEdit = {
                        vm.exportFinished()
                        screen = Screen.Save
                    },
                    onFinish = {
                        vm.finish()
                        screen = Screen.Home
                    },
                )
            } else {
                // Android closed the app on this screen: the pages are still kept (until Finish),
                // so show them rather than Home, where a new scan would add to them unseen.
                LaunchedEffect(Unit) { screen = if (pages.isEmpty()) Screen.Home else Screen.Save }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    vm.discard()
                    screen = Screen.Home
                }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.keep_editing))
                }
            },
        )
    }
}
