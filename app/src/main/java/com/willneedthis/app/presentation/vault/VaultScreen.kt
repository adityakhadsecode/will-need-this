package com.willneedthis.app.presentation.vault

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.settings.VaultLayout
import com.willneedthis.app.domain.model.HashtagChip
import com.willneedthis.app.domain.model.cleanHashtag
import com.willneedthis.app.presentation.capture.CaptureActivity
import com.willneedthis.app.presentation.common.ItemActionsHost
import com.willneedthis.app.presentation.common.bleedHorizontally
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.EmptyState
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.InnerTextField
import com.willneedthis.app.presentation.components.ItemCard
import com.willneedthis.app.presentation.components.ItemCardSkeleton
import com.willneedthis.app.presentation.components.ItemGridTile
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SearchField
import com.willneedthis.app.presentation.components.SectionLabel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType

@Composable
fun VaultScreen(
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTag: (String) -> Unit,
    vm: VaultViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val items by vm.items.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val selectedTag by vm.selectedTag.collectAsStateWithLifecycle()
    val hashtags by vm.hashtags.collectAsStateWithLifecycle()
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
    var editingTags by remember { mutableStateOf(false) }
    var tagActions by remember { mutableStateOf<String?>(null) }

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
            item(key = "hashtags", span = { GridItemSpan(maxLineSpan) }) {
                // The person's hashtags and the popular ones. Tap to filter, long-press for more.
                LazyRow(
                    modifier = Modifier.bleedHorizontally(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "edit") {
                        Pill(
                            if (hashtags.isEmpty()) "Add hashtag" else "Edit",
                            icon = if (hashtags.isEmpty()) R.drawable.ic_add else R.drawable.ic_edit,
                            style = PillStyle.Dashed,
                            textStyle = WntType.chip,
                            height = 36.dp,
                            onClick = { editingTags = true },
                            contentDescription = null,
                        )
                    }
                    items(hashtags, key = { "tag-${it.tag}" }) { chip ->
                        HashtagPill(
                            tag = chip.tag,
                            selected = chip.tag == selectedTag,
                            onClick = { vm.selectTag(chip.tag) },
                            onLongClick = { tagActions = chip.tag },
                        )
                    }
                }
            }
            item(key = "label", span = { GridItemSpan(maxLineSpan) }) {
                val count = items?.size ?: total
                val tag = selectedTag
                val label = when {
                    query.isNotBlank() -> "Results · $count"
                    tag != null -> "#$tag · $count"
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
                    val tag = selectedTag
                    EmptyState(
                        icon = R.drawable.ic_manage_search,
                        title = when {
                            query.isNotBlank() && tag != null -> "Nothing tagged #$tag matches “${query.trim()}”"
                            query.isNotBlank() -> "Nothing matches “${query.trim()}”"
                            else -> "Nothing tagged #$tag yet"
                        },
                        body = if (query.isNotBlank()) {
                            "Search looks at titles, notes, voice-note and reel transcripts and text in screenshots. For questions in your own words, try Ask AI."
                        } else {
                            "Saves get a hashtag when the AI files them, or when you add it on a save's page."
                        },
                        secondaryLabel = when {
                            query.isNotBlank() -> "Clear search"
                            tag != null -> "Show everything"
                            else -> null
                        },
                        onSecondary = when {
                            query.isNotBlank() -> ({ vm.setQuery("") })
                            tag != null -> ({ vm.selectTag(null) })
                            else -> null
                        },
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

    if (editingTags) {
        HashtagSheet(
            chips = hashtags,
            onAdd = vm::addHashtag,
            onRemove = vm::removeHashtag,
            onDismiss = { editingTags = false },
        )
    }

    tagActions?.let { tag ->
        WntBottomSheet(onDismiss = { tagActions = null }) {
            Text("#$tag", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetActionRow(R.drawable.ic_tag, "Open #$tag", detail = "Every save with this hashtag", onClick = {
                tagActions = null
                onOpenTag(tag)
            })
            SheetActionRow(R.drawable.ic_close, "Remove from this row", detail = "Saves keep the hashtag", destructive = true, onClick = {
                tagActions = null
                vm.removeHashtag(tag)
            })
        }
    }
}

/** A hashtag on the Vault row; the picked one is inverted and shows that tapping clears it. */
@Composable
private fun HashtagPill(tag: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier
            .pressable(role = Role.Tab, onLongClick = onLongClick, onClick = onClick)
            .height(36.dp)
            .clip(WntShapes.pill)
            .background(if (selected) c.text1 else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else c.borderStrong, WntShapes.pill)
            .padding(start = 14.dp, end = if (selected) 10.dp else 14.dp)
            .semantics { this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("#$tag", style = WntType.chip, color = if (selected) c.bg else c.text2, maxLines = 1)
        if (selected) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = "Show everything", tint = c.bg, modifier = Modifier.size(15.dp))
        }
    }
}

/** Add hashtags to the row or take any off it (popular ones included). */
@Composable
private fun HashtagSheet(
    chips: List<HashtagChip>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Wnt.colors
    var input by remember { mutableStateOf("") }
    val add = {
        if (cleanHashtag(input).isNotEmpty()) {
            onAdd(input)
            input = ""
        }
    }
    WntBottomSheet(onDismiss = onDismiss) {
        Text("Hashtags on your Vault", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        Text(
            "Tap one on the Vault to see its saves. The most used hashtags show up on their own; add your own or remove any of them.",
            style = WntType.caption,
            color = c.text3,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InnerTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = "#recipes",
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            PrimaryButton("Add", onClick = add, enabled = cleanHashtag(input).isNotEmpty(), height = 50.dp)
        }
        if (chips.isEmpty()) {
            Text(
                "No hashtags yet. They appear as the AI files your saves.",
                style = WntType.bodySmall,
                color = c.text2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(chips, key = { it.tag }) { chip ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 20.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("#${chip.tag}", style = WntType.body, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(if (chip.pinned) "Added by you" else "Popular")
                                if (chip.count > 0) append(" · ${chip.count} ${if (chip.count == 1) "save" else "saves"}")
                            },
                            style = WntType.caption,
                            color = c.text3,
                        )
                    }
                    IconCircleButton(
                        R.drawable.ic_close,
                        contentDescription = "Remove #${chip.tag}",
                        onClick = { onRemove(chip.tag) },
                        size = 38.dp,
                        bordered = false,
                        background = c.surface2,
                    )
                }
            }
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
