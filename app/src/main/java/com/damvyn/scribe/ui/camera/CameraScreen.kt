package com.damvyn.scribe.ui.camera

import android.annotation.SuppressLint
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.OrientationEventListener
import android.widget.Toast
import androidx.core.content.edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.TorchState
import androidx.lifecycle.Observer
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.cameraPermissionBlocked
import com.damvyn.scribe.pages.PageStore
import com.damvyn.scribe.pages.rotationForOrientation
import com.damvyn.scribe.ui.findActivity
import com.damvyn.scribe.ui.pages.PageThumbnail
import kotlinx.coroutines.launch
import java.io.File

/**
 * Built-in camera: each shutter tap saves a photo straight away and adds it as a page.
 * [onPhoto] receives the new page's content:// URI; [lastPhoto] is shown as a thumbnail.
 */
@Composable
fun CameraScreen(
    store: PageStore,
    pageCount: Int,
    lastPhoto: String?,
    onPhoto: (String) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    fun showRationale() = context.findActivity()
        ?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
    // Blocked on an earlier visit: go straight to "Open settings" instead of a request Android
    // would refuse without showing anything.
    val blockedBefore = remember { !granted && !showRationale() && wasCameraBlocked(context) }
    var asked by rememberSaveable { mutableStateOf(blockedBefore) }
    var sawRationale by rememberSaveable { mutableStateOf(blockedBefore) }
    var silentDenials by rememberSaveable { mutableIntStateOf(0) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        granted = allowed
        asked = true
        if (!allowed) {
            if (showRationale()) sawRationale = true else silentDenials++
            if (cameraPermissionBlocked(showRationale(), sawRationale, silentDenials)) setCameraBlocked(context, true)
        }
    }
    LaunchedEffect(Unit) {
        if (!granted && !asked) request.launch(Manifest.permission.CAMERA)
    }
    // Re-check when coming back, e.g. after turning the permission on in Settings.
    LifecycleResumeEffect(Unit) {
        granted = hasCameraPermission(context)
        if (granted) setCameraBlocked(context, false)
        onPauseOrDispose { }
    }
    // The viewfinder is laid out for portrait; sideways shots are handled via targetRotation.
    // Locked only while this screen is open (lint's SourceLockedOrientationActivity is about whole activities).
    @SuppressLint("SourceLockedOrientationActivity")
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        // Always unlock: the app never locks rotation elsewhere, and a "previous" value read after
        // Android re-created the screen here would already be this portrait lock.
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            Viewfinder(store, pageCount, lastPhoto, onPhoto, onDone)
        } else {
            val blocked = asked && cameraPermissionBlocked(showRationale(), sawRationale, silentDenials)
            PermissionPrompt(
                blocked = blocked,
                onAllow = { request.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
            )
        }
        CloseButton(onDone, Modifier.align(Alignment.TopStart))
    }
}

