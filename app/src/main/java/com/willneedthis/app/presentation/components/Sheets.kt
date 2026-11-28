package com.willneedthis.app.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType

/** Bottom sheet with the app's surface, 24dp top corners and a drag handle. */
@Composable
fun WntBottomSheet(onDismiss: () -> Unit, skipPartiallyExpanded: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val c = Wnt.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        containerColor = c.surface,
        contentColor = c.text1,
        shape = WntShapes.sheet,
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).width(36.dp).height(4.dp).clip(WntShapes.pill).background(c.borderStrong))
        },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), content = content)
    }
}

@Composable
fun SheetActionRow(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    detail: String? = null,
) {
    val c = Wnt.colors
    val tint = if (destructive) c.accent else c.text1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowClickable(onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = if (destructive) c.accent else c.text2, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = WntType.body, color = tint)
            if (detail != null) Text(detail, style = WntType.caption, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Folder chooser. [autoLabel] adds a first row that hands the choice back to the AI
 * (or to Unsorted), reported as onPick(null).
 */
@Composable
fun FolderPickerSheet(
    folders: List<FolderEntity>,
    selectedId: String?,
    onPick: (FolderEntity?) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    autoLabel: String? = null,
    autoDetail: String? = null,
) {
    val c = Wnt.colors
    var creating by remember { mutableStateOf(false) }
    WntBottomSheet(onDismiss = onDismiss) {
        Text("Choose a folder", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            if (autoLabel != null) {
                item(key = "auto") {
                    FolderOptionRow(
                        icon = R.drawable.ic_hub,
                        name = autoLabel,
                        detail = autoDetail,
                        selected = selectedId == null,
                        onClick = { onPick(null) },
                    )
                }
            }
            items(folders, key = { it.id }) { folder ->
                FolderOptionRow(
                    icon = R.drawable.ic_folder,
                    name = folder.name,
                    detail = if (folder.isAiGenerated) "Created by AI" else null,
                    selected = folder.id == selectedId,
                    onClick = { onPick(folder) },
                )
            }
            item(key = "new") {
                FolderOptionRow(
                    icon = R.drawable.ic_create_folder,
                    name = "New folder…",
                    detail = null,
                    selected = false,
                    accent = true,
                    onClick = { creating = true },
                )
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
                onCreate(name)
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun FolderOptionRow(
    @DrawableRes icon: Int,
    name: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Boolean = false,
) {
    val c = Wnt.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowClickable(onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (selected || accent) c.accentSurface else c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = if (selected || accent) c.accent else c.text2, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = WntType.body, color = if (accent) c.accent else c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = WntType.caption, color = c.text3, maxLines = 2)
        }
        if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun TextEntryDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    singleLine: Boolean = true,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    allowEmpty: Boolean = false,
) {
    val c = Wnt.colors
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = WntShapes.card,
        title = { Text(title, style = WntType.title, color = c.text1) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder, style = WntType.body, color = c.text3) },
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 3,
                maxLines = if (singleLine) 1 else 6,
                textStyle = WntType.body.copy(color = c.text1),
                shape = WntShapes.inner,
                colors = wntTextFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
                keyboardActions = KeyboardActions(onDone = { if (allowEmpty || text.isNotBlank()) onConfirm(text.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = allowEmpty || text.isNotBlank()) {
                Text(confirmLabel, style = WntType.button, color = if (allowEmpty || text.isNotBlank()) c.accent else c.text3)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = WntType.button, color = c.text2) }
        },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    val c = Wnt.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = WntShapes.card,
        title = { Text(title, style = WntType.title, color = c.text1) },
        text = { Text(text, style = WntType.bodySmall, color = c.text2) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, style = WntType.button, color = if (destructive) c.accent else c.text1)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = WntType.button, color = c.text2) }
        },
    )
}

@Composable
fun wntTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Wnt.colors.accentBorder,
    unfocusedBorderColor = Wnt.colors.border,
    focusedContainerColor = Wnt.colors.surface2,
    unfocusedContainerColor = Wnt.colors.surface2,
    cursorColor = Wnt.colors.accent,
    focusedTextColor = Wnt.colors.text1,
    unfocusedTextColor = Wnt.colors.text1,
)

/** Single-select segmented choice built from pills. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Row(
        modifier = modifier.fillMaxWidth().clip(WntShapes.pill).background(c.surface2).border(1.dp, c.border, WntShapes.pill).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(WntShapes.pill)
                    .background(if (isSelected) c.surface else Color.Transparent)
                    .then(if (isSelected) Modifier.border(1.dp, c.borderStrong, WntShapes.pill) else Modifier)
                    .pressable(onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = WntType.buttonSmall, color = if (isSelected) c.text1 else c.text2)
            }
        }
    }
}
