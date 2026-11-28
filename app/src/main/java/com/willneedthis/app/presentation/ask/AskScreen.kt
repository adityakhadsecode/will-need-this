package com.willneedthis.app.presentation.ask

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.AskConversationSummary
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.search.FtsQuery
import com.willneedthis.app.domain.usecase.AskBrainUseCase
import com.willneedthis.app.presentation.common.ItemActions
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.CompactItemRow
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.IntentBox
import com.willneedthis.app.presentation.components.ItemText
import com.willneedthis.app.presentation.components.ItemThumbnail
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PlayPill
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SecondaryButton
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.Waveform
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.WntCard
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters

@Composable
fun AskScreen(
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: AskViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val turns by vm.turns.collectAsStateWithLifecycle()
    val input by vm.input.collectAsStateWithLifecycle()
    val target by vm.chatTarget.collectAsStateWithLifecycle()
    val semantic by vm.semanticReady.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val voice by vm.voice.state.collectAsStateWithLifecycle()
    val voiceMessage by vm.voiceMessage.collectAsStateWithLifecycle()
    val itemCount by vm.itemCount.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val conversationId by vm.conversationId.collectAsStateWithLifecycle()
    var showHistory by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val onMic = rememberMicAction(vm::onMic)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pending = turns.lastOrNull()?.pending == true

    // Keep the newest question in view: when it's asked, and again when its answer lands.
    val leading = (if (target == null) 1 else 0) + (if (turns.isEmpty()) 1 else 0)
    LaunchedEffect(turns.size, pending) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(leading + (turns.size - 1) * 2)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .imePadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = top + 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Ask My Brain", style = WntType.display, color = c.text1, maxLines = 1)
                val subtitle = when (val t = target) {
                    null -> if (semantic) "No AI provider · on-device search" else "No AI provider · keyword search"
                    else -> "${Formatters.modelName(t.model)} · ${if (semantic) "Local vector DB" else "Keyword index"}"
                }
                Text(subtitle, style = WntType.bodySmall, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconCircleButton(
                R.drawable.ic_history,
                contentDescription = "Previous chats",
                onClick = { showHistory = true },
                size = 42.dp,
                modifier = Modifier.padding(start = 12.dp),
            )
            if (turns.isNotEmpty()) {
                Pill(
                    "New",
                    icon = R.drawable.ic_add,
                    style = PillStyle.Outline,
                    textStyle = WntType.chip,
                    height = 42.dp,
                    onClick = vm::newConversation,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (target == null) {
                item(key = "no-ai") {
                    InlineNotice(
                        "Add an AI key in Settings for direct answers. Until then, Ask lists saves that match your words.",
                        accent = false,
                        actionLabel = "Settings",
                        onAction = onOpenSettings,
                    )
                }
            }
            if (turns.isEmpty()) {
                item(key = "intro") { AskIntro(itemCount) }
            }
            turns.forEach { turn ->
                item(key = "q-${turn.id}") { QuestionBubble(turn.question) }
                item(key = "a-${turn.id}") {
                    AnswerBlock(
                        turn = turn,
                        player = player,
                        onOpenItem = onOpenItem,
                        onOpenExternal = { full -> ItemActions.open(context, full.item) },
                        onToggleVoice = vm::toggleVoiceNote,
                        onRetry = { vm.retry(turn.id) },
                    )
                }
            }
        }

        if (!pending && voice !is VoiceInput.State.Listening && suggestions.isNotEmpty() && itemCount > 0) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                items(suggestions, key = { it }) { suggestion ->
                    Pill(suggestion, style = PillStyle.Outline, textStyle = WntType.chip, height = 38.dp, onClick = { vm.send(suggestion) })
                }
            }
        }

        voiceMessage?.let { message ->
            InlineNotice(
                message,
                actionLabel = "OK",
                onAction = vm::dismissVoiceMessage,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AskInputField(
                value = input,
                onValueChange = vm::setInput,
                voice = voice,
                onMic = onMic,
                onSend = { vm.send() },
                modifier = Modifier.weight(1f),
            )
            SendButton(enabled = input.isNotBlank() && !pending, busy = pending, onClick = { vm.send() })
        }
    }

    if (showHistory) {
        HistorySheet(
            history = history,
            currentId = conversationId.takeIf { turns.isNotEmpty() },
            onOpen = { id ->
                showHistory = false
                vm.openConversation(id)
            },
            onDelete = vm::deleteConversation,
            onClearAll = {
                showHistory = false
                vm.clearHistory()
            },
            onDismiss = { showHistory = false },
        )
    }
}

