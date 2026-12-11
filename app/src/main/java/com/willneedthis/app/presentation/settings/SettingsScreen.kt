package com.willneedthis.app.presentation.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.willneedthis.app.BuildConfig
import com.willneedthis.app.R
import com.willneedthis.app.core.ai.ApiFormat
import com.willneedthis.app.core.ai.EndpointConfig
import com.willneedthis.app.core.ai.ProviderCatalog
import com.willneedthis.app.core.ai.ProviderId
import com.willneedthis.app.core.settings.AppSettings
import com.willneedthis.app.core.settings.BackupErrorKind
import com.willneedthis.app.core.settings.ThemeMode
import com.willneedthis.app.core.whisper.WhisperModelManager
import com.willneedthis.app.presentation.common.ItemActions
import com.willneedthis.app.presentation.components.ChoiceRow
import com.willneedthis.app.presentation.components.isTextCrowded
import com.willneedthis.app.presentation.components.ConfirmDialog
import com.willneedthis.app.presentation.components.IconCircleButton
import com.willneedthis.app.presentation.components.InlineNotice
import com.willneedthis.app.presentation.components.GooeyDots
import com.willneedthis.app.presentation.components.InnerTextField
import com.willneedthis.app.presentation.components.LiquidSegmented
import com.willneedthis.app.presentation.components.Pill
import com.willneedthis.app.presentation.components.PillStyle
import com.willneedthis.app.presentation.components.PrimaryButton
import com.willneedthis.app.presentation.components.SecondaryButton
import com.willneedthis.app.presentation.components.SectionLabel
import com.willneedthis.app.presentation.components.SheetActionRow
import com.willneedthis.app.presentation.components.SpinnerLine
import com.willneedthis.app.presentation.components.TextEntryDialog
import com.willneedthis.app.presentation.components.ValueRow
import com.willneedthis.app.presentation.components.WntBottomSheet
import com.willneedthis.app.presentation.components.WntCard
import com.willneedthis.app.presentation.components.WntDivider
import com.willneedthis.app.presentation.components.WntSwitch
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.rowClickable
import com.willneedthis.app.presentation.navigation.LocalNavBar
import com.willneedthis.app.presentation.theme.LocalThemeFade
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LANGUAGES = listOf(
    "auto" to "Auto-detect",
    "en" to "English",
    "hi" to "Hindi",
    "mr" to "Marathi",
    "bn" to "Bengali",
    "ta" to "Tamil",
    "te" to "Telugu",
    "gu" to "Gujarati",
    "ur" to "Urdu",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "pt" to "Portuguese",
    "it" to "Italian",
    "ru" to "Russian",
    "ar" to "Arabic",
    "ja" to "Japanese",
    "ko" to "Korean",
    "zh" to "Chinese",
)

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val c = Wnt.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val restoring by vm.restoring.collectAsStateWithLifecycle()
    val restartRequired by vm.restartRequired.collectAsStateWithLifecycle()
    val offerRestore by vm.offerRestore.collectAsStateWithLifecycle()
    val driveSetup by vm.driveSetup.collectAsStateWithLifecycle()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.dismissMessage()
        }
    }

    val s = settings
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = Wnt.gutter, end = Wnt.gutter, top = top, bottom = LocalNavBar.current.space),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = WntType.headline, color = c.text1)
        }
        if (s == null) return@Column

        GroupLabel("AI provider", first = true)
        ProviderCard(vm, s)

        GroupLabel("Speech on this phone")
        SpeechCard(vm, s)

        GroupLabel("Backup")
        DriveCard(vm, s)

        GroupLabel("Appearance")
        AppearanceCard(vm, s)

        GroupLabel("Your data")
        DataCard(vm)

        Text(
            "Will Need This ${BuildConfig.VERSION_NAME}\nYour saves stay on this phone unless you back them up. AI requests go straight from this phone to the provider you choose, with your own key.",
            style = WntType.caption,
            color = c.text3,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        )
    }

    offerRestore?.let { info ->
        ConfirmDialog(
            title = "Restore your backup?",
            text = buildString {
                append("This Google account has a backup")
                info.modifiedAt?.let { append(" from ${Formatters.dayAndTime(it)}") }
                info.sizeBytes?.let { append(" (${Formatters.bytes(it)})") }
                append(". Restore it to this phone? The app restarts afterwards.")
            },
            confirmLabel = "Restore",
            destructive = false,
            onConfirm = vm::restoreFromDrive,
            onDismiss = vm::dismissRestoreOffer,
        )
    }

    if (restoring) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            containerColor = c.surface,
            title = { Text("Restoring…", style = WntType.title, color = c.text1) },
            text = { SpinnerLine("Replacing this phone's saves with your backup") },
            confirmButton = {},
        )
    }

    if (restartRequired) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            containerColor = c.surface,
            title = { Text("Restore complete", style = WntType.title, color = c.text1) },
            text = { Text("Restart to load your restored saves.", style = WntType.body, color = c.text2) },
            confirmButton = { TextButton(onClick = vm::restartApp) { Text("Restart now", color = c.text1) } },
        )
    }

    driveSetup?.let { help -> DriveSetupSheet(help, onDismiss = vm::dismissDriveSetupHelp) }
}

// ---- AI provider --------------------------------------------------------------------------

