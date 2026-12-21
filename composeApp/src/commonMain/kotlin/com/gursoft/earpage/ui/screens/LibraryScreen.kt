package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.Screen
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.data.LibraryFilter
import com.gursoft.earpage.data.LibrarySort
import com.gursoft.earpage.platform.shareFile
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.BookCover
import com.gursoft.earpage.ui.components.ConfirmDialog
import com.gursoft.earpage.ui.components.EmptyState
import com.gursoft.earpage.ui.components.FilterChipPill
import com.gursoft.earpage.ui.components.PillButton
import com.gursoft.earpage.ui.components.ProgressLine
import com.gursoft.earpage.ui.components.RoundIcon
import com.gursoft.earpage.ui.components.ScreenTitle

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val settings = data.settings
    var filter by remember { mutableStateOf(LibraryFilter.All) }
    var sortMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Book?>(null) }
    var confirmRemove by remember { mutableStateOf<Book?>(null) }

    val books = data.books
    val continueBook = books.filter { it.isStarted && !it.finished }.maxByOrNull { it.lastOpenedAt }
    val counts = mapOf(
        LibraryFilter.All to books.size,
        LibraryFilter.Reading to books.count { it.isStarted && !it.finished },
        LibraryFilter.Audio to books.count { it.listenedMillis > 0 },
        LibraryFilter.Finished to books.count { it.finished },
    )
    val shown = books
        .filter {
            when (filter) {
                LibraryFilter.All -> true
                LibraryFilter.Reading -> it.isStarted && !it.finished
                LibraryFilter.Audio -> it.listenedMillis > 0
                LibraryFilter.Finished -> it.finished
            }
        }
        .let { list ->
            when (settings.librarySort) {
                LibrarySort.Recent -> list.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
                LibrarySort.Title -> list.sortedBy { it.title.lowercase() }
                LibrarySort.Added -> list.sortedByDescending { it.addedAt }
            }
        }
    val initials = settings.userName.trim().split(" ").filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

    Box(Modifier.fillMaxSize().background(C.paper)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (settings.libraryGrid) 3 else 1),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle(S.myLibrary, Modifier.weight(1f))
                    RoundIcon(Icons.Rounded.Search, S.search, { state.switchTab(Screen.Search) })
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(C.chip)
                            .clickable(role = Role.Button) { state.switchTab(Screen.Settings) },
                        contentAlignment = Alignment.Center,
                    ) { Text(initials, style = Type.bodyStrong, color = C.ink) }
                }
            }

            if (continueBook != null) item(span = { GridItemSpan(maxLineSpan) }) {
                ContinueCard(continueBook)
            }

            if (books.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChipPill(S.filterAll(counts[LibraryFilter.All] ?: 0), filter == LibraryFilter.All) { filter = LibraryFilter.All }
                        FilterChipPill(S.filterReading, filter == LibraryFilter.Reading) { filter = LibraryFilter.Reading }
                        FilterChipPill(S.filterAudio, filter == LibraryFilter.Audio) { filter = LibraryFilter.Audio }
                        FilterChipPill(S.filterFinished, filter == LibraryFilter.Finished) { filter = LibraryFilter.Finished }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Row(
                                Modifier.height(44.dp).clip(RoundedCornerShape(8.dp)).clickable { sortMenu = true }.padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp), tint = C.muted)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when (settings.librarySort) {
                                        LibrarySort.Recent -> S.sortRecent
                                        LibrarySort.Title -> S.sortTitle
                                        LibrarySort.Added -> S.sortAdded
                                    }, style = Type.small, color = C.muted,
                                )
                            }
                            DropdownMenu(sortMenu, { sortMenu = false }) {
                                listOf(LibrarySort.Recent to S.sortRecentShort, LibrarySort.Title to S.sortTitleShort, LibrarySort.Added to S.sortAddedShort).forEach { (s, l) ->
                                    DropdownMenuItem(text = { Text(l) }, onClick = {
                                        state.repo.updateSettings { it.copy(librarySort = s) }; sortMenu = false
                                    })
                                }
                            }
                        }
                        RoundIcon(
                            if (settings.libraryGrid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            S.changeView,
                            { state.repo.updateSettings { it.copy(libraryGrid = !it.libraryGrid) } },
                        )
                    }
                }
            }

            if (books.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.AutoMirrored.Rounded.MenuBook, S.libraryEmptyTitle, S.libraryEmptyText) {
                    PillButton(S.addPdf, { state.navigate(Screen.Import) }, C.read, C.onAccent, Icons.Rounded.Add)
                }
            } else if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(S.noBooksInFilter, style = Type.body, color = C.muted, modifier = Modifier.padding(vertical = 24.dp))
            }

            items(shown, key = { it.id }) { book ->
                Box {
                    val open = { state.navigate(Screen.Detail(book.id)) }
                    val long = { menuFor = book }
                    if (settings.libraryGrid) {
                        Column(
                            Modifier.clip(RoundedCornerShape(8.dp)).combinedClickable(onClick = open, onLongClick = long),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BookCover(book, Modifier.fillMaxWidth(), badge = badgeFor(book, S.badgeFinished, S.badgeNew, S.code))
                            Text(book.author.ifBlank { book.title }, style = Type.caption, color = C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = open, onLongClick = long).padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BookCover(book, Modifier.width(56.dp), titleSize = 9)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(book.title, style = Type.bookTitle.copy(fontSize = 16.sp, lineHeight = 21.sp), color = C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOf(book.author, S.pagesCount(book.pageCount)).filter { it.isNotBlank() }.joinToString(" · "), style = Type.small, color = C.muted)
                                ProgressLine(book.progress, Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                    DropdownMenu(menuFor?.id == book.id, { menuFor = null }) {
                        DropdownMenuItem(text = { Text(S.read) }, onClick = { menuFor = null; state.openReader(book) })
                        DropdownMenuItem(text = { Text(S.listen) }, onClick = { menuFor = null; state.listen(book) })
                        DropdownMenuItem(text = { Text(if (book.finished) S.markUnread else S.markFinished) },
                            onClick = { menuFor = null; state.repo.markFinished(book.id, !book.finished) })
                        DropdownMenuItem(text = { Text(S.share) }, onClick = { menuFor = null; shareFile(book.path, book.title) })
                        DropdownMenuItem(text = { Text(S.remove, color = C.danger) }, onClick = { menuFor = null; confirmRemove = book })
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { state.navigate(Screen.Import) },
            containerColor = C.read, contentColor = C.onAccent,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text(S.addPdf, style = Type.bodyStrong) },
        )
    }

    confirmRemove?.let { b ->
        ConfirmDialog(S.removeBookTitle, S.removeBookText(b.title), S.remove,
            onConfirm = { state.removeBook(b) }, onDismiss = { confirmRemove = null })
    }
}

private fun badgeFor(b: Book, finished: String, new: String, code: String): String? = when {
    b.finished -> finished
    !b.isStarted -> new
    else -> percent(b.progress, code)
}

@Composable
private fun ContinueCard(book: Book) {
    val state = AppGraph.state
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.surface)
            .border(1.dp, C.line, RoundedCornerShape(20.dp))
            .clickable { state.openReader(book) }.padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BookCover(book, Modifier.width(74.dp), titleSize = 11)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(S.continueReading, style = Type.overline, color = C.muted)
            Text(book.title, style = Type.bookTitle, color = C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(S.pageOf(book.currentPage + 1, book.pageCount), style = Type.small, color = C.muted)
            ProgressLine(book.progress, Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(S.read, { state.openReader(book) }, C.read, C.onAccent)
                PillButton(S.listen, { state.listen(book) }, C.listenSoft, C.listenInk, Icons.Rounded.PlayArrow)
            }
        }
    }
}

