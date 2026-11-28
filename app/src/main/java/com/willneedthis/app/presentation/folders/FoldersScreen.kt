package com.willneedthis.app.presentation.folders

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.EmptyState
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.SearchField
import com.willneedthis.app.presentation.components.SectionLabel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.WntCard
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters

@Composable
fun FoldersScreen(
    onOpenFolder: (String) -> Unit,
    onOpenUnsorted: () -> Unit,
    onOpenTag: (String) -> Unit,
    vm: FoldersViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val tiles by vm.tiles.collectAsStateWithLifecycle()
    val unsorted by vm.unsortedCount.collectAsStateWithLifecycle()
    val topics by vm.topics.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var creating by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<FolderEntity?>(null) }
    var renaming by remember { mutableStateOf<FolderEntity?>(null) }
    var deleting by remember { mutableStateOf<FolderTile?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Folders", style = WntType.display, color = c.text1, modifier = Modifier.weight(1f))
                Pill(
                    "New Folder",
                    icon = R.drawable.ic_add,
                    style = PillStyle.Accent,
                    textStyle = WntType.chip,
                    height = 44.dp,
                    onClick = { creating = true },
                )
            }
        }
        item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
            SearchField(
                value = query,
                onValueChange = vm::setQuery,
                placeholder = "Filter folders or smart topics…",
                voice = VoiceInput.State.Idle,
                onMic = {},
                showMic = false,
            )
        }
        if (unsorted > 0) {
            item(key = "unsorted", span = { GridItemSpan(maxLineSpan) }) {
                UnsortedBanner(unsorted, onClick = onOpenUnsorted)
            }
        }
        message?.let { text ->
            item(key = "message", span = { GridItemSpan(maxLineSpan) }) {
                InlineNotice(text, actionLabel = "OK", onAction = vm::dismissMessage)
            }
        }

        val list = tiles
        when {
            list == null -> items(4, key = { "skeleton-$it" }) { FolderSkeleton() }
            list.isEmpty() && query.isBlank() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = R.drawable.ic_folder,
                    title = "No folders yet",
                    body = "Your AI creates folders as it files your saves. You can also make your own for things you collect.",
                    actionLabel = "New folder",
                    onAction = { creating = true },
                )
            }
            list.isEmpty() -> item(key = "no-match", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "No folders match “${query.trim()}”.",
                    style = WntType.body,
                    color = c.text2,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            else -> items(list, key = { it.folder.id }) { tile ->
                FolderCard(
                    tile = tile,
                    onClick = { onOpenFolder(tile.folder.id) },
                    onLongClick = { actionsFor = tile.folder },
                )
            }
        }

        if (topics.isNotEmpty()) {
            item(key = "topics-label", span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel("AI topics", modifier = Modifier.padding(top = 14.dp))
            }
            item(key = "topics", span = { GridItemSpan(maxLineSpan) }) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topics.forEach { topic ->
                        Pill(
                            "${topicName(topic.tag)} · ${topic.count}",
                            style = PillStyle.Outline,
                            textStyle = WntType.chip,
                            height = 40.dp,
                            onClick = { onOpenTag(topic.tag) },
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        TextEntryDialog(
            title = "New folder",
            initial = "",
            placeholder = "e.g. Video Ideas",
            confirmLabel = "Create",
            onConfirm = { name ->
                creating = false
                vm.create(name)
            },
            onDismiss = { creating = false },
        )
    }

    actionsFor?.let { folder ->
        WntBottomSheet(onDismiss = { actionsFor = null }) {
            Text(folder.name, style = WntType.title, color = c.text1, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetActionRow(R.drawable.ic_folder_open, "Open", onClick = {
                actionsFor = null
                onOpenFolder(folder.id)
            })
            SheetActionRow(R.drawable.ic_edit, "Rename", onClick = {
                actionsFor = null
                renaming = folder
            })
            SheetActionRow(R.drawable.ic_delete, "Delete folder", destructive = true, detail = "Its saves move to Unsorted", onClick = {
                actionsFor = null
                deleting = tiles?.firstOrNull { it.folder.id == folder.id }
            })
        }
    }

    renaming?.let { folder ->
        TextEntryDialog(
            title = "Rename folder",
            initial = folder.name,
            placeholder = "Folder name",
            confirmLabel = "Rename",
            onConfirm = { name ->
                renaming = null
                vm.rename(folder, name)
            },
            onDismiss = { renaming = null },
        )
    }

    deleting?.let { tile ->
        ConfirmDialog(
            title = "Delete “${tile.folder.name}”?",
            text = if (tile.count > 0) {
                "Its ${Formatters.count(tile.count, "save")} move to Unsorted. Nothing else is deleted."
            } else {
                "The folder is empty."
            },
            confirmLabel = "Delete folder",
            onConfirm = {
                deleting = null
                vm.delete(tile.folder)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun UnsortedBanner(count: Int, onClick: () -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.card)
            .background(c.surface)
            .border(1.dp, c.accentBorder, WntShapes.card)
            .rowClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(c.accent))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(count.toString()) }
                append(if (count == 1) " save is waiting for a folder" else " saves are waiting for a folder")
            },
            style = WntType.body,
            color = c.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Text("Sort", style = WntType.bodyStrong, color = c.accent)
    }
}

@Composable
private fun FolderCard(tile: FolderTile, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = Wnt.colors
    WntCard(onClick = onClick, onLongClick = onLongClick, contentPadding = PaddingValues(10.dp)) {
        Collage(tile, Modifier.fillMaxWidth().aspectRatio(1.95f))
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
            Icon(
                painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = if (tile.latest) c.accent else c.text2,
                modifier = Modifier.padding(top = 2.dp).size(18.dp),
            )
            Column(Modifier.padding(start = 8.dp)) {
                Text(tile.folder.name, style = WntType.cardTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Formatters.count(tile.count, "item"), style = WntType.meta, color = c.text2)
            }
        }
    }
}