/** Previous chats, newest first: tap to reopen one (and keep asking), or delete. */
@Composable
private fun HistorySheet(
    history: List<AskConversationSummary>,
    currentId: String?,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Wnt.colors
    var confirmClear by remember { mutableStateOf(false) }
    WntBottomSheet(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Previous chats", style = WntType.title, color = c.text1, modifier = Modifier.weight(1f))
            if (history.isNotEmpty()) {
                Text(
                    "Clear all",
                    style = WntType.buttonSmall,
                    color = c.accent,
                    modifier = Modifier.clip(WntShapes.pill).pressable(onClick = { confirmClear = true }).padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        if (history.isEmpty()) {
            Text(
                "Questions you ask are kept here, so you can come back to an answer later.",
                style = WntType.bodySmall,
                color = c.text2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 500.dp)) {
            items(history, key = { it.conversation.id }) { summary ->
                val conversation = summary.conversation
                val current = conversation.id == currentId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .rowClickable({ onOpen(conversation.id) })
                        .heightIn(min = 64.dp)
                        .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_ask),
                        contentDescription = null,
                        tint = if (current) c.accent else c.text3,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(conversation.title, style = WntType.body, color = c.text1, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                if (current) append("Open now · ")
                                append(Formatters.relative(conversation.updatedAt))
                                append(" · ")
                                append(Formatters.count(summary.turnCount, "question"))
                            },
                            style = WntType.caption,
                            color = if (current) c.accent else c.text3,
                        )
                    }
                    IconCircleButton(
                        R.drawable.ic_delete,
                        contentDescription = "Delete this chat",
                        onClick = { onDelete(conversation.id) },
                        size = 38.dp,
                        bordered = false,
                        background = c.surface,
                    )
                }
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Delete all previous chats?",
            text = "Your saves aren't affected, only the questions and answers.",
            confirmLabel = "Delete all",
            onConfirm = {
                confirmClear = false
                onClearAll()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun AskIntro(itemCount: Int) {
    val c = Wnt.colors
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(c.accentSurface), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_ask), contentDescription = null, tint = c.accent, modifier = Modifier.size(26.dp))
        }
        Text("Ask about anything you saved", style = WntType.headline, color = c.text1)
        Text(
            if (itemCount == 0) {
                "Your vault is empty so far. Share a reel, link or file to Will Need This, then ask about it here in your own words."
            } else {
                "Describe it the way you remember it, like “the reel where I said I'd recreate the desk lighting”. Answers link back to the saves they came from."
            },
            style = WntType.body,
            color = c.text2,
        )
    }
}

