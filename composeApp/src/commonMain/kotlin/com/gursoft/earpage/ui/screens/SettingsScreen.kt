package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.data.ReaderTheme
import com.gursoft.earpage.data.TextIndex
import com.gursoft.earpage.data.ThemeMode
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.platform.PlatformFiles
import com.gursoft.earpage.platform.VoiceInfo
import com.gursoft.earpage.player.SLEEP_END_OF_PAGE
import com.gursoft.earpage.resources.Res
import com.gursoft.earpage.resources.logo
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.AppSwitch
import com.gursoft.earpage.ui.components.ChoiceDialog
import com.gursoft.earpage.ui.components.ConfirmDialog
import com.gursoft.earpage.ui.components.ScreenTitle
import com.gursoft.earpage.ui.components.SectionLabel
import com.gursoft.earpage.ui.components.SettingsGroup
import com.gursoft.earpage.ui.components.SettingsRow
import com.gursoft.earpage.ui.components.TextInputDialog
import com.gursoft.earpage.ui.components.formatDuration
import com.gursoft.earpage.ui.components.formatRate
import com.gursoft.earpage.ui.components.formatSize
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

private enum class Dialog { None, TranslateFrom, TranslateTo, Name, Language, Mode, Voice, Speed, Sleep, Theme, TextSize, ClearCache, ClearAll }

