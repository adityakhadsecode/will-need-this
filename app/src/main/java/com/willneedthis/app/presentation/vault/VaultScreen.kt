package com.willneedthis.app.presentation.vault

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.willneedthis.app.presentation.components.isTextCrowded
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.InnerTextField
import com.willneedthis.app.presentation.components.ItemCard
import com.willneedthis.app.presentation.components.ItemCardSkeleton
import com.willneedthis.app.presentation.components.ItemGridTile
import com.willneedthis.app.presentation.components.LogoMark
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SearchField
import com.willneedthis.app.presentation.components.SectionLabel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.WntEaseOut
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.navigation.LocalNavBar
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
    var moveRequest by remember { mutableStateOf<ItemWithRelations?>(null) }
    var deleteRequest by remember { mutableStateOf<ItemWithRelations?>(null) }
    var editingTags by remember { mutableStateOf(false) }
    var tagActions by remember { mutableStateOf<String?>(null) }

    val onMic = rememberMicAction(vm::onMic)
    val grid = layout == VaultLayout.GRID
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val gutter = Wnt.gutter
    val navSpace = LocalNavBar.current.space

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (grid) 2 else 1),
            contentPadding = PaddingValues(start = gutter, end = gutter, top = top, bottom = navSpace),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    AppBar(sync = sync, grid = grid, onToggleLayout = vm::toggleLayout, onOpenSettings = onOpenSettings)
                    Text("Vault", style = WntType.display, color = c.text1, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        when (total) {
                            0 -> "Nothing saved yet"
                            1 -> "1 save"
                            else -> "$total saves"
                        },
                        style = WntType.intent,
                        color = c.text2,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    // A brand-new vault has nothing to search, tag or sort yet: skip those rows so
                    // the welcome and its button sit on the first screen, even on small phones.
                    val fresh = total == 0 && query.isBlank() && selectedTag == null
                    if (!fresh) SearchField(
                        value = query,
                        onValueChange = vm::setQuery,
                        placeholder = if (isTextCrowded()) "Search your saves" else "Search notes, reels, transcripts",
                        voice = voice,
                        onMic = onMic,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                    voiceMessage?.let { message ->
                        InlineNotice(message, actionLabel = "OK", onAction = vm::dismissVoiceMessage, modifier = Modifier.padding(top = 8.dp))
                    }
                    // Your hashtags and the popular ones. Tap to filter, long-press for more.
                    if (!fresh) LazyRow(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .bleedHorizontally(gutter),
                        contentPadding = PaddingValues(horizontal = gutter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(hashtags, key = { "tag-${it.tag}" }) { chip ->
                            HashtagChipView(
                                tag = chip.tag,
                                selected = chip.tag == selectedTag,
                                onClick = { vm.selectTag(chip.tag) },
                                onLongClick = { tagActions = chip.tag },
                            )
                        }
                        item(key = "edit") {
                            Pill(
                                if (hashtags.isEmpty()) "Add hashtag" else "Edit",
                                icon = R.drawable.ic_add,
                                style = PillStyle.Dashed,
                                height = 36.dp,
                                onClick = { editingTags = true },
                            )
                        }
                    }
                    val count = items?.size ?: total
                    val tag = selectedTag
                    when {
                        fresh -> Unit
                        query.isNotBlank() -> SectionLabel("Results", count = count, trailing = "Clear", trailingIcon = R.drawable.ic_close, onTrailing = { vm.setQuery("") }, modifier = Modifier.padding(top = 24.dp))
                        tag != null -> SectionLabel("#$tag", count = count, trailing = "Clear", trailingIcon = R.drawable.ic_close, onTrailing = { vm.selectTag(null) }, modifier = Modifier.padding(top = 24.dp))
                        else -> SectionLabel(
                            "Recent",
                            count = total,
                            trailing = if (newestFirst) "Newest" else "Oldest",
                            trailingIcon = R.drawable.ic_chevron_down,
                            onTrailing = vm::toggleSort,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
            }

            val list = items
            when {
                list == null -> items(3, key = { "skeleton-$it" }, span = { GridItemSpan(maxLineSpan) }) { ItemCardSkeleton() }
                list.isEmpty() && total == 0 && query.isBlank() -> item(key = "welcome", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = R.drawable.ic_bookmark_filled,
                        title = "Save anything you'll need later",
                        body = "In Instagram, YouTube, your browser or gallery, tap Share and pick Will Need This. Say what it's for, and it gets filed for you.",
                        actionLabel = "Add something now",
                        onAction = { context.startActivity(CaptureActivity.forQuickCapture(context)) },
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
                            "Search looks at titles, notes, voice-note and reel transcripts and text in screenshots. For questions in your own words, try Ask."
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
                    ItemGridTile(
                        full,
                        onClick = { onOpenItem(full.item.id) },
                        onLongClick = { actionsFor = full },
                        modifier = Modifier.animateItem(),
                    )
                }
                else -> items(list, key = { it.item.id }) { full ->
                    ItemCard(
                        full = full,
                        voice = player,
                        onClick = { onOpenItem(full.item.id) },
                        onToggleVoice = vm::toggleVoiceNote,
                        onLongClick = { actionsFor = full },
                        onMove = { moveRequest = full },
                        onDelete = { deleteRequest = full },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    ItemActionsHost(
        target = actionsFor,
        folders = folders,
        onDismiss = { actionsFor = null },
        onMove = vm::moveToFolder,
        onCreateFolderAndMove = vm::createFolderAndMove,
        onDelete = vm::delete,
        moveRequest = moveRequest,
        deleteRequest = deleteRequest,
        onRequestHandled = {
            moveRequest = null
            deleteRequest = null
        },
    )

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

/** Mark, wordmark, a quiet sync line, and the list/grid switch. */
@Composable
private fun AppBar(sync: SyncBadge, grid: Boolean, onToggleLayout: () -> Unit, onOpenSettings: () -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LogoMark(size = 36.dp)
        Text("Will Need This", style = WntType.wordmark, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        SyncLine(sync, onClick = onOpenSettings)
        IconCircleButton(
            icon = if (grid) R.drawable.ic_view_agenda else R.drawable.ic_grid_view,
            contentDescription = if (grid) "Show as list" else "Show as grid",
            onClick = onToggleLayout,
            size = 40.dp,
        )
    }
}

@Composable
private fun SyncLine(state: SyncBadge, onClick: () -> Unit) {
    val c = Wnt.colors
    val (icon, label, color) = when (state) {
        SyncBadge.SYNCED -> Triple(R.drawable.ic_cloud_ok, "synced", c.text3)
        SyncBadge.SYNCING -> Triple(R.drawable.ic_cloud_sync, "syncing", c.text3)
        SyncBadge.NOT_SYNCED -> Triple(R.drawable.ic_cloud_sync, "not synced", c.text3)
        SyncBadge.FAILED -> Triple(R.drawable.ic_error, "sync failed", c.danger)
        SyncBadge.LOCAL_ONLY -> Triple(R.drawable.ic_cloud_off, "on this phone", c.text3)
    }
    SyncLineContent(icon, label, color, onClick)
}

@Composable
private fun SyncLineContent(@DrawableRes icon: Int, label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(WntShapes.pill)
            .pressable(onClick = onClick)
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        // On a crowded header the label goes and the icon speaks for it, so the wordmark fits.
        val crowded = isTextCrowded()
        Icon(painterResource(icon), contentDescription = if (crowded) label else null, tint = color, modifier = Modifier.size(16.dp))
        if (!crowded) Text(label, style = WntType.mono, color = color, maxLines = 1)
    }
}

/** A hashtag on the Vault row: the picked one turns brand green; tap it again to clear. */
@Composable
private fun HashtagChipView(tag: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = Wnt.colors
    val bg by animateColorAsState(if (selected) c.brand else c.surface2, tween(220, easing = WntEaseOut), label = "tag-bg")
    val fg by animateColorAsState(if (selected) c.onBrand else c.text2, tween(220, easing = WntEaseOut), label = "tag-fg")
    Box(
        Modifier
            .pressable(role = Role.Tab, onLongClick = onLongClick, onClick = onClick)
            .height(36.dp)
            .clip(WntShapes.pill)
            .background(bg)
            .padding(horizontal = 16.dp)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text("#$tag", style = WntType.chip, color = fg, maxLines = 1)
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
            style = WntType.bodySmall,
            color = c.text2,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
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
            PrimaryButton("Add", onClick = add, enabled = cleanHashtag(input).isNotEmpty())
        }
        if (chips.isEmpty()) {
            Text(
                "No hashtags yet. Type one like #recipes in a note, or the AI adds them as it files your saves.",
                style = WntType.bodySmall,
                color = c.text2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(chips, key = { it.tag }) { chip ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 12.dp),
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
                        size = 40.dp,
                        bordered = false,
                        background = c.surface2,
                    )
                }
            }
        }
    }
}