@Composable
private fun QuestionBubble(text: String) {
    val c = Wnt.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer {
            Text(
                text,
                style = WntType.body,
                color = c.text1,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp))
                    .background(c.surface2)
                    .border(1.dp, c.border, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun AnswerBlock(
    turn: AskViewModel.Turn,
    player: VoicePlayer.State,
    onOpenItem: (String) -> Unit,
    onOpenExternal: (com.willneedthis.app.core.database.entities.ItemWithRelations) -> Unit,
    onToggleVoice: (VoiceNoteEntity) -> Unit,
    onRetry: () -> Unit,
) {
    val c = Wnt.colors
    val answer = turn.answer
    when {
        turn.pending -> SpinnerLine("Searching your saves…", modifier = Modifier.padding(vertical = 4.dp))
        turn.failure != null -> InlineNotice("Search failed: ${turn.failure}", icon = R.drawable.ic_error, actionLabel = "Retry", onAction = onRetry)
        answer != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MetaLine(answer)
            if (answer.error != null) {
                InlineNotice(answer.error, icon = R.drawable.ic_error, actionLabel = "Retry", onAction = onRetry)
                if (answer.matches.isNotEmpty()) {
                    Text("Saves that match your words:", style = WntType.bodySmall, color = c.text2)
                }
            } else {
                SelectionContainer {
                    Text(emphasiseHandles(answer.text, c.text1), style = WntType.body.copy(lineHeight = WntType.body.lineHeight * 1.05f), color = c.text1)
                }
            }
            val terms = FtsQuery.terms(turn.question)
            answer.matches.firstOrNull()?.let { best ->
                BestMatchCard(
                    match = best,
                    terms = terms,
                    player = player,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleVoice = onToggleVoice,
                )
            }
            answer.matches.drop(1).forEach { match ->
                val full = match.item
                CompactItemRow(
                    full = full,
                    detail = listOfNotNull(full.item.type.label, full.folder?.name, kindLabel(match.kind)).joinToString(" · "),
                    onClick = { onOpenItem(full.item.id) },
                )
            }
        }
    }
}

@Composable
private fun MetaLine(answer: AskBrainUseCase.Answer) {
    val c = Wnt.colors
    val how = if (answer.usedSemantic) "local vectors + keywords" else "keyword search"
    val text = when (val n = answer.matches.size) {
        0 -> "Searched ${Formatters.count(answer.searchedCount, "candidate")} via $how (${answer.elapsedMs} ms)"
        else -> "Matched ${Formatters.count(n, "item")} via $how (${answer.elapsedMs} ms)"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_hub), contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
        Text(text, style = WntType.meta, color = c.text3, maxLines = 2)
    }
}

