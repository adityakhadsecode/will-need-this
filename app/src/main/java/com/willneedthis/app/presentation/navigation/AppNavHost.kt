package com.willneedthis.app.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.willneedthis.app.R
import com.willneedthis.app.presentation.ask.AskScreen
import com.willneedthis.app.presentation.capture.CaptureActivity
import com.willneedthis.app.presentation.collection.CollectionScreen
import com.willneedthis.app.presentation.components.WntEaseOutSoft
import com.willneedthis.app.presentation.components.rememberLiquidEdges
import com.willneedthis.app.presentation.detail.ItemDetailScreen
import com.willneedthis.app.presentation.folders.FoldersScreen
import com.willneedthis.app.presentation.settings.SettingsScreen
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntBrand
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.vault.VaultScreen
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.reflect.KClass

@Serializable data object VaultRoute
@Serializable data object AskRoute
@Serializable data object FoldersRoute
@Serializable data object SettingsRoute
@Serializable data class ItemRoute(val id: String)

/** A list of items: one folder, the Unsorted inbox, or an AI topic (tag). */
@Serializable data class CollectionRoute(val kind: String, val key: String = "") {
    companion object {
        const val FOLDER = "folder"
        const val UNSORTED = "unsorted"
        const val TAG = "tag"
    }
}

enum class Tab(val route: Any, val routeClass: KClass<*>, val label: String, @DrawableRes val icon: Int, @DrawableRes val iconSelected: Int) {
    VAULT(VaultRoute, VaultRoute::class, "Vault", R.drawable.ic_nav_vault, R.drawable.ic_nav_vault_filled),
    ASK(AskRoute, AskRoute::class, "Ask AI", R.drawable.ic_nav_ask, R.drawable.ic_nav_ask_filled),
    FOLDERS(FoldersRoute, FoldersRoute::class, "Folders", R.drawable.ic_nav_folders, R.drawable.ic_nav_folders_filled),
    SETTINGS(SettingsRoute, SettingsRoute::class, "Settings", R.drawable.ic_nav_settings, R.drawable.ic_nav_settings_filled),
}

private fun NavDestination?.tab(): Tab? = Tab.entries.firstOrNull { tab -> this?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true }

/**
 * What a top-level screen needs to know about the floating navbar: how much room to leave at
 * the bottom, and how far it's showing right now (1 shown, 0 tucked away).
 */
@Stable
class NavBarInfo(
    /** Bottom padding a scrolling screen needs so its last row clears the bar. */
    val space: Dp,
    /** Height of the bar's top edge above the system navigation inset. */
    val barTop: Dp,
    private val shown: () -> Float,
) {
    /** 1 when the bar is showing, 0 when tucked away; read it in layout or draw blocks. */
    val shownFraction: Float get() = shown()
}

val LocalNavBar = staticCompositionLocalOf { NavBarInfo(0.dp, 0.dp) { 0f } }

