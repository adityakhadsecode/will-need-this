package com.willneedthis.app.presentation.vault

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.settings.VaultLayout
import com.willneedthis.app.domain.model.VaultFilter
import com.willneedthis.app.presentation.capture.CaptureActivity
import com.willneedthis.app.presentation.common.ItemActionsHost
import com.willneedthis.app.presentation.common.bleedHorizontally
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.EmptyState
import com.willneedthis.app.presentation.components.FilterPill
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.ItemCard
import com.willneedthis.app.presentation.components.ItemCardSkeleton
import com.willneedthis.app.presentation.components.ItemGridTile
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.SearchField
import com.willneedthis.app.presentation.components.SectionLabel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntType

@Composable
fun VaultScreen(
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: VaultViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val items by vm.items.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val newestFirst by vm.newestFirst.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val voice by vm.voice.state.collectAsStateWithLifecycle()
    val voiceMessage by vm.voiceMessage.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()

    var actionsFor by remember { mutableStateOf<ItemWithRelations?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    val onMic = rememberMicAction(vm::onMic)
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) context.startActivity(CaptureActivity.forFiles(context, uris))
    }
    val grid = layout == VaultLayout.GRID
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (grid) 2 else 1),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 10.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Will Need This", style = WntType.display, color = c.text1, maxLines = 1, modifier = Modifier.weight(1f))
                    SyncPill(sync, onClick = onOpenSettings)
                    IconCircleButton(
                        icon = if (grid) R.drawable.ic_view_agenda else R.drawable.ic_grid_view,
                        contentDescription = if (grid) "Show as list" else "Show as grid",
                        onClick = vm::toggleLayout,
                        modifier = Modifier.padding(start = 8.dp),
                        size = 44.dp,
                    )
                }
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(
                        value = query,
                        onValueChange = vm::setQuery,
                        placeholder = "Search notes, reels, transcripts…",
                        voice = voice,
                        onMic = onMic,
                    )
                    voiceMessage?.let { message ->
                        InlineNotice(message, actionLabel = "OK", onAction = vm::dismissVoiceMessage)
                    }
                }
            }
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    modifier = Modifier.bleedHorizontally(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(VaultFilter.entries, key = { it.name }) { option ->
                        FilterPill(option.label, selected = option == filter, onClick = { vm.setFilter(option) })
                    }
                }
            }
            item(key = "label", span = { GridItemSpan(maxLineSpan) }) {
                val count = items?.size ?: total
                val label = when {
                    query.isNotBlank() -> "Results · $count"
                    filter != VaultFilter.ALL -> "${filter.label} · $count"
                    else -> "Recent captures · $total"
                }
                SectionLabel(label, trailing = if (newestFirst) "Newest" else "Oldest", onTrailing = vm::toggleSort, modifier = Modifier.padding(top = 2.dp))
            }

            val list = items
            when {
                list == null -> items(3, key = { "skeleton-$it" }, span = { GridItemSpan(maxLineSpan) }) { ItemCardSkeleton() }
                list.isEmpty() && total == 0 && query.isBlank() -> item(key = "welcome", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = R.drawable.ic_bookmark_filled,
                        title = "Save anything you'll need later",
                        body = "In Instagram, YouTube, your browser or gallery, tap Share and pick Will Need This. Add a note or say what it's for, and it gets filed for you.",
                        actionLabel = "Add something now",
                        onAction = { showAdd = true },
                    )
                }
                list.isEmpty() -> item(key = "no-results", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = R.drawable.ic_manage_search,
                        title = if (query.isNotBlank()) "Nothing matches “${query.trim()}”" else "No ${filter.label.lowercase()} yet",
                        body = if (query.isNotBlank()) {
                            "Search looks at titles, notes, voice-note transcripts and text in screenshots. For questions in your own words, try Ask AI."
                        } else {
                            "Things you save of this kind will show up here."
                        },
                        secondaryLabel = if (query.isNotBlank()) "Clear search" else null,
                        onSecondary = if (query.isNotBlank()) ({ vm.setQuery("") }) else null,
                    )
                }
                grid -> items(list, key = { it.item.id }) { full ->
                    ItemGridTile(full, onClick = { onOpenItem(full.item.id) }, onLongClick = { actionsFor = full })
                }
                else -> items(list, key = { it.item.id }) { full ->
                    ItemCard(
                        full = full,
                        voice = player,
                        onClick = { onOpenItem(full.item.id) },
                        onToggleVoice = vm::toggleVoiceNote,
                        onLongClick = { actionsFor = full },
                    )
                }
            }
        }

        AddButton(onClick = { showAdd = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 18.dp))
    }

    ItemActionsHost(
        target = actionsFor,
        folders = folders,
        onDismiss = { actionsFor = null },
        onMove = vm::moveToFolder,
        onCreateFolderAndMove = vm::createFolderAndMove,
        onDelete = vm::delete,
    )

    if (showAdd) {
        WntBottomSheet(onDismiss = { showAdd = false }) {
            Text("Add to your vault", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetActionRow(R.drawable.ic_paste, "Paste a link", detail = "From your clipboard", onClick = {
                showAdd = false
                val text = clipboardText(context)
                if (text.isNullOrBlank()) {
                    Toast.makeText(context, "Your clipboard is empty", Toast.LENGTH_SHORT).show()
                } else {
                    context.startActivity(CaptureActivity.forText(context, text))
                }
            })
            SheetActionRow(R.drawable.ic_mic, "Record a voice memo", detail = "Transcribed on this phone", onClick = {
                showAdd = false
                context.startActivity(CaptureActivity.forRecording(context))
            })
            SheetActionRow(R.drawable.ic_upload_file, "Choose photos or files", detail = "Screenshots, PDFs, audio, video", onClick = {
                showAdd = false
                pickFiles.launch(arrayOf("*/*"))
            })
            SheetActionRow(R.drawable.ic_note, "Write a note", onClick = {
                showAdd = false
                context.startActivity(CaptureActivity.forNote(context))
            })
        }
    }
}

@Composable
private fun SyncPill(state: SyncBadge, onClick: () -> Unit) {
    when (state) {
        SyncBadge.SYNCED -> Pill("Synced", icon = R.drawable.ic_cloud_done, style = PillStyle.Success, height = 38.dp, textStyle = WntType.chip, onClick = onClick)
        SyncBadge.SYNCING -> Pill("Syncing", icon = R.drawable.ic_cloud_sync, style = PillStyle.Neutral, height = 38.dp, textStyle = WntType.chip, onClick = onClick)
        SyncBadge.NOT_SYNCED -> Pill("Not synced", icon = R.drawable.ic_cloud_sync, style = PillStyle.Neutral, height = 38.dp, textStyle = WntType.chip, onClick = onClick)
        SyncBadge.FAILED -> Pill("Sync failed", icon = R.drawable.ic_error, style = PillStyle.Accent, height = 38.dp, textStyle = WntType.chip, onClick = onClick)
        SyncBadge.LOCAL_ONLY -> Pill("On device", icon = R.drawable.ic_cloud_off, style = PillStyle.Neutral, height = 38.dp, textStyle = WntType.chip, onClick = onClick)
    }
}

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .shadow(10.dp, CircleShape, ambientColor = c.accent, spotColor = c.accent)
            .size(58.dp)
            .clip(CircleShape)
            .background(c.accent)
            .semantics { contentDescription = "Add to vault" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(28.dp))
    }
}

private fun clipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip: ClipData = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
