package com.willneedthis.app.presentation.detail

import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.MediaTranscriptStatus
import com.willneedthis.app.domain.model.ProcessingStep
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.SaveCaptureUseCase
import com.willneedthis.app.presentation.common.ItemActions
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.FolderPickerSheet
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.ItemCardSkeleton
import com.willneedthis.app.presentation.components.ItemText
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PlayButton
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.GooeyDots
import com.willneedthis.app.presentation.components.HighlightedText
import com.willneedthis.app.presentation.components.AiPanel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.ValueRow
import com.willneedthis.app.presentation.components.Waveform
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.WntCard
import com.willneedthis.app.presentation.components.WntDivider
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.previewModel
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import com.willneedthis.app.presentation.util.iconRes
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

@Composable
fun ItemDetailScreen(
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenTag: (String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: ItemDetailViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val load by vm.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val chatTarget by vm.chatTarget.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val voice by vm.voice.state.collectAsStateWithLifecycle()
    val voiceMessage by vm.voiceMessage.collectAsStateWithLifecycle()
    val transcribing by vm.transcribing.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val onRecord = rememberMicAction(vm::toggleRecording)
    // A downloaded copy of the reel, for when Instagram won't hand the video over.
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::transcribeReelFrom)
    }

    var menu by remember { mutableStateOf(false) }
    var pickingFolder by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf(false) }
    var editingText by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var addingTag by remember { mutableStateOf(false) }
    var tagSheet by remember { mutableStateOf<String?>(null) }
    var reminderSheet by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Deleted while open (here, from a notification, or a restore): leave quietly.
    LaunchedEffect(load) {
        if (load is ItemDetailViewModel.Load.Missing) onBack()
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        vm.dismissMessage()
    }

    val full = (load as? ItemDetailViewModel.Load.Ready)?.full
    val item = full?.item
    val canOpen = item != null && ItemActions.canOpen(item)

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Wnt.gutter)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconCircleButton(R.drawable.ic_back, contentDescription = "Back", onClick = onBack)
            Box(Modifier.weight(1f))
            if (item != null && canOpen) {
                PrimaryButton(
                    item.type.openLabel,
                    icon = R.drawable.ic_open_in_new,
                    onClick = { ItemActions.open(context, item) },
                    height = 40.dp,
                )
            }
            if (item != null) {
                IconCircleButton(R.drawable.ic_more_vert, contentDescription = "More options", onClick = { menu = true })
            }
        }

        if (full == null || item == null) {
            Column(Modifier.padding(horizontal = Wnt.gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ItemCardSkeleton()
                ItemCardSkeleton()
            }
            return@Column
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = Wnt.gutter, end = Wnt.gutter, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Hero(
                full,
                onOpen = when {
                    canOpen -> ({ ItemActions.open(context, item) })
                    // A written note opens its editor: tapping the text is the natural way to fix it.
                    item.type == ItemType.NOTE -> ({ editingText = true })
                    else -> null
                },
            )

            item.processingStep?.let { step -> SpinnerLine("$step…") }

            voiceMessage?.let { message ->
                InlineNotice(message, actionLabel = "OK", onAction = vm::dismissVoiceMessage)
            }

            VoiceCard(
                notes = full.voiceNotes.sortedByDescending { it.createdAt },
                player = player,
                voice = voice,
                transcribingNow = transcribing || item.processingStep == ProcessingStep.TRANSCRIBING,
                onToggle = vm::togglePlay,
                onSeek = vm::seek,
                onRecord = onRecord,
                onCancelRecording = vm::cancelRecording,
                onTranscribe = vm::transcribeNow,
                onOpenSettings = onOpenSettings,
            )

            AiCard(
                full = full,
                aiReady = chatTarget != null,
                onRerun = vm::reorganize,
                onPickFolder = { pickingFolder = true },
                onReminder = { reminderSheet = true },
                onTag = { tagSheet = it },
                onAddTag = { addingTag = true },
                onOpenSettings = onOpenSettings,
            )

            NoteCard(note = item.userNote, onEdit = { editingNote = true })

            if (SaveCaptureUseCase.canTranscribeAudio(item.type) || item.mediaTranscriptStatus != null) {
                ReelTranscriptCard(
                    item = item,
                    onTranscribe = vm::transcribeReel,
                    onPickVideo = { pickVideo.launch(arrayOf("video/*", "audio/*")) },
                    onCopy = { text ->
                        ItemActions.copyText(context, "Said in the reel", text)
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                    onSaveAsNote = vm::saveReelTranscriptAsNote,
                    onOpenSettings = onOpenSettings,
                )
            }

            DetailsCard(full, onOpenLink = { ItemActions.open(context, item) }, onCopyLink = {
                ItemActions.copyLink(context, item)
                Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
            })
        }
    }

    if (item == null) return // item is full?.item, so full is non-null below too

    if (menu) {
        WntBottomSheet(onDismiss = { menu = false }) {
            full.folder?.let { folder ->
                SheetActionRow(R.drawable.ic_folder_open, "Open folder", detail = folder.name, onClick = {
                    menu = false
                    onOpenFolder(folder.id)
                })
            }
            if (item.type == ItemType.NOTE) {
                SheetActionRow(R.drawable.ic_edit, "Edit note", detail = "Change what the note says", onClick = {
                    menu = false
                    editingText = true
                })
            }
            SheetActionRow(R.drawable.ic_text_doc, "Rename", detail = if (item.titleLocked) "Change your title" else "Give it a title for lists and search", onClick = {
                menu = false
                renaming = true
            })
            SheetActionRow(R.drawable.ic_share, "Share", onClick = {
                menu = false
                ItemActions.share(context, item)
            })
            if (item.url != null || item.sharedText != null) {
                SheetActionRow(R.drawable.ic_copy, if (item.url != null) "Copy link" else "Copy text", onClick = {
                    menu = false
                    ItemActions.copyLink(context, item)
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                })
            }
            if (chatTarget != null) {
                SheetActionRow(R.drawable.ic_refresh, "Re-organize with AI", detail = "A folder you picked stays put", onClick = {
                    menu = false
                    vm.reorganize()
                })
            }
            SheetActionRow(R.drawable.ic_delete, "Delete", destructive = true, onClick = {
                menu = false
                confirmDelete = true
            })
        }
    }

    if (pickingFolder) {
        FolderPickerSheet(
            folders = folders,
            selectedId = item.folderId,
            onPick = { folder ->
                pickingFolder = false
                vm.moveToFolder(folder)
            },
            onCreate = { name ->
                pickingFolder = false
                vm.createFolderAndMove(name)
            },
            onDismiss = { pickingFolder = false },
            autoLabel = "Unsorted",
            autoDetail = "Not in any folder",
        )
    }

    if (editingNote) {
        TextEntryDialog(
            title = "Your note",
            initial = item.userNote.orEmpty(),
            placeholder = "What's this for?",
            confirmLabel = "Save",
            singleLine = false,
            capitalization = KeyboardCapitalization.Sentences,
            allowEmpty = true,
            onConfirm = { text ->
                editingNote = false
                if (text.trim() != item.userNote.orEmpty().trim()) vm.setNote(text)
            },
            onDismiss = { editingNote = false },
        )
    }

    if (editingText) {
        TextEntryDialog(
            title = "Edit note",
            initial = item.sharedText.orEmpty(),
            placeholder = "Write something",
            confirmLabel = "Save",
            singleLine = false,
            capitalization = KeyboardCapitalization.Sentences,
            onConfirm = { text ->
                editingText = false
                if (text.trim() != item.sharedText.orEmpty().trim()) vm.setText(text)
            },
            onDismiss = { editingText = false },
        )
    }

    if (renaming) {
        TextEntryDialog(
            title = "Rename",
            initial = item.title.orEmpty(),
            placeholder = ItemText.title(item),
            confirmLabel = "Save",
            capitalization = KeyboardCapitalization.Sentences,
            allowEmpty = true,
            onConfirm = { text ->
                renaming = false
                if (text.trim() != item.title.orEmpty().trim()) vm.rename(text)
            },
            onDismiss = { renaming = false },
        )
    }

    if (addingTag) {
        TextEntryDialog(
            title = "Add a tag",
            initial = "",
            placeholder = "e.g. lighting",
            confirmLabel = "Add",
            capitalization = KeyboardCapitalization.None,
            onConfirm = { tag ->
                addingTag = false
                vm.addTag(tag)
            },
            onDismiss = { addingTag = false },
        )
    }

    tagSheet?.let { tag ->
        WntBottomSheet(onDismiss = { tagSheet = null }) {
            Text("#$tag", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetActionRow(R.drawable.ic_tag, "Show every save tagged #$tag", onClick = {
                tagSheet = null
                onOpenTag(tag)
            })
            SheetActionRow(R.drawable.ic_close, "Remove from this save", destructive = true, onClick = {
                tagSheet = null
                vm.removeTag(tag)
            })
        }
    }

    if (reminderSheet) {
        WntBottomSheet(onDismiss = { reminderSheet = false }) {
            Text("Remind me", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            reminderPresets().forEach { preset ->
                SheetActionRow(R.drawable.ic_schedule, preset.label, detail = Formatters.dayAndTime(preset.at), onClick = {
                    reminderSheet = false
                    vm.setReminder(preset.at)
                })
            }
            SheetActionRow(R.drawable.ic_edit, "Pick a date and time…", onClick = {
                reminderSheet = false
                pickingDate = true
            })
            if (item.reminderAt != null) {
                SheetActionRow(R.drawable.ic_close, "Remove reminder", destructive = true, onClick = {
                    reminderSheet = false
                    vm.setReminder(null)
                })
            }
        }
    }

    if (pickingDate) {
        val todayUtc = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = todayUtc,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = false
                    pickedDate = dateState.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                }) { Text("Next", color = c.text1) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel", color = c.text2) } },
        ) {
            DatePicker(state = dateState)
        }
    }

    pickedDate?.let { date ->
        val timeState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            containerColor = c.surface,
            title = { Text("Time", style = WntType.title, color = c.text1) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val at = date.atTime(LocalTime.of(timeState.hour, timeState.minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (at <= System.currentTimeMillis()) {
                        Toast.makeText(context, "Pick a time in the future", Toast.LENGTH_SHORT).show()
                    } else {
                        pickedDate = null
                        vm.setReminder(at)
                    }
                }) { Text("Set reminder", color = c.text1) }
            },
            dismissButton = { TextButton(onClick = { pickedDate = null }) { Text("Cancel", color = c.text2) } },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this save?",
            text = "“${ItemText.title(item)}” and its voice notes will be removed from this phone. Your last backup keeps a copy.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                vm.delete(onDone = onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun Hero(full: ItemWithRelations, onOpen: (() -> Unit)?) {
    val c = Wnt.colors
    val item = full.item
    val image = item.previewModel()
    val badge = ItemText.badge(full)
    val byline = listOfNotNull(
        item.author?.let { if (it.startsWith("@") || it.contains(' ')) it else "@$it" },
        Formatters.date(item.createdAt),
    ).joinToString(" · ")

    if (image != null && item.type != ItemType.NOTE) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (item.type == ItemType.IMAGE) 280.dp else 184.dp)
                .then(if (onOpen != null) Modifier.pressable(onClick = onOpen) else Modifier)
                .clip(WntShapes.card)
                .background(c.surface2),
        ) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.3f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
            )
            Pill(badge, icon = item.type.iconRes, style = PillStyle.White, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(byline, style = WntType.meta, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    ItemText.title(item),
                    style = WntType.title.copy(fontSize = WntType.title.fontSize * 0.9f, lineHeight = WntType.title.lineHeight * 0.92f),
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        WntCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
            Pill(badge, icon = item.type.iconRes, style = PillStyle.Neutral)
            if (item.type == ItemType.NOTE && !item.sharedText.isNullOrBlank()) {
                if (item.titleLocked && !item.title.isNullOrBlank()) {
                    Text(item.title, style = WntType.title, color = c.text1, modifier = Modifier.padding(top = 12.dp))
                }
                Text(item.sharedText, style = WntType.body, color = c.text1, modifier = Modifier.padding(top = 12.dp))
            } else {
                Text(ItemText.title(item), style = WntType.title, color = c.text1, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
            }
            Text(byline, style = WntType.meta, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun CardHeader(text: String, @Suppress("UNUSED_PARAMETER") accent: Boolean = false, trailing: @Composable () -> Unit = {}) {
    val c = Wnt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = WntType.sectionLabel, color = c.text2, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    val c = Wnt.colors
    Text(
        text,
        style = WntType.buttonSmall,
        color = c.text1,
        modifier = Modifier
            .clip(WntShapes.pill)
            .rowClickable(onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
private fun VoiceCard(
    notes: List<VoiceNoteEntity>,
    player: VoicePlayer.State,
    voice: VoiceInput.State,
    transcribingNow: Boolean,
    onToggle: (VoiceNoteEntity) -> Unit,
    onSeek: (VoiceNoteEntity, Float) -> Unit,
    onRecord: () -> Unit,
    onCancelRecording: () -> Unit,
    onTranscribe: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Wnt.colors
    WntCard {
        CardHeader(
            when {
                notes.size > 1 -> "Your voice notes"
                notes.size == 1 -> "Your voice note"
                else -> "Add a voice note"
            },
            accent = true,
        )
        if (notes.isEmpty()) {
            Text(
                "Say what this is for, or where it should go. It's turned into text on this phone and the AI files it again.",
                style = WntType.body,
                color = c.text2,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        notes.forEachIndexed { index, note ->
            if (index > 0) WntDivider(Modifier.padding(top = 14.dp))
            VoiceNoteBlock(note, player, transcribingNow, onToggle, onSeek, onTranscribe, onOpenSettings)
        }
        Box(Modifier.padding(top = 14.dp)) {
            RecorderRow(voice = voice, hasNotes = notes.isNotEmpty(), onRecord = onRecord, onCancel = onCancelRecording)
        }
    }
}

@Composable
private fun VoiceNoteBlock(
    note: VoiceNoteEntity,
    player: VoicePlayer.State,
    transcribingNow: Boolean,
    onToggle: (VoiceNoteEntity) -> Unit,
    onSeek: (VoiceNoteEntity, Float) -> Unit,
    onTranscribe: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Wnt.colors
    val active = player.key == note.id
    if (note.hasAudio) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PlayButton(playing = active && player.isPlaying, onClick = { onToggle(note) }, size = 48.dp)
            Waveform(
                levels = note.waveformLevels,
                progress = if (active) player.progress else 0f,
                onSeek = { fraction -> onSeek(note, fraction) },
                modifier = Modifier.weight(1f).height(44.dp),
            )
            val position = if (active) "${Formatters.duration(player.positionMs)} / " else ""
            Text(position + Formatters.duration(note.durationMs), style = WntType.mono, color = c.text2)
        }
    } else {
        // "Keep voice recordings" is off: the words stayed, the audio was deleted.
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(R.drawable.ic_voice_memo), contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp))
            Text("Recording deleted · text kept", style = WntType.bodySmall, color = c.text3, modifier = Modifier.weight(1f))
            Text(Formatters.duration(note.durationMs), style = WntType.mono, color = c.text3)
        }
    }
    if (note.transcriptStatus == TranscriptStatus.DONE && !note.transcript.isNullOrBlank()) {
        SelectionContainer {
            HighlightedText(note.transcript.trim(), modifier = Modifier.padding(top = 12.dp))
        }
        return
    }
    Column(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.surface2)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (note.transcriptStatus) {
            TranscriptStatus.DONE -> Text("No speech was heard in this recording.", style = WntType.body, color = c.text3)
            TranscriptStatus.EMPTY -> Text("No speech was heard in this recording.", style = WntType.body, color = c.text3)
            TranscriptStatus.PENDING, TranscriptStatus.NO_MODEL, TranscriptStatus.FAILED -> when {
                transcribingNow -> SpinnerLine("Transcribing on this phone…")
                note.transcriptStatus == TranscriptStatus.NO_MODEL -> {
                    Text("Not transcribed yet: this phone has no speech model. The audio is safe.", style = WntType.body, color = c.text2)
                    Pill("Get a speech model", icon = R.drawable.ic_download, style = PillStyle.Accent, height = 34.dp, onClick = onOpenSettings)
                }
                note.transcriptStatus == TranscriptStatus.FAILED -> {
                    Text("Transcription didn't work last time.", style = WntType.body, color = c.text2)
                    Pill("Try again", icon = R.drawable.ic_refresh, style = PillStyle.Accent, height = 34.dp, onClick = onTranscribe)
                }
                else -> {
                    Text("Not transcribed yet.", style = WntType.body, color = c.text2)
                    Pill("Transcribe now", icon = R.drawable.ic_mic, style = PillStyle.Accent, height = 34.dp, onClick = onTranscribe)
                }
            }
        }
    }
}

@Composable
private fun RecorderRow(voice: VoiceInput.State, hasNotes: Boolean, onRecord: () -> Unit, onCancel: () -> Unit) {
    val c = Wnt.colors
    when (voice) {
        is VoiceInput.State.Listening -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .pressable(onClick = onRecord)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(13.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).background(c.accentFg))
            }
            Waveform(levels = voice.levels, modifier = Modifier.weight(1f).height(32.dp))
            Text(Formatters.timer(voice.elapsedMs), style = WntType.mono, color = c.text1)
            IconCircleButton(R.drawable.ic_close, contentDescription = "Discard recording", onClick = onCancel, size = 36.dp, bordered = false, background = c.surface2)
        }
        is VoiceInput.State.Transcribing -> SpinnerLine("Transcribing on this phone…")
        else -> Pill(
            if (hasNotes) "Record another note" else "Record a voice note",
            icon = R.drawable.ic_mic,
            style = PillStyle.Outline,
            textStyle = WntType.chip,
            height = 40.dp,
            onClick = onRecord,
        )
    }
}

