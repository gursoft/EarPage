package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.Screen
import com.gursoft.earpage.data.SentenceSplitter
import com.gursoft.earpage.platform.OutlineEntry
import com.gursoft.earpage.platform.shareFile
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.CoverStyles
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.ActionTile
import com.gursoft.earpage.ui.components.BigButton
import com.gursoft.earpage.ui.components.BookCover
import com.gursoft.earpage.ui.components.ConfirmDialog
import com.gursoft.earpage.ui.components.RoundIcon
import com.gursoft.earpage.ui.components.TextInputDialog
import com.gursoft.earpage.ui.components.formatDuration
import com.gursoft.earpage.ui.components.formatSize

@Composable
fun DetailScreen(bookId: String) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val book = data.books.firstOrNull { it.id == bookId } ?: run {
        LaunchedEffect(Unit) { state.back() }
        return
    }
    val job = state.imports.firstOrNull { it.bookId == bookId }
    var outline by remember { mutableStateOf<List<OutlineEntry>>(emptyList()) }
    var listenMillis by remember { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }

    LaunchedEffect(bookId) {
        state.doc(book)?.let { outline = it.outline() }
    }
    LaunchedEffect(bookId, book.indexed, data.settings.speechRate) {
        if (book.indexed) {
            val texts = state.textIndex.allCached(bookId)
            listenMillis = texts.values.sumOf { SentenceSplitter.estimateMillis(it, data.settings.speechRate) }
        }
    }

    val bookmarks = data.bookmarks.count { it.bookId == bookId }
    val notes = data.notes.count { it.bookId == bookId }

    Column(Modifier.fillMaxSize().background(C.paper).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(268.dp).background(Brush.verticalGradient(listOf(Color(0xFF6A2AB4), Color(0xFF2A1458))))) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
                RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, S.back, { state.back() }, tint = Color(0xFFF7F1FF), background = Color(0x24FFFDF8))
                Spacer(Modifier.weight(1f))
                RoundIcon(Icons.Rounded.Share, S.share, { shareFile(book.path, book.title) }, tint = Color(0xFFF7F1FF), background = Color(0x24FFFDF8))
                Spacer(Modifier.width(8.dp))
                Box {
                    RoundIcon(Icons.Rounded.MoreHoriz, S.more, { menu = true }, tint = Color(0xFFF7F1FF), background = Color(0x24FFFDF8))
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(S.rename) }, onClick = { menu = false; rename = true })
                        DropdownMenuItem(text = { Text(if (book.finished) S.markUnread else S.markFinished) },
                            onClick = { menu = false; state.repo.markFinished(book.id, !book.finished) })
                        DropdownMenuItem(text = { Text(S.startOver) }, onClick = { menu = false; state.repo.setPosition(book.id, 0); state.repo.markFinished(book.id, false) })
                    }
                }
            }
            BookCover(
                book,
                Modifier.align(Alignment.BottomCenter).offset(y = 96.dp).width(150.dp)
                    .shadow(20.dp, RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)),
                titleSize = 18,
            )
        }

        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 110.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, style = Type.title.copy(fontSize = 26.sp, lineHeight = 31.sp), color = C.ink, textAlign = TextAlign.Center)
                Text(listOf(book.author, "PDF", formatSize(book.sizeBytes)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = Type.small.copy(fontSize = 14.sp), color = C.muted, textAlign = TextAlign.Center)
            }

            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface).border(1.dp, C.line, RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
                Stat("${book.pageCount}", S.statPages, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(40.dp).background(C.line))
                Stat(listenMillis?.let { formatDuration(it) } ?: "—", S.statListenTime, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(40.dp).background(C.line))
                Stat(if (book.finished) S.statFinished else percent(book.progress, S.code), S.statCompleted, Modifier.weight(1f))
            }

            if (job != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(job.status, style = Type.small, color = C.muted)
                    LinearProgressIndicator(progress = { job.progress }, Modifier.fillMaxWidth(), color = C.read, trackColor = C.chip)
                }
            } else if (book.indexed && !book.hasText) {
                Text(S.noTextWarning,
                    style = Type.small, color = C.danger)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(if (book.isStarted) S.continueBtn else S.startBtn, { state.openReader(book) },
                    Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.MenuBook)
                BigButton(S.listenBtn, { state.listen(book) }, Modifier.weight(1f), color = C.listen, icon = Icons.Rounded.Headphones)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionTile(Icons.Rounded.Share, S.share, { shareFile(book.path, book.title) }, Modifier.weight(1f))
                ActionTile(Icons.Rounded.Bookmark, if (bookmarks > 0) S.bookmarksN(bookmarks) else S.bookmarks, { state.navigate(Screen.Toc(book.id, 1)) }, Modifier.weight(1f))
                ActionTile(Icons.Rounded.Edit, if (notes > 0) S.notesN(notes) else S.notes, { state.navigate(Screen.Toc(book.id, 2)) }, Modifier.weight(1f))
                ActionTile(Icons.Rounded.DeleteOutline, S.remove, { confirmRemove = true }, Modifier.weight(1f), danger = true)
            }

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(S.chapters, style = Type.bodyStrong.copy(fontSize = 16.sp), color = C.ink, modifier = Modifier.weight(1f))
                    Text(S.all, style = Type.bodyStrong.copy(fontSize = 14.sp), color = C.read,
                        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                            .clickable { state.navigate(Screen.Toc(book.id, 0)) }.padding(horizontal = 6.dp, vertical = 12.dp))
                }
                val top = outline.filter { it.level == 0 }.ifEmpty { outline }
                val ci = top.indexOfLast { it.page <= book.currentPage }.coerceAtLeast(0)
                val currentTop = top.getOrNull(ci)
                val from = maxOf(0, ci - 1)
                val preview = if (top.isEmpty()) emptyList() else top.subList(from, minOf(top.size, from + 4))
                if (preview.isEmpty()) {
                    Text(S.noOutline,
                        style = Type.small, color = C.muted, modifier = Modifier.padding(vertical = 8.dp))
                }
                preview.forEach { e ->
                    val now = e == currentTop
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { state.openReader(book, e.page) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("${e.page + 1}", style = Type.small, color = if (now) C.read else C.muted,
                            fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.width(36.dp))
                        Text(e.title, style = if (now) Type.bodyStrong else Type.body, color = C.ink,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            when {
                                now -> S.now
                                e.page < book.currentPage -> S.readDone
                                else -> ""
                            },
                            style = Type.small, color = if (now) C.read else C.muted,
                            fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }

    if (confirmRemove) ConfirmDialog(S.removeBookTitle, S.removeBookText(book.title), S.remove,
        onConfirm = { state.removeBook(book) }, onDismiss = { confirmRemove = false })
    if (rename) TextInputDialog(S.bookTitle, initial = book.title, onConfirm = { t ->
        state.repo.updateBook(book.id) { it.copy(title = t.trim()) }
    }, onDismiss = { rename = false })
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Type.bodyStrong.copy(fontSize = 17.sp), color = C.ink, maxLines = 1)
        Text(label, style = Type.caption, color = C.muted)
    }
}

/** Yüzde: Türkçede %15, İngilizcede 15% */
internal fun percent(p: Float, code: String): String {
    val v = (p * 100).toInt()
    return if (code == "tr") "%$v" else "$v%"
}
