package com.damvyn.scribe.ui.pages

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Page
import com.damvyn.scribe.pages.PageList
import kotlinx.coroutines.launch

private const val ADD_TILE_KEY = "add-page"

@Composable
fun PagesScreen(
    pages: PageList,
    processing: Set<Long>,
    onPagesChange: (PageList) -> Unit,
    onOpenPage: (Long) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onBack: () -> Unit,
    onCreatePdf: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pageRemovedText = stringResource(R.string.page_removed)
    val undoText = stringResource(R.string.undo)
    val haptics = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    // Latest values, so drag moves and "Undo" (which runs later) never act on a stale list.
    val currentPages by rememberUpdatedState(pages)
    val currentOnChange by rememberUpdatedState(onPagesChange)
    val reorder = rememberGridReorderState(gridState, pages.size) { from, to ->
        currentOnChange(currentPages.move(from, to))
    }

    fun removePage(page: Page, index: Int) {
        currentOnChange(currentPages.remove(page.id))
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                pageRemovedText,
                actionLabel = undoText,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) currentOnChange(currentPages.restore(page, index))
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopBar(pages.size, onBack) },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (pages.isEmpty()) {
                    Text(
                        stringResource(R.string.need_one_page),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                } else {
                    Button(
                        onClick = onCreatePdf,
                        shape = CircleShape,
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(painterResource(R.drawable.ic_document), null, Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.create_pdf), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                stringResource(R.string.reorder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(pages.pages, key = { _, page -> page.id }) { index, page ->
                    val dragging = reorder.draggingIndex == index
                    val currentIndex by rememberUpdatedState(index)
                    PageTile(
                        page = page,
                        number = index + 1,
                        dragging = dragging,
                        busy = page.id in processing,
                        onOpen = { onOpenPage(page.id) },
                        onRemove = { removePage(page, index) },
                        onRotate = { onPagesChange(pages.rotate(page.id)) },
                        // Same modifier structure whether dragging or not, so the drag
                        // gesture isn't restarted when the item starts moving.
                        modifier = Modifier
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer {
                                val d = reorder.displacement(index)
                                translationX = d.x
                                translationY = d.y
                                val scale = if (dragging) 1.06f else 1f
                                scaleX = scale
                                scaleY = scale
                            }
                            .animateItem(placementSpec = if (dragging) null else spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold))
                            .reorderableItem(reorder, page.id, { currentIndex }) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                    )
                }
                item(key = ADD_TILE_KEY) {
                    AddPageTile(onCamera, onGallery, Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun TopBar(count: Int, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
        }
        Text(
            pluralStringResource(R.plurals.new_pdf_title, count, count),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun PageTile(
    page: Page,
    number: Int,
    dragging: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onRotate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .aspectRatio(3f / 4f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(R.string.open_page, number), onClick = onOpen),
    ) {
        PageThumbnail(page.uri, Modifier.fillMaxSize(), rotation = page.rotation, contentScale = ContentScale.Fit)
        if (busy) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        if (!dragging) {
            // 40dp touch target around a 26dp visible circle.
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.remove_page, number),
                        modifier = Modifier.padding(4.dp).size(18.dp),
                    )
                }
            }
            // Rotating here is quicker than in the Save preview when there are many pages.
            IconButton(
                onClick = onRotate,
                modifier = Modifier.align(Alignment.BottomEnd).size(40.dp),
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White) {
                    Icon(
                        painterResource(R.drawable.ic_rotate),
                        contentDescription = stringResource(R.string.rotate_page, number),
                        modifier = Modifier.padding(4.dp).size(18.dp),
                    )
                }
            }
        }
    }
}

/** Dashed "Add page" tile with two halves: camera on top, gallery below. */
@Composable
private fun AddPageTile(onCamera: () -> Unit, onGallery: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.aspectRatio(3f / 4f),
    ) {
        Column {
            AddOption(R.drawable.ic_camera, R.string.camera, onCamera, Modifier.weight(1f))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AddOption(R.drawable.ic_gallery, R.string.gallery, onGallery, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AddOption(icon: Int, label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
    }
}
