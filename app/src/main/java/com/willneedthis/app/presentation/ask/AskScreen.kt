package com.willneedthis.app.presentation.ask

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.AskConversationSummary
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.search.FtsQuery
import com.willneedthis.app.domain.usecase.AskBrainUseCase
import com.willneedthis.app.presentation.common.ItemActions
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.common.rememberMicAction
import com.willneedthis.app.presentation.components.CompactItemRow
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.GooeyDots
import com.willneedthis.app.presentation.components.GooeyPulse
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.isTextCrowded
import com.willneedthis.app.presentation.components.ItemText
import com.willneedthis.app.presentation.components.ItemThumbnail
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PlayPill
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SearchField
import com.willneedthis.app.presentation.components.SwipeAction
import com.willneedthis.app.presentation.components.SwipeActions
import com.willneedthis.app.presentation.components.Waveform
import com.willneedthis.app.presentation.components.WntCard
import com.willneedthis.app.presentation.components.WntEaseOutSoft
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.navigation.LocalNavBar
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AskScreen(
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit,
    vm: AskViewModel = hiltViewModel(),
) {
    val c = Wnt.colors
    val context = LocalContext.current
    val density = LocalDensity.current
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
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val onMic = rememberMicAction(vm::onMic)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pending = turns.lastOrNull()?.pending == true
    val gutter = Wnt.gutter
    val nav = LocalNavBar.current
    val bottomInsets = WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)
    val bottomInset = bottomInsets.asPaddingValues().calculateBottomPadding()
    var composerHeight by remember { mutableIntStateOf(0) }
    val composerDp = with(density) { composerHeight.toDp() }
    // Small screen / large text: suggestions sit in the list, so the pinned composer stays one row.
    val crowded = isTextCrowded()

    // Keep the newest question in view: when it's asked, and again when its answer lands.
    val leading = (if (target == null) 1 else 0) + (if (turns.isEmpty()) 1 else 0)
    LaunchedEffect(turns.size, pending) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(leading + (turns.size - 1) * 2)
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(start = gutter, end = gutter, top = top)) {
                Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ask", style = WntType.headline, color = c.text1, modifier = Modifier.weight(1f))
                    IconCircleButton(R.drawable.ic_history, contentDescription = "Previous chats", onClick = { showHistory = true })
                    if (turns.isNotEmpty()) {
                        IconCircleButton(R.drawable.ic_add, contentDescription = "New chat", onClick = vm::newConversation)
                    }
                }
                val subtitle = when (val t = target) {
                    null -> if (semantic) "No AI key · searching on this phone" else "No AI key · matching your words"
                    else -> "${Formatters.modelName(t.model)} · ${if (semantic) "smart search" else "word search"}"
                }
                Text(subtitle, style = WntType.mono, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = 16.dp,
                    bottom = composerDp + nav.barTop + bottomInset + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    // Crowded and no AI: the notice above already explains Ask, so skip the
                    // intro and let the suggestions sit right under it, clear of the composer.
                    if (!(crowded && target == null && itemCount > 0)) item(key = "intro") { AskIntro(itemCount) }
                    if (crowded && !pending && suggestions.isNotEmpty() && itemCount > 0) {
                        item(key = "suggestions") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                suggestions.forEach { suggestion ->
                                    Pill(suggestion, style = PillStyle.Raised, height = 40.dp, onClick = { vm.send(suggestion) })
                                }
                            }
                        }
                    }
                }
                turns.forEach { turn ->
                    item(key = "q-${turn.id}") { QuestionBubble(turn.question, Modifier.animateItem()) }
                    item(key = "a-${turn.id}") {
                        AnswerBlock(
                            turn = turn,
                            player = player,
                            onOpenItem = onOpenItem,
                            onOpenExternal = { full -> ItemActions.open(context, full.item) },
                            onToggleVoice = vm::toggleVoiceNote,
                            onRetry = { vm.retry(turn.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        // The composer rides just above the floating navbar and drops down when it tucks away.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(bottomInsets)
                .offset { IntOffset(0, -(nav.barTop.toPx() * nav.shownFraction).roundToInt()) }
                .onSizeChanged { composerHeight = it.height },
        ) {
            Box(Modifier.fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0f), c.bg))))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.bg)
                    .padding(bottom = 12.dp),
            ) {
                if (!crowded && !pending && voice !is VoiceInput.State.Listening && suggestions.isNotEmpty() && itemCount > 0) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = gutter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    ) {
                        items(suggestions, key = { it }) { suggestion ->
                            Pill(suggestion, style = PillStyle.Raised, height = 36.dp, onClick = { vm.send(suggestion) })
                        }
                    }
                }
                voiceMessage?.let { message ->
                    InlineNotice(
                        message,
                        actionLabel = "OK",
                        onAction = vm::dismissVoiceMessage,
                        modifier = Modifier.padding(start = gutter, end = gutter, bottom = 12.dp),
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = gutter),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
        }

        AnimatedVisibility(
            visible = showHistory,
            enter = slideInHorizontally(tween(380, easing = WntEaseOutSoft)) { it / 3 } + fadeIn(tween(220)),
            exit = slideOutHorizontally(tween(260, easing = WntEaseOutSoft)) { it / 3 } + fadeOut(tween(180)),
        ) {
            PreviousChats(
                history = history,
                currentId = conversationId.takeIf { turns.isNotEmpty() },
                onBack = { showHistory = false },
                onOpen = { id ->
                    showHistory = false
                    vm.openConversation(id)
                },
                onDelete = vm::deleteConversation,
                onClearAll = {
                    showHistory = false
                    vm.clearHistory()
                },
            )
        }
    }
    BackHandler(enabled = showHistory) { showHistory = false }
}