@Composable
fun SettingsScreen() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val player by state.player.state.collectAsState()
    val s = data.settings
    val t = S
    var dialog by remember { mutableStateOf(Dialog.None) }
    var voices by remember { mutableStateOf<List<VoiceInfo>>(emptyList()) }
    val uri = LocalUriHandler.current

    // Dil değişince ses adları da o dilde gelsin
    val installedVoices by com.gursoft.earpage.voice.VoiceManager.installed.collectAsState()
    LaunchedEffect(t.code, installedVoices) { voices = state.player.voices() }

    val booksBytes = data.books.sumOf { it.sizeBytes }
    val textBytes = remember(data.books.size, dialog) { data.books.sumOf { PlatformFiles.size(TextIndex.fileFor(it.id)) } }
    val week = state.repo.weekMillis()
    val name = s.userName.ifBlank { t.reader0 }
    val initials = s.userName.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

    val languageLabel = when (s.language) { "tr" -> "Türkçe"; "en" -> "English"; else -> t.langSystem }
    val modeLabel = when (s.themeMode) { ThemeMode.System -> t.modeSystem; ThemeMode.Light -> t.modeDay; ThemeMode.Dark -> t.modeNight }
    val themeNames = mapOf(ReaderTheme.Light to t.themeLight, ReaderTheme.Sepia to t.themeSepia, ReaderTheme.Gray to t.themeGray, ReaderTheme.Dark to t.themeDark)

    Column(
        Modifier.fillMaxSize().background(C.paper).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle(t.settings)

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.surface)
                .border(1.dp, C.line, RoundedCornerShape(18.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(C.read), contentAlignment = Alignment.Center) {
                Text(initials, style = Type.bodyStrong.copy(fontSize = 18.sp), color = C.onAccent)
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = Type.bodyStrong.copy(fontSize = 16.sp), color = C.ink)
                Text(if (week > 0) t.weekStat(formatDuration(week)) else t.weekNone, style = Type.small, color = C.muted)
            }
            OutlinedButton(onClick = { dialog = Dialog.Name }, shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = C.ink)) { Text(t.edit) }
        }

        SectionLabel(t.sectionAppearance)
        SettingsGroup {
            SettingsRow(t.language, languageLabel, divider = false, onClick = { dialog = Dialog.Language })
            SettingsRow(t.dayNight, modeLabel, onClick = { dialog = Dialog.Mode })
        }

        SectionLabel(t.sectionAudio)
        SettingsGroup {
            SettingsRow(t.defaultVoiceSetting, voices.firstOrNull { it.id == s.voiceId }?.name?.substringBefore(" (") ?: t.defaultVoice,
                divider = false, onClick = { dialog = Dialog.Voice })
            SettingsRow(t.voiceLibrary, t.installedCount(installedVoices.size), sub = t.voiceLibrarySub,
                onClick = { state.navigate(com.gursoft.earpage.Screen.Voices) })
            SettingsRow(t.readingSpeed, formatRate(s.speechRate), onClick = { dialog = Dialog.Speed })
            SettingsRow(t.sleepTimer, when {
                player.sleepMinutes == SLEEP_END_OF_PAGE -> t.endOfPage
                player.sleepMinutes > 0 -> t.minutesLong(player.sleepMinutes)
                else -> t.off
            }, onClick = { dialog = Dialog.Sleep })
            fun setHeaders(on: Boolean) { state.repo.updateSettings { it.copy(readHeaders = on) }; state.player.onReadingAreaChanged() }
            SettingsRow(t.readHeaders, sub = t.readHeadersSub, onClick = { setHeaders(!s.readHeaders) }) {
                AppSwitch(s.readHeaders) { on -> setHeaders(on) }
            }
            SettingsRow(t.focusArea, sub = t.focusAreaWhere)
        }

        SectionLabel(t.sectionTranslate)
        SettingsGroup {
            val tl = com.gursoft.earpage.translate.TranslationLanguages
            val trUi = t.code == "tr"
            fun setTr(f: (com.gursoft.earpage.data.Settings) -> com.gursoft.earpage.data.Settings) {
                state.repo.updateSettings(f); state.player.onTranslationSettingsChanged()
            }
            SettingsRow(t.translateReadAloud, sub = t.translateReadAloudSub, divider = false, onClick = {
                setTr { it.copy(translateEnabled = !it.translateEnabled) }
            }) { AppSwitch(s.translateEnabled) { on -> setTr { it.copy(translateEnabled = on) } } }
            if (s.translateEnabled) {
                SettingsRow(t.sourceLanguage, if (s.translateFrom == "auto") t.autoDetect else tl.name(s.translateFrom, trUi),
                    onClick = { dialog = Dialog.TranslateFrom })
                SettingsRow(t.targetLanguage, if (s.translateTo.isEmpty()) t.appLanguageOption(tl.name(t.code, trUi)) else tl.name(s.translateTo, trUi),
                    onClick = { dialog = Dialog.TranslateTo })
                Text(t.translateNote, style = Type.caption, color = C.muted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }

        SectionLabel(t.sectionReading)
        SettingsGroup {
            SettingsRow(t.readerTheme, themeNames[s.readerTheme], divider = false, onClick = { dialog = Dialog.Theme })
            SettingsRow(t.textSizeInTextView, t.textSizeNames[s.textSizeStep.coerceIn(0, 6)], onClick = { dialog = Dialog.TextSize })
            SettingsRow(t.keepScreenOn, sub = t.keepScreenOnSub, onClick = {
                state.repo.updateSettings { it.copy(keepScreenOn = !it.keepScreenOn) }
            }) { AppSwitch(s.keepScreenOn) { on -> state.repo.updateSettings { it.copy(keepScreenOn = on) } } }
        }

        SectionLabel(t.sectionStorage)
        SettingsGroup {
            SettingsRow(t.ocrScanned, sub = t.ocrScannedSub, divider = false, onClick = {
                state.repo.updateSettings { it.copy(ocrOnImport = !it.ocrOnImport) }
            }) { AppSwitch(s.ocrOnImport) { on -> state.repo.updateSettings { it.copy(ocrOnImport = on) } } }
            SettingsRow(t.booksLabel, t.booksSize(data.books.size, formatSize(booksBytes)))
            SettingsRow(t.textCache, formatSize(textBytes), sub = t.textCacheSub, onClick = { dialog = Dialog.ClearCache })
            SettingsRow(t.deleteAll, danger = true, onClick = { dialog = Dialog.ClearAll })
        }

        SectionLabel(t.sectionAbout)
        SettingsGroup {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(painterResource(Res.drawable.logo), contentDescription = null, modifier = Modifier.size(56.dp))
                Column {
                    Text("EarPage", style = Type.bookTitle, color = C.ink)
                    Text("${t.version} 1.0.0 · Gursoft", style = Type.small, color = C.muted)
                }
            }
            SettingsRow("Gursoft", "gursoft.com", onClick = { runCatching { uri.openUri("https://www.gursoft.com") } })
            SettingsRow(t.contact, "info@gursoft.com", onClick = { runCatching { uri.openUri("mailto:info@gursoft.com") } })
        }
        Box(Modifier.padding(bottom = 12.dp))
    }

    val close = { dialog = Dialog.None }
    when (dialog) {
        Dialog.None -> {}
        Dialog.TranslateFrom -> {
            val tl = com.gursoft.earpage.translate.TranslationLanguages
            val trUi = t.code == "tr"
            ChoiceDialog(t.sourceLanguage,
                listOf("auto" to t.autoDetect) + tl.all.map { it.code to (if (trUi) it.tr else it.en) }.sortedBy { it.second },
                s.translateFrom, onSelect = { v ->
                    state.repo.updateSettings { it.copy(translateFrom = v) }; state.player.onTranslationSettingsChanged(); close()
                }, onDismiss = close)
        }
        Dialog.TranslateTo -> {
            val tl = com.gursoft.earpage.translate.TranslationLanguages
            val trUi = t.code == "tr"
            ChoiceDialog(t.targetLanguage,
                listOf("" to t.appLanguageOption(tl.name(t.code, trUi))) + tl.all.map { it.code to (if (trUi) it.tr else it.en) }.sortedBy { it.second },
                s.translateTo, onSelect = { v ->
                    state.repo.updateSettings { it.copy(translateTo = v) }; state.player.onTranslationSettingsChanged(); close()
                }, onDismiss = close)
        }
        Dialog.Name -> TextInputDialog(t.yourName, initial = s.userName, placeholder = t.namePlaceholder,
            onConfirm = { n -> state.repo.updateSettings { it.copy(userName = n.trim()) } }, onDismiss = close)
        Dialog.Language -> ChoiceDialog(t.language,
            listOf("system" to t.langSystem, "tr" to "Türkçe", "en" to "English"),
            s.language, onSelect = { l -> state.repo.updateSettings { it.copy(language = l) } }, onDismiss = close)
        Dialog.Mode -> ChoiceDialog(t.dayNight,
            listOf(ThemeMode.System to t.modeSystem, ThemeMode.Light to t.modeDay, ThemeMode.Dark to t.modeNight),
            s.themeMode, onSelect = { m -> state.repo.updateSettings { it.copy(themeMode = m) } }, onDismiss = close)
        Dialog.Voice -> ChoiceDialog(t.defaultVoiceSetting,
            listOf<Pair<String?, String>>(null to t.defaultVoice) + voices.map { it.id to it.name },
            s.voiceId, onSelect = { state.player.setVoice(it) }, onDismiss = close)
        Dialog.Speed -> ChoiceDialog(t.readingSpeed, SpeedOptions.map { it to formatRate(it) }, s.speechRate,
            onSelect = { state.player.setRate(it) }, onDismiss = close)
        Dialog.Sleep -> ChoiceDialog(t.sleepTimer,
            listOf(0 to t.off, 15 to t.minutesLong(15), 30 to t.minutesLong(30), 45 to t.minutesLong(45), 60 to t.oneHour, SLEEP_END_OF_PAGE to t.endOfPage),
            player.sleepMinutes, onSelect = { state.player.setSleep(it) }, onDismiss = close)
        Dialog.Theme -> ChoiceDialog(t.readerTheme, themeNames.toList(),
            s.readerTheme, onSelect = { th -> state.repo.updateSettings { it.copy(readerTheme = th) } }, onDismiss = close)
        Dialog.TextSize -> ChoiceDialog(t.textSize, (0..6).map { it to t.textSizeNames[it] },
            s.textSizeStep, onSelect = { v -> state.repo.updateSettings { it.copy(textSizeStep = v) } }, onDismiss = close)
        Dialog.ClearCache -> ConfirmDialog(t.clearCacheTitle, t.clearCacheText, t.clear,
            onConfirm = {
                state.scope.launch {
                    data.books.forEach { b -> state.textIndex.forget(b.id); state.repo.updateBook(b.id) { it.copy(indexed = false) } }
                    state.toast(I18n.current.cacheCleared)
                }
            }, onDismiss = close)
        Dialog.ClearAll -> ConfirmDialog(t.deleteAll, t.deleteAllText, t.deleteAllConfirm,
            onConfirm = { state.clearAllData() }, onDismiss = close)
    }
}
