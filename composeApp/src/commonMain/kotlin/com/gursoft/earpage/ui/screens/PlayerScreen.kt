package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.Screen
import com.gursoft.earpage.platform.VoiceInfo
import com.gursoft.earpage.platform.nowMillis
import com.gursoft.earpage.player.SLEEP_END_OF_PAGE
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.PlayerColors
import com.gursoft.earpage.ui.Serif
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.BookCover
import com.gursoft.earpage.ui.components.ChoiceDialog
import com.gursoft.earpage.ui.components.formatClock
import com.gursoft.earpage.ui.components.formatRate
import kotlinx.coroutines.delay

val SpeedOptions = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@Composable
fun PlayerScreen() {
    val state = AppGraph.state
    val player by state.player.state.collectAsState()
    val data by state.repo.data.collectAsState()
    val book = player.bookId?.let { id -> data.books.firstOrNull { it.id == id } }

    if (book == null) {
        PickBookToListen()
        return
    }

    var speedDialog by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    var voiceDialog by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf<List<VoiceInfo>>(emptyList()) }
    var now by remember { mutableLongStateOf(nowMillis()) }
    val list = rememberLazyListState()
    val bookmarked = data.bookmarks.any { it.bookId == book.id && it.page == player.page }

    val installedVoices by com.gursoft.earpage.voice.VoiceManager.installed.collectAsState()
    LaunchedEffect(installedVoices) { voices = state.player.voices() }
    LaunchedEffect(player.sleepEndsAt) { while (player.sleepEndsAt > 0) { now = nowMillis(); delay(1000) } }
    LaunchedEffect(player.sentenceIndex, player.page) {
        if (player.sentences.isNotEmpty()) list.animateScrollToItem(maxOf(0, player.sentenceIndex - 1 + (if (player.translationInfo != null) 1 else 0)))
    }
    LaunchedEffect(player.message) {
        player.message?.let { state.toast(it); state.player.clearMessage() }
    }

    Column(
        Modifier.fillMaxSize().background(PlayerColors.bg).statusBarsPadding()
            .then(if (state.stack.size > 1) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PIcon(Icons.Rounded.KeyboardArrowDown, S.minimize) { state.back() }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(S.nowReadingAloud, style = Type.overline.copy(fontSize = 11.sp), color = PlayerColors.muted)
                Text(book.title, style = Type.bodyStrong.copy(fontSize = 14.sp), color = PlayerColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PIcon(Icons.AutoMirrored.Rounded.List, S.chapters) { state.navigate(Screen.Toc(book.id, 0)) }
        }

        // Okunan cümle listesi
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp)).background(PlayerColors.card)) {
            when {
                player.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = PlayerColors.accentBright)
                player.sentences.isEmpty() -> Text(player.message ?: S.noTextOnPage, style = Type.body,
                    color = PlayerColors.muted, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                else -> LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    player.translationInfo?.let { info ->
                        item {
                            Text(info, style = Type.overline.copy(fontSize = 11.sp), color = PlayerColors.accentBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    items(player.sentences.size) { i ->
                        val current = i == player.sentenceIndex
                        Column {
                        Text(
                            player.sentences[i],
                            fontFamily = Serif, fontSize = 19.sp, lineHeight = 27.sp,
                            color = when {
                                current -> Color(0xFFFFFFFF)
                                i < player.sentenceIndex -> PlayerColors.faint
                                else -> PlayerColors.muted
                            },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (current) PlayerColors.highlight else Color.Transparent)
                                .clickable { state.player.seekSentence(i) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        player.translations[i]?.let { tr ->
                            Text(tr, fontFamily = Serif, fontSize = 17.sp, lineHeight = 24.sp,
                                color = if (current) PlayerColors.accentBright else PlayerColors.muted,
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp))
                        }
                        }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(S.pageOf(player.page + 1, player.pageCount), style = Type.title, color = PlayerColors.text)
                Text(book.author.ifBlank { book.title }, style = Type.small.copy(fontSize = 14.sp), color = PlayerColors.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, PlayerColors.line, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { state.openReader(book, player.page) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, null, Modifier.size(16.dp), tint = PlayerColors.text)
                Text(S.backToText, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = PlayerColors.text)
            }
        }

        // İlerleme (sayfa içi, cümle bazında)
        Column {
            val maxIndex = (player.sentences.size - 1).coerceAtLeast(1)
            var drag by remember { mutableStateOf<Float?>(null) }
            Slider(
                value = drag ?: player.sentenceIndex.toFloat().coerceIn(0f, maxIndex.toFloat()),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { state.player.seekSentence(it.toInt()) }; drag = null },
                valueRange = 0f..maxIndex.toFloat(),
                enabled = player.sentences.size > 1,
                colors = SliderDefaults.colors(thumbColor = PlayerColors.accentBright, activeTrackColor = PlayerColors.accentBright,
                    inactiveTrackColor = PlayerColors.line, disabledInactiveTrackColor = PlayerColors.line),
            )
            Row {
                Text(formatClock(player.elapsedMillis()), style = Type.caption, color = PlayerColors.muted)
                Spacer(Modifier.weight(1f))
                Text("−" + formatClock(player.remainingMillis()), style = Type.caption, color = PlayerColors.muted)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PIcon(Icons.Rounded.SkipPrevious, S.prevPage) { state.player.goToPage(player.page - 1) }
            SkipButton("15", S.back15, mirror = false) { state.player.skipBy(-15) }
            Box(
                Modifier.size(80.dp).clip(CircleShape).background(PlayerColors.accent).clickable(role = Role.Button) { state.player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    player.loading -> CircularProgressIndicator(Modifier.size(30.dp), color = PlayerColors.onAccent, strokeWidth = 3.dp)
                    player.playing -> Icon(Icons.Rounded.Pause, S.pause, Modifier.size(36.dp), tint = PlayerColors.onAccent)
                    else -> Icon(Icons.Rounded.PlayArrow, S.play, Modifier.size(40.dp), tint = PlayerColors.onAccent)
                }
            }
            SkipButton("30", S.forward30, mirror = true) { state.player.skipBy(30) }
            PIcon(Icons.Rounded.SkipNext, S.nextPage) { state.player.goToPage(player.page + 1) }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(null, formatRate(player.rate), S.speed, Modifier.weight(1f)) { speedDialog = true }
            Tile(Icons.Rounded.Bedtime, null,
                when {
                    player.sleepMinutes == SLEEP_END_OF_PAGE -> S.endOfPage
                    player.sleepEndsAt > 0 -> formatClock((player.sleepEndsAt - now).coerceAtLeast(0))
                    else -> S.sleep
                }, Modifier.weight(1f), active = player.sleepMinutes != 0) { sleepDialog = true }
            Tile(Icons.Rounded.RecordVoiceOver, null,
                voices.firstOrNull { it.id == player.voiceId }?.name?.substringBefore(" ·") ?: S.voice, Modifier.weight(1f)) { voiceDialog = true }
            Tile(if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null,
                if (bookmarked) S.bookmarked else S.bookmark, Modifier.weight(1f), active = bookmarked) {
                state.repo.toggleBookmark(book.id, player.page, player.currentSentence.orEmpty())
            }
        }
    }

    if (speedDialog) ChoiceDialog(S.readingSpeed, SpeedOptions.map { it to formatRate(it) }, player.rate,
        onSelect = { state.player.setRate(it) }, onDismiss = { speedDialog = false })
    if (sleepDialog) ChoiceDialog(S.sleepTimer,
        listOf(0 to S.off, 15 to S.minutesLong(15), 30 to S.minutesLong(30), 45 to S.minutesLong(45), 60 to S.oneHour, SLEEP_END_OF_PAGE to S.atEndOfThisPage),
        player.sleepMinutes, onSelect = { state.player.setSleep(it) }, onDismiss = { sleepDialog = false })
    if (voiceDialog) ChoiceDialog(S.voice,
        listOf<Pair<String?, String>>(null to S.defaultVoice) + voices.map { it.id to it.name },
        player.voiceId, onSelect = { state.player.setVoice(it) }, onDismiss = { voiceDialog = false })
}

@Composable
private fun PIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) { Icon(icon, label, tint = PlayerColors.text, modifier = Modifier.size(28.dp)) }
}

@Composable
private fun SkipButton(text: String, label: String, mirror: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Replay, label, tint = PlayerColors.text,
                modifier = Modifier.size(36.dp).then(if (mirror) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier))
            Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PlayerColors.text, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun Tile(icon: ImageVector?, big: String?, label: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier.height(64.dp).clip(RoundedCornerShape(16.dp))
            .background(if (active) PlayerColors.highlight else PlayerColors.card)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = PlayerColors.text)
        if (big != null) Text(big, style = Type.bodyStrong.copy(fontSize = 16.sp), color = PlayerColors.text)
        Text(label, style = Type.caption.copy(fontSize = 11.sp), color = PlayerColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Oynatıcıda kitap yokken: dinlemek için kitap seç. */
@Composable
private fun PickBookToListen() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val books = data.books.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
    Column(Modifier.fillMaxSize().background(C.paper).statusBarsPadding()) {
        Text(S.tabListen, style = Type.display, color = C.ink, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp))
        if (books.isEmpty()) {
            com.gursoft.earpage.ui.components.EmptyState(Icons.Rounded.Headphones, S.nothingToListenTitle, S.nothingToListenText)
            return@Column
        }
        Text(S.pickBookToListen, style = Type.body, color = C.muted, modifier = Modifier.padding(horizontal = 20.dp))
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(books, key = { it.id }) { b ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface)
                        .border(1.dp, C.line, RoundedCornerShape(16.dp))
                        .clickable { state.player.open(b, b.currentPage, b.currentSentence, autoplay = true) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BookCover(b, Modifier.width(48.dp), titleSize = 8)
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = Type.bodyStrong, color = C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(S.pageOf(b.currentPage + 1, b.pageCount), style = Type.small, color = C.muted)
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).background(C.listen), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, S.listen, tint = C.onAccent)
                    }
                }
            }
        }
    }
}