// -------------------------------------------------------------------------------------------
// Previous chats
// -------------------------------------------------------------------------------------------

/** Previous chats grouped by day; swipe one left to delete it, tap to pick it back up. */
@Composable
private fun PreviousChats(
    history: List<AskConversationSummary>,
    currentId: String?,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val c = Wnt.colors
    val gutter = Wnt.gutter
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navSpace = LocalNavBar.current.space
    var query by rememberSaveable { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val filtered = remember(history, query) {
        val q = query.trim()
        if (q.isEmpty()) history else history.filter { it.conversation.title.contains(q, ignoreCase = true) }
    }
    val groups = remember(filtered) { filtered.groupBy { dayLabel(it.conversation.updatedAt) }.toList() }

    LazyColumn(
        Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(start = gutter, end = gutter, top = top, bottom = navSpace),
    ) {
        item(key = "bar") {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconCircleButton(R.drawable.ic_back, contentDescription = "Back", onClick = onBack)
                Text("Previous chats", style = WntType.title, color = c.text1, maxLines = 1, modifier = Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    Pill("Clear all", style = PillStyle.Raised, height = 36.dp, onClick = { confirmClear = true })
                }
            }
        }
        item(key = "search") {
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search chats",
                voice = VoiceInput.State.Idle,
                onMic = {},
                showMic = false,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (history.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Questions you ask are kept here, so you can come back to an answer later.",
                    style = WntType.bodySmall,
                    color = c.text2,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp),
                )
            }
        } else if (filtered.isEmpty()) {
            item(key = "no-match") {
                Text(
                    "No chats match “${query.trim()}”.",
                    style = WntType.bodySmall,
                    color = c.text2,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp),
                )
            }
        }
        groups.forEach { (label, rows) ->
            item(key = "label-$label") {
                Text(label, style = WntType.sectionLabel, color = c.text2, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp))
            }
            item(key = "group-$label") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(WntShapes.card)
                        .background(c.surface)
                        .border(1.dp, c.border, WntShapes.card),
                ) {
                    rows.forEachIndexed { index, summary ->
                        if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                        key(summary.conversation.id) {
                            ChatRow(
                                summary = summary,
                                current = summary.conversation.id == currentId,
                                onOpen = { onOpen(summary.conversation.id) },
                                onDelete = { onDelete(summary.conversation.id) },
                            )
                        }
                    }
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
private fun ChatRow(summary: AskConversationSummary, current: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val c = Wnt.colors
    val conversation = summary.conversation
    SwipeActions(
        end = SwipeAction(R.drawable.ic_delete, "Delete", background = c.danger, tint = Color.White, onTrigger = onDelete),
        shape = RoundedCornerShape(0.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(c.surface)
                .rowClickable(onOpen)
                .heightIn(min = 60.dp)
                .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(if (current) R.drawable.ic_nav_ask_filled else R.drawable.ic_nav_ask),
                contentDescription = null,
                tint = if (current) c.text1 else c.text3,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(conversation.title, style = WntType.body, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        if (current) append("Open now · ")
                        append(Formatters.count(summary.turnCount, "question"))
                        append(" · ")
                        append(timeOfDay(conversation.updatedAt))
                    },
                    style = WntType.mono,
                    color = c.text2,
                    maxLines = 1,
                )
            }
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = c.text3, modifier = Modifier.size(16.dp))
        }
    }
}

private val DAY = DateTimeFormatter.ofPattern("MMM d")
private val DAY_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy")

