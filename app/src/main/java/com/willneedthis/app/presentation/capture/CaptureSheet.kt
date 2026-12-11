package com.willneedthis.app.presentation.capture

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.CapturedVoice
import com.willneedthis.app.domain.usecase.SharedPayload
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.AiPanel
import com.willneedthis.app.presentation.components.isTextCrowded
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.FolderPickerSheet
import com.willneedthis.app.presentation.components.GooeyDots
import com.willneedthis.app.presentation.components.HighlightedText
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.InnerSurface
import com.willneedthis.app.presentation.components.InnerTextField
import com.willneedthis.app.presentation.components.LogoMark
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SecondaryButton
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.Waveform
import com.willneedthis.app.presentation.components.WntEaseOut
import com.willneedthis.app.presentation.components.WntEaseOutSoft
import com.willneedthis.app.presentation.components.WntSwitch
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import com.willneedthis.app.presentation.util.iconRes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The capture surface. In RECORD mode it's the recorder (green cloud, live waveform, timer);
 * a share from another app, or a note, gets the compact sheet with the same voice card.
 */
@Composable
fun CaptureSheet(
    vm: CaptureViewModel,
    onClose: () -> Unit,
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val voice by vm.voice.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val aiReady by vm.aiReady.collectAsStateWithLifecycle()
    val speechReady by vm.speechModelReady.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var pickingFolder by remember { mutableStateOf(false) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var recorderMode by remember { mutableStateOf(RecorderMode.VOICE) }

    val listening = voice is VoiceInput.State.Listening
    val transcribing = voice is VoiceInput.State.Transcribing
    val unsaved = state.hasUnsavedWork || listening || transcribing
    val locked = state.saving || state.saveRequested || state.savedIds != null
    val recorder = state.mode == CaptureMode.RECORD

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
    LaunchedEffect(state.mode, state.autoRecord) {
        if (state.mode == CaptureMode.RECORD && state.autoRecord && !autoStarted) {
            autoStarted = true
            toggleRecording()
        }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            vm.switchTo(CaptureMode.SHARE, SharedPayload(uris = uris, mimeType = CaptureActivity.mimeFor(context, uris)))
        } else {
            recorderMode = RecorderMode.VOICE
        }
    }

    // The mode buttons: let the pill travel first, then swap what the sheet is adding.
    fun onMode(mode: RecorderMode) {
        if (mode == recorderMode || locked) return
        recorderMode = mode
        scope.launch {
            when (mode) {
                RecorderMode.VOICE -> Unit
                RecorderMode.NOTE -> {
                    delay(MODE_SETTLE_MS)
                    vm.switchTo(CaptureMode.NOTE)
                }
                RecorderMode.FILES -> {
                    delay(MODE_SETTLE_MS / 2)
                    pickFiles.launch(arrayOf("*/*"))
                }
                RecorderMode.LINK -> {
                    val text = clipboardText(context)?.trim()
                    delay(MODE_SETTLE_MS)
                    if (text.isNullOrEmpty()) {
                        Toast.makeText(context, "Copy a link first, then tap this again", Toast.LENGTH_SHORT).show()
                        recorderMode = RecorderMode.VOICE
                    } else {
                        vm.switchTo(CaptureMode.SHARE, SharedPayload(text = text))
                    }
                }
            }
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible.targetState) 1f else 0f,
        animationSpec = tween(if (visible.targetState) 320 else 200, easing = WntEaseOut),
        label = "scrim",
    )
    val dragFraction = if (sheetHeight > 0) (dragOffset / sheetHeight).coerceIn(0f, 1f) else 0f
    val sheetColor by animateColorAsState(if (recorder) c.sheet else c.surface, tween(320), label = "sheet-bg")
    val rc = recorderColors()

    val dragZone = Modifier.draggable(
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
                    animate(dragOffset, 0f, velocity, spring(dampingRatio = 0.8f, stiffness = 420f)) { value, _ ->
                        dragOffset = value
                    }
                    if (wantsClose && unsaved && !locked) confirmDiscard = true
                }
            }
        },
    )

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha * (1f - dragFraction) }
                .background(c.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                ) { requestClose() },
        )

        AnimatedVisibility(
            visibleState = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(420, easing = WntEaseOutSoft)) { it },
            exit = slideOutVertically(tween(240, easing = WntEaseOut)) { it },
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
                    .background(sheetColor)
                    .animateContentSize(spring(dampingRatio = 0.86f, stiffness = 360f))
                    .navigationBarsPadding(),
            ) {
                Box(
                    dragZone
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(WntShapes.pill)
                            .background(rc.grab),
                    )
                }
                AnimatedContent(
                    targetState = recorder,
                    transitionSpec = { fadeIn(tween(260, delayMillis = 90)) togetherWith fadeOut(tween(120)) using null },
                    label = "sheet-kind",
                ) { isRecorder ->
                    if (isRecorder) {
                        RecorderBody(
                            state = state,
                            voice = voice,
                            speechReady = speechReady,
                            player = player,
                            aiReady = aiReady,
                            locked = locked,
                            mode = recorderMode,
                            dragZone = dragZone,
                            onMode = ::onMode,
                            onToggle = toggleRecording,
                            onRedo = vm::redoRecording,
                            onPlay = vm::togglePreviewPlayback,
                            onSeek = vm::seekPreview,
                            onPickFolder = { pickingFolder = true },
                            onSave = vm::save,
                            onSettings = onOpenSettings,
                            onDismissError = vm::dismissError,
                        )
                    } else {
                        CompactBody(
                            state = state,
                            voice = voice,
                            speechReady = speechReady,
                            player = player,
                            aiReady = aiReady,
                            locked = locked,
                            dragZone = dragZone,
                            onClose = ::requestClose,
                            onOpenItem = onOpenItem,
                            onToggle = toggleRecording,
                            onRedo = vm::redoRecording,
                            onPlay = vm::togglePreviewPlayback,
                            onSeek = vm::seekPreview,
                            onSetNote = vm::setNote,
                            onSetBody = vm::setBody,
                            onTranscribeReel = vm::setTranscribeReel,
                            onPickFolder = { pickingFolder = true },
                            onSave = vm::save,
                            onDismissError = vm::dismissError,
                        )
                    }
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
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                close(discard = true)
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

private const val MODE_SETTLE_MS = 280L

// -------------------------------------------------------------------------------------------
// Recorder
// -------------------------------------------------------------------------------------------

private enum class Phase { READY, LIVE, TRANSCRIBING, DONE }

@Composable
private fun RecorderBody(
    state: CaptureUiState,
    voice: VoiceInput.State,
    speechReady: Boolean?,
    player: VoicePlayer.State,
    aiReady: Boolean,
    locked: Boolean,
    mode: RecorderMode,
    dragZone: Modifier,
    onMode: (RecorderMode) -> Unit,
    onToggle: () -> Unit,
    onRedo: () -> Unit,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onPickFolder: () -> Unit,
    onSave: () -> Unit,
    onSettings: () -> Unit,
    onDismissError: () -> Unit,
) {
    val captured = state.captured
    val phase = when {
        voice is VoiceInput.State.Listening -> Phase.LIVE
        voice is VoiceInput.State.Transcribing -> Phase.TRANSCRIBING
        captured != null -> Phase.DONE
        else -> Phase.READY
    }
    // Exiting content keeps drawing for a moment after the state moves on; keep its last values.
    val lastListening = remember { mutableStateOf<VoiceInput.State.Listening?>(null) }
    if (voice is VoiceInput.State.Listening) lastListening.value = voice
    val lastTranscribing = remember { mutableStateOf<VoiceInput.State.Transcribing?>(null) }
    if (voice is VoiceInput.State.Transcribing) lastTranscribing.value = voice
    val lastCaptured = remember { mutableStateOf<CapturedVoice?>(null) }
    if (captured != null) lastCaptured.value = captured

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Wnt.gutter),
    ) {
        AnimatedContent(
            targetState = phase == Phase.DONE,
            transitionSpec = {
                (fadeIn(tween(280, delayMillis = 80)) + slideInVertically(tween(380, easing = WntEaseOutSoft)) { it / 10 }) togetherWith
                    fadeOut(tween(140)) using null
            },
            label = "rec-done",
        ) { done ->
            if (done) {
                val shown = lastCaptured.value
                if (shown != null) {
                    DoneBlock(
                        captured = shown,
                        player = player,
                        folder = state.folder,
                        aiReady = aiReady,
                        error = state.error,
                        saving = state.saving || state.saveRequested,
                        saved = state.savedIds != null,
                        locked = locked,
                        onPlay = onPlay,
                        onSeek = onSeek,
                        onRedo = onRedo,
                        onPickFolder = onPickFolder,
                        onSave = onSave,
                        onDismissError = onDismissError,
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Smaller glow on crowded screens so Start recording stays on screen.
                    val glowHeight = if (isTextCrowded()) 120.dp else (LocalConfiguration.current.screenWidthDp * 0.58f).dp.coerceIn(160.dp, 240.dp)
                    val level = (voice as? VoiceInput.State.Listening)?.levels?.lastOrNull() ?: 0f
                    RecorderGlow(
                        live = phase == Phase.LIVE,
                        level = level,
                        modifier = dragZone
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(glowHeight),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(painterResource(R.drawable.ic_wave_spark), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                            AnimatedContent(
                                targetState = when (phase) {
                                    Phase.LIVE -> "Recording…"
                                    Phase.TRANSCRIBING -> "Transcribing…"
                                    else -> ""
                                },
                                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                                label = "glow-label",
                            ) { label ->
                                if (label.isNotEmpty()) {
                                    Text(label, style = WntType.sectionLabel, color = Color.White, modifier = Modifier.padding(top = 12.dp))
                                }
                            }
                        }
                    }
                    AnimatedContent(
                        targetState = phase,
                        transitionSpec = {
                            (fadeIn(tween(240, delayMillis = 60)) + slideInVertically(tween(360, easing = WntEaseOutSoft)) { it / 12 }) togetherWith
                                fadeOut(tween(120)) using null
                        },
                        label = "rec-phase",
                    ) { p ->
                        when (p) {
                            Phase.LIVE -> LiveBlock(listening = lastListening.value, speechReady = speechReady, onStop = onToggle)
                            Phase.TRANSCRIBING -> TranscribingBlock(transcribing = lastTranscribing.value)
                            else -> ReadyBlock(
                                speechReady = speechReady,
                                failure = (voice as? VoiceInput.State.Failed)?.message,
                                mode = mode,
                                locked = locked,
                                onMode = onMode,
                                onStart = onToggle,
                                onSettings = onSettings,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadyBlock(
    speechReady: Boolean?,
    failure: String?,
    mode: RecorderMode,
    locked: Boolean,
    onMode: (RecorderMode) -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = Wnt.colors
    val rc = recorderColors()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val title = remember(c.text3) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = c.text3)) { append("Say it once") }
                append("\nFind it when you need it")
            }
        }
        Text(title, style = WntType.headline, color = c.text1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        Text(
            if (speechReady == false) "Records on this phone. Add a speech model in Settings to get the words." else "Records on this phone and files it for you",
            style = WntType.bodySmall,
            color = rc.sub,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (failure != null) {
            Text(failure, style = WntType.bodySmall, color = c.danger, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
        val gap = if (isTextCrowded()) 16.dp else 32.dp
        ModeSwitch(selected = mode, onSelect = onMode, enabled = !locked, modifier = Modifier.padding(top = gap))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = gap, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrimaryButton("Start recording", onClick = onStart, enabled = !locked, modifier = Modifier.weight(1f))
            SheetRoundButton(R.drawable.ic_gear_line, "Settings", onSettings)
        }
    }
}

@Composable
private fun LiveBlock(listening: VoiceInput.State.Listening?, speechReady: Boolean?, onStop: () -> Unit) {
    val elapsed = listening?.elapsedMs ?: 0L
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LiveWave(levels = listening?.levels.orEmpty(), modifier = Modifier.padding(top = 24.dp))
        RecorderTimer(elapsed, Modifier.padding(top = 20.dp))
        ActionPill(onClick = onStop, description = "Stop recording", modifier = Modifier.padding(top = 24.dp)) {
            StopMark()
        }
        val remaining = CaptureViewModel.MAX_RECORDING_MS - elapsed
        QuietLine(
            text = when {
                remaining in 1..20_000 -> "Stops by itself at ${Formatters.duration(CaptureViewModel.MAX_RECORDING_MS)}"
                speechReady == false -> "No speech model yet · the audio is kept"
                else -> "on this phone"
            },
            center = true,
            modifier = Modifier.padding(top = 20.dp, bottom = 28.dp),
        )
    }
}

@Composable
private fun TranscribingBlock(transcribing: VoiceInput.State.Transcribing?) {
    val c = Wnt.colors
    val rc = recorderColors()
    val recording = transcribing?.recording
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Waveform(
            levels = recording?.waveform?.map { it / 100f }.orEmpty(),
            barWidth = 2.dp,
            gap = 3.dp,
            activeColor = rc.bar,
            modifier = Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .height(40.dp),
        )
        RecorderTimer(recording?.durationMs ?: 0L, Modifier.padding(top = 20.dp))
        Box(
            Modifier
                .padding(top = 24.dp)
                .size(width = 72.dp, height = 52.dp)
                .clip(WntShapes.pill)
                .background(c.accent),
            contentAlignment = Alignment.Center,
        ) {
            GooeyDots(color = c.accentFg, dot = 5.dp)
        }
        QuietLine("Turning it into words on this phone", center = true, modifier = Modifier.padding(top = 20.dp, bottom = 28.dp))
    }
}

@Composable
private fun DoneBlock(
    captured: CapturedVoice,
    player: VoicePlayer.State,
    folder: FolderChoice,
    aiReady: Boolean,
    error: String?,
    saving: Boolean,
    saved: Boolean,
    locked: Boolean,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onRedo: () -> Unit,
    onPickFolder: () -> Unit,
    onSave: () -> Unit,
    onDismissError: () -> Unit,
) {
    val c = Wnt.colors
    val playingThis = player.key == CaptureViewModel.PREVIEW_KEY
    val playing = playingThis && player.isPlaying
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Voice note", style = WntType.title, color = c.text1, modifier = Modifier.weight(1f))
            Text(Formatters.duration(captured.recording.durationMs), style = WntType.mono, color = c.text3)
        }
        Row(
            Modifier.padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ActionPill(onClick = onPlay, description = if (playing) "Pause" else "Play your voice note", width = 52.dp) {
                Icon(
                    painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = null,
                    tint = c.accentFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Waveform(
                levels = captured.recording.waveform.map { it / 100f },
                progress = if (playingThis) player.progress else 0f,
                onSeek = onSeek,
                modifier = Modifier.weight(1f).height(40.dp),
            )
        }
        CapturedWords(captured, Modifier.padding(top = 16.dp))
        FolderPanel(folder, aiReady, enabled = !locked, onChange = onPickFolder, modifier = Modifier.padding(top = 16.dp))
        if (error != null) {
            InlineNotice(error, icon = R.drawable.ic_error, actionLabel = "OK", onAction = onDismissError, modifier = Modifier.padding(top = 12.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 32.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SheetRoundButton(R.drawable.ic_delete, "Delete and record again", onRedo, enabled = !locked)
            PrimaryButton(
                text = if (saved) "Saved" else "Save",
                icon = if (saved) R.drawable.ic_check else null,
                onClick = onSave,
                enabled = !saved,
                loading = saving,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Where a recorder save goes: a lavender panel, since the AI (or your voice) is choosing. */
@Composable
private fun FolderPanel(choice: FolderChoice, aiReady: Boolean, enabled: Boolean, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    val label = when (choice) {
        FolderChoice.Auto -> if (aiReady) "Your AI files it when you save" else "Goes to Unsorted"
        is FolderChoice.FromVoice -> "Filed from what you said"
        is FolderChoice.FromNote -> "Filed from your note"
        is FolderChoice.Picked -> "Folder"
    }
    val chip = if (c.isDark) PillStyle.Outline else PillStyle.White
    val onClick = if (enabled) onChange else null
    AiPanel(modifier = modifier, label = label) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(
                folderLabel(choice, aiReady),
                icon = folderIcon(choice, aiReady),
                style = chip,
                onClick = onClick,
                modifier = Modifier.weight(1f, fill = false),
            )
            Pill("Change", style = chip, onClick = onClick)
        }
    }
}

// -------------------------------------------------------------------------------------------
// Compact sheet (shares and notes)
// -------------------------------------------------------------------------------------------

@Composable
private fun CompactBody(
    state: CaptureUiState,
    voice: VoiceInput.State,
    speechReady: Boolean?,
    player: VoicePlayer.State,
    aiReady: Boolean,
    locked: Boolean,
    dragZone: Modifier,
    onClose: () -> Unit,
    onOpenItem: (String) -> Unit,
    onToggle: () -> Unit,
    onRedo: () -> Unit,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSetNote: (String) -> Unit,
    onSetBody: (String) -> Unit,
    onTranscribeReel: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onSave: () -> Unit,
    onDismissError: () -> Unit,
) {
    val c = Wnt.colors
    val gutter = Wnt.gutter
    val listening = voice is VoiceInput.State.Listening
    val transcribing = voice is VoiceInput.State.Transcribing
    Column(Modifier.fillMaxWidth()) {
        Row(
            dragZone
                .fillMaxWidth()
                .padding(horizontal = gutter)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LogoMark(size = 36.dp, speaking = listening)
            Text(
                if (state.mode == CaptureMode.NOTE) "Write a note" else "Save to Will Need This",
                style = WntType.wordmark,
                color = c.text1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconCircleButton(R.drawable.ic_close, contentDescription = "Close", onClick = onClose)
        }

        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = gutter, end = gutter, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.duplicate?.let { duplicate ->
                val where = state.duplicateFolder?.let { " in $it" }.orEmpty()
                val whenSaved = Formatters.relative(duplicate.createdAt).lowercase().let {
                    if (it.endsWith("ago") || it == "just now" || it == "yesterday") it else "on $it"
                }
                InlineNotice(
                    text = "Already in your vault, saved $whenSaved$where.",
                    accent = false,
                    actionLabel = "View",
                    onAction = { onOpenItem(duplicate.id) },
                )
            }

            if (state.mode == CaptureMode.SHARE && state.preview?.isEmpty == false) {
                PreviewRow(state)
            }

            if (state.mode == CaptureMode.NOTE) {
                val focus = remember { FocusRequester() }
                InnerTextField(
                    value = state.body,
                    onValueChange = onSetBody,
                    placeholder = "What do you want to remember?",
                    minLines = 4,
                    maxLines = 12,
                    enabled = !locked,
                    modifier = Modifier.focusRequester(focus),
                )
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            }

            VoiceCard(
                voice = voice,
                captured = state.captured,
                speechReady = speechReady,
                player = player,
                enabled = !locked,
                onToggle = onToggle,
                onRedo = onRedo,
                onPlay = onPlay,
                onSeek = onSeek,
            )

            Column {
                if (state.canTranscribeReel) {
                    ReelRow(checked = state.transcribeReel, speechReady = speechReady, enabled = !locked, onChange = onTranscribeReel)
                }
                FolderRow(choice = state.folder, aiReady = aiReady, enabled = !locked, onChange = onPickFolder)
                if (state.mode != CaptureMode.NOTE) {
                    TypedNoteRow(note = state.note, enabled = !locked, onChange = onSetNote)
                }
            }

            state.error?.let { message ->
                InlineNotice(message, icon = R.drawable.ic_error, actionLabel = "OK", onAction = onDismissError)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = gutter, end = gutter, top = 24.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SecondaryButton(text = "Cancel", onClick = onClose, enabled = !locked, modifier = Modifier.weight(1f))
            val saved = state.savedIds != null
            PrimaryButton(
                text = if (saved) "Saved" else "Save",
                icon = if (saved) R.drawable.ic_check else null,
                onClick = onSave,
                enabled = (state.hasContent || listening || transcribing) && !saved,
                loading = state.saving || state.saveRequested,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

@Composable
private fun PreviewRow(state: CaptureUiState) {
    val c = Wnt.colors
    val preview = state.preview ?: return
    val metadata = state.metadata
    if (preview.type == ItemType.NOTE) {
        InnerSurface {
            Text(preview.sharedText.orEmpty().trim(), style = WntType.intent, color = c.text1, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val isImageFile = preview.firstUri != null && preview.mimeType?.startsWith("image/") == true
        val image: Any? = metadata?.thumbnailUrl ?: if (isImageFile) preview.firstUri else null
        PreviewThumb(image, preview.type)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val title = metadata?.title ?: preview.title
            when {
                title != null -> Text(title, style = WntType.cardTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                state.fetchingPreview -> Box(
                    Modifier
                        .padding(vertical = 4.dp)
                        .fillMaxWidth(0.7f)
                        .height(12.dp)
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
                else -> mimeLabel(preview.mimeType) ?: preview.type.label
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = WntType.meta, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PreviewThumb(model: Any?, type: ItemType) {
    val c = Wnt.colors
    Box(
        Modifier
            .size(48.dp)
            .clip(if (type.isProfile) CircleShape else WntShapes.inner)
            .background(c.surface2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(type.iconRes), contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * "Say why you're saving this": the voice note in the compact sheet. Idle it invites a tap,
 * live it shows the level bars and timer, after it plays back with the words highlighted.
 */
@Composable
private fun VoiceCard(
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
    val idle = listening == null && transcribing == null && captured == null
    val borderColor by animateColorAsState(if (listening != null) c.accentBorder else c.border, tween(240), label = "voice-border")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.card)
            .then(
                if (idle && enabled) {
                    Modifier.clickable(onClickLabel = "Record a voice note", onClick = onToggle)
                } else {
                    Modifier
                },
            )
            .background(c.surface)
            .border(1.dp, borderColor, WntShapes.card)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (captured != null && listening == null && transcribing == null) "Your voice note" else "Say why you're saving this",
                style = WntType.sectionLabel,
                color = c.text1,
                modifier = Modifier.weight(1f),
            )
            when {
                listening != null -> Text(Formatters.duration(listening.elapsedMs), style = WntType.mono, color = c.text1)
                transcribing != null -> Text(Formatters.duration(transcribing.recording.durationMs), style = WntType.mono, color = c.text3)
                captured != null -> Pill("Redo", icon = R.drawable.ic_refresh, style = PillStyle.Raised, onClick = if (enabled) onRedo else null)
                else -> Text("Optional", style = WntType.meta, color = c.text3)
            }
        }
        Row(
            Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                listening != null -> {
                    ActionPill(onClick = onToggle, description = "Stop recording", width = 52.dp) { StopMark(14.dp) }
                    LiveWave(levels = listening.levels, height = 32.dp, barShare = 0.72f, modifier = Modifier.weight(1f))
                }
                transcribing != null -> {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(WntShapes.pill)
                            .background(c.accent),
                        contentAlignment = Alignment.Center,
                    ) { GooeyDots(color = c.accentFg, dot = 4.dp) }
                    Waveform(
                        levels = transcribing.recording.waveform.map { it / 100f },
                        barWidth = 2.dp,
                        gap = 3.dp,
                        modifier = Modifier.weight(1f).height(32.dp),
                    )
                }
                captured != null -> {
                    val playingThis = player.key == CaptureViewModel.PREVIEW_KEY
                    val playing = playingThis && player.isPlaying
                    ActionPill(onClick = onPlay, description = if (playing) "Pause" else "Play your voice note", width = 52.dp) {
                        Icon(
                            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                            contentDescription = null,
                            tint = c.accentFg,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Waveform(
                        levels = captured.recording.waveform.map { it / 100f },
                        progress = if (playingThis) player.progress else 0f,
                        onSeek = onSeek,
                        barWidth = 2.dp,
                        gap = 3.dp,
                        modifier = Modifier.weight(1f).height(32.dp),
                    )
                    val position = if (playingThis && player.positionMs > 0) "${Formatters.duration(player.positionMs)} / " else ""
                    Text(position + Formatters.duration(captured.recording.durationMs), style = WntType.mono, color = c.text2)
                }
                else -> {
                    ActionPill(onClick = onToggle, description = "Record a voice note", width = 52.dp, enabled = enabled) {
                        Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        "“Add this to Video ideas, I want to try it next month”",
                        style = WntType.bodySmall,
                        color = c.text3,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        when {
            listening != null -> Text(
                "Say where it goes and why. Your words show up when you stop.",
                style = WntType.bodySmall,
                color = c.text3,
                modifier = Modifier.padding(top = 12.dp),
            )
            transcribing != null -> SpinnerLine("Transcribing on this phone", modifier = Modifier.padding(top = 12.dp))
            captured != null -> CapturedWords(captured, Modifier.padding(top = 12.dp))
            voice is VoiceInput.State.Failed -> Text(voice.message, style = WntType.bodySmall, color = c.danger, modifier = Modifier.padding(top = 12.dp))
        }
        QuietLine(quietFor(captured.takeIf { listening == null && transcribing == null }, speechReady), Modifier.padding(top = 10.dp))
    }
}

private fun quietFor(captured: CapturedVoice?, speechReady: Boolean?): String = when {
    captured != null -> when (captured.status) {
        TranscriptStatus.DONE -> "on this phone"
        TranscriptStatus.EMPTY -> "No speech heard · audio kept"
        TranscriptStatus.NO_MODEL -> "No speech model yet · audio kept"
        TranscriptStatus.FAILED -> "Transcription failed · audio kept"
        TranscriptStatus.PENDING -> "Auto-transcribe is off · audio kept"
    }
    speechReady == false -> "No speech model yet · audio is kept"
    else -> "on this phone"
}

/** Your own words get the highlighter; anything else is a plain status line. */
@Composable
private fun CapturedWords(captured: CapturedVoice, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    val words = captured.transcript?.trim().orEmpty()
    if (captured.status == TranscriptStatus.DONE && words.isNotEmpty()) {
        HighlightedText(words, modifier = modifier, sweep = true)
    } else {
        val message = when (captured.status) {
            TranscriptStatus.DONE, TranscriptStatus.EMPTY -> "Nothing was said loud enough to transcribe. The audio is still saved."
            TranscriptStatus.NO_MODEL -> "The audio is saved. It's transcribed once you download a speech model in Settings."
            TranscriptStatus.FAILED -> "Transcription didn't work this time. The audio is saved, and you can retry from the item."
            TranscriptStatus.PENDING -> "Auto-transcribe is off, so this is kept as audio. Transcribe it from the item whenever you like."
        }
        Text(message, style = WntType.bodySmall, color = c.text2, modifier = modifier)
    }
}

/** An Instagram reel was shared: offer to transcribe what's said in it into the save. */
@Composable
private fun ReelRow(checked: Boolean, speechReady: Boolean?, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val c = Wnt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Text("Transcribe what's said in the reel", style = WntType.intent, color = c.text1)
            if (speechReady == false) {
                Text("Needs a speech model from Settings. It runs once one is downloaded.", style = WntType.caption, color = c.text3)
            }
        }
        WntSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun FolderRow(choice: FolderChoice, aiReady: Boolean, enabled: Boolean, onChange: () -> Unit) {
    val c = Wnt.colors
    val onClick = if (enabled) onChange else null
    val reason = when (choice) {
        is FolderChoice.FromVoice -> "From what you said"
        is FolderChoice.FromNote -> "From your note"
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Folder", style = WntType.intent, color = c.text1)
            if (reason != null) Text(reason, style = WntType.caption, color = c.text3)
        }
        Pill(
            folderLabel(choice, aiReady),
            icon = folderIcon(choice, aiReady),
            style = PillStyle.Ai,
            onClick = onClick,
            modifier = Modifier.widthIn(max = 200.dp),
        )
        Pill("Change", style = PillStyle.Raised, onClick = onClick)
    }
}

/** The typed note stays out of the way until asked for. */
@Composable
private fun TypedNoteRow(note: String, enabled: Boolean, onChange: (String) -> Unit) {
    val c = Wnt.colors
    var open by rememberSaveable { mutableStateOf(note.isNotEmpty()) }
    val focus = remember { FocusRequester() }
    AnimatedContent(
        targetState = open || note.isNotEmpty(),
        transitionSpec = { (fadeIn(tween(200)) + scaleIn(tween(240), initialScale = 0.98f)) togetherWith fadeOut(tween(100)) using null },
        label = "typed-note",
    ) { expanded ->
        if (expanded) {
            Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                InnerTextField(
                    value = note,
                    onValueChange = onChange,
                    placeholder = "Type a note to go with it",
                    minLines = 2,
                    maxLines = 6,
                    enabled = enabled,
                    modifier = Modifier.focusRequester(focus),
                )
                LaunchedEffect(Unit) { if (note.isEmpty()) runCatching { focus.requestFocus() } }
            }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Typed note", style = WntType.intent, color = c.text1, modifier = Modifier.weight(1f))
                Pill("Add", icon = R.drawable.ic_add, style = PillStyle.Raised, onClick = if (enabled) ({ open = true }) else null)
            }
        }
    }
}

private fun folderLabel(choice: FolderChoice, aiReady: Boolean): String = when (choice) {
    FolderChoice.Auto -> if (aiReady) "AI decides" else "Unsorted"
    is FolderChoice.Picked -> choice.folder.name
    is FolderChoice.FromVoice -> choice.folder.name
    is FolderChoice.FromNote -> choice.folder.name
}

private fun folderIcon(choice: FolderChoice, aiReady: Boolean): Int = when (choice) {
    FolderChoice.Auto -> if (aiReady) R.drawable.ic_spark else R.drawable.ic_inbox
    else -> R.drawable.ic_folder
}

private fun clipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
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
