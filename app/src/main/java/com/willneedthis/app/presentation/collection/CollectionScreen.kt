package com.willneedthis.app.presentation.collection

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.navigation.CollectionRoute
import com.willneedthis.app.presentation.theme.Wnt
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
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
    val filing by vm.filing.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var actionsFor by remember { mutableStateOf<ItemWithRelations?>(null) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deletingFolder by remember { mutableStateOf(false) }

    // The folder was deleted (here or elsewhere): nothing left to show.
    LaunchedEffect(folder, folderSeen) {
        if (vm.kind == CollectionRoute.FOLDER && folderSeen && folder == null) onBack()
    }

    val title = when (vm.kind) {
        CollectionRoute.FOLDER -> folder?.name ?: ""
        CollectionRoute.TAG -> "#${vm.key}"
        else -> "Unsorted"
    }
    val count = items?.size

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 8.dp, bottom = bottom + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "bar") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircleButton(R.drawable.ic_back, contentDescription = "Back", onClick = onBack, size = 44.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, style = WntType.headline, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (count != null) {
                        val kindLabel = when (vm.kind) {
                            CollectionRoute.FOLDER -> if (folder?.isAiGenerated == true) "Folder created by AI" else "Folder"
                            CollectionRoute.TAG -> "AI topic"
                            else -> "Not in a folder"
                        }
                        Text("$kindLabel · ${Formatters.count(count, "item")}", style = WntType.meta, color = c.text2)
                    }
                }
                if (vm.kind == CollectionRoute.FOLDER && folder != null) {
                    IconCircleButton(R.drawable.ic_more_vert, contentDescription = "Folder options", onClick = { menu = true }, size = 44.dp)
                }
            }
        }

        if (vm.kind == CollectionRoute.UNSORTED && !items.isNullOrEmpty()) {
            item(key = "file-with-ai") {
                when {
                    filing -> SpinnerLine("Your AI is filing these…", modifier = Modifier.padding(vertical = 6.dp))
                    aiReady -> InlineNotice(
                        "Long-press a save to move it, or let your AI file all of these.",
                        icon = R.drawable.ic_hub,
                        actionLabel = "File with AI",
                        onAction = vm::fileWithAi,
                    )
                    else -> InlineNotice(
                        "Long-press a save to move it. Add an AI key in Settings and new saves get filed for you.",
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
                Box(Modifier.fillMaxWidth().padding(top = 24.dp)) {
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