private fun dayLabel(epochMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (ChronoUnit.DAYS.between(date, today)) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> (if (date.year == today.year) DAY else DAY_YEAR).withLocale(Locale.getDefault()).format(date)
    }
}

private fun timeOfDay(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

// -------------------------------------------------------------------------------------------
// Conversation
// -------------------------------------------------------------------------------------------

@Composable
private fun AskIntro(itemCount: Int) {
    val c = Wnt.colors
    val crowded = isTextCrowded()
    Column(Modifier.fillMaxWidth().padding(top = if (crowded) 8.dp else 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(if (crowded) 8.dp else 12.dp)) {
        if (!crowded) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(c.ai), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_spark), contentDescription = null, tint = c.onAi, modifier = Modifier.size(24.dp))
            }
        }
        Text("Ask about anything you saved", style = if (crowded) WntType.title else WntType.headline, color = c.text1)
        Text(
            if (itemCount == 0) {
                "Your vault is empty so far. Share a reel, link or file to Will Need This, then ask about it here in your own words."
            } else if (crowded) {
                "Describe it the way you remember it. Answers link back to your saves."
            } else {
                "Describe it the way you remember it, like “the reel where I said I'd recreate the desk lighting”. Answers link back to the saves they came from."
            },
            style = WntType.body,
            color = c.text2,
        )
    }
}

