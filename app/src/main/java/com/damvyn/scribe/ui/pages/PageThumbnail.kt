package com.damvyn.scribe.ui.pages

import androidx.core.net.toUri
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Small decoded previews, so scrolling the grid doesn't decode the same photo again. */
private val thumbnailCache = LruCache<String, ImageBitmap>(80)

private sealed interface Thumb {
    data object Loading : Thumb
    data object Failed : Thumb
    data class Ready(val bitmap: ImageBitmap) : Thumb
}

@Composable
fun PageThumbnail(
    uri: String,
    modifier: Modifier = Modifier,
    rotation: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current.applicationContext
    val key = "$rotation|$uri"
    val thumb by produceState<Thumb>(thumbnailCache.get(key)?.let(Thumb::Ready) ?: Thumb.Loading, key) {
        // produceState keeps the previous image when uri changes, so look up this uri itself.
        thumbnailCache.get(key)?.let { value = Thumb.Ready(it); return@produceState }
        value = Thumb.Loading
        value = withContext(Dispatchers.IO) { decodeThumbnail(context, uri, rotation) }
            ?.also { thumbnailCache.put(key, it) }
            ?.let(Thumb::Ready)
            ?: Thumb.Failed
    }

    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        when (val t = thumb) {
            is Thumb.Ready -> Image(
                bitmap = t.bitmap,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
            Thumb.Failed -> Column(
                Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painterResource(R.drawable.ic_broken_image), null,
                    Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.image_unavailable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Thumb.Loading -> Unit
        }
    }
}

/**
 * Decodes a downsampled copy (longest side at least [minSide] px, power-of-two sampling).
 * ImageDecoder applies the photo's EXIF rotation, so portrait photos show upright.
 */
private fun decodeThumbnail(context: Context, uri: String, rotation: Int, minSide: Int = 360): ImageBitmap? =
    runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri.toUri())
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            var sample = 1
            while (longest / (sample * 2) >= minSide) sample *= 2
            decoder.setTargetSampleSize(sample)
        }
        val turned = if (rotation == 0) bitmap else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }
        turned.asImageBitmap()
    }.getOrNull()
