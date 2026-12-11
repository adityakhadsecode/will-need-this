package com.willneedthis.app.presentation.common

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.FolderPickerSheet
import com.willneedthis.app.presentation.components.ItemText
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntType

/**
 * Long-press actions for an item, shared by every list: open, move, share, delete.
 * Shows the sheet while [target] is non-null; moving and deleting continue in their own dialogs.
 * A swipe on a card skips the sheet: [moveRequest] opens the folder picker, [deleteRequest]
 * the delete confirmation, and [onRequestHandled] clears the request.
 */
@Composable
fun ItemActionsHost(
    target: ItemWithRelations?,
    folders: List<FolderEntity>,
    onDismiss: () -> Unit,
    onMove: (itemId: String, folder: FolderEntity?) -> Unit,
    onCreateFolderAndMove: (itemId: String, name: String) -> Unit,
    onDelete: (itemId: String) -> Unit,
    moveRequest: ItemWithRelations? = null,
    deleteRequest: ItemWithRelations? = null,
    onRequestHandled: () -> Unit = {},
) {
    val c = Wnt.colors
    val context = LocalContext.current
    var moving by remember { mutableStateOf<ItemWithRelations?>(null) }
    var deleting by remember { mutableStateOf<ItemWithRelations?>(null) }
    LaunchedEffect(moveRequest, deleteRequest) {
        if (moveRequest != null) moving = moveRequest
        if (deleteRequest != null) deleting = deleteRequest
        if (moveRequest != null || deleteRequest != null) onRequestHandled()
    }

    target?.let { full ->
        WntBottomSheet(onDismiss = onDismiss) {
            Text(
                ItemText.title(full.item),
                style = WntType.title,
                color = c.text1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (ItemActions.canOpen(full.item)) {
                SheetActionRow(R.drawable.ic_open_in_new, full.item.type.openLabel, onClick = {
                    onDismiss()
                    ItemActions.open(context, full.item)
                })
            }
            SheetActionRow(R.drawable.ic_folder_open, "Move to folder", detail = full.folder?.name ?: "Unsorted", onClick = {
                onDismiss()
                moving = full
            })
            SheetActionRow(R.drawable.ic_share, "Share", onClick = {
                onDismiss()
                ItemActions.share(context, full.item)
            })
            SheetActionRow(R.drawable.ic_delete, "Delete", destructive = true, onClick = {
                onDismiss()
                deleting = full
            })
        }
    }

    moving?.let { full ->
        FolderPickerSheet(
            folders = folders,
            selectedId = full.item.folderId,
            onPick = { folder ->
                moving = null
                onMove(full.item.id, folder)
            },
            onCreate = { name ->
                moving = null
                onCreateFolderAndMove(full.item.id, name)
            },
            onDismiss = { moving = null },
            autoLabel = "Unsorted",
            autoDetail = "Not in any folder",
        )
    }

    deleting?.let { full ->
        ConfirmDialog(
            title = "Delete this save?",
            text = "“${ItemText.title(full.item)}” and its voice notes will be removed from this phone. Your last backup keeps a copy.",
            confirmLabel = "Delete",
            onConfirm = {
                deleting = null
                onDelete(full.item.id)
            },
            onDismiss = { deleting = null },
        )
    }
}