@Composable
private fun AiCard(
    full: ItemWithRelations,
    aiReady: Boolean,
    onRerun: () -> Unit,
    onPickFolder: () -> Unit,
    onReminder: () -> Unit,
    onTag: (String) -> Unit,
    onAddTag: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Wnt.colors
    val item = full.item
    val organizing = item.processingStep == ProcessingStep.ORGANIZING
    WntCard {
        CardHeader("Filed by your AI") {
            when {
                organizing -> GooeyDots(color = c.text2, dot = 4.dp)
                aiReady -> TextAction("Re-run", onRerun)
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Folder", style = WntType.body, color = c.text2)
                Text(
                    when {
                        full.folder == null -> "Not filed yet"
                        item.folderLocked -> "Chosen by you"
                        else -> "Chosen by AI"
                    },
                    style = WntType.caption,
                    color = c.text3,
                )
            }
            Pill(
                full.folder?.name ?: "Unsorted",
                icon = R.drawable.ic_folder,
                style = if (full.folder != null) PillStyle.Accent else PillStyle.Raised,
                height = 40.dp,
                onClick = onPickFolder,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        val intent = item.aiIntent ?: item.aiAction
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                intent != null -> AiPanel(label = "What it's for") {
                    SelectionContainer { Text(intent, style = WntType.intent, color = c.onAi) }
                }
                organizing -> SpinnerLine("Organizing with AI…")
                !aiReady -> {
                    Text("Add an AI key in Settings and a folder, intent and tags get filled in for you.", style = WntType.body, color = c.text3)
                    Pill("Open Settings", icon = R.drawable.ic_key, style = PillStyle.Accent, height = 34.dp, onClick = onOpenSettings)
                }
                item.aiStatus == AiStatus.FAILED -> {
                    Text(item.aiError ?: "The AI couldn't organize this one.", style = WntType.body, color = c.text2)
                    Pill("Try again", icon = R.drawable.ic_refresh, style = PillStyle.Accent, height = 34.dp, onClick = onRerun)
                }
                item.aiStatus == AiStatus.PENDING -> Text("Waiting for your AI…", style = WntType.body, color = c.text3)
                else -> Text("Nothing specific to do with this one.", style = WntType.body, color = c.text3)
            }
        }

        ReminderRow(item.reminderAt, onClick = onReminder, modifier = Modifier.padding(top = 14.dp))

        FlowRow(
            Modifier.padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            full.tagNames.forEach { tag ->
                Pill("#$tag", style = PillStyle.Raised, height = 36.dp, onClick = { onTag(tag) })
            }
            Pill("Tag", icon = R.drawable.ic_add, style = PillStyle.Dashed, height = 36.dp, onClick = onAddTag)
        }

        item.aiModel?.let { model ->
            Text(
                "filed by ${Formatters.modelName(model)}",
                style = WntType.mono,
                color = c.text3,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun ReminderRow(at: Long?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    val upcoming = at != null && at > System.currentTimeMillis()
    Row(
        modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.surface2)
            .rowClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_bell), contentDescription = null, tint = if (at != null) c.text1 else c.text3, modifier = Modifier.size(20.dp))
        if (at != null) {
            Text("Reminder · ${Formatters.dayAndTime(at)}", style = WntType.bodyStrong, color = c.text1, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (upcoming) "Active" else "Done", style = WntType.bodySmall, color = c.text2)
        } else {
            Text("Add a reminder", style = WntType.body, color = c.text2, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun NoteCard(note: String?, onEdit: () -> Unit) {
    val c = Wnt.colors
    WntCard {
        CardHeader("Your note", accent = false) {
            TextAction(if (note.isNullOrBlank()) "Add" else "Edit", onEdit)
        }
        if (note.isNullOrBlank()) {
            Text(
                "Add context in your own words. Changing it lets the AI re-file the save.",
                style = WntType.body,
                color = c.text3,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            SelectionContainer {
                Text(note, style = WntType.body, color = c.text1, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/**
 * What's said in a reel: the video's audio, transcribed on this phone. It's searchable, the
 * AI reads it when filing, and it can be kept as a note of its own.
 */
@Composable
private fun ReelTranscriptCard(
    item: SavedItemEntity,
    onTranscribe: () -> Unit,
    onPickVideo: () -> Unit,
    onCopy: (String) -> Unit,
    onSaveAsNote: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Wnt.colors
    val status = item.mediaTranscriptStatus
    val transcript = item.mediaTranscript?.trim()?.takeIf { it.isNotEmpty() }
    WntCard {
        CardHeader("What's said in the reel") {
            if (status == MediaTranscriptStatus.DONE && transcript != null) {
                TextAction("Copy") { onCopy(transcript) }
            } else {
                Text("on this phone", style = WntType.meta, color = c.text3)
            }
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (status) {
                null -> {
                    Text(
                        "Get the reel's audio and turn what's said into text. It runs on this phone and keeps going if you leave.",
                        style = WntType.body,
                        color = c.text2,
                    )
                    Pill("Transcribe the reel's audio", icon = R.drawable.ic_voice_memo, style = PillStyle.Accent, height = 38.dp, onClick = onTranscribe)
                }
                MediaTranscriptStatus.PENDING -> SpinnerLine(
                    if (item.processingStep == ProcessingStep.TRANSCRIBING_MEDIA) "Transcribing the reel's audio…" else "Waiting to start…",
                )
                MediaTranscriptStatus.DONE -> {
                    if (transcript != null) {
                        TranscriptText(transcript)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Save as a note", icon = R.drawable.ic_note, style = PillStyle.Accent, height = 36.dp, onClick = onSaveAsNote)
                            Pill("Transcribe again", icon = R.drawable.ic_refresh, style = PillStyle.Outline, textStyle = WntType.chip, height = 36.dp, onClick = onTranscribe)
                        }
                    } else {
                        Text("No speech was found in this reel.", style = WntType.body, color = c.text3)
                    }
                }
                MediaTranscriptStatus.EMPTY -> {
                    Text("No speech was found in this reel. It may be music only.", style = WntType.body, color = c.text3)
                    Pill("Try again", icon = R.drawable.ic_refresh, style = PillStyle.Outline, textStyle = WntType.chip, height = 36.dp, onClick = onTranscribe)
                }
                MediaTranscriptStatus.NO_MODEL -> {
                    Text("This phone needs a speech model first. Download one in Settings and the reel is transcribed then.", style = WntType.body, color = c.text2)
                    Pill("Get a speech model", icon = R.drawable.ic_download, style = PillStyle.Accent, height = 36.dp, onClick = onOpenSettings)
                }
                MediaTranscriptStatus.NO_MEDIA -> {
                    Text(
                        "Instagram didn't hand over the video. It may be private or removed. If you saved a copy of it, choose that file.",
                        style = WntType.body,
                        color = c.text2,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Choose the video", icon = R.drawable.ic_video, style = PillStyle.Accent, height = 36.dp, onClick = onPickVideo)
                        Pill("Try again", icon = R.drawable.ic_refresh, style = PillStyle.Outline, textStyle = WntType.chip, height = 36.dp, onClick = onTranscribe)
                    }
                }
                MediaTranscriptStatus.FAILED -> {
                    Text("Transcribing the reel didn't work last time.", style = WntType.body, color = c.text2)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Try again", icon = R.drawable.ic_refresh, style = PillStyle.Accent, height = 36.dp, onClick = onTranscribe)
                        Pill("Choose the video", icon = R.drawable.ic_video, style = PillStyle.Outline, textStyle = WntType.chip, height = 36.dp, onClick = onPickVideo)
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptText(text: String) {
    val c = Wnt.colors
    var expanded by remember { mutableStateOf(false) }
    val long = text.length > 280
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.surface2)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        SelectionContainer {
            Text(
                text,
                style = WntType.intent,
                color = c.text1,
                maxLines = if (expanded || !long) Int.MAX_VALUE else 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (long) {
            Box(Modifier.padding(top = 4.dp)) {
                TextAction(if (expanded) "Show less" else "Show all") { expanded = !expanded }
            }
        }
    }
}

@Composable
private fun DetailsCard(full: ItemWithRelations, onOpenLink: () -> Unit, onCopyLink: () -> Unit) {
    val c = Wnt.colors
    val item = full.item
    WntCard {
        CardHeader("Details", accent = false)
        Column(Modifier.padding(top = 6.dp)) {
            ValueRow("Saved", Formatters.dayAndTime(item.createdAt), valueStyle = WntType.body)
            item.url?.let { url ->
                ValueRow("Link", Formatters.shortUrl(url), valueStyle = WntType.body, onClick = onOpenLink, trailing = {
                    IconCircleButton(R.drawable.ic_copy, contentDescription = "Copy link", onClick = onCopyLink, size = 34.dp, bordered = false, background = Color.Transparent)
                })
            }
            item.fileName?.let { name ->
                val size = item.fileSize?.let { " · ${Formatters.bytes(it)}" }.orEmpty()
                ValueRow("File", name + size, valueStyle = WntType.body)
            }
            item.siteName?.takeIf { item.author == null || it != item.author }?.let { ValueRow("From", it, valueStyle = WntType.body) }
        }
        item.aiSummary?.let { DetailText("Summary", it) }
        item.description?.takeIf { it.isNotBlank() }?.let { DetailText("Caption", it) }
        item.ocrText?.takeIf { it.isNotBlank() }?.let { DetailText("Text in image", it, mono = true) }
        if (item.sharedText != null && item.type != ItemType.NOTE && item.sharedText.trim() != item.url) {
            DetailText("Shared text", item.sharedText)
        }
    }
}

@Composable
private fun ColumnScope.DetailText(label: String, text: String, mono: Boolean = false) {
    val c = Wnt.colors
    var expanded by remember { mutableStateOf(false) }
    val long = text.length > 220
    Text(label, style = WntType.body, color = c.text2, modifier = Modifier.padding(top = 14.dp, start = 4.dp))
    SelectionContainer {
        Text(
            text.trim(),
            style = if (mono) WntType.mono else WntType.body,
            color = c.text1,
            maxLines = if (expanded || !long) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        )
    }
    if (long) {
        Box(Modifier.padding(top = 2.dp)) {
            TextAction(if (expanded) "Show less" else "Show more") { expanded = !expanded }
        }
    }
}

private data class ReminderPreset(val label: String, val at: Long)

/** Quick picks, skipping any that are already in the past. */
private fun reminderPresets(now: ZonedDateTime = ZonedDateTime.now()): List<ReminderPreset> {
    val today = now.toLocalDate()
    val zone = now.zone
    fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone)
    val candidates = listOf(
        "This evening" to at(today, 18),
        "Tomorrow morning" to at(today.plusDays(1), 9),
        "This weekend" to at(today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)), 10),
        "Next week" to at(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), 9),
        "In a month" to at(today.plusMonths(1), 9),
    )
    return candidates
        .filter { (_, time) -> time.isAfter(now.plusMinutes(30)) }
        .map { (label, time) -> ReminderPreset(label, time.toInstant().toEpochMilli()) }
}
