package com.pdfmaker.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pdfmaker.app.R
import com.pdfmaker.app.pages.CameraExit
import com.pdfmaker.app.pages.PageList
import com.pdfmaker.app.pages.PageStore
import com.pdfmaker.app.pages.cameraExit
import com.pdfmaker.app.ui.camera.CameraScreen
import com.pdfmaker.app.ui.home.HomeScreen
import com.pdfmaker.app.ui.pages.PagesScreen
import com.pdfmaker.app.ui.scan.rememberDocumentScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { Home, Pages, Camera }

/** Saves the page list across rotation and process death (as the list of image URIs). */
private val PageListSaver = listSaver<PageList, String>(
    save = { list -> list.pages.map { it.uri } },
    restore = { uris -> PageList.of(uris) },
)

/** Top-level screen switching. The app is small enough not to need a navigation library. */
@Composable
fun PdfMakerApp() {
    val context = LocalContext.current
    val store = remember { PageStore(context) }
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var pages by rememberSaveable(stateSaver = PageListSaver) { mutableStateOf(PageList()) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // Leftover camera photos from an earlier session with no PDF in progress.
    LaunchedEffect(Unit) {
        if (pages.isEmpty()) store.clearAll()
    }

    // System photo picker: no storage permission needed (see CLAUDE.md).
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            pages = pages.add(uris.map(Uri::toString))
            screen = Screen.Pages
        }
    }
    val openGallery = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }

    // Camera button: Google's document scanner (crops to the page). If it can't run on this
    // phone (e.g. no Google Play services), fall back to the app's own camera.
    val scope = rememberCoroutineScope()
    val openCamera = rememberDocumentScanner(
        onPages = { scanned ->
            scope.launch {
                val uris = withContext(Dispatchers.IO) {
                    scanned.mapNotNull { store.import(it) }.map { store.uriFor(it).toString() }
                }
                if (uris.size < scanned.size) {
                    Toast.makeText(context, R.string.photo_not_saved, Toast.LENGTH_SHORT).show()
                }
                if (uris.isNotEmpty()) {
                    pages = pages.add(uris)
                    screen = Screen.Pages
                }
            }
        },
        onUnavailable = { screen = Screen.Camera },
    )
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
    BackHandler(enabled = screen == Screen.Camera) { leaveCamera() }

    when (screen) {
        Screen.Home -> HomeScreen(onCamera = openCamera, onGallery = openGallery)
        Screen.Camera -> CameraScreen(
            store = store,
            pageCount = pages.size,
            lastPhoto = pages.pages.lastOrNull()?.uri,
            onPhoto = { pages = pages.add(listOf(it)) },
            onDone = ::leaveCamera,
        )
        Screen.Pages -> PagesScreen(
            pages = pages,
            onPagesChange = { pages = it },
            onCamera = openCamera,
            onGallery = openGallery,
            onBack = ::leavePages,
            onCreatePdf = {
                Toast.makeText(context, R.string.coming_soon_save, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    pages = PageList()
                    store.clearAll()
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