@Composable
private fun ProviderCard(vm: SettingsViewModel, s: AppSettings) {
    val c = Wnt.colors
    val context = LocalContext.current
    val keyState by vm.keyState.collectAsStateWithLifecycle()
    val options by vm.providerOptions.collectAsStateWithLifecycle()
    val verifying by vm.verifying.collectAsStateWithLifecycle()
    val keyError by vm.keyError.collectAsStateWithLifecycle()
    val canSaveUnverified by vm.canSaveUnverified.collectAsStateWithLifecycle()
    val embeddingTarget by vm.embeddingTarget.collectAsStateWithLifecycle()
    val loadingModels by vm.modelsLoading.collectAsStateWithLifecycle()
    val state = keyState ?: return
    val provider = state.provider

    var editing by remember(provider) { mutableStateOf(false) }
    var keyInput by remember(provider) { mutableStateOf("") }
    var reveal by remember(provider) { mutableStateOf(false) }
    var baseUrl by remember(provider, s.customBaseUrl) { mutableStateOf(s.customBaseUrl) }
    var endpointName by remember(provider, s.endpoint) { mutableStateOf(s.endpoint.name) }
    var endpointUrl by remember(provider, s.endpoint) { mutableStateOf(s.endpoint.baseUrl) }
    var endpointFormat by remember(provider, s.endpoint) { mutableStateOf(s.endpoint.format) }
    var modelSheet by remember { mutableStateOf(false) }
    var embeddingSheet by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    val draftEndpoint = EndpointConfig(endpointName, endpointUrl, endpointFormat)
    // A connected endpoint whose fields were edited: offer to save (and re-check) the change.
    val endpointChanged = provider == ProviderId.ENDPOINT && state.verified && (
        endpointName.trim() != s.endpoint.name ||
            ProviderCatalog.normalizeBaseUrl(endpointUrl) != s.endpoint.baseUrl ||
            endpointFormat != s.endpoint.format
        )

    WntCard {
        ProviderDropdown(options, selected = provider, onSelect = vm::selectProvider)
        Text(provider.blurb, style = WntType.caption, color = c.text3, modifier = Modifier.padding(top = 10.dp, start = 2.dp))

        if (!state.active && state.activeProvider != null && !state.ready) {
            InlineNotice(
                "${state.activeName} stays in use until ${state.name} is connected.",
                accent = false,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        when (provider) {
            ProviderId.CUSTOM -> {
                FieldLabel("Server address")
                InnerTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        vm.onDraftChanged(provider, keyInput, it, draftEndpoint)
                    },
                    placeholder = ProviderCatalog.DEFAULT_CUSTOM_BASE_URL,
                    singleLine = true,
                    mono = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                )
            }
            ProviderId.ENDPOINT -> EndpointFields(
                name = endpointName,
                url = endpointUrl,
                format = endpointFormat,
                onName = { endpointName = it },
                onUrl = {
                    endpointUrl = it
                    vm.onDraftChanged(provider, keyInput, baseUrl, draftEndpoint.copy(baseUrl = it))
                },
                onFormat = {
                    endpointFormat = it
                    vm.onDraftChanged(provider, keyInput, baseUrl, draftEndpoint.copy(format = it))
                },
            )
            else -> Unit
        }

        val saved = state.savedKey
        Column(Modifier.padding(top = 14.dp)) {
            when {
                saved != null && !editing -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(WntShapes.inner)
                            .background(c.surface2)
                            .border(1.dp, c.border, WntShapes.inner)
                            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("API key (encrypted in Android Keystore)", style = WntType.caption, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (reveal) saved else maskKey(saved),
                                style = WntType.mono.copy(fontSize = WntType.body.fontSize),
                                color = c.text1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconCircleButton(
                            if (reveal) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                            contentDescription = if (reveal) "Hide key" else "Show key",
                            onClick = { reveal = !reveal },
                            size = 38.dp,
                            bordered = false,
                            background = c.surface2,
                        )
                        ConnectionPill(state)
                    }
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConnectAction(vm, state, endpointChanged, onConnect = { vm.verifyAndSave(provider, "", baseUrl, draftEndpoint) })
                        Pill("Replace key", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { editing = true })
                        Pill("Remove", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { confirmRemove = true })
                    }
                }
                saved == null && state.ready && !editing -> {
                    // Connected without a key: a local server, or an endpoint that doesn't ask for one.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(WntShapes.inner)
                            .background(c.surface2)
                            .border(1.dp, c.border, WntShapes.inner)
                            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("No API key", style = WntType.body, color = c.text1)
                            Text("${state.name} answered without one", style = WntType.caption, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        ConnectionPill(state)
                    }
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConnectAction(vm, state, endpointChanged, onConnect = { vm.verifyAndSave(provider, "", baseUrl, draftEndpoint) })
                        Pill("Add a key", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { editing = true })
                        Pill("Remove", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { confirmRemove = true })
                    }
                }
                else -> {
                    InnerTextField(
                        value = keyInput,
                        onValueChange = {
                            keyInput = it
                            vm.onDraftChanged(provider, it, baseUrl, draftEndpoint)
                        },
                        placeholder = when {
                            provider.requiresKey && isTextCrowded() -> "Paste your ${provider.label} key"
                            provider.requiresKey -> "Paste your ${provider.label} key (${provider.keyHint})"
                            provider == ProviderId.ENDPOINT -> "API key, if the endpoint needs one"
                            else -> "API key (optional)"
                        },
                        singleLine = true,
                        mono = true,
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                    )
                    // Wraps onto a second line on narrow screens instead of cutting the labels off.
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val crowded = isTextCrowded()
                        PrimaryButton(
                            text = if (provider == ProviderId.ENDPOINT || provider == ProviderId.CUSTOM) "Connect" else "Verify & save",
                            onClick = { vm.verifyAndSave(provider, keyInput, baseUrl, draftEndpoint) },
                            enabled = when (provider) {
                                ProviderId.ENDPOINT -> draftEndpoint.isConfigured
                                else -> keyInput.isNotBlank() || !provider.requiresKey
                            },
                            loading = verifying,
                            height = 48.dp,
                            // Crowded: the main button gets a line of its own so its label isn't cut.
                            modifier = if (crowded) Modifier.fillMaxWidth() else Modifier.weight(1f),
                        )
                        provider.consoleUrl?.let { url ->
                            SecondaryButton(
                                text = "Get a key",
                                icon = R.drawable.ic_open_in_new,
                                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } },
                                height = 46.dp,
                            )
                        }
                        if (editing) {
                            SecondaryButton(text = "Cancel", onClick = {
                                editing = false
                                keyInput = ""
                            }, height = 46.dp)
                        }
                    }
                    Text(
                        if (verifying) {
                            "Checking with ${state.name} and loading your models…"
                        } else {
                            "Paste a key and it's checked on its own by listing your models, which costs nothing. It never leaves this phone except to call ${state.name}."
                        },
                        style = WntType.caption,
                        color = c.text3,
                        modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                    )
                }
            }
            keyError?.let { error ->
                Text(error, style = WntType.bodySmall, color = c.danger, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                if (canSaveUnverified) {
                    Pill(
                        "Save it anyway and type the model",
                        style = PillStyle.Raised,
                        textStyle = WntType.chip,
                        height = 36.dp,
                        onClick = { vm.saveEndpointWithoutModels(keyInput, draftEndpoint) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }

        LaunchedEffect(state.verified, saved) {
            if (state.verified && saved != null) {
                editing = false
                keyInput = ""
            }
        }

        Column(Modifier.padding(top = 8.dp)) {
            val model = s.modelFor(provider)
            ValueRow(
                "AI model",
                when {
                    model.isNotBlank() -> if (provider == ProviderId.ENDPOINT) model else Formatters.modelName(model)
                    provider in loadingModels -> "Loading models…"
                    else -> "Choose a model"
                },
                valueStyle = if (provider == ProviderId.ENDPOINT) WntType.mono else WntType.bodyStrong,
                onClick = { modelSheet = true },
            )
            ValueRow(
                "Smart search",
                embeddingTarget?.model ?: if (s.embeddingChoice == AppSettings.EMBEDDING_OFF) "Off" else "Not available",
                valueStyle = WntType.mono,
                onClick = { embeddingSheet = true },
            )
        }
    }

    if (modelSheet) {
        ModelSheet(vm, provider, state.name, current = s.modelFor(provider), onDismiss = { modelSheet = false })
    }
    if (embeddingSheet) {
        EmbeddingSheet(vm, s, onDismiss = { embeddingSheet = false })
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = if (provider == ProviderId.ENDPOINT) "Remove ${state.name}?" else "Remove your ${provider.label} key?",
            text = when {
                state.active -> "AI filing and answers stop until you set up a provider again. Your saves stay."
                provider == ProviderId.ENDPOINT -> "The endpoint and its key are deleted from this phone."
                else -> "The key is deleted from this phone."
            },
            confirmLabel = if (provider == ProviderId.ENDPOINT) "Remove" else "Remove key",
            onConfirm = {
                confirmRemove = false
                vm.removeKey(provider)
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/** Name, address and protocol of the person's own provider. */
@Composable
private fun EndpointFields(
    name: String,
    url: String,
    format: ApiFormat,
    onName: (String) -> Unit,
    onUrl: (String) -> Unit,
    onFormat: (ApiFormat) -> Unit,
) {
    val c = Wnt.colors
    FieldLabel("Base URL")
    InnerTextField(
        value = url,
        onValueChange = onUrl,
        placeholder = format.example,
        singleLine = true,
        mono = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
    )
    if (url.isNotBlank() && !ProviderCatalog.isValidBaseUrl(url)) {
        Text("Enter the whole address, like ${format.example}", style = WntType.caption, color = c.danger, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
    }
    FieldLabel("API format")
    ChoiceRow(
        options = ApiFormat.entries,
        selected = format,
        label = { if (it == ApiFormat.OPENAI) "OpenAI style" else "Anthropic style" },
        onSelect = onFormat,
    )
    FieldLabel("Name (optional)")
    InnerTextField(
        value = name,
        onValueChange = onName,
        placeholder = "e.g. OpenRouter",
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = WntType.meta, color = Wnt.colors.text2, modifier = Modifier.padding(top = 14.dp, start = 4.dp, bottom = 6.dp))
}

@Composable
private fun ConnectionPill(state: SettingsViewModel.KeyState) {
    when {
        state.verified && state.active -> Pill("Connected", icon = R.drawable.ic_check, style = PillStyle.Success, textStyle = WntType.chip, height = 34.dp)
        state.verified -> Pill("Saved", style = PillStyle.Neutral, textStyle = WntType.chip, height = 34.dp)
        else -> Pill("Not verified", style = PillStyle.Accent, textStyle = WntType.chip, height = 34.dp)
    }
}

/** "Save changes", "Use …" or "Verify", whichever the provider needs next (nothing when it's in use). */
@Composable
private fun ConnectAction(vm: SettingsViewModel, state: SettingsViewModel.KeyState, endpointChanged: Boolean, onConnect: () -> Unit) {
    val verifying by vm.verifying.collectAsStateWithLifecycle()
    val label = when {
        verifying -> "Checking…"
        endpointChanged -> "Save changes"
        !state.verified -> "Verify"
        !state.active -> "Use ${state.name}"
        else -> return
    }
    Pill(label, style = PillStyle.AccentSolid, textStyle = WntType.buttonSmall, height = 40.dp, onClick = if (verifying) null else onConnect)
}

/** The provider picker: one field that opens a menu of every provider and its status. */
@Composable
private fun ProviderDropdown(
    options: List<SettingsViewModel.ProviderOption>,
    selected: ProviderId,
    onSelect: (ProviderId) -> Unit,
) {
    val c = Wnt.colors
    val density = LocalDensity.current
    var expanded by remember { mutableStateOf(false) }
    var anchorWidth by remember { mutableIntStateOf(0) }
    val current = options.firstOrNull { it.provider == selected }

    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { anchorWidth = it.width }
                .clip(WntShapes.inner)
                .background(c.surface2)
                .border(1.dp, if (expanded) c.accentBorder else c.border, WntShapes.inner)
                .clickable(role = Role.DropdownList, onClickLabel = "Choose an AI provider") { expanded = true }
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Provider", style = WntType.caption, color = c.text3)
                Text(current?.name ?: selected.label, style = WntType.bodyStrong, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            current?.let { StatusText(it.status) }
            Icon(
                painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = c.text2,
                modifier = Modifier.padding(start = 8.dp).size(22.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(with(density) { anchorWidth.toDp() }),
            shape = WntShapes.inner,
            containerColor = c.surface,
            border = BorderStroke(1.dp, c.border),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(option.name, style = WntType.body, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when (option.status) {
                                    SettingsViewModel.ProviderStatus.ACTIVE -> "In use"
                                    SettingsViewModel.ProviderStatus.READY -> "Connected"
                                    SettingsViewModel.ProviderStatus.NOT_SET_UP ->
                                        if (option.provider == ProviderId.ENDPOINT) "Any OpenAI- or Anthropic-style API" else "Not set up"
                                },
                                style = WntType.caption,
                                color = if (option.status == SettingsViewModel.ProviderStatus.ACTIVE) c.success else c.text3,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option.provider)
                    },
                    trailingIcon = if (option.provider == selected) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(20.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusText(status: SettingsViewModel.ProviderStatus) {
    val c = Wnt.colors
    when (status) {
        SettingsViewModel.ProviderStatus.ACTIVE ->
            Pill("In use", icon = R.drawable.ic_check, style = PillStyle.Success, textStyle = WntType.chip, height = 28.dp)
        SettingsViewModel.ProviderStatus.READY -> Text("Connected", style = WntType.chip, color = c.text2)
        SettingsViewModel.ProviderStatus.NOT_SET_UP -> Text("Not set up", style = WntType.chip, color = c.text3)
    }
}

@Composable
private fun ModelSheet(vm: SettingsViewModel, provider: ProviderId, name: String, current: String, onDismiss: () -> Unit) {
    val c = Wnt.colors
    val live by vm.liveModels.collectAsStateWithLifecycle()
    val loading by vm.modelsLoading.collectAsStateWithLifecycle()
    val errors by vm.modelsError.collectAsStateWithLifecycle()
    var typing by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    LaunchedEffect(provider) { vm.loadModels(provider) }

    val suggested = ProviderCatalog.suggestedModels(provider)
    val fetched = live[provider]?.chat.orEmpty().filter { ProviderCatalog.isChatModel(provider, it) }
    val extra = fetched.filterNot { id -> suggested.any { it.id == id } }.sorted()
    val query = filter.trim().lowercase()
    val shownSuggested = if (query.isEmpty()) suggested else suggested.filter { query in it.id.lowercase() }
    val shownExtra = if (query.isEmpty()) extra else extra.filter { query in it.lowercase() }
    val typedIn = current.isNotBlank() && current !in fetched && suggested.none { it.id == current }

    WntBottomSheet(onDismiss = onDismiss) {
        Text("AI model · $name", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        if (suggested.size + extra.size > SEARCHABLE_MODELS) {
            InnerTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = "Search ${suggested.size + extra.size} models",
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        val error = errors[provider]
        when {
            provider in loading -> SpinnerLine("Loading models from $name…", Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            error != null && fetched.isEmpty() -> InlineNotice(
                error,
                icon = R.drawable.ic_error,
                actionLabel = "Retry",
                onAction = { vm.loadModels(provider, force = true) },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
            if (typedIn && query.isEmpty()) {
                item(key = "current") { ChoiceItem(current, "Typed in", selected = true) { onDismiss() } }
            }
            items(shownSuggested, key = { "s-${it.id}" }) { option ->
                ChoiceItem(Formatters.modelName(option.id), "${option.id} · ${option.note}", selected = option.id == current) {
                    vm.setModel(provider, option.id)
                    onDismiss()
                }
            }
            if (shownExtra.isNotEmpty()) {
                if (suggested.isNotEmpty()) {
                    item(key = "more") {
                        SectionLabel("More on your account", modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp))
                    }
                }
                items(shownExtra, key = { "l-$it" }) { id ->
                    ChoiceItem(id, null, selected = id == current) {
                        vm.setModel(provider, id)
                        onDismiss()
                    }
                }
            }
            item(key = "custom") {
                SheetActionRow(R.drawable.ic_edit, "Type a model id…", onClick = { typing = true })
            }
        }
    }
    if (typing) {
        TextEntryDialog(
            title = "Model id",
            initial = current,
            placeholder = ProviderCatalog.defaultModel(provider).ifBlank { "e.g. openai/gpt-5-mini" },
            confirmLabel = "Use model",
            capitalization = KeyboardCapitalization.None,
            onConfirm = { id ->
                typing = false
                vm.setModel(provider, id)
                onDismiss()
            },
            onDismiss = { typing = false },
        )
    }
}

@Composable
private fun EmbeddingSheet(vm: SettingsViewModel, s: AppSettings, onDismiss: () -> Unit) {
    val c = Wnt.colors
    val target by vm.embeddingTarget.collectAsStateWithLifecycle()
    val live by vm.liveModels.collectAsStateWithLifecycle()
    // A custom endpoint's embedding models are only known from its live list.
    val endpointReady = ProviderId.ENDPOINT in s.verifiedProviders && s.endpoint.isConfigured && s.endpoint.format == ApiFormat.OPENAI
    LaunchedEffect(endpointReady) { if (endpointReady) vm.loadModels(ProviderId.ENDPOINT) }

    WntBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            Text("Smart search", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            Text(
                "Turns each save into a vector so Ask finds things by meaning, not just matching words. The text of each save is sent to the provider you pick here.",
                style = WntType.caption,
                color = c.text3,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            ChoiceItem(
                "Automatic",
                target?.takeIf { s.embeddingChoice == AppSettings.EMBEDDING_AUTO }?.let { "Now using ${it.providerName} · ${it.model}" }
                    ?: "Uses your Gemini, OpenAI or Ollama connection when there is one",
                selected = s.embeddingChoice == AppSettings.EMBEDDING_AUTO,
            ) {
                vm.setEmbeddingChoice(AppSettings.EMBEDDING_AUTO)
                onDismiss()
            }
            ProviderId.entries.filter { it.supportsEmbeddings }.forEach { provider ->
                val model = ProviderCatalog.defaultEmbeddingModel(provider) ?: return@forEach
                val available = if (provider.requiresKey) vm.hasKey(provider) else provider in s.verifiedProviders
                val choice = "${provider.name}|$model"
                ChoiceItem(
                    "${provider.label} · $model",
                    if (available) null else "Add a ${provider.label} ${if (provider.requiresKey) "key" else "server"} first",
                    selected = s.embeddingChoice == choice,
                    enabled = available,
                ) {
                    vm.setEmbeddingChoice(choice)
                    onDismiss()
                }
            }
            if (endpointReady) {
                val prefix = "${ProviderId.ENDPOINT.name}|"
                val chosen = s.embeddingChoice.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)
                (live[ProviderId.ENDPOINT]?.embedding.orEmpty() + listOfNotNull(chosen)).distinct().forEach { id ->
                    val choice = prefix + id
                    ChoiceItem("${s.endpoint.displayName} · $id", null, selected = s.embeddingChoice == choice) {
                        vm.setEmbeddingChoice(choice)
                        onDismiss()
                    }
                }
            }
            ChoiceItem("Off", "Keyword search only. Nothing is sent for embedding.", selected = s.embeddingChoice == AppSettings.EMBEDDING_OFF) {
                vm.setEmbeddingChoice(AppSettings.EMBEDDING_OFF)
                onDismiss()
            }
        }
    }
}

@Composable
private fun ChoiceItem(label: String, detail: String?, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.rowClickable(onClick) else Modifier)
            .heightIn(min = 54.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = WntType.body, color = if (enabled) c.text1 else c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = WntType.caption, color = c.text3, maxLines = 2)
        }
        if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(20.dp))
    }
}

private fun maskKey(key: String): String =
    if (key.length <= 10) "•".repeat(key.length) else key.take(6) + "•".repeat(12) + key.takeLast(4)

// ---- On-device speech ---------------------------------------------------------------------

@Composable
private fun SpeechCard(vm: SettingsViewModel, s: AppSettings) {
    val c = Wnt.colors
    val installed by vm.installedModels.collectAsStateWithLifecycle()
    val download by vm.download.collectAsStateWithLifecycle()
    var modelSheet by remember { mutableStateOf(false) }
    var languageSheet by remember { mutableStateOf(false) }
    var confirmDropAudio by remember { mutableStateOf(false) }
    val active = installed.firstOrNull { it.isActive }

    WntCard {
        val running = download?.takeIf {
            it.status == WhisperModelManager.DownloadState.Status.RUNNING || it.status == WhisperModelManager.DownloadState.Status.PAUSED
        }
        when {
            !vm.speechSupported -> ModelHeader(
                title = "On-device speech unavailable",
                detail = "This build doesn't include the whisper.cpp library for this phone's processor.",
                accent = false,
            ) {}
            running != null -> Column {
                ModelHeader(
                    title = "Downloading speech model",
                    detail = if (running.totalBytes > 0) {
                        "${Formatters.bytes(running.downloadedBytes)} of ${Formatters.bytes(running.totalBytes)}" +
                            if (running.status == WhisperModelManager.DownloadState.Status.PAUSED) " · waiting for network" else ""
                    } else {
                        "Starting…"
                    },
                    accent = true,
                ) {
                    Pill("Cancel", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = vm::cancelDownload)
                }
                LinearProgressIndicator(
                    progress = { running.progress },
                    color = c.accent,
                    trackColor = c.surface3,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp).clip(WntShapes.pill),
                )
            }
            active != null -> ModelHeader(
                title = active.label,
                detail = "${Formatters.bytes(active.sizeBytes)} · Runs offline on this phone",
                accent = true,
            ) {
                Pill("Switch", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { modelSheet = true })
            }
            else -> ModelHeader(
                title = "No speech model yet",
                detail = "Download one (57 MB) to transcribe voice notes offline",
                accent = false,
            ) {
                Pill("Get model", style = PillStyle.AccentSolid, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { modelSheet = true })
            }
        }

        WntDivider(Modifier.padding(vertical = 14.dp))
        SwitchRow(
            "Auto-transcribe on Share",
            "Transcribe voice notes as you save. Off keeps them as audio until you tap Transcribe.",
            checked = s.autoTranscribe,
            onChange = vm::setAutoTranscribe,
        )
        WntDivider(Modifier.padding(vertical = 10.dp))
        SwitchRow(
            "Keep voice recordings",
            if (s.keepVoiceRecordings) {
                "The audio stays with its transcript so you can play it back."
            } else {
                "A voice note's audio is deleted once it's transcribed. Only the text is kept."
            },
            checked = s.keepVoiceRecordings,
            onChange = { keep -> if (keep) vm.setKeepVoiceRecordings(true) else confirmDropAudio = true },
        )
        WntDivider(Modifier.padding(vertical = 10.dp))
        ValueRow(
            "Speech language",
            LANGUAGES.firstOrNull { it.first == s.whisperLanguage }?.second ?: s.whisperLanguage,
            valueStyle = WntType.bodyStrong,
            onClick = { languageSheet = true },
        )
    }

    if (modelSheet) SpeechModelSheet(vm, onDismiss = { modelSheet = false })

    if (confirmDropAudio) {
        ConfirmDialog(
            title = "Stop keeping recordings?",
            text = "Voice notes that are already transcribed lose their audio now, and new ones lose it once transcribed. The text stays. Deleted audio can't be brought back.",
            confirmLabel = "Delete recordings",
            onConfirm = {
                confirmDropAudio = false
                vm.setKeepVoiceRecordings(false)
            },
            onDismiss = { confirmDropAudio = false },
        )
    }

    if (languageSheet) {
        WntBottomSheet(onDismiss = { languageSheet = false }) {
            Text("Speech language", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            Text(
                "Auto-detect works for most people. Pick a language if short notes get mistaken for another one.",
                style = WntType.caption,
                color = c.text3,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(LANGUAGES, key = { it.first }) { (code, label) ->
                    ChoiceItem(label, null, selected = s.whisperLanguage == code) {
                        vm.setWhisperLanguage(code)
                        languageSheet = false
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelHeader(title: String, detail: String, accent: Boolean, trailing: @Composable () -> Unit) {
    val c = Wnt.colors
    val crowded = isTextCrowded()
    val icon: @Composable () -> Unit = {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (accent) c.brand else c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_chip), contentDescription = null, tint = if (accent) c.onBrand else c.text2, modifier = Modifier.size(20.dp))
        }
    }
    if (crowded) {
        // Narrow screen / large text: the action drops below, so the title and detail get the full width.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(title, style = WntType.cardTitle, color = c.text1, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(detail, style = WntType.meta, color = c.text2, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing()
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = WntType.cardTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = WntType.meta, color = c.text2, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}

@Composable
private fun SpeechModelSheet(vm: SettingsViewModel, onDismiss: () -> Unit) {
    val c = Wnt.colors
    val installed by vm.installedModels.collectAsStateWithLifecycle()
    val download by vm.download.collectAsStateWithLifecycle()
    val busy by vm.modelBusy.collectAsStateWithLifecycle()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importModel(uri)
    }
    val downloading = download != null
    var deleting by remember { mutableStateOf<WhisperModelManager.InstalledModel?>(null) }

    WntBottomSheet(onDismiss = onDismiss) {
        Text("Speech models", style = WntType.title, color = c.text1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        Text(
            "They run entirely on this phone. Bigger models are more accurate and slower.",
            style = WntType.caption,
            color = c.text3,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
            items(vm.catalog, key = { it.fileName }) { model ->
                val have = installed.firstOrNull { it.file.name == model.fileName }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(model.label, style = WntType.bodyStrong, color = c.text1)
                            if (model.fileName == vm.catalog.first().fileName) {
                                Pill("Recommended", style = PillStyle.Accent, height = 22.dp, textStyle = WntType.caption)
                            }
                        }
                        Text("${model.sizeMb} MB · ${model.note}", style = WntType.caption, color = c.text3, maxLines = 2)
                    }
                    Spacer(Modifier.width(10.dp))
                    when {
                        have?.isActive == true -> Pill("In use", icon = R.drawable.ic_check, style = PillStyle.Success, textStyle = WntType.chip, height = 34.dp)
                        have != null -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill("Use", style = PillStyle.Raised, textStyle = WntType.chip, height = 34.dp, onClick = { vm.useModel(have.file) })
                            IconCircleButton(R.drawable.ic_delete, contentDescription = "Delete ${model.label}", onClick = { deleting = have }, size = 34.dp, bordered = false, background = c.surface2)
                        }
                        else -> Pill(
                            "Download",
                            icon = R.drawable.ic_download,
                            style = if (downloading) PillStyle.Neutral else PillStyle.Accent,
                            textStyle = WntType.chip,
                            height = 34.dp,
                            onClick = if (downloading) null else ({
                                vm.downloadModel(model)
                                onDismiss()
                            }),
                        )
                    }
                }
            }
            val imported = installed.filter { inst -> vm.catalog.none { it.fileName == inst.file.name } }
            items(imported, key = { it.file.name }) { model ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(model.label, style = WntType.bodyStrong, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${Formatters.bytes(model.sizeBytes)} · Imported", style = WntType.caption, color = c.text3)
                    }
                    if (model.isActive) {
                        Pill("In use", icon = R.drawable.ic_check, style = PillStyle.Success, textStyle = WntType.chip, height = 34.dp)
                    } else {
                        Pill("Use", style = PillStyle.Raised, textStyle = WntType.chip, height = 34.dp, onClick = { vm.useModel(model.file) })
                    }
                    IconCircleButton(R.drawable.ic_delete, contentDescription = "Delete ${model.label}", onClick = { deleting = model }, size = 34.dp, bordered = false, background = c.surface2, modifier = Modifier.padding(start = 6.dp))
                }
            }
            item(key = "import") {
                SheetActionRow(
                    R.drawable.ic_upload_file,
                    if (busy) "Importing…" else "Import a model file…",
                    detail = "A whisper.cpp ggml .bin you already have",
                    onClick = { if (!busy) importLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                )
            }
        }
    }

    deleting?.let { model ->
        ConfirmDialog(
            title = "Delete ${model.label}?",
            text = "Frees ${Formatters.bytes(model.sizeBytes)}. Voice notes stay; new ones wait for a model to be transcribed.",
            confirmLabel = "Delete",
            onConfirm = {
                deleting = null
                vm.deleteModel(model.file)
            },
            onDismiss = { deleting = null },
        )
    }
}

// ---- Google Drive -------------------------------------------------------------------------

@Composable
private fun DriveCard(vm: SettingsViewModel, s: AppSettings) {
    val c = Wnt.colors
    val context = LocalContext.current
    val busy by vm.driveBusy.collectAsStateWithLifecycle()
    val driveError by vm.driveError.collectAsStateWithLifecycle()
    val backup by vm.manualBackup.collectAsStateWithLifecycle()
    var confirmRestore by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    // Every outcome (allowed, declined, backed out, error) reports back so the button never stays busy.
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        vm.onDriveConsent(result.data)
    }
    val connect = {
        vm.connectDrive(context) { pending ->
            consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
    }

    WntCard {
        val email = s.driveEmail
        if (email == null) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_backup), contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Back up to Google Drive", style = WntType.cardTitle, color = c.text1)
                    Text(
                        "Saves, voice notes and files go to a private app folder in your Drive that only this app can open.",
                        style = WntType.meta,
                        color = c.text2,
                    )
                }
            }
            PrimaryButton(
                text = "Connect Google Drive",
                onClick = connect,
                loading = busy,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
            driveError?.let { error ->
                InlineNotice(
                    error,
                    icon = R.drawable.ic_error,
                    actionLabel = "How to fix",
                    onAction = { vm.showDriveSetupHelp(error) },
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Text(
                "Trouble connecting? Setup help",
                style = WntType.buttonSmall,
                color = c.text2,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(WntShapes.pill)
                    .clickable { vm.showDriveSetupHelp() }
                    .padding(vertical = 8.dp),
            )
        } else {
            val running = backup?.state == WorkInfo.State.RUNNING
            val waiting = backup?.state == WorkInfo.State.ENQUEUED
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(email, style = WntType.cardTitle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        s.lastBackupAt?.let { at ->
                            "Last sync: ${Formatters.dayAndTime(at)}" + (s.lastBackupBytes?.let { " · ${Formatters.bytes(it)}" } ?: "")
                        } ?: "Not backed up yet",
                        style = WntType.meta,
                        color = c.text2,
                    )
                }
                if (running || waiting) {
                    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GooeyDots(color = c.text2, dot = 4.dp)
                        Text(if (running) "Backing up" else "Waiting", style = WntType.chip, color = c.text2)
                    }
                } else {
                    Pill("Back up", style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = vm::syncNow, modifier = Modifier.padding(start = 12.dp))
                }
            }
            val error = s.lastBackupError
            if (error != null && !running && !waiting) {
                when (s.lastBackupErrorKind) {
                    BackupErrorKind.AUTH -> InlineNotice(error, icon = R.drawable.ic_error, actionLabel = "Reconnect", onAction = connect, modifier = Modifier.padding(top = 12.dp))
                    BackupErrorKind.SETUP -> InlineNotice(
                        error,
                        icon = R.drawable.ic_error,
                        actionLabel = "How to fix",
                        onAction = { vm.showDriveSetupHelp(error) },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    BackupErrorKind.OTHER -> InlineNotice(error, icon = R.drawable.ic_error, actionLabel = "Try again", onAction = vm::syncNow, modifier = Modifier.padding(top = 12.dp))
                }
            }
            WntDivider(Modifier.padding(vertical = 14.dp))
            SwitchRow("Sync over Wi-Fi only", null, checked = s.backupWifiOnly, onChange = vm::setWifiOnly)
            Spacer(Modifier.height(10.dp))
            SwitchRow("Back up every day", "Runs in the background while the battery isn't low.", checked = s.autoBackup, onChange = vm::setAutoBackup)
            WntDivider(Modifier.padding(top = 14.dp, bottom = 4.dp))
            CardAction(R.drawable.ic_restore, "Restore from Drive", "Replaces what's on this phone with your backup") { confirmRestore = true }
            CardAction(R.drawable.ic_logout, "Disconnect", "Backups stop; your Drive copy stays") { confirmDisconnect = true }
        }
    }

    if (confirmRestore) {
        ConfirmDialog(
            title = "Restore from Google Drive?",
            text = "Everything on this phone is replaced with your Drive backup. The app restarts afterwards.",
            confirmLabel = "Restore",
            onConfirm = {
                confirmRestore = false
                vm.restoreFromDrive()
            },
            onDismiss = { confirmRestore = false },
        )
    }
    if (confirmDisconnect) {
        ConfirmDialog(
            title = "Disconnect Google Drive?",
            text = "Automatic backups stop. The backup already in your Drive stays there.",
            confirmLabel = "Disconnect",
            onConfirm = {
                confirmDisconnect = false
                vm.disconnectDrive()
            },
            onDismiss = { confirmDisconnect = false },
        )
    }
}

/**
 * Google only lets an app use Drive once its developer has registered it. People building
 * this app themselves get the exact values to register for this build, with copy buttons.
 */
@Composable
private fun DriveSetupSheet(help: SettingsViewModel.DriveSetupHelp, onDismiss: () -> Unit) {
    val c = Wnt.colors
    val context = LocalContext.current
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }
    WntBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Set up Google Drive backup", style = WntType.title, color = c.text1)
            help.reason?.let { InlineNotice(it, icon = R.drawable.ic_error) }
            Text(
                "Google lets an app reach Drive only after it's registered in a Google Cloud project. If you build this app yourself, do this once:",
                style = WntType.bodySmall,
                color = c.text2,
            )
            SetupStep(1, "In Google Cloud Console, pick or create a project and enable the Google Drive API.") {
                Pill("Open the Drive API page", icon = R.drawable.ic_open_in_new, style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { open(DRIVE_API_URL) })
            }
            SetupStep(2, "Set up the OAuth consent screen. While it's in Testing, add your Google account as a test user.") {
                Pill("Open the consent screen", icon = R.drawable.ic_open_in_new, style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { open(CONSENT_URL) })
            }
            SetupStep(3, "Create an OAuth client ID of type Android with exactly these values:") {
                CopyField("Package name", help.packageName)
                CopyField("SHA-1 certificate fingerprint", help.sha1 ?: "Couldn't read it on this phone")
                Pill("Open Credentials", icon = R.drawable.ic_open_in_new, style = PillStyle.Raised, textStyle = WntType.buttonSmall, height = 40.dp, onClick = { open(CREDENTIALS_URL) })
            }
            Text(
                "Debug and release builds are signed with different keys, so each one needs its own Android client. Changes can take a few minutes to apply. Then tap Connect Google Drive again.",
                style = WntType.caption,
                color = c.text3,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SetupStep(number: Int, text: String, extra: @Composable ColumnScope.() -> Unit) {
    val c = Wnt.colors
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(c.accentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = WntType.chip, color = c.accent)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = WntType.body, color = c.text1)
            extra()
        }
    }
}

@Composable
private fun CopyField(label: String, value: String) {
    val c = Wnt.colors
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.surface2)
            .border(1.dp, c.border, WntShapes.inner)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = WntType.caption, color = c.text3)
            Text(value, style = WntType.mono, color = c.text1)
        }
        IconCircleButton(
            R.drawable.ic_copy,
            contentDescription = "Copy $label",
            onClick = {
                ItemActions.copyText(context, label, value)
                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
            },
            size = 36.dp,
            bordered = false,
            background = c.surface2,
        )
    }
}

