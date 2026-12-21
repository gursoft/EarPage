package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.data.Note
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Serif
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.BookCover
import com.gursoft.earpage.ui.components.EmptyState
import com.gursoft.earpage.ui.components.FilterChipPill
import com.gursoft.earpage.ui.components.ScreenTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class TextHit(val book: Book, val page: Int, val pre: String, val match: String, val post: String)
private data class Results(val titles: List<Book>, val text: List<TextHit>, val notes: List<Pair<Note, Book>>, val capped: Boolean)

/** Türkçe büyük/küçük harf dönüşümü (I→ı, İ→i), uzunluğu korur. */
private fun trFold(s: String): String = buildString(s.length) {
    for (c in s) append(when (c) { 'I' -> 'ı'; 'İ' -> 'i'; else -> c.lowercaseChar() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(0) } // 0 metin, 1 başlık, 2 not
    var results by remember { mutableStateOf<Results?>(null) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query, data.books.size, data.notes.size) {
        val q = query.trim()
        if (q.length < 2) { results = null; searching = false; return@LaunchedEffect }
        searching = true
        delay(300)
        val fq = trFold(q)
        val books = data.books
        val notes = data.notes
        results = withContext(Dispatchers.Default) {
            val titles = books.filter { trFold(it.title).contains(fq) || trFold(it.author).contains(fq) }
            val hits = ArrayList<TextHit>()
            var capped = false
            outer@ for (b in books) {
                val pages = state.textIndex.allCached(b.id)
                for (p in pages.keys.sorted()) {
                    val text = pages[p] ?: continue
                    val folded = trFold(text)
                    var from = 0
                    while (true) {
                        val i = folded.indexOf(fq, from)
                        if (i < 0) break
                        val s = maxOf(0, i - 40)
                        val e = minOf(text.length, i + q.length + 60)
                        hits += TextHit(b, p,
                            (if (s > 0) "…" else "") + text.substring(s, i),
                            text.substring(i, i + q.length),
                            text.substring(i + q.length, e) + if (e < text.length) "…" else "")
                        if (hits.size >= 200) { capped = true; break@outer }
                        from = i + q.length
                    }
                }
            }
            val noteHits = notes.filter { trFold(it.text).contains(fq) }
                .mapNotNull { n -> books.firstOrNull { it.id == n.bookId }?.let { n to it } }
            Results(titles, hits, noteHits, capped)
        }
        searching = false
    }

    Column(Modifier.fillMaxSize().background(C.paper).statusBarsPadding().padding(horizontal = 20.dp)) {
        ScreenTitle(S.search, Modifier.padding(top = 12.dp, bottom = 14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(S.searchHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.muted) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, S.clear, tint = C.muted) }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { state.repo.addRecentSearch(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = C.read, unfocusedBorderColor = C.line,
                focusedContainerColor = C.surface, unfocusedContainerColor = C.surface,
            ),
        )

        val r = results
        if (r == null) {
            val recents = data.settings.recentSearches
            if (recents.isNotEmpty()) {
                Row(Modifier.padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(S.recentSearches, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted, modifier = Modifier.weight(1f))
                    Text(S.clear, style = Type.small, color = C.read,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { state.repo.clearRecentSearches() }.padding(8.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recents.forEach { q ->
                        Box(
                            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(C.surface)
                                .border(1.dp, C.line, RoundedCornerShape(18.dp)).clickable { query = q }.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(q, style = Type.small, color = C.ink) }
                    }
                }
            } else if (query.trim().length < 2) {
                EmptyState(Icons.Rounded.Search, S.searchEmptyTitle, S.searchEmptyText)
            }
            if (searching) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = C.read)
            }
            return@Column
        }

        Row(Modifier.padding(vertical = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChipPill(S.inText(r.text.size, r.capped), scope == 0) { scope = 0 }
            FilterChipPill(S.inTitles(r.titles.size), scope == 1) { scope = 1 }
            FilterChipPill(S.inNotes(r.notes.size), scope == 2) { scope = 2 }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            when (scope) {
                0 -> {
                    if (r.text.isEmpty()) item { Text(S.noTextResults, style = Type.body, color = C.muted) }
                    var lastBook: String? = null
                    r.text.forEach { h ->
                        if (h.book.id != lastBook) {
                            lastBook = h.book.id
                            item(key = "h-${h.book.id}") {
                                Text(h.book.title, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                            }
                        }
                        item {
                            Column(
                                Modifier.fillMaxWidth().clickable {
                                    state.repo.addRecentSearch(query); state.openReader(h.book, h.page)
                                }.padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(S.page(h.page + 1), style = Type.caption, color = C.muted)
                                Text(
                                    buildAnnotatedString {
                                        append(h.pre)
                                        withStyle(SpanStyle(background = C.listenSoft, color = C.listenInk)) { append(h.match) }
                                        append(h.post)
                                    },
                                    fontFamily = Serif, fontSize = 15.sp, lineHeight = 21.sp, color = C.ink,
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                        }
                    }
                }
                1 -> {
                    if (r.titles.isEmpty()) item { Text(S.noTitleResults, style = Type.body, color = C.muted) }
                    items(r.titles, key = { it.id }) { b ->
                        Row(
                            Modifier.fillMaxWidth().clickable { state.repo.addRecentSearch(query); state.navigate(com.gursoft.earpage.Screen.Detail(b.id)) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BookCover(b, Modifier.width(44.dp), titleSize = 7)
                            Column(Modifier.weight(1f)) {
                                Text(b.title, style = Type.bodyStrong, color = C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (b.author.isNotBlank()) Text(b.author, style = Type.small, color = C.muted)
                            }
                        }
                    }
                }
                else -> {
                    if (r.notes.isEmpty()) item { Text(S.noNoteResults, style = Type.body, color = C.muted) }
                    items(r.notes, key = { it.first.id }) { (n, b) ->
                        Column(
                            Modifier.fillMaxWidth().clickable { state.openReader(b, n.page) }.padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(S.bookPage(b.title, n.page + 1), style = Type.caption, color = C.muted)
                            Text(n.text, fontFamily = Serif, fontSize = 15.sp, lineHeight = 21.sp, color = C.ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    }
                }
            }
        }
    }
}
