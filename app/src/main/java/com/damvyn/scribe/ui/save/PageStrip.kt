package com.damvyn.scribe.ui.save

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Page
import com.damvyn.scribe.ui.pages.PageThumbnail
import com.damvyn.scribe.ui.pages.rememberGridReorderState
import com.damvyn.scribe.ui.pages.reorderableItem

/**
 * The Page tab: Camera and Gallery tiles that add pages, then every page as a small thumbnail, five
 * in a row, left to right and top to bottom; the grid scrolls up and down, and the next row peeks in
 * from the bottom. Tap a page to show it in the preview (it becomes the active page), hold and drag
 * to reorder.
 */
@Composable
internal fun PageStrip(
    pages: List<Page>,
    current: Int,
    processing: Set<Long>,
    state: LazyGridState,
    onSelect: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Grid indexes count the two add tiles first; the page list doesn't.
    val reorder = rememberGridReorderState(state, pages.size, STRIP_ADD_TILES) { from, to -> onMove(from - STRIP_ADD_TILES, to - STRIP_ADD_TILES) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(STRIP_COLUMNS),
        state = state,
        contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "camera") { AddTile(R.drawable.ic_camera, R.string.camera, onCamera) }
        item(key = "gallery") { AddTile(R.drawable.ic_gallery, R.string.gallery, onGallery) }
        itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
            val gridIndex = index + STRIP_ADD_TILES
            val dragging = reorder.draggingIndex == gridIndex
            val currentIndex by rememberUpdatedState(gridIndex)
            StripTile(
                page = page,
                number = index + 1,
                active = index == current,
                busy = page.id in processing,
                onClick = { onSelect(index) },
                // Same modifier structure whether dragging or not, so the drag isn't restarted.
                modifier = Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        val d = reorder.displacement(gridIndex)
                        translationX = d.x
                        translationY = d.y
                        val scale = if (dragging) 1.08f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .animateItem(placementSpec = if (dragging) null else spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold))
                    .reorderableItem(reorder, page.id, { currentIndex }) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
            )
        }
    }
}

/** Camera and Gallery come before the pages. */
internal const val STRIP_ADD_TILES = 2

private const val STRIP_COLUMNS = 5

@Composable
private fun StripTile(page: Page, number: Int, active: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(shape)
            .then(if (active) Modifier.border(3.dp, ActiveOutline, shape) else Modifier)
            .clickable(onClickLabel = stringResource(R.string.open_page, number), onClick = onClick),
    ) {
        PageThumbnail(page.uri, Modifier.fillMaxSize(), rotation = page.rotation, contentScale = ContentScale.Crop)
        if (busy) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = if (active) ActiveOutline else Color.Black.copy(alpha = 0.6f),
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp))
        }
    }
}

@Composable
private fun AddTile(icon: Int, label: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(MaterialTheme.shapes.small)
            .border(1.dp, colors.outline, MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = colors.primary)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}
