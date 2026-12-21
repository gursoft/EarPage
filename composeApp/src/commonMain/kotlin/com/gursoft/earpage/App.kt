package com.gursoft.earpage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.gursoft.earpage.platform.setLightSystemBars
import com.gursoft.earpage.platform.systemLanguage
import com.gursoft.earpage.data.ThemeMode
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.i18n.LocalStrings
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.i18n.Strings
import com.gursoft.earpage.i18n.stringsFor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.EarPageTheme
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.screens.DetailScreen
import com.gursoft.earpage.ui.screens.ImportScreen
import com.gursoft.earpage.ui.screens.LibraryScreen
import com.gursoft.earpage.ui.screens.OnboardingScreen
import com.gursoft.earpage.ui.screens.PlayerScreen
import com.gursoft.earpage.ui.screens.ReaderScreen
import com.gursoft.earpage.ui.screens.SearchScreen
import com.gursoft.earpage.ui.screens.SettingsScreen
import com.gursoft.earpage.ui.screens.TocScreen

private data class Tab(val screen: Screen, val label: (Strings) -> String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Screen.Library, { it.tabLibrary }, Icons.AutoMirrored.Rounded.MenuBook),
    Tab(Screen.Player, { it.tabListen }, Icons.Rounded.Headphones),
    Tab(Screen.Search, { it.tabSearch }, Icons.Rounded.Search),
    Tab(Screen.Settings, { it.tabSettings }, Icons.Rounded.Settings),
)

@Composable
fun App() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val settings = data.settings
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        state.messages.collect { snackbar.showSnackbar(it) }
    }

    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val strings = remember(settings.language) { stringsFor(settings.language, systemLanguage()) }
    SideEffect { I18n.current = strings }

    CompositionLocalProvider(LocalStrings provides strings) {
    EarPageTheme(dark = dark) {
        val screen = state.current
        val darkScreen = screen is Screen.Player || (screen is Screen.Reader &&
            (settings.readerTheme == com.gursoft.earpage.data.ReaderTheme.Dark || settings.readerTheme == com.gursoft.earpage.data.ReaderTheme.Gray))
        LaunchedEffect(darkScreen, dark) { setLightSystemBars(!darkScreen && !dark) }

        val showTabs = screen in listOf(Screen.Library, Screen.Search, Screen.Settings) ||
            (screen == Screen.Player && state.stack.size == 1)

        Box(Modifier.fillMaxSize().background(C.paper)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "screen",
                    ) { s ->
                        when (s) {
                            Screen.Onboarding -> OnboardingScreen()
                            Screen.Library -> LibraryScreen()
                            is Screen.Detail -> DetailScreen(s.bookId)
                            is Screen.Reader -> ReaderScreen(s.bookId)
                            Screen.Player -> PlayerScreen()
                            is Screen.Toc -> TocScreen(s.bookId, s.tab)
                            Screen.Search -> SearchScreen()
                            Screen.Import -> ImportScreen()
                            Screen.Settings -> SettingsScreen()
                            Screen.Voices -> com.gursoft.earpage.ui.screens.VoicesScreen()
                        }
                    }
                }
                if (showTabs) BottomTabs(screen) { state.switchTab(it) }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (showTabs) 96.dp else 24.dp))
        }
    }
    }
}

@Composable
private fun BottomTabs(current: Screen, onSelect: (Screen) -> Unit) {
    Box(Modifier.fillMaxWidth().background(C.surface).navigationBarsPadding()) {
    NavigationBar(containerColor = C.surface, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.height(68.dp)) {
        tabs.forEach { tab ->
            val selected = current == tab.screen
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(tab.screen) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label(S), style = Type.caption) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = C.read, selectedTextColor = C.read,
                    unselectedIconColor = C.muted, unselectedTextColor = C.muted,
                    indicatorColor = C.readSoft,
                ),
            )
        }
    }
}
}
