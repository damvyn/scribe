package com.damvyn.scribe.ui.adjust

import androidx.core.net.toUri
import android.graphics.ImageDecoder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Page
import com.damvyn.scribe.pages.Pt
import com.damvyn.scribe.pages.Quad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Shows the original photo with 4 draggable corners; Apply crops the page to them. */
@Composable
fun AdjustScreen(
    page: Page,
    detect: suspend (String) -> Quad?,
    onApply: (Quad?) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var quad by rememberSaveable(page.id, stateSaver = QuadSaver) { mutableStateOf(page.corners ?: Quad.FULL) }
    var detecting by remember { mutableStateOf(false) }

    fun autoDetect() {
        detecting = true
        scope.launch {
            detect(page.source)?.let { quad = it }
            detecting = false
        }
    }
    // Pages that were never cropped (e.g. from the gallery) start with a suggestion.
    LaunchedEffect(page.id) { if (page.corners == null) autoDetect() }

    val image by produceState<ImageBitmap?>(null, page.source) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, page.source.toUri())) { d, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > 1600) {
                        val f = 1600f / longest
                        d.setTargetSize((info.size.width * f).roundToInt(), (info.size.height * f).roundToInt())
                    }
                }.asImageBitmap()
            }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCancel) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                }
                Text(stringResource(R.string.adjust_title), style = MaterialTheme.typography.titleLarge)
            }
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { quad = Quad.FULL }) { Text(stringResource(R.string.full_photo)) }
                TextButton(onClick = ::autoDetect, enabled = !detecting) { Text(stringResource(R.string.auto_detect)) }
                Box(Modifier.weight(1f))
                Button(
                    onClick = { onApply(if (quad == Quad.FULL) null else quad) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                ) { Text(stringResource(R.string.apply)) }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            val img = image
            if (img == null) {
                CircularProgressIndicator()
            } else {
                CornerEditor(img, quad, onChange = { quad = it })
                if (detecting) CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun CornerEditor(image: ImageBitmap, quad: Quad, onChange: (Quad) -> Unit) {
    var box by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val grabRadius = with(density) { 44.dp.toPx() }
    val accent = MaterialTheme.colorScheme.primary
    // Where the photo is drawn inside the box (scaled to fit, centered).
    val rect = remember(box, image) {
        if (box == IntSize.Zero) Rect.Zero else {
            val scale = minOf(box.width / image.width.toFloat(), box.height / image.height.toFloat())
            val w = image.width * scale
            val h = image.height * scale
            Rect(Offset((box.width - w) / 2, (box.height - h) / 2), androidx.compose.ui.geometry.Size(w, h))
        }
    }
    fun toScreen(p: Pt) = Offset(rect.left + p.x * rect.width, rect.top + p.y * rect.height)
    var active by remember { mutableStateOf<Int?>(null) }
    val latestQuad by rememberUpdatedState(quad)
    val latestOnChange by rememberUpdatedState(onChange)

    Box(Modifier.fillMaxSize().onSizeChanged { box = it }) {
        Image(image, contentDescription = null, modifier = Modifier.fillMaxSize())
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(rect) {
                    // Corners as moved during this drag (the parent's copy may lag a frame).
                    var dragQuad = latestQuad
                    detectDragGestures(
                        onDragStart = { start ->
                            dragQuad = latestQuad
                            active = dragQuad.corners
                                .mapIndexed { i, p -> i to (toScreen(p) - start).getDistance() }
                                .filter { it.second < grabRadius }
                                .minByOrNull { it.second }?.first
                        },
                        onDrag = { change, delta ->
                            val i = active ?: return@detectDragGestures
                            change.consume()
                            val p = dragQuad.corners[i]
                            val moved = Pt(
                                (p.x + delta.x / rect.width).coerceIn(0f, 1f),
                                (p.y + delta.y / rect.height).coerceIn(0f, 1f),
                            )
                            dragQuad = dragQuad.withCorner(i, moved)
                            latestOnChange(dragQuad)
                        },
                        onDragEnd = { active = null },
                        onDragCancel = { active = null },
                    )
                },
        ) {
            if (rect == Rect.Zero) return@Canvas
            val pts = quad.corners.map(::toScreen)
            val outline = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            // Darken everything outside the page.
            val shade = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(rect)
                addPath(outline)
            }
            drawPath(shade, Color.Black.copy(alpha = 0.55f))
            drawPath(outline, accent, style = Stroke(width = 2.dp.toPx()))
            pts.forEachIndexed { i, p ->
                val r = if (i == active) 16.dp.toPx() else 12.dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.4f), r, p)
                drawCircle(accent, r, p, style = Stroke(width = 3.dp.toPx()))
            }
        }
    }
}

private val QuadSaver = androidx.compose.runtime.saveable.Saver<Quad, String>(
    save = { it.encode() },
    restore = { Quad.decode(it) },
)
