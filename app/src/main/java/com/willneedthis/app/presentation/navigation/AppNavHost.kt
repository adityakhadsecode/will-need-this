package com.willneedthis.app.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.willneedthis.app.presentation.collection.CollectionScreen
import com.willneedthis.app.presentation.components.WntDivider
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.detail.ItemDetailScreen
import com.willneedthis.app.presentation.folders.FoldersScreen
import com.willneedthis.app.presentation.settings.SettingsScreen
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.vault.VaultScreen
import kotlinx.serialization.Serializable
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
    VAULT(VaultRoute, VaultRoute::class, "Vault", R.drawable.ic_vault, R.drawable.ic_vault_filled),
    ASK(AskRoute, AskRoute::class, "Ask AI", R.drawable.ic_ask, R.drawable.ic_ask_filled),
    FOLDERS(FoldersRoute, FoldersRoute::class, "Folders", R.drawable.ic_folder, R.drawable.ic_folder_filled),
    SETTINGS(SettingsRoute, SettingsRoute::class, "Settings", R.drawable.ic_settings, R.drawable.ic_settings_filled),
}

private fun NavDestination?.tab(): Tab? = Tab.entries.firstOrNull { tab -> this?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true }

@Composable
fun AppRoot(openItemId: String?, onItemOpened: () -> Unit, openSettings: Boolean = false, onSettingsOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val currentTab = entry?.destination.tab()
    val c = Wnt.colors
    val density = LocalDensity.current
    // The tab bar already covers this much of the keyboard, so screens' imePadding() only adds the rest.
    var barHeight by remember { mutableStateOf(0.dp) }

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

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Box(Modifier.weight(1f)) {
            NavHost(
                navController = nav,
                startDestination = VaultRoute,
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(PaddingValues(bottom = if (currentTab != null) barHeight else 0.dp)),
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
            // Lists scroll under the transparent status bar; this keeps the clock and icons legible.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(c.bg.copy(alpha = 0.94f)),
            )
        }
        if (currentTab != null) {
            BottomBar(
                current = currentTab,
                modifier = Modifier.onSizeChanged { size -> barHeight = with(density) { size.height.toDp() } },
                onSelect = { tab ->
                    if (tab == currentTab) {
                        // Re-tapping the active tab pops back to its root.
                        nav.popBackStack(tab.route, inclusive = false)
                    } else {
                        nav.selectTab(tab)
                    }
                },
            )
        }
    }
}

private fun NavHostController.selectTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

// Tabs are peers: they cross-fade quickly and never slide. Detail screens push from the side.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.tab() != null && targetState.destination.tab() != null

private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(): EnterTransition =
    if (isTabSwitch()) fadeIn(tween(140)) else slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(220))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(): ExitTransition =
    if (isTabSwitch()) fadeOut(tween(100)) else slideOutHorizontally(tween(280)) { -it / 10 } + fadeOut(tween(200))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(): EnterTransition =
    if (isTabSwitch()) fadeIn(tween(140)) else slideInHorizontally(tween(260)) { -it / 10 } + fadeIn(tween(200))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(): ExitTransition =
    if (isTabSwitch()) fadeOut(tween(100)) else slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(180))

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Column(modifier.fillMaxWidth().background(c.tabBg)) {
        WntDivider()
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressable(pressedScale = 0.94f, role = Role.Tab, onClick = { onSelect(tab) })
                        .semantics { this.selected = selected }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(if (selected) tab.iconSelected else tab.icon),
                            contentDescription = null,
                            tint = if (selected) c.accent else c.text3,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        tab.label,
                        style = if (selected) WntType.tab.copy(fontWeight = FontWeight.SemiBold) else WntType.tab,
                        color = if (selected) c.accent else c.text3,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