private val NAV_HEIGHT = 64.dp
private val NAV_MARGIN = 20.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRoot(openItemId: String?, onItemOpened: () -> Unit, openSettings: Boolean = false, onSettingsOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val currentTab = entry?.destination.tab()
    val c = Wnt.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeVisible = WindowInsets.isImeVisible

    // Scrolling down tucks the navbar away; any scroll up brings it back.
    var hiddenByScroll by remember { mutableStateOf(false) }
    val threshold = with(density) { 18.dp.toPx() }
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            var travel = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = consumed.y
                if (dy == 0f || abs(consumed.x) > abs(dy)) return Offset.Zero
                if ((dy < 0f) != (travel < 0f)) travel = 0f
                travel += dy
                if (travel < -threshold) hiddenByScroll = true
                if (travel > threshold) hiddenByScroll = false
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(entry?.destination?.route) { hiddenByScroll = false }

    val hidden = hiddenByScroll || imeVisible
    val shown by animateFloatAsState(
        targetValue = if (hidden || currentTab == null) 0f else 1f,
        animationSpec = tween(360, easing = WntEaseOutSoft),
        label = "nav-shown",
    )
    val navInfo = remember(bottomInset) {
        NavBarInfo(space = NAV_HEIGHT + NAV_MARGIN + bottomInset + 20.dp, barTop = NAV_HEIGHT + NAV_MARGIN) { shown }
    }

    LaunchedEffect(openItemId) {
        if (openItemId != null) {
            nav.navigate(ItemRoute(openItemId)) { launchSingleTop = true }
            onItemOpened()
        }
    }
    LaunchedEffect(openSettings) {
        if (openSettings) {
            nav.selectTab(Tab.SETTINGS)
            onSettingsOpened()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .nestedScroll(hideOnScroll),
    ) {
        CompositionLocalProvider(LocalNavBar provides navInfo) {
            NavHost(
                navController = nav,
                startDestination = VaultRoute,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { enter() },
                exitTransition = { exit() },
                popEnterTransition = { popEnter() },
                popExitTransition = { popExit() },
            ) {
                composable<VaultRoute> {
                    VaultScreen(
                        onOpenItem = { nav.navigate(ItemRoute(it)) },
                        onOpenSettings = { nav.selectTab(Tab.SETTINGS) },
                        onOpenTag = { nav.navigate(CollectionRoute(CollectionRoute.TAG, it)) },
                    )
                }
                composable<AskRoute> {
                    AskScreen(
                        onOpenItem = { nav.navigate(ItemRoute(it)) },
                        onOpenSettings = { nav.selectTab(Tab.SETTINGS) },
                    )
                }
                composable<FoldersRoute> {
                    FoldersScreen(
                        onOpenFolder = { nav.navigate(CollectionRoute(CollectionRoute.FOLDER, it)) },
                        onOpenUnsorted = { nav.navigate(CollectionRoute(CollectionRoute.UNSORTED)) },
                        onOpenTag = { nav.navigate(CollectionRoute(CollectionRoute.TAG, it)) },
                    )
                }
                composable<SettingsRoute> { SettingsScreen() }
                composable<ItemRoute> {
                    ItemDetailScreen(
                        onBack = { nav.popBackStack() },
                        onOpenFolder = { nav.navigate(CollectionRoute(CollectionRoute.FOLDER, it)) },
                        onOpenTag = { nav.navigate(CollectionRoute(CollectionRoute.TAG, it)) },
                        onOpenSettings = { nav.selectTab(Tab.SETTINGS) },
                    )
                }
                composable<CollectionRoute> {
                    CollectionScreen(
                        onBack = { nav.popBackStack() },
                        onOpenItem = { nav.navigate(ItemRoute(it)) },
                    )
                }
            }
        }

        // Lists scroll under the transparent status bar; this keeps the clock and icons legible.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(c.bg.copy(alpha = 0.94f)),
        )
        // Same for the system navigation bar: with 3-button navigation, scrolled text would
        // otherwise show through behind the back/home/recents buttons.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .background(c.bg.copy(alpha = 0.94f)),
        )

        val lastTab = remember { mutableStateOf(Tab.VAULT) }
        if (currentTab != null) lastTab.value = currentTab
        FloatingNavBar(
            current = lastTab.value,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = NAV_MARGIN + bottomInset)
                .graphicsLayer {
                    val travel = (NAV_HEIGHT + NAV_MARGIN + bottomInset + 28.dp).toPx()
                    translationY = travel * (1f - shown)
                    alpha = shown
                },
            enabled = shown > 0.5f,
            onSelect = { tab ->
                if (tab == currentTab) {
                    // Re-tapping the active tab pops back to its root.
                    nav.popBackStack(tab.route, inclusive = false)
                } else {
                    nav.selectTab(tab)
                }
            },
            onCapture = { context.startActivity(CaptureActivity.forQuickCapture(context)) },
        )
    }
}

private fun NavHostController.selectTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