private const val DRIVE_API_URL = "https://console.cloud.google.com/apis/library/drive.googleapis.com"
private const val CONSENT_URL = "https://console.cloud.google.com/auth/overview"
private const val CREDENTIALS_URL = "https://console.cloud.google.com/apis/credentials"
private const val SEARCHABLE_MODELS = 12
private const val THEME_FADE_DELAY_MS = 280L

/** A group label, inset to line up with the text inside the card under it. */
@Composable
private fun GroupLabel(text: String, first: Boolean = false) {
    SectionLabel(text, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (first) 8.dp else 24.dp, bottom = 8.dp))
}

/** Lets a row's press highlight reach [x] past the card padding while its content stays aligned. */
private fun Modifier.bleed(x: Dp): Modifier = layout { measurable, constraints ->
    val extra = x.roundToPx() * 2
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

@Composable
private fun SwitchRow(label: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Wnt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = WntType.body, color = c.text1)
            if (detail != null) Text(detail, style = WntType.caption, color = c.text3)
        }
        WntSwitch(checked = checked, onCheckedChange = onChange, label = label)
    }
}

@Composable
private fun CardAction(@DrawableRes icon: Int, label: String, detail: String?, onClick: () -> Unit) {
    val c = Wnt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .bleed(8.dp)
            .clip(WntShapes.inner)
            .rowClickable(onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = WntType.body, color = c.text1)
            if (detail != null) Text(detail, style = WntType.caption, color = c.text3)
        }
    }
}