@Composable
private fun Viewfinder(
    store: PageStore,
    pageCount: Int,
    lastPhoto: String?,
    onPhoto: (String) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    var saving by remember { mutableIntStateOf(0) }

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            // The phone's full photo processing (noise reduction, sharpening): a little slower per
            // shot, but small print stays readable.
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val cameraControl: CameraControl? = camera?.cameraControl

    // Start the camera while this screen is shown; release it when leaving.
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            provider = future.get()
            // Bind once the viewfinder has its size, so the photo is cropped to exactly
            // what the viewfinder shows (the "viewport").
            previewView.doOnLayout {
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(imageCapture)
                previewView.viewPort?.let(group::setViewPort)
                try {
                    provider?.unbindAll()
                    camera = provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, group.build())
                } catch (e: Exception) {
                    Toast.makeText(context, R.string.camera_unavailable, Toast.LENGTH_LONG).show()
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }

    // Flashlight: the button shows the camera's real torch state. Off each time the camera opens;
    // Android switches it off whenever the camera closes (Done, Close, the app in the background).
    var torchOn by remember { mutableStateOf(false) }
    DisposableEffect(camera) {
        val state = camera?.cameraInfo?.torchState
        val observer = Observer<Int> { torchOn = it == TorchState.ON }
        state?.observe(lifecycleOwner, observer)
        onDispose { state?.removeObserver(observer) }
    }

    // Keep photos upright when the phone is turned sideways (the screen itself doesn't rotate).
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                rotationForOrientation(degrees)?.let { imageCapture.targetRotation = it }
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    fun takePhoto() {
        val file = store.newPhotoFile()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            flash.snapTo(0.6f)
            flash.animateTo(0f, tween(250))
        }
        saving++
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    saving--
                    onPhoto(store.uriFor(file).toString())
                }

                override fun onError(e: ImageCaptureException) {
                    saving--
                    file.delete()
                    Toast.makeText(context, R.string.photo_not_saved, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    Column(Modifier.fillMaxSize()) {
        // The viewfinder takes all the space above the controls; photos match what it shows.
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                factory = {
                    previewView.apply {
                        // Tap to focus: useful up close on paper.
                        setOnTouchListener { v, event ->
                            if (event.action == android.view.MotionEvent.ACTION_UP) {
                                val point = meteringPointFactory.createPoint(event.x, event.y)
                                cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                                v.performClick()
                            }
                            true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
            if (camera?.cameraInfo?.hasFlashUnit() == true) {
                TorchButton(
                    on = torchOn,
                    onClick = { cameraControl?.enableTorch(!torchOn) },
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
            if (pageCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp),
                ) {
                    Text(
                        pluralStringResource(R.plurals.pages_count, pageCount, pageCount),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: last page taken (tap to finish and see all pages).
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (lastPhoto != null) {
                    PageThumbnail(
                        lastPhoto,
                        Modifier
                            .size(width = 48.dp, height = 64.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(Color.DarkGray),
                    )
                }
            }
            Shutter(onClick = ::takePhoto)
            // Right: Done, once there is at least one page.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (pageCount > 0 || saving > 0) {
                    Button(
                        onClick = onDone,
                        enabled = saving == 0,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) { Text(stringResource(R.string.done)) }
                }
            }
        }
    }
}

@Composable
private fun Shutter(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(4.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.size(84.dp),
    ) {
        Box(Modifier.padding(8.dp)) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_camera), stringResource(R.string.shutter), Modifier.size(30.dp))
                }
            }
        }
    }
}

/** Flashlight on/off, top right (Close is top left). Teal while the light is on. */
@Composable
private fun TorchButton(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.6f),
        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else Color.White,
        modifier = modifier.statusBarsPadding().padding(8.dp).size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(if (on) R.drawable.ic_flash_on else R.drawable.ic_flash_off),
                stringResource(if (on) R.string.flashlight_off else R.string.flashlight_on),
                Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.statusBarsPadding().padding(4.dp)) {
        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close_camera), tint = Color.White)
    }
}

@Composable
private fun PermissionPrompt(blocked: Boolean, onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (blocked) R.string.camera_permission_blocked else R.string.camera_permission_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = if (blocked) onOpenSettings else onAllow, shape = CircleShape) {
            Text(stringResource(if (blocked) R.string.open_settings else R.string.allow_camera))
        }
        Spacer(Modifier.width(1.dp))
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun cameraPrefs(context: Context) =
    context.applicationContext.getSharedPreferences("camera", Context.MODE_PRIVATE)

/** Whether Android stopped showing the camera prompt on an earlier visit (see [cameraPermissionBlocked]). */
private fun wasCameraBlocked(context: Context) = cameraPrefs(context).getBoolean(KEY_BLOCKED, false)

private fun setCameraBlocked(context: Context, blocked: Boolean) {
    cameraPrefs(context).edit { putBoolean(KEY_BLOCKED, blocked) }
}

private const val KEY_BLOCKED = "permission_blocked"
