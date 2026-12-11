package com.willneedthis.app.presentation.folders

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.SmokeSurface
import com.willneedthis.app.presentation.components.folderGlyph
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.rememberPulse
import com.willneedthis.app.presentation.components.rememberReducedMotion
import com.willneedthis.app.presentation.components.rememberSecondsClock
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.navigation.LocalNavBar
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
    val gutter = Wnt.gutter
    val navSpace = LocalNavBar.current.space

    var creating by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<FolderEntity?>(null) }
    var renaming by remember { mutableStateOf<FolderEntity?>(null) }
    var deleting by remember { mutableStateOf<FolderTile?>(null) }

    // One clock drives every tile's smoke, so a full grid costs one frame callback.
    val smokeClock = rememberSecondsClock(running = !rememberReducedMotion())

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(start = gutter, end = gutter, top = top, bottom = navSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Folders", style = WntType.headline, color = c.text1, modifier = Modifier.weight(1f))
                    Pill("New folder", icon = R.drawable.ic_add, style = PillStyle.Raised, height = 40.dp, onClick = { creating = true })
                }
                SearchField(
                    value = query,
                    onValueChange = vm::setQuery,
                    placeholder = "Filter folders and topics",
                    voice = VoiceInput.State.Idle,
                    onMic = {},
                    showMic = false,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (unsorted > 0) {
                    UnsortedBanner(unsorted, onClick = onOpenUnsorted, modifier = Modifier.padding(top = 12.dp))
                }
                message?.let { text ->
                    InlineNotice(text, actionLabel = "OK", onAction = vm::dismissMessage, modifier = Modifier.padding(top = 12.dp))
                }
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
                SmokeTile(
                    tile = tile,
                    clock = smokeClock,
                    onClick = { onOpenFolder(tile.folder.id) },
                    onLongClick = { actionsFor = tile.folder },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (topics.isNotEmpty()) {
            item(key = "topics", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(
                        "Topics your AI found",
                        style = WntType.sectionLabel,
                        color = c.text2,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topics.forEach { topic ->
                            Pill(
                                "${topicName(topic.tag)} · ${topic.count}",
                                style = PillStyle.Ai,
                                height = 36.dp,
                                onClick = { onOpenTag(topic.tag) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        TextEntryDialog(
            title = "New folder",
            initial = "",
            placeholder = "e.g. Video ideas",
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
private fun UnsortedBanner(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(WntShapes.card)
            .background(c.surface)
            .rowClickable(onClick)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c.text1))
        Text(
            if (count == 1) "1 save waiting for a folder" else "$count saves waiting for a folder",
            style = WntType.intent,
            color = c.text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Text("Review", style = WntType.chip, color = c.text1, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

// -------------------------------------------------------------------------------------------
// Smoke tiles
// -------------------------------------------------------------------------------------------

@Composable
private fun SmokeTile(
    tile: FolderTile,
    clock: State<Float>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seed = remember(tile.folder.id) { tile.folder.id.hashCode() }
    val label = "${tile.folder.name}, ${Formatters.count(tile.count, "save")}"
    Box(
        modifier
            .pressable(pressedScale = 0.97f, onLongClick = onLongClick, onClick = onClick)
            .fillMaxWidth()
            .height(160.dp)
            .clip(WntShapes.card)
            .semantics { contentDescription = label },
    ) {
        SmokeSurface(seed, tile.tone, clock, Modifier.matchParentSize())
        Box(
            Modifier
                .padding(12.dp)
                .size(44.dp)
                .clip(WntShapes.inner)
                .background(Color.White.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(folderGlyph(tile.dominantType)), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 12.dp, bottom = 16.dp),
        ) {
            val shadow = Shadow(Color.Black.copy(alpha = 0.18f), Offset(0f, 2f), blurRadius = 16f)
            Text(
                tile.folder.name,
                style = WntType.title.copy(fontSize = WntType.cardTitle.fontSize * 1.2f, lineHeight = WntType.title.lineHeight * 0.85f, shadow = shadow),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                Formatters.count(tile.count, "save"),
                style = WntType.meta.copy(fontWeight = WntType.chip.fontWeight, shadow = shadow),
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

@Composable
private fun FolderSkeleton() {
    val c = Wnt.colors
    val pulse by rememberPulse()
    Box(
        Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(WntShapes.card)
            .background(c.surface2.copy(alpha = c.surface2.alpha * pulse)),
    )
}

/** "desk setup" -> "Desk setup" for topic chips (sentence case, like everything else). */
private fun topicName(tag: String): String = tag.replaceFirstChar { it.titlecase() }
