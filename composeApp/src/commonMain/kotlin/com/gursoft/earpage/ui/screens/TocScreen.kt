package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.platform.OutlineEntry
import com.gursoft.earpage.platform.nowMillis
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Serif
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.EmptyState
import com.gursoft.earpage.ui.components.RoundIcon
import com.gursoft.earpage.ui.components.Segmented
import com.gursoft.earpage.ui.components.TextInputDialog
import com.gursoft.earpage.ui.components.formatDate

@Composable
fun TocScreen(bookId: String, initialTab: Int) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val book = data.books.firstOrNull { it.id == bookId } ?: run {
        LaunchedEffect(Unit) { state.back() }
        return
    }
    var tab by remember { mutableIntStateOf(initialTab) }
    var outline by remember { mutableStateOf<List<OutlineEntry>?>(null) }
    var addNote by remember { mutableStateOf(false) }

    LaunchedEffect(bookId) { outline = state.doc(book)?.outline().orEmpty() }

    Box(Modifier.fillMaxSize().background(C.paper)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                RoundIcon(Icons.Rounded.Close, S.close, { state.back() }, Modifier.padding(end = 4.dp))
                Text(book.title, style = Type.title, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Segmented(listOf(0 to S.contents, 1 to S.bookmarks, 2 to S.notes), tab, { tab = it },
                Modifier.fillMaxWidth().padding(vertical = 12.dp))
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> OutlineList(book, outline)
                    1 -> BookmarkList(book)
                    else -> NoteList(book)
                }
            }
        }
        if (tab == 2) {
            ExtendedFloatingActionButton(
                onClick = { addNote = true }, containerColor = C.read, contentColor = C.onAccent,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
                icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(S.addNote) },
            )
        }
    }
    if (addNote) TextInputDialog(S.noteFor(book.currentPage + 1), placeholder = S.notePlaceholder, singleLine = false,
        onConfirm = { state.repo.addNote(book.id, book.currentPage, it) }, onDismiss = { addNote = false })
}

@Composable
private fun OutlineList(book: Book, outline: List<OutlineEntry>?) {
    val state = AppGraph.state
    when {
        outline == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.read) }
        outline.isEmpty() -> {
            // İçindekiler yoksa sayfa ızgarası (10'ar sayfa)
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                item {
                    Text(S.noOutlinePickRange, style = Type.small, color = C.muted,
                        modifier = Modifier.padding(bottom = 8.dp))
                }
                items((0 until book.pageCount step 10).toList()) { start ->
                    val end = minOf(book.pageCount, start + 10)
                    val here = book.currentPage in start until end
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { state.openReader(book, start) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(S.pageRange(start + 1, end), style = if (here) Type.bodyStrong else Type.body,
                            color = if (here) C.read else C.ink, modifier = Modifier.weight(1f))
                        if (here) Text(S.nowAt(book.currentPage + 1), style = Type.small, color = C.read)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                }
            }
        }
        else -> {
            val current = outline.lastOrNull { it.page <= book.currentPage }
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                items(outline) { e ->
                    val now = e == current
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { state.openReader(book, e.page) }
                            .padding(start = (e.level * 18).dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (now) "${e.title} · ${S.nowSuffix}" else e.title,
                            style = Type.body.copy(fontWeight = if (e.level == 0 || now) FontWeight.SemiBold else FontWeight.Normal),
                            color = if (now) C.read else C.ink, modifier = Modifier.weight(1f),
                        )
                        Text("${e.page + 1}", style = Type.small, color = C.muted)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                }
            }
        }
    }
}

@Composable
private fun BookmarkList(book: Book) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val marks = data.bookmarks.filter { it.bookId == book.id }.sortedBy { it.page }
    if (marks.isEmpty()) {
        EmptyState(Icons.Rounded.Bookmark, S.noBookmarksTitle, S.noBookmarksText)
        return
    }
    val now = nowMillis()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
        items(marks, key = { it.id }) { m ->
            var menu by remember { mutableStateOf(false) }
            EntryCard(
                accent = C.read,
                meta = "${S.page(m.page + 1)} · ${formatDate(m.createdAt, now)}",
                text = m.excerpt.ifBlank { S.page(m.page + 1) },
                onClick = { state.openReader(book, m.page) },
                onMore = { menu = true },
            ) {
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(S.listenHere) }, onClick = { menu = false; state.listen(book, m.page, 0) })
                    DropdownMenuItem(text = { Text(S.delete, color = C.danger) }, onClick = { menu = false; state.repo.removeBookmark(m.id) })
                }
            }
        }
    }
}

@Composable
private fun NoteList(book: Book) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val notes = data.notes.filter { it.bookId == book.id }.sortedBy { it.page }
    var editing by remember { mutableStateOf<com.gursoft.earpage.data.Note?>(null) }
    if (notes.isEmpty()) {
        EmptyState(Icons.Rounded.Edit, S.noNotesTitle, S.noNotesText)
    } else {
        val now = nowMillis()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
            items(notes, key = { it.id }) { n ->
                var menu by remember { mutableStateOf(false) }
                EntryCard(
                    accent = C.listen,
                    meta = "${S.page(n.page + 1)} · ${formatDate(n.createdAt, now)}",
                    text = n.text,
                    onClick = { state.openReader(book, n.page) },
                    onMore = { menu = true },
                ) {
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(S.edit) }, onClick = { menu = false; editing = n })
                        DropdownMenuItem(text = { Text(S.delete, color = C.danger) }, onClick = { menu = false; state.repo.removeNote(n.id) })
                    }
                }
            }
        }
    }
    editing?.let { n ->
        TextInputDialog(S.editNote, initial = n.text, singleLine = false,
            onConfirm = { state.repo.updateNote(n.id, it) }, onDismiss = { editing = null })
    }
}

@Composable
private fun EntryCard(accent: Color, meta: String, text: String, onClick: () -> Unit, onMore: () -> Unit, menu: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface)
            .border(1.dp, C.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(4.dp).height(48.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(meta, style = Type.caption.copy(fontWeight = FontWeight.SemiBold), color = C.muted)
            Text(text, fontFamily = Serif, fontSize = 15.sp, lineHeight = 21.sp, color = C.ink, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        Box {
            RoundIcon(Icons.Rounded.MoreHoriz, S.more, onMore, tint = C.muted)
            menu()
        }
    }
}