// ---- Appearance & data ----------------------------------------------------------------------

/** Light, Dark or System, picked in place. The blob slides first, then the whole app fades over. */
@Composable
private fun AppearanceCard(vm: SettingsViewModel, s: AppSettings) {
    val c = Wnt.colors
    val fade = LocalThemeFade.current
    val systemDark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    var picked by remember(s.themeMode) { mutableStateOf(s.themeMode) }
    var pending by remember { mutableStateOf<Job?>(null) }
    WntCard {
        Text("Theme", style = WntType.cardTitle, color = c.text1)
        Text(
            when (picked) {
                ThemeMode.SYSTEM -> if (systemDark) "Follows your phone, dark now" else "Follows your phone, light now"
                ThemeMode.LIGHT -> "Always light"
                ThemeMode.DARK -> "Always dark"
            },
            style = WntType.meta,
            color = c.text2,
            modifier = Modifier.padding(top = 2.dp),
        )
        LiquidSegmented(
            options = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM),
            selected = picked,
            onSelect = { mode ->
                picked = mode
                val goesDark = when (mode) {
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                    ThemeMode.SYSTEM -> systemDark
                }
                pending?.cancel()
                pending = scope.launch {
                    if (goesDark == c.isDark) {
                        vm.setTheme(mode)
                    } else {
                        delay(THEME_FADE_DELAY_MS)
                        fade { vm.setTheme(mode) }
                    }
                }
            },
            label = { it.label },
            height = 48.dp,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
private fun DataCard(vm: SettingsViewModel) {
    val exporting by vm.exporting.collectAsStateWithLifecycle()
    val indexing by vm.indexing.collectAsStateWithLifecycle()
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri = uri
    }
    WntCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        CardAction(R.drawable.ic_download, if (exporting) "Saving backup file…" else "Export a backup file", "Everything in one .zip, saved wherever you like") {
            if (!exporting) exportLauncher.launch("will-need-this-backup-${LocalDate.now()}.zip")
        }
        CardAction(R.drawable.ic_restore, "Restore from a backup file", "Replaces what's on this phone") {
            importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }
        CardAction(R.drawable.ic_refresh, if (indexing) "Updating search and AI filing…" else "Rebuild search index", "Re-reads every save for search, and files anything waiting for AI") {
            if (!indexing) vm.rebuildIndex()
        }
    }
    restoreUri?.let { uri ->
        ConfirmDialog(
            title = "Restore from this file?",
            text = "Everything on this phone is replaced with the backup. The app restarts afterwards.",
            confirmLabel = "Restore",
            onConfirm = {
                restoreUri = null
                vm.restoreFromFile(uri)
            },
            onDismiss = { restoreUri = null },
        )
    }
}
