package com.willneedthis.app.presentation.capture

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.CapturedVoice
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.FolderPickerSheet
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.InnerTextField
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PlayButton
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SecondaryButton
import com.willneedthis.app.presentation.components.Waveform
import com.willneedthis.app.presentation.components.WntEaseOut
import com.willneedthis.app.presentation.components.WntSwitch
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import com.willneedthis.app.presentation.util.iconRes
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val LIVE_BARS = 28

@Composable
fun CaptureSheet(vm: CaptureViewModel, onClose: () -> Unit, onOpenItem: (String) -> Unit) {
    val c = Wnt.colors
    val state by vm.state.collectAsStateWithLifecycle()
    val voice by vm.voice.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
    val speechReady by vm.speechModelReady.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var pickingFolder by remember { mutableStateOf(false) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val listening = voice is VoiceInput.State.Listening
    val transcribing = voice is VoiceInput.State.Transcribing
    val unsaved = state.hasUnsavedWork || listening || transcribing
    val locked = state.saving || state.saveRequested || state.savedIds != null

    fun close(discard: Boolean) {
        if (closing) return
        closing = true
        if (discard) vm.discard()
        visible.targetState = false
    }

    fun requestClose() {
        when {
            closing || state.saving || state.saveRequested -> Unit
            state.savedIds != null -> close(discard = false)
            unsaved -> confirmDiscard = true
            else -> close(discard = true)
        }
    }

    LaunchedEffect(visible.currentState, visible.isIdle) {
        if (visible.isIdle && !visible.currentState && closing) onClose()
    }

    // Saved: confirm with a haptic, hold a beat so it registers, then get out of the way.
    LaunchedEffect(state.savedIds) {
        if (state.savedIds != null) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            delay(650)
            close(discard = false)
        }
    }

    BackHandler(enabled = !closing) { requestClose() }

    val toggleRecording = rememberMicAction {
        haptics.performHapticFeedback(
            if (vm.voice.state.value is VoiceInput.State.Listening) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
        )
        vm.toggleRecording()
    }
    var autoStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.mode) {
        if (state.mode == CaptureMode.RECORD && !autoStarted) {
            autoStarted = true
            toggleRecording()
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible.targetState) 1f else 0f,
        animationSpec = tween(if (visible.targetState) 300 else 200, easing = WntEaseOut),
        label = "scrim",
    )
    val dragFraction = if (sheetHeight > 0) (dragOffset / sheetHeight).coerceIn(0f, 1f) else 0f

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha * (1f - dragFraction) }
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                ) { requestClose() },
        )

        AnimatedVisibility(
            visibleState = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(320, easing = WntEaseOut)) { it },
            exit = slideOutVertically(tween(220, easing = WntEaseOut)) { it },
        ) {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .imePadding()
                    .offset { IntOffset(0, dragOffset.roundToInt()) }
                    .onSizeChanged { sheetHeight = it.height }
                    .clip(WntShapes.sheet)
                    .background(c.surface)
                    .border(1.dp, c.border, WntShapes.sheet)
                    .navigationBarsPadding(),
            ) {
                // Handle + header: the drag-to-dismiss zone (the body scrolls instead).
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            enabled = !closing,
                            state = rememberDraggableState { delta ->
                                val next = dragOffset + delta
                                // Rubber-band upwards; follow the finger downwards.
                                dragOffset = if (next < 0f) (next * 0.35f).coerceAtLeast(-with(density) { 20.dp.toPx() }) else next
                            },
                            onDragStopped = { velocity ->
                                val height = sheetHeight.toFloat()
                                val projected = dragOffset + velocity * 0.18f
                                val wantsClose = height > 0f && projected > height * 0.4f
                                when {
                                    wantsClose && !unsaved && !locked -> {
                                        closing = true
                                        vm.discard()
                                        animate(dragOffset, height, velocity, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)) { value, _ ->
                                            dragOffset = value
                                        }
                                        onClose()
                                    }
                                    else -> {
                                        animate(dragOffset, 0f, velocity, spring(dampingRatio = 1f, stiffness = 400f)) { value, _ ->
                                            dragOffset = value
                                        }
                                        if (wantsClose && unsaved && !locked) confirmDiscard = true
                                    }
                                }
                            },
                        ),
                ) {
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 8.dp)
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(WntShapes.pill)
                            .background(c.borderStrong),
                    )
                    SheetHeader(state = state, onClose = ::requestClose)
                }

                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    state.duplicate?.let { duplicate ->
                        val where = state.duplicateFolder?.let { " in $it" }.orEmpty()
                        InlineNotice(
                            text = "Already in your vault, saved ${Formatters.relative(duplicate.createdAt).lowercase().let { if (it.endsWith("ago") || it == "just now" || it == "yesterday") it else "on $it" }}$where.",
                            accent = false,
                            actionLabel = "View",
                            onAction = { onOpenItem(duplicate.id) },
                        )
                    }

                    if (state.mode == CaptureMode.SHARE && state.preview?.isEmpty == false) {
                        PreviewCard(state)
                    }

                    if (state.canTranscribeReel) {
                        ReelTranscribeRow(
                            checked = state.transcribeReel,
                            speechReady = speechReady,
                            enabled = !locked,
                            onChange = vm::setTranscribeReel,
                        )
                    }

                    if (state.mode == CaptureMode.NOTE) {
                        val focus = remember { FocusRequester() }
                        InnerTextField(
                            value = state.body,
                            onValueChange = vm::setBody,
                            placeholder = "What do you want to remember?",
                            minLines = 4,
                            maxLines = 12,
                            enabled = !locked,
                            modifier = Modifier.focusRequester(focus),
                        )
                        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    }

                    RecordCard(
                        voice = voice,
                        captured = state.captured,
                        speechReady = speechReady,
                        player = player,
                        enabled = !locked,
                        onToggle = toggleRecording,
                        onRedo = vm::redoRecording,
                        onPlay = vm::togglePreviewPlayback,
                        onSeek = vm::seekPreview,
                    )

                    FolderRow(
                        choice = state.folder,
                        aiReady = aiReady,
                        enabled = !locked,
                        onChange = { pickingFolder = true },
                    )

                    if (state.mode != CaptureMode.NOTE) {
                        InnerTextField(
                            value = state.note,
                            onValueChange = vm::setNote,
                            placeholder = "Type an extra note (optional)…",
                            enabled = !locked,
                        )
                    }

                    state.error?.let { message ->
                        InlineNotice(message, icon = R.drawable.ic_error, actionLabel = "OK", onAction = vm::dismissError)
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = ::requestClose,
                        enabled = !locked,
                        modifier = Modifier.weight(0.4f),
                    )
                    val saved = state.savedIds != null
                    val canSave = state.hasContent || listening || transcribing
                    PrimaryButton(
                        text = when {
                            saved -> "Saved"
                            aiReady -> "Save & Categorize"
                            else -> "Save"
                        },
                        icon = if (saved) R.drawable.ic_check else null,
                        onClick = vm::save,
                        enabled = canSave && !saved,
                        loading = state.saving || state.saveRequested,
                        modifier = Modifier.weight(0.6f),
                    )
                }
            }
        }
    }

    if (pickingFolder) {
        val selectedId = when (val choice = state.folder) {
            FolderChoice.Auto -> null
            is FolderChoice.Picked -> choice.folder.id
            is FolderChoice.FromVoice -> choice.folder.id
            is FolderChoice.FromNote -> choice.folder.id
        }
        FolderPickerSheet(
            folders = folders,
            selectedId = selectedId,
            onPick = { folder ->
                vm.pickFolder(folder)
                pickingFolder = false
            },
            onCreate = { name ->
                vm.createFolder(name)
                pickingFolder = false
            },
            onDismiss = { pickingFolder = false },
            autoLabel = if (aiReady) "Auto · AI decides" else "Unsorted",
            autoDetail = if (aiReady) "Filed from the link, your note and what you said" else "Add an AI key in Settings to file saves automatically",
        )
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard this save?",
            text = if (state.captured != null || listening) "Your voice note and anything you typed will be lost." else "What you typed will be lost.",
            confirmLabel = "Discard",
            onConfirm = {
                confirmDiscard = false
                close(discard = true)
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/** Instagram reel shared: offer to transcribe what's said in it into the save's notes. */
@Composable
private fun ReelTranscribeRow(checked: Boolean, speechReady: Boolean?, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(if (checked) c.accentSurface else c.surface2)
            .border(1.dp, if (checked) c.accentBorder else c.border, WntShapes.inner)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_voice_memo),
            contentDescription = null,
            tint = if (checked) c.accent else c.text2,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Transcribe what's said in the reel", style = WntType.body, color = c.text1)
            Text(
                if (speechReady == false) {
                    "Needs a speech model from Settings. It runs as soon as one is downloaded."
                } else {
                    "Fetches the reel's audio and adds the words to this save's notes. Runs on this phone."
                },
                style = WntType.caption,
                color = c.text3,
            )
        }
        WntSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SheetHeader(state: CaptureUiState, onClose: () -> Unit) {
    val c = Wnt.colors
    val type = when (state.mode) {
        CaptureMode.NOTE -> ItemType.NOTE
        CaptureMode.RECORD -> ItemType.VOICE_MEMO
        CaptureMode.SHARE -> state.preview?.takeUnless { it.isEmpty }?.type
    }
    val badge = type?.let {
        val count = state.preview?.fileCount ?: 0
        if (count > 1) "$count files" else it.label
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Will Need This", style = WntType.title, color = c.text1, maxLines = 1)
        Box(Modifier.weight(1f).padding(start = 10.dp, end = 10.dp)) {
            if (type != null && badge != null) {
                Pill(badge, icon = type.iconRes, style = PillStyle.Neutral, height = 32.dp)
            }
        }
        IconCircleButton(R.drawable.ic_close, contentDescription = "Close", onClick = onClose, size = 40.dp)
    }
}

@Composable
private fun PreviewCard(state: CaptureUiState) {
    val c = Wnt.colors
    val preview = state.preview ?: return
    val metadata = state.metadata
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.card)
            .background(c.surface2)
            .border(1.dp, c.border, WntShapes.card)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val isImageFile = preview.firstUri != null && preview.mimeType?.startsWith("image/") == true
        val image: Any? = metadata?.thumbnailUrl ?: if (isImageFile) preview.firstUri else null
        PreviewThumb(image, preview.type)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (preview.type == ItemType.NOTE) {
                Text(
                    preview.sharedText.orEmpty().trim(),
                    style = WntType.body,
                    color = c.text1,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                val title = metadata?.title ?: preview.title
                when {
                    title != null -> Text(title, style = WntType.cardTitle, color = c.text1, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    state.fetchingPreview -> Box(
                        Modifier
                            .padding(vertical = 4.dp)
                            .fillMaxWidth(0.7f)
                            .height(14.dp)
                            .clip(WntShapes.pill)
                            .background(c.surface3),
                    )
                    else -> Text(preview.type.label, style = WntType.cardTitle, color = c.text1, maxLines = 1)
                }
                val subtitle = when {
                    preview.url != null -> {
                        val who = metadata?.author?.let { if (it.startsWith("@") || it.contains(' ')) it else "@$it" }
                            ?: preview.handle?.let { "@$it" }
                        listOfNotNull(who, Formatters.shortUrl(preview.url)).joinToString(" · ")
                    }
                    preview.fileCount > 1 -> "${preview.fileCount} files"
                    else -> mimeLabel(preview.mimeType)
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = WntType.meta, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PreviewThumb(model: Any?, type: ItemType) {
    val c = Wnt.colors
    Box(
        Modifier
            .size(56.dp)
            .clip(if (type.isProfile) CircleShape else RoundedCornerShape(10.dp))
            .background(c.surface3),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(type.iconRes), contentDescription = null, tint = c.text3, modifier = Modifier.size(22.dp))
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun RecordCard(
    voice: VoiceInput.State,
    captured: CapturedVoice?,
    speechReady: Boolean?,
    player: VoicePlayer.State,
    enabled: Boolean,
    onToggle: () -> Unit,
    onRedo: () -> Unit,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
) {
    val c = Wnt.colors
    val listening = voice as? VoiceInput.State.Listening
    val transcribing = voice as? VoiceInput.State.Transcribing
    val active = listening != null || transcribing != null
    val idle = !active && captured == null
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (idle && enabled) Modifier.pressable(onClick = onToggle) else Modifier)
            .clip(WntShapes.card)
            .background(c.bg)
            .border(1.dp, if (active) c.accentBorder else c.border, WntShapes.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when {
            listening != null -> {
                CardLabel("Record & Save · Listening", accent = true) {
                    Text(Formatters.timer(listening.elapsedMs), style = WntType.mono.copy(fontSize = WntType.bodyStrong.fontSize), color = c.text1)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RecordButton(recording = true, onClick = onToggle)
                    val levels = listening.levels.takeLast(LIVE_BARS)
                    Waveform(
                        levels = levels + List(LIVE_BARS - levels.size) { 0.06f },
                        progress = levels.size / LIVE_BARS.toFloat(),
                        modifier = Modifier.weight(1f).height(44.dp),
                    )
                }
                TranscriptBox(status = speechStatus(speechReady)) {
                    Text("Say where it goes and why. Your words appear here when you stop.", style = WntType.body, color = c.text3)
                }
            }

            transcribing != null -> {
                CardLabel("Record & Save · Transcribing", accent = true) {
                    Text(Formatters.duration(transcribing.recording.durationMs), style = WntType.mono, color = c.text2)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RecordButton(recording = false, busy = true, onClick = {})
                    Waveform(
                        levels = transcribing.recording.waveform.map { it / 100f },
                        modifier = Modifier.weight(1f).height(44.dp),
                    )
                }
                TranscriptBox(status = speechStatus(speechReady)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text("Transcribing on this phone…", style = WntType.body, color = c.text2)
                    }
                }
            }

            captured != null -> {
                val playingThis = player.key == CaptureViewModel.PREVIEW_KEY
                CardLabel("Your voice note", accent = false) {
                    Pill(
                        "Redo",
                        icon = R.drawable.ic_refresh,
                        style = PillStyle.Outline,
                        height = 30.dp,
                        onClick = if (enabled) onRedo else null,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlayButton(playing = playingThis && player.isPlaying, onClick = onPlay, size = 48.dp)
                    Waveform(
                        levels = captured.recording.waveform.map { it / 100f },
                        progress = if (playingThis) player.progress else 1f,
                        onSeek = onSeek,
                        modifier = Modifier.weight(1f).height(40.dp),
                    )
                    val position = if (playingThis && player.positionMs > 0) "${Formatters.duration(player.positionMs)} / " else ""
                    Text(position + Formatters.duration(captured.recording.durationMs), style = WntType.mono, color = c.text2)
                }
                CapturedTranscript(captured)
            }

            else -> {
                CardLabel("Record & Save", accent = true) {
                    if (speechReady == true) Text("Offline ready", style = WntType.caption, color = c.success)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RecordButton(recording = false, onClick = onToggle, enabled = enabled)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Say why you're saving this", style = WntType.bodyStrong, color = c.text1)
                        Text(
                            if (speechReady == false) {
                                "No speech model yet. The audio is kept and transcribed once you add one in Settings."
                            } else {
                                "“Add this to Video Ideas, I want to recreate it next month.”"
                            },
                            style = WntType.caption,
                            color = c.text3,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardLabel(text: String, accent: Boolean, trailing: @Composable () -> Unit = {}) {
    val c = Wnt.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = WntType.sectionLabel, color = if (accent) c.accent else c.text3, modifier = Modifier.weight(1f))
        trailing()
    }
}

private data class SpeechStatus(val label: String, val good: Boolean)

private fun speechStatus(ready: Boolean?): SpeechStatus? = when (ready) {
    true -> SpeechStatus("Offline ready", good = true)
    false -> SpeechStatus("No model yet", good = false)
    null -> null
}

@Composable
private fun TranscriptBox(status: SpeechStatus?, content: @Composable () -> Unit) {
    val c = Wnt.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.surface)
            .border(1.dp, c.border, WntShapes.inner)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("WHISPER.CPP · ON-DEVICE STT", style = WntType.monoSmall, color = c.text3, maxLines = 1, modifier = Modifier.weight(1f))
            if (status != null) {
                Text(status.label, style = WntType.caption, color = if (status.good) c.success else c.text3)
            }
        }
        content()
    }
}

@Composable
private fun CapturedTranscript(captured: CapturedVoice) {
    val c = Wnt.colors
    val (status, body, isQuote) = when (captured.status) {
        TranscriptStatus.DONE -> Triple(SpeechStatus("Transcribed offline", true), captured.transcript.orEmpty(), true)
        TranscriptStatus.EMPTY -> Triple(SpeechStatus("No speech heard", false), "Nothing was said loud enough to transcribe. The audio is still saved.", false)
        TranscriptStatus.NO_MODEL -> Triple(
            SpeechStatus("No model yet", false),
            "The audio is saved. It's transcribed once you download a speech model in Settings.",
            false,
        )
        TranscriptStatus.FAILED -> Triple(
            SpeechStatus("Didn't work", false),
            "Transcription failed this time. The audio is saved, and you can retry from the item.",
            false,
        )
        TranscriptStatus.PENDING -> Triple(
            SpeechStatus("Saved as audio", false),
            "Auto-transcribe is off, so this is kept as audio. Transcribe it from the item whenever you like.",
            false,
        )
    }
    TranscriptBox(status) {
        Text(
            if (isQuote) "“$body”" else body,
            style = WntType.body,
            color = if (isQuote) c.text1 else c.text2,
        )
    }
}

@Composable
private fun RecordButton(recording: Boolean, onClick: () -> Unit, busy: Boolean = false, enabled: Boolean = true) {
    val c = Wnt.colors
    Box(
        Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(c.accentSurface),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .pressable(enabled = enabled && !busy, onClick = onClick)
                .size(48.dp)
                .clip(CircleShape)
                .background(c.accent)
                .semantics { contentDescription = if (recording) "Stop recording" else "Record a voice note" },
            contentAlignment = Alignment.Center,
        ) {
            when {
                busy -> CircularProgressIndicator(color = c.accentFg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                recording -> Box(Modifier.size(15.dp).clip(RoundedCornerShape(3.dp)).background(c.accentFg))
                else -> Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun FolderRow(choice: FolderChoice, aiReady: Boolean, enabled: Boolean, onChange: () -> Unit) {
    val c = Wnt.colors
    val onClick = if (enabled) onChange else null
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Folder", style = WntType.body, color = c.text2)
        Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterEnd) {
            when (choice) {
                FolderChoice.Auto -> Pill(
                    if (aiReady) "Auto · AI decides" else "Unsorted",
                    icon = if (aiReady) R.drawable.ic_hub else R.drawable.ic_inbox,
                    style = PillStyle.Neutral,
                    textStyle = WntType.chip,
                    height = 38.dp,
                    onClick = onClick,
                )
                is FolderChoice.Picked -> FolderPill(choice.folder.name, null, onClick)
                is FolderChoice.FromVoice -> FolderPill(choice.folder.name, "From voice", onClick)
                is FolderChoice.FromNote -> FolderPill(choice.folder.name, "From note", onClick)
            }
        }
        Pill("Change", style = PillStyle.Outline, textStyle = WntType.chip, height = 38.dp, onClick = onClick)
    }
}

@Composable
private fun FolderPill(name: String, reason: String?, onClick: (() -> Unit)?) {
    Pill(
        if (reason != null) "$name · $reason" else name,
        icon = R.drawable.ic_folder,
        style = PillStyle.Accent,
        textStyle = WntType.chip,
        height = 38.dp,
        onClick = onClick,
    )
}

private fun mimeLabel(mime: String?): String? {
    if (mime == null || mime == "*/*") return null
    val kind = mime.substringBefore('/')
    val sub = mime.substringAfter('/', "")
    return when {
        sub == "pdf" -> "PDF document"
        sub.contains("wordprocessing") || sub == "msword" -> "Word document"
        sub.contains("spreadsheet") || sub.contains("excel") -> "Spreadsheet"
        sub.contains("presentation") || sub.contains("powerpoint") -> "Presentation"
        sub == "zip" -> "ZIP archive"
        kind == "image" -> if (sub.isEmpty() || sub == "*") "Image" else "${sub.uppercase().replace("JPEG", "JPG")} image"
        kind == "video" -> "Video"
        kind == "audio" -> if (sub == "mpeg") "MP3 audio" else "Audio"
        kind == "text" -> "Text file"
        else -> "File"
    }
}