@Composable
private fun BestMatchCard(
    match: AskBrainUseCase.Match,
    terms: List<String>,
    player: VoicePlayer.State,
    onOpenItem: (String) -> Unit,
    onOpenExternal: (com.willneedthis.app.core.database.entities.ItemWithRelations) -> Unit,
    onToggleVoice: (VoiceNoteEntity) -> Unit,
) {
    val c = Wnt.colors
    val full = match.item
    val item = full.item
    WntCard(onClick = { onOpenItem(item.id) }, highlighted = true) {
        Row(verticalAlignment = Alignment.Top) {
            ItemThumbnail(item, size = 76.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Best match · ${kindLabel(match.kind)}",
                        style = WntType.meta.copy(fontWeight = FontWeight.SemiBold),
                        color = c.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(Formatters.relative(item.createdAt), style = WntType.meta, color = c.text3, modifier = Modifier.padding(start = 8.dp))
                }
                Text(ItemText.title(item), style = WntType.cardTitle, color = c.text1, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val where = full.folder?.name?.let { "Folder: $it" } ?: item.author ?: Formatters.shortUrl(item.url)
                if (where != null) Text(where, style = WntType.meta, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        ItemText.quote(full)?.let { quote ->
            IntentBox(text = quote, modifier = Modifier.padding(top = 12.dp), maxLines = 4) {
                Text(
                    highlightTerms("“${quote.trim()}”", terms, c.accent),
                    style = WntType.intent,
                    color = c.text1,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val canOpen = ItemActions.canOpen(item)
            PrimaryButton(
                text = if (canOpen) item.type.openLabel else "View details",
                icon = if (canOpen) R.drawable.ic_open_in_new else null,
                onClick = { if (canOpen) onOpenExternal(full) else onOpenItem(item.id) },
                height = 46.dp,
                modifier = Modifier.weight(1f),
            )
            full.voiceNote?.takeIf { it.hasAudio }?.let { note ->
                val playing = player.key == note.id && player.isPlaying
                PlayPill(
                    durationMs = note.durationMs,
                    playing = playing,
                    positionMs = if (player.key == note.id) player.positionMs else 0,
                    onClick = { onToggleVoice(note) },
                )
            }
            if (canOpen) {
                SecondaryButton(text = "Detail", onClick = { onOpenItem(item.id) }, height = 46.dp)
            }
        }
    }
}

@Composable
private fun AskInputField(
    value: String,
    onValueChange: (String) -> Unit,
    voice: VoiceInput.State,
    onMic: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Wnt.colors
    val shape = RoundedCornerShape(28.dp)
    val listening = voice as? VoiceInput.State.Listening
    val transcribing = voice is VoiceInput.State.Transcribing
    Row(
        modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, if (listening != null) c.accentBorder else c.borderStrong, shape)
            .padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            when {
                listening != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Waveform(levels = listening.levels, modifier = Modifier.weight(1f).height(22.dp), barWidth = 2.5.dp, gap = 2.5.dp)
                    Text(Formatters.timer(listening.elapsedMs), style = WntType.mono, color = c.text2)
                }
                transcribing -> Text("Transcribing on this phone…", style = WntType.body, color = c.text2, maxLines = 1)
                else -> BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = WntType.body.copy(color = c.text1),
                    cursorBrush = SolidColor(c.accent),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text("Ask anything you saved…", style = WntType.body, color = c.text3, maxLines = 1)
                            inner()
                        }
                    },
                )
            }
        }
        Box(
            Modifier
                .pressable(enabled = !transcribing, onClick = onMic)
                .size(44.dp)
                .clip(CircleShape)
                .background(if (listening != null) c.accent else Color.Transparent)
                .semantics { contentDescription = if (listening != null) "Stop and ask" else "Ask by voice" },
            contentAlignment = Alignment.Center,
        ) {
            when {
                transcribing -> CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                listening != null -> Icon(painterResource(R.drawable.ic_stop), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(20.dp))
                else -> Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun SendButton(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val c = Wnt.colors
    Box(
        Modifier
            .pressable(enabled = enabled, onClick = onClick)
            .size(56.dp)
            .clip(CircleShape)
            .background(if (enabled || busy) c.accent else c.surface2)
            .semantics { contentDescription = "Ask" },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(color = c.accentFg, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            Icon(painterResource(R.drawable.ic_send), contentDescription = null, tint = if (enabled) c.accentFg else c.text3, modifier = Modifier.size(22.dp))
        }
    }
}

private fun kindLabel(kind: AskBrainUseCase.MatchKind): String = when (kind) {
    AskBrainUseCase.MatchKind.BOTH -> "words + meaning"
    AskBrainUseCase.MatchKind.SEMANTIC -> "by meaning"
    AskBrainUseCase.MatchKind.KEYWORD -> "by keywords"
    AskBrainUseCase.MatchKind.RECENT -> "recent save"
}

private val WORD = Regex("[\\p{L}\\p{M}\\p{N}']+")
private val HANDLE = Regex("@[A-Za-z0-9._]{2,}")

/** Accent + semibold on the words of the quote that the question used. */
private fun highlightTerms(text: String, terms: List<String>, color: Color): AnnotatedString = buildAnnotatedString {
    val wanted = terms.filter { it.length >= 3 }
    var last = 0
    for (match in WORD.findAll(text)) {
        append(text.substring(last, match.range.first))
        val word = match.value.lowercase()
        val hit = wanted.any { term -> word.startsWith(term) || (word.length >= 4 && term.startsWith(word)) }
        if (hit) withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(match.value) } else append(match.value)
        last = match.range.last + 1
    }
    append(text.substring(last))
}

/** Creator handles in answers read as names, so they get weight. */
private fun emphasiseHandles(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in HANDLE.findAll(text)) {
        append(text.substring(last, match.range.first))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(match.value) }
        last = match.range.last + 1
    }
    append(text.substring(last))
}
