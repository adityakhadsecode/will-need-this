package com.willneedthis.app.presentation.collection

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.presentation.common.ItemActionsHost
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.EmptyState
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.ItemCard
import com.willneedthis.app.presentation.components.ItemCardSkeleton
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.SmokeSurface
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.folderGlyph
import com.willneedthis.app.presentation.components.rememberReducedMotion
import com.willneedthis.app.presentation.components.rememberSecondsClock
import com.willneedthis.app.presentation.navigation.CollectionRoute
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters

@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    vm: CollectionViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val items by vm.items.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    val folderSeen by vm.folderSeen.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val folderTone by vm.folderTone.collectAsStateWithLifecycle()
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
    val filing by vm.filing.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val gutter = Wnt.gutter

    var actionsFor by remember { mutableStateOf<ItemWithRelations?>(null) }
    var moveRequest by remember { mutableStateOf<ItemWithRelations?>(null) }
    var deleteRequest by remember { mutableStateOf<ItemWithRelations?>(null) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deletingFolder by remember { mutableStateOf(false) }
    val smokeClock = rememberSecondsClock(running = vm.kind == CollectionRoute.FOLDER && !rememberReducedMotion())

    // The folder was deleted (here or elsewhere): nothing left to show.
    LaunchedEffect(folder, folderSeen) {
        if (vm.kind == CollectionRoute.FOLDER && folderSeen && folder == null) onBack()
    }

    val count = items?.size
    val glyph = remember(items) {
        folderGlyph(items?.groupingBy { it.item.type }?.eachCount()?.maxByOrNull { it.value }?.key)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(start = gutter, end = gutter, top = top, bottom = bottom + 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "bar") {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconCircleButton(R.drawable.ic_back, contentDescription = "Back", onClick = onBack)
                Box(Modifier.weight(1f))
                if (vm.kind == CollectionRoute.FOLDER && folder != null) {
                    IconCircleButton(R.drawable.ic_more_vert, contentDescription = "Folder options", onClick = { menu = true })
                }
            }
        }

        item(key = "header") {
            when (vm.kind) {
                CollectionRoute.FOLDER -> {
                    val f = folder
                    val tone = folderTone
                    if (f != null && tone != null) {
                        FolderBanner(
                            name = f.name,
                            detail = count?.let { n ->
                                Formatters.count(n, "save") + if (f.isAiGenerated) " · made by your AI" else ""
                            },
                            seed = f.id.hashCode(),
                            tone = tone,
                            glyph = glyph,
                            clock = smokeClock,
                        )
                    }
                }
                CollectionRoute.TAG -> CollectionTitle(
                    title = "#${vm.key}",
                    detail = count?.let { Formatters.count(it, "save") },
                    badge = "Topic your AI found",
                )
                else -> CollectionTitle(
                    title = "Unsorted",
                    detail = count?.takeIf { it > 0 }?.let { "${Formatters.count(it, "save")} waiting for a folder" },
                )
            }
        }

        if (vm.kind == CollectionRoute.UNSORTED && !items.isNullOrEmpty()) {
            item(key = "file-with-ai") {
                when {
                    filing -> SpinnerLine("Your AI is filing these…", modifier = Modifier.padding(vertical = 8.dp))
                    aiReady -> InlineNotice(
                        "Swipe a save right to move it, or let your AI file them all.",
                        icon = R.drawable.ic_hub,
                        actionLabel = "File with AI",
                        onAction = vm::fileWithAi,
                    )
                    else -> InlineNotice(
                        "Swipe a save right to move it. Add an AI key in Settings and new saves get filed for you.",
                        accent = false,
                    )
                }
            }
        }

        message?.let { text ->
            item(key = "message") { InlineNotice(text, actionLabel = "OK", onAction = vm::dismissMessage) }
        }

        val list = items
        when {
            list == null -> items(3, key = { "skeleton-$it" }) { ItemCardSkeleton() }
            list.isEmpty() -> item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    EmptyState(
                        icon = if (vm.kind == CollectionRoute.UNSORTED) R.drawable.ic_check_circle else R.drawable.ic_folder_open,
                        title = when (vm.kind) {
                            CollectionRoute.UNSORTED -> "Everything is filed"
                            CollectionRoute.TAG -> "Nothing with this topic"
                            else -> "This folder is empty"
                        },
                        body = when (vm.kind) {
                            CollectionRoute.UNSORTED -> "Saves without a folder show up here until they're filed."
                            CollectionRoute.TAG -> "Saves tagged with this topic will show up here."
                            else -> "Pick this folder when you save something, or say its name in your voice note."
                        },
                    )
                }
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

    if (menu) {
        WntBottomSheet(onDismiss = { menu = false }) {
            SheetActionRow(R.drawable.ic_edit, "Rename folder", onClick = {
                menu = false
                renaming = true
            })
            SheetActionRow(R.drawable.ic_delete, "Delete folder", destructive = true, detail = "Its saves move to Unsorted", onClick = {
                menu = false
                deletingFolder = true
            })
        }
    }

    if (renaming) {
        TextEntryDialog(
            title = "Rename folder",
            initial = folder?.name.orEmpty(),
            placeholder = "Folder name",
            confirmLabel = "Rename",
            onConfirm = { name ->
                renaming = false
                vm.renameFolder(name)
            },
            onDismiss = { renaming = false },
        )
    }

    if (deletingFolder) {
        ConfirmDialog(
            title = "Delete “${folder?.name.orEmpty()}”?",
            text = if ((count ?: 0) > 0) {
                "Its ${Formatters.count(count ?: 0, "save")} move to Unsorted. Nothing else is deleted."
            } else {
                "The folder is empty."
            },
            confirmLabel = "Delete folder",
            onConfirm = {
                deletingFolder = false
                vm.deleteFolder()
            },
            onDismiss = { deletingFolder = false },
        )
    }
}

/** The folder's own tile, wide: same colour and smoke as on the Folders grid. */
@Composable
private fun FolderBanner(name: String, detail: String?, seed: Int, tone: Int, @DrawableRes glyph: Int, clock: State<Float>) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(WntShapes.card),
    ) {
        SmokeSurface(seed, tone, clock, Modifier.matchParentSize())
        Box(
            Modifier
                .padding(16.dp)
                .size(44.dp)
                .clip(WntShapes.inner)
                .background(Color.White.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(glyph), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        ) {
            val shadow = Shadow(Color.Black.copy(alpha = 0.18f), Offset(0f, 2f), blurRadius = 16f)
            Text(
                name,
                style = WntType.display.copy(shadow = shadow),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (detail != null) {
                Text(
                    detail,
                    style = WntType.meta.copy(fontWeight = FontWeight.Medium, shadow = shadow),
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun CollectionTitle(title: String, detail: String?, badge: String? = null) {
    val c = Wnt.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        if (badge != null) {
            Pill(badge, style = PillStyle.Ai, height = 28.dp, modifier = Modifier.padding(bottom = 10.dp))
        }
        Text(
            title,
            style = WntType.display,
            color = c.text1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (detail != null) {
            Text(detail, style = WntType.meta, color = c.text2, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