@Composable
private fun QuestionBubble(text: String, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer {
            Text(
                text,
                style = WntType.intent,
                color = c.bg,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .wrapContentWidth(Alignment.End)
                    .clip(WntShapes.card)
                    .background(c.text1)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun AnswerBlock(
    turn: AskViewModel.Turn,
    player: VoicePlayer.State,
    onOpenItem: (String) -> Unit,
    onOpenExternal: (ItemWithRelations) -> Unit,
    onToggleVoice: (VoiceNoteEntity) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Wnt.colors
    val answer = turn.answer
    AnimatedContent(
        targetState = when {
            turn.pending -> 0
            turn.failure != null -> 1
            else -> 2
        },
        transitionSpec = {
            (fadeIn(tween(260, delayMillis = 60)) + slideInVertically(tween(360, easing = WntEaseOutSoft)) { it / 10 }) togetherWith fadeOut(tween(120)) using null
        },
        label = "answer",
        modifier = modifier,
    ) { phase ->
        when (phase) {
            0 -> Thinking()
            1 -> InlineNotice("Search failed: ${turn.failure}", icon = R.drawable.ic_error, actionLabel = "Retry", onAction = onRetry)
            else -> if (answer != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetaLine(answer)
                    if (answer.error != null) {
                        InlineNotice(answer.error, icon = R.drawable.ic_error, actionLabel = "Retry", onAction = onRetry)
                        if (answer.matches.isNotEmpty()) {
                            Text("Saves that match your words", style = WntType.sectionLabel, color = c.text2)
                        }
                    } else if (answer.text.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                emphasiseHandles(answer.text),
                                style = WntType.intent,
                                color = c.onAi,
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .wrapContentWidth(Alignment.Start)
                                    .clip(WntShapes.card)
                                    .background(c.ai)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            )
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
    }
}

/** The AI is reading: a lavender bubble with three dots that melt into each other. */
@Composable
private fun Thinking() {
    val c = Wnt.colors
    Row(
        Modifier
            .clip(WntShapes.card)
            .background(c.ai)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .semantics { contentDescription = "Searching your saves" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GooeyDots(color = c.onAi, dot = 5.dp)
        Text("Searching your saves", style = WntType.intent, color = c.onAi)
    }
}

@Composable
private fun MetaLine(answer: AskBrainUseCase.Answer) {
    val c = Wnt.colors
    val text = when (val n = answer.matches.size) {
        0 -> "Nothing matched · searched ${answer.searchedCount} in ${answer.elapsedMs} ms"
        1 -> "1 save matched in ${answer.elapsedMs} ms"
        else -> "$n saves matched in ${answer.elapsedMs} ms"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = c.text3, modifier = Modifier.size(16.dp))
        Text(text, style = WntType.mono, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BestMatchCard(
    match: AskBrainUseCase.Match,
    terms: List<String>,
    player: VoicePlayer.State,
    onOpenItem: (String) -> Unit,
    onOpenExternal: (ItemWithRelations) -> Unit,
    onToggleVoice: (VoiceNoteEntity) -> Unit,
) {
    val c = Wnt.colors
    val full = match.item
    val item = full.item
    WntCard(onClick = { onOpenItem(item.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemThumbnail(item, size = 56.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "best match · ${kindLabel(match.kind)}",
                        style = WntType.mono,
                        color = c.text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(Formatters.relative(item.createdAt), style = WntType.mono, color = c.text3, modifier = Modifier.padding(start = 8.dp))
                }
                Text(ItemText.title(item), style = WntType.cardTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val where = full.folder?.name ?: item.author ?: Formatters.shortUrl(item.url)
                if (where != null) Text(where, style = WntType.bodySmall, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        ItemText.quote(full)?.let { quote ->
            Text(
                highlightTerms(quote.trim(), terms, c.highlight, c.onHighlight),
                style = WntType.intent,
                color = c.text1,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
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
                height = 40.dp,
                modifier = Modifier.weight(1f),
            )
            full.voiceNote?.takeIf { it.hasAudio }?.let { note ->
                val playing = player.key == note.id && player.isPlaying
                PlayPill(
                    durationMs = note.durationMs,
                    playing = playing,
                    positionMs = if (player.key == note.id) player.positionMs else 0,
                    onClick = { onToggleVoice(note) },
                    modifier = Modifier.height(40.dp),
                )
            }
        }
    }
}

/** The "search" pill from the mockups, with an inline mic that turns into a gooey stop. */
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
    val listening = voice as? VoiceInput.State.Listening
    val transcribing = voice is VoiceInput.State.Transcribing
    val shape = RoundedCornerShape(26.dp)
    val ring by animateColorAsState(if (listening != null) c.accentBorder else c.borderStrong, tween(200), label = "ask-ring")
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, ring, shape)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
        Box(
            Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        ) {
            when {
                listening != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Waveform(levels = listening.levels, modifier = Modifier.weight(1f).height(22.dp), barWidth = 2.dp, gap = 3.dp)
                    Text(Formatters.duration(listening.elapsedMs), style = WntType.mono, color = c.text2)
                }
                transcribing -> Text("Transcribing on this phone", style = WntType.body, color = c.text2, maxLines = 1)
                else -> BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = WntType.body.copy(color = c.text1),
                    cursorBrush = SolidColor(c.text1),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(if (isTextCrowded()) "Ask anything" else "Ask about your saves", style = WntType.body, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            inner()
                        }
                    },
                )
            }
        }
        Box(
            Modifier
                .pressable(enabled = !transcribing, pressedScale = 0.9f, role = Role.Button, onClick = onMic)
                .size(44.dp)
                .semantics { contentDescription = if (listening != null) "Stop and ask" else "Ask by voice" },
            contentAlignment = Alignment.Center,
        ) {
            when {
                listening != null -> {
                    GooeyPulse(color = c.accent, level = listening.levels.lastOrNull() ?: 0f, modifier = Modifier.size(40.dp))
                    Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(c.accentFg))
                }
                transcribing -> GooeyDots(color = c.text2, dot = 4.dp)
                else -> Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun SendButton(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val c = Wnt.colors
    val bg by animateColorAsState(if (enabled || busy) c.accent else c.surface2, tween(200), label = "send-bg")
    Box(
        Modifier
            .pressable(enabled = enabled, pressedScale = 0.9f, role = Role.Button, onClick = onClick)
            .size(52.dp)
            .clip(CircleShape)
            .background(bg)
            .semantics { contentDescription = "Ask" },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = busy,
            transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(100)) },
            label = "send-icon",
        ) { working ->
            if (working) {
                GooeyDots(color = c.accentFg, dot = 4.dp)
            } else {
                Icon(painterResource(R.drawable.ic_arrow_up), contentDescription = null, tint = if (enabled) c.accentFg else c.text3, modifier = Modifier.size(22.dp))
            }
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

/** The highlighter goes on the words of the quote that the question used. */
private fun highlightTerms(text: String, terms: List<String>, marker: Color, onMarker: Color): AnnotatedString = buildAnnotatedString {
    val wanted = terms.filter { it.length >= 3 }
    var last = 0
    for (match in WORD.findAll(text)) {
        append(text.substring(last, match.range.first))
        val word = match.value.lowercase()
        val hit = wanted.any { term -> word.startsWith(term) || (word.length >= 4 && term.startsWith(word)) }
        if (hit) withStyle(SpanStyle(background = marker, color = onMarker)) { append(match.value) } else append(match.value)
        last = match.range.last + 1
    }
    append(text.substring(last))
}

/** Creator handles in answers read as names, so they get weight. */
private fun emphasiseHandles(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in HANDLE.findAll(text)) {
        append(text.substring(last, match.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(match.value) }
        last = match.range.last + 1
    }
    append(text.substring(last))
}