// Tabs slide toward the side of the tab you picked; detail screens push in from the right.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDirection(): Int? {
    val from = initialState.destination.tab() ?: return null
    val to = targetState.destination.tab() ?: return null
    return if (to.ordinal >= from.ordinal) 1 else -1
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(): EnterTransition {
    val dir = tabDirection()
    return if (dir != null) {
        slideInHorizontally(tween(380, easing = WntEaseOutSoft)) { dir * it / 6 } +
            fadeIn(tween(240, delayMillis = 40)) +
            scaleIn(tween(380, easing = WntEaseOutSoft), initialScale = 0.985f)
    } else {
        slideInHorizontally(tween(340, easing = WntEaseOutSoft)) { it / 3 } + fadeIn(tween(220))
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(): ExitTransition {
    val dir = tabDirection()
    return if (dir != null) {
        slideOutHorizontally(tween(300, easing = WntEaseOutSoft)) { -dir * it / 8 } + fadeOut(tween(160))
    } else {
        slideOutHorizontally(tween(340, easing = WntEaseOutSoft)) { -it / 10 } + fadeOut(tween(200)) +
            scaleOut(tween(340), targetScale = 0.98f)
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(): EnterTransition {
    val dir = tabDirection()
    return if (dir != null) enter() else slideInHorizontally(tween(320, easing = WntEaseOutSoft)) { -it / 10 } + fadeIn(tween(200)) +
        scaleIn(tween(320), initialScale = 0.98f)
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(): ExitTransition {
    val dir = tabDirection()
    return if (dir != null) exit() else slideOutHorizontally(tween(280, easing = WntEaseOutSoft)) { it / 3 } + fadeOut(tween(180))
}

/**
 * The floating navbar from the mockups: icons only, the active one filled, a raised ink pill
 * with a sparkle in the middle. A small liquid dot runs under the active icon.
 */
@Composable
private fun FloatingNavBar(
    current: Tab,
    onSelect: (Tab) -> Unit,
    onCapture: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Wnt.colors
    val density = LocalDensity.current
    val centers = remember { mutableStateMapOf<Tab, Float>() }
    val dotR = with(density) { 2.5.dp.toPx() }
    // Until the icons are measured the span is zero, which makes the first real position snap.
    val target = centers[current]
    val dot = rememberLiquidEdges(target?.minus(dotR) ?: 0f, target?.plus(dotR) ?: 0f)
    val shadowColor = if (c.isDark) Color.Black.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.16f)
    Box(
        modifier
            .fillMaxWidth()
            .height(NAV_HEIGHT)
            .shadow(18.dp, WntShapes.pill, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(WntShapes.pill)
            .background(c.tabBg)
            .border(1.dp, c.border, WntShapes.pill),
    ) {
        Canvas(Modifier.matchParentSize()) {
            if (centers.isEmpty()) return@Canvas
            val y = size.height - 9.dp.toPx()
            val s = dot.start.value
            val e = dot.end.value
            drawRoundRect(c.text1, topLeft = Offset(s, y - dotR), size = Size(e - s, dotR * 2), cornerRadius = CornerRadius(dotR))
        }
        Row(
            Modifier.matchParentSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(Tab.VAULT, current == Tab.VAULT, enabled, onSelect) { centers[Tab.VAULT] = it }
            NavItem(Tab.ASK, current == Tab.ASK, enabled, onSelect) { centers[Tab.ASK] = it }
            CaptureButton(onClick = onCapture, enabled = enabled)
            NavItem(Tab.FOLDERS, current == Tab.FOLDERS, enabled, onSelect) { centers[Tab.FOLDERS] = it }
            NavItem(Tab.SETTINGS, current == Tab.SETTINGS, enabled, onSelect) { centers[Tab.SETTINGS] = it }
        }
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, enabled: Boolean, onSelect: (Tab) -> Unit, onCenter: (Float) -> Unit) {
    val c = Wnt.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val padPx = with(density) { 12.dp.toPx() }
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (selected) spring(dampingRatio = 0.42f, stiffness = 420f) else tween(160),
        label = "nav-${tab.name}",
    )
    val tint by animateColorAsState(if (selected) c.text1 else c.text3, tween(200), label = "nav-tint")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "nav-press")
    Box(
        Modifier
            .size(48.dp)
            .onGloballyPositioned { coords ->
                // Centre in the bar's coordinates (the row is inset by its 12dp padding).
                val b = coords.boundsInParent()
                onCenter(padPx + (b.left + b.right) / 2f)
            }
            .clip(WntShapes.pill)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Tab) {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onSelect(tab)
            }
            .semantics {
                this.selected = selected
                contentDescription = tab.label
            },
        contentAlignment = Alignment.Center,
    ) {
        val pop = 0.78f + 0.22f * progress
        Icon(
            painterResource(tab.icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp).graphicsLayer {
                alpha = 1f - progress
                scaleX = press
                scaleY = press
            },
        )
        Icon(
            painterResource(tab.iconSelected),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp).graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                scaleX = pop * press
                scaleY = pop * press
            },
        )
    }
}

/** The raised centre action: opens the recorder. The sparkle turns a quarter on press. */
@Composable
private fun CaptureButton(onClick: () -> Unit, enabled: Boolean) {
    val c = Wnt.colors
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.45f, stiffness = 520f), label = "cap-scale")
    val turn by animateFloatAsState(if (pressed) 45f else 0f, spring(dampingRatio = 0.55f, stiffness = 300f), label = "cap-turn")
    val bg = if (c.isDark) WntBrand.green else WntBrand.deep
    val fg = if (c.isDark) WntBrand.ink else Color.White
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(width = 72.dp, height = 52.dp)
            .shadow(6.dp, WntShapes.pill, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(WntShapes.pill)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .semantics { contentDescription = "Record or add something" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_spark),
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn },
        )
    }
}
