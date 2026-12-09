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
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.damvyn.scribe.ui.pages.PagesScreen
import com.damvyn.scribe.ui.scan.rememberDocumentScanner
import com.damvyn.scribe.settings.CameraChoice
import com.damvyn.scribe.settings.ThemeChoice
import com.damvyn.scribe.ui.settings.SettingsScreen
import com.damvyn.scribe.ui.theme.ScribeTheme

private enum class Screen { Home, Pages, Camera, Adjust, Save, Done, Settings }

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
    val activity = LocalContext.current.findActivity() as? ComponentActivity
    LaunchedEffect(darkScreen) {
        val bars = if (darkScreen) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        activity?.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
    ScribeTheme(dark = darkScreen) { ScribeScreens(vm, screenState) }
}

@Composable
private fun ScribeScreens(vm: AppViewModel, screenState: MutableState<Screen>) {
    val context = LocalContext.current
    val pages = vm.pages
    var screen by screenState
    var adjustId by rememberSaveable { mutableLongStateOf(-1L) }
    // Edit edges can be opened from Pages or from the Save preview; go back to where it came from.
    var adjustFrom by rememberSaveable { mutableStateOf(Screen.Pages) }
    var previewPage by rememberSaveable { mutableIntStateOf(0) }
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
            screen = Screen.Pages
        }
    }
    val openGallery = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }

    // Camera button: the camera chosen in Settings. Scribe's own camera (CameraX + OpenCV) by
    // default; Google's document scanner if chosen, falling back to ours without Play services.
    val openScanner = rememberDocumentScanner(
        onPages = { scanned ->
            vm.addScannedPages(scanned)
            screen = Screen.Pages
        },
        onUnavailable = { screen = Screen.Camera },
    )
    val openCamera = {
        if (vm.settings.camera == CameraChoice.Google) openScanner() else screen = Screen.Camera
    }

    fun leaveCamera() {
        screen = when (cameraExit(pages.size)) {
            CameraExit.Pages -> Screen.Pages
            CameraExit.Home -> Screen.Home
        }
    }
    fun leavePages() {
        if (pages.isEmpty()) screen = Screen.Home else confirmDiscard = true
    }
    BackHandler(enabled = screen == Screen.Pages) { leavePages() }
    BackHandler(enabled = screen == Screen.Settings) { screen = Screen.Home }
    BackHandler(enabled = screen == Screen.Camera) { leaveCamera() }
    BackHandler(enabled = screen == Screen.Adjust) { screen = adjustFrom }
    BackHandler(enabled = screen == Screen.Save) {
        if (vm.export !is ExportState.Working) screen = Screen.Pages
    }
    // Back from Done keeps the pages (like Back to edit); only Finish lets them go.
    BackHandler(enabled = screen == Screen.Done) {
        vm.exportFinished()
        screen = Screen.Pages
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
        )
        Screen.Settings -> SettingsScreen(vm.settings, vm::updateSettings)
        Screen.Camera -> CameraScreen(
            store = vm.store,
            pageCount = pages.size,
            lastPhoto = pages.pages.lastOrNull()?.uri,
            onPhoto = vm::addCameraPhoto,
            onDone = ::leaveCamera,
        )
        Screen.Pages -> PagesScreen(
            pages = pages,
            processing = vm.processing,
            onPagesChange = vm::updatePages,
            onOpenPage = { id ->
                adjustId = id
                adjustFrom = Screen.Pages
                screen = Screen.Adjust
            },
            onCamera = openCamera,
            onGallery = openGallery,
            onCreatePdf = {
                previewPage = 0
                screen = Screen.Save
            },
        )
        Screen.Adjust -> {
            val page = pages.find(adjustId)
            if (page == null) {
                LaunchedEffect(Unit) { screen = adjustFrom }
            } else {
                AdjustScreen(
                    page = page,
                    detect = vm::detect,
                    onApply = { corners ->
                        vm.applyCorners(page.id, corners)
                        screen = adjustFrom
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
                adjustFrom = Screen.Save
                screen = Screen.Adjust
            },
            onRotatePage = vm::rotatePage,
            previewPage = previewPage,
            onPreviewPageChange = { previewPage = it },
        )
        Screen.Done -> {
            if (export is ExportState.Done) {
                DoneScreen(
                    export.pdf,
                    export.inDownloads,
                    onBackToEdit = {
                        vm.exportFinished()
                        screen = Screen.Pages
                    },
                    onFinish = {
                        vm.finish()
                        screen = Screen.Home
                    },
                )
            } else {
                LaunchedEffect(Unit) { screen = Screen.Home }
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