@Composable
private fun Collage(tile: FolderTile, modifier: Modifier) {
    val c = Wnt.colors
    Box(modifier.clip(WntShapes.inner).background(c.surface2).border(1.dp, c.border, WntShapes.inner), contentAlignment = Alignment.Center) {
        when (tile.images.size) {
            0 -> PlaceholderArt(tile.dominantType)
            1 -> AsyncImage(model = tile.images[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                tile.images.take(2).forEach { image ->
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

private val PLACEHOLDER_BARS = floatArrayOf(0.30f, 0.50f, 0.40f, 0.70f, 0.45f, 0.90f, 1f, 0.75f, 0.95f, 0.60f, 0.45f, 0.65f, 0.40f, 0.30f)

@Composable
private fun PlaceholderArt(type: ItemType?) {
    val c = Wnt.colors
    when (type) {
        ItemType.AUDIO, ItemType.VOICE_MEMO -> Canvas(Modifier.fillMaxWidth(0.62f).height(38.dp)) {
            val step = size.width / PLACEHOLDER_BARS.size
            val stroke = step * 0.42f
            PLACEHOLDER_BARS.forEachIndexed { index, level ->
                val x = step * index + step / 2
                val h = size.height * level
                val color = if (index in 4..9) c.accent else c.text3.copy(alpha = 0.6f)
                drawLine(color, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
        ItemType.DOCUMENT, ItemType.NOTE, ItemType.LINK, ItemType.X_POST -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.4f).height(6.dp).clip(WntShapes.pill).background(c.surface3))
            Box(Modifier.fillMaxWidth(0.85f).height(6.dp).clip(WntShapes.pill).background(c.surface3))
            Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(WntShapes.pill).background(c.surface3))
        }
        else -> Icon(painterResource(R.drawable.ic_folder), contentDescription = null, tint = c.text3, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun FolderSkeleton() {
    val c = Wnt.colors
    WntCard(contentPadding = PaddingValues(10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.95f).clip(WntShapes.inner).background(c.surface2))
        Box(Modifier.padding(start = 4.dp, top = 14.dp).fillMaxWidth(0.7f).height(14.dp).clip(WntShapes.pill).background(c.surface2))
        Box(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp).fillMaxWidth(0.35f).height(12.dp).clip(WntShapes.pill).background(c.surface2))
    }
}

/** "desk setup" -> "Desk Setup" for topic chips. */
private fun topicName(tag: String): String =
    tag.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
