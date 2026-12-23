package com.gursoft.earpage.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.Screen
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.data.PageMode
import com.gursoft.earpage.data.ReaderFont
import com.gursoft.earpage.data.ReaderTheme
import com.gursoft.earpage.data.SentenceSplitter
import com.gursoft.earpage.data.Settings
import com.gursoft.earpage.platform.OutlineEntry
import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.platform.keepScreenOn
import com.gursoft.earpage.platform.setScreenBrightness
import com.gursoft.earpage.platform.shareFile
import com.gursoft.earpage.player.PlayerState
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.ReaderPalette
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.readerPalette
import com.gursoft.earpage.ui.components.TextInputDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(bookId: String) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val settings = data.settings
    val book = data.books.firstOrNull { it.id == bookId } ?: run {
        LaunchedEffect(Unit) { state.back() }
        return
    }
    val player by state.player.state.collectAsState()
    val palette = readerPalette(settings.readerTheme)

    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var failed by remember { mutableStateOf(false) }
    var outline by remember { mutableStateOf<List<OutlineEntry>>(emptyList()) }
    var page by remember { mutableIntStateOf(book.currentPage) }
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    var chrome by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var noteDialog by remember { mutableStateOf(false) }
    var gotoDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(bookId) {
        val d = state.doc(book)
        if (d == null) failed = true else { doc = d; outline = d.outline() }
    }
    DisposableEffect(settings.brightness) {
        setScreenBrightness(if (settings.brightness < 0) null else settings.brightness)
        onDispose { setScreenBrightness(null) }
    }
    DisposableEffect(Unit) { onDispose { state.focusEditorOpen = false } }
    DisposableEffect(settings.keepScreenOn) {
        keepScreenOn(settings.keepScreenOn)
        onDispose { keepScreenOn(false) }
    }
    LaunchedEffect(bookId) {
        while (true) { delay(15_000); state.repo.addTime(bookId, 15_000, listening = false) }
    }
    // Sayfa değişince konumu kaydet
    LaunchedEffect(page) {
        val keepSentence = player.bookId == bookId && player.page == page
        state.repo.setPosition(bookId, page, if (keepSentence) player.sentenceIndex else 0)
    }
    // Sesli okuma sayfa değiştirince okuyucu da takip etsin
    LaunchedEffect(player.page, player.bookId, player.playing) {
        if (player.bookId == bookId && player.playing && player.page != page) jumpTo = player.page
    }

    val chapter = outline.lastOrNull { it.page <= page }?.title
    val bookmarked = data.bookmarks.any { it.bookId == bookId && it.page == page }

    Box(Modifier.fillMaxSize().background(palette.bg)) {
        val d = doc
        when {
            failed -> Text(S.pdfOpenFailed, style = Type.body, color = palette.text, modifier = Modifier.align(Alignment.Center))
            d == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = C.read)
            settings.textMode || d.reflowable -> TextModeContent(book, d, settings, palette, player, page, jumpTo,
                onJumpDone = { jumpTo = null }, onPage = { page = it }, onTap = { chrome = !chrome })
            else -> PdfContent(d, settings, palette, page, jumpTo, book.focusArea,
                onJumpDone = { jumpTo = null }, onPage = { page = it }, onTap = { chrome = !chrome },
                onToggleZoom = { state.repo.updateSettings { s -> s.copy(pdfZoom = if (s.pdfZoom > 1.05f) 1f else 2f) } })
        }

        // Üst çubuk
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(palette.bar.copy(alpha = 0.97f)).statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, S.back, palette.text) { state.back() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(book.title, style = Type.bodyStrong.copy(fontSize = 14.sp), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chapter ?: S.page(page + 1), style = Type.caption.copy(fontSize = 11.sp), color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BarIcon(Icons.AutoMirrored.Rounded.List, S.contents, palette.text) { state.navigate(Screen.Toc(bookId, 0)) }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { state.readerSheetOpen = true },
                    contentAlignment = Alignment.Center,
                ) { Text("Aa", fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = palette.text) }
                BarIcon(if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    if (bookmarked) S.removeBookmark else S.addBookmark, if (bookmarked) C.read else palette.text) {
                    val p = page
                    scope.launch {
                        val excerpt = state.textIndex.cached(bookId, p).orEmpty().take(200)
                        state.repo.toggleBookmark(bookId, p, excerpt)
                    }
                }
                Box {
                    BarIcon(Icons.Rounded.MoreVert, S.more, palette.text) { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(S.addNoteHere) }, onClick = { menu = false; noteDialog = true })
                        DropdownMenuItem(text = { Text(S.goToPageEllipsis) }, onClick = { menu = false; gotoDialog = true })
                        if (doc?.reflowable != true) DropdownMenuItem(text = { Text(if (settings.textMode) S.switchToPdf else S.switchToText) },
                            onClick = { menu = false; state.repo.updateSettings { it.copy(textMode = !it.textMode) } })
                        DropdownMenuItem(text = { Text(S.share) }, onClick = { menu = false; shareFile(book.path, book.title) })
                    }
                }
            }
        }

        // Alt çubuk: sayfa kaydırıcı + mini oynatıcı
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
                val count = doc?.pageCount ?: book.pageCount
                if (count > 1) {
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.bar.copy(alpha = 0.94f)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${(drag?.toInt() ?: page) + 1}", style = Type.caption, color = palette.muted, modifier = Modifier.width(34.dp))
                        Slider(
                            value = drag ?: page.toFloat(),
                            onValueChange = { drag = it },
                            onValueChangeFinished = { drag?.let { jumpTo = it.toInt() }; drag = null },
                            valueRange = 0f..(count - 1).toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = C.read, activeTrackColor = C.read, inactiveTrackColor = palette.muted.copy(alpha = 0.3f)),
                        )
                        Text("$count", style = Type.caption, color = palette.muted, modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                MiniPlayer(book, page, player)
            }
        }
    }

    if (state.readerSheetOpen) ReaderSettingsSheet(
        onDismiss = { state.readerSheetOpen = false },
        bookId = bookId,
        canDrawArea = doc?.reflowable == false,
        onDrawArea = { state.readerSheetOpen = false; state.focusEditorOpen = true },
    )
    val ed = doc
    if (state.focusEditorOpen && ed != null) FocusAreaEditor(ed, page, book.focusArea,
        onSave = { area ->
            state.repo.updateBook(bookId) { it.copy(focusArea = area) }
            state.player.onReadingAreaChanged()
            state.toast(I18n.current.focusAreaSaved)
            state.focusEditorOpen = false
        },
        onCancel = { state.focusEditorOpen = false })
    if (noteDialog) TextInputDialog(S.noteFor(page + 1), placeholder = S.notePlaceholder, singleLine = false,
        onConfirm = { state.repo.addNote(bookId, page, it); state.toast(I18n.current.noteAdded) }, onDismiss = { noteDialog = false })
    if (gotoDialog) TextInputDialog(S.goToPage, placeholder = "1 – ${book.pageCount}", confirm = S.go,
        onConfirm = { it.trim().toIntOrNull()?.let { n -> jumpTo = (n - 1).coerceIn(0, book.pageCount - 1) } },
        onDismiss = { gotoDialog = false })
}

@Composable
private fun BarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) { Icon(icon, label, tint = tint) }
}

@Composable
private fun MiniPlayer(book: Book, page: Int, player: PlayerState) {
    val state = AppGraph.state
    val mine = player.bookId == book.id
    Row(
        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF1F1535))
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).clickable {
                if (mine) state.navigate(Screen.Player) else state.player.open(book, page, 0, autoplay = true)
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(40.dp, 52.dp).clip(RoundedCornerShape(3.dp, 6.dp, 6.dp, 3.dp)).background(Color(0xFF5B239F)))
            Column {
                Text(
                    if (mine) (if (player.playing) S.playingPage(player.page + 1) else S.pausedPage(player.page + 1)) else S.listenFromHere,
                    style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFF7F1FF), maxLines = 1,
                )
                Text(
                    if (mine && player.sentences.isNotEmpty()) S.sentenceOf(player.sentenceIndex + 1, player.sentences.size)
                    else S.readAloud,
                    style = Type.caption, color = Color(0xFFC3B6DE), maxLines = 1,
                )
            }
        }
        IconButton(onClick = { if (mine) state.player.skipBy(-15) }, modifier = Modifier.size(44.dp), enabled = mine) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Replay, S.back15, tint = Color(0xFFF7F1FF).copy(alpha = if (mine) 1f else 0.4f), modifier = Modifier.size(28.dp))
                Text("15", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF7F1FF), modifier = Modifier.padding(top = 3.dp))
            }
        }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(C.listen).clickable {
                if (mine) state.player.toggle() else state.player.open(book, page, 0, autoplay = true)
            },
            contentAlignment = Alignment.Center,
        ) {
            when {
                mine && player.loading -> CircularProgressIndicator(Modifier.size(22.dp), color = C.onAccent, strokeWidth = 2.dp)
                mine && player.playing -> Icon(Icons.Rounded.Pause, S.pause, tint = C.onAccent)
                else -> Icon(Icons.Rounded.PlayArrow, S.startReadAloud, tint = C.onAccent)
            }
        }
    }
}

/* ---------------- PDF görünümü ---------------- */

private fun pageFilter(theme: ReaderTheme): ColorFilter? = when (theme) {
    ReaderTheme.Light -> null
    ReaderTheme.Sepia -> ColorFilter.tint(Color(0xFFF3E7D0), BlendMode.Multiply)
    // Ters çevirip zemin ve yazı renklerine eşle: out = yazı - k * in
    ReaderTheme.Gray -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        -0.592f, 0f, 0f, 0f, 242f,
        0f, -0.592f, 0f, 0f, 240f,
        0f, 0f, -0.592f, 0f, 234f,
        0f, 0f, 0f, 1f, 0f,
    )))
    ReaderTheme.Dark -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        -0.827f, 0f, 0f, 0f, 232f,
        0f, -0.827f, 0f, 0f, 226f,
        0f, 0f, -0.827f, 0f, 214f,
        0f, 0f, 0f, 1f, 0f,
    )))
}

@Composable
private fun PdfContent(
    doc: PdfDoc,
    settings: Settings,
    palette: ReaderPalette,
    page: Int,
    jumpTo: Int?,
    area: com.gursoft.earpage.data.ReadArea?,
    onJumpDone: () -> Unit,
    onPage: (Int) -> Unit,
    onTap: () -> Unit,
    onToggleZoom: () -> Unit,
) {
    val filter = pageFilter(settings.readerTheme)
    val zoom = settings.pdfZoom.coerceIn(1f, 2.5f)
    val gestures = Modifier.pointerInput(Unit) {
        detectTapGestures(onTap = { onTap() }, onDoubleTap = { onToggleZoom() })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidth = maxWidth * zoom
        val screenHeight = maxHeight
        if (settings.pageMode == PageMode.Paged) {
            val pager = rememberPagerState(initialPage = page.coerceIn(0, doc.pageCount - 1)) { doc.pageCount }
            LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { onPage(it) } }
            LaunchedEffect(jumpTo) { jumpTo?.let { pager.scrollToPage(it); onJumpDone() } }
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { i ->
                Box(
                    Modifier.fillMaxSize().then(gestures).verticalScroll(rememberScrollState())
                        .then(if (zoom > 1f) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                ) {
                    Box(Modifier.heightIn(min = screenHeight).padding(top = 64.dp, bottom = 120.dp), contentAlignment = Alignment.Center) {
                        PdfPage(doc, i, Modifier.width(pageWidth), filter, area)
                    }
                }
            }
        } else {
            val list = rememberLazyListState(initialFirstVisibleItemIndex = page.coerceIn(0, doc.pageCount - 1))
            LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { onPage(it) } }
            LaunchedEffect(jumpTo) { jumpTo?.let { list.scrollToItem(it); onJumpDone() } }
            Box(Modifier.fillMaxSize().then(if (zoom > 1f) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
                LazyColumn(
                    state = list,
                    modifier = Modifier.width(pageWidth).fillMaxSize().then(gestures),
                    contentPadding = PaddingValues(top = 72.dp, bottom = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(doc.pageCount, key = { it }) { i -> PdfPage(doc, i, Modifier.fillMaxWidth(), filter, area) }
                }
            }
        }
    }
}

@Composable
private fun PdfPage(doc: PdfDoc, index: Int, modifier: Modifier, filter: ColorFilter?, area: com.gursoft.earpage.data.ReadArea? = null) {
    BoxWithConstraints(modifier.aspectRatio(doc.pageAspect(index).coerceIn(0.2f, 5f)).background(Color.White)
        .then(if (area != null) Modifier.focusAreaOutline(area, dim = true) else Modifier)) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceAtMost(2600)
        var bmp by remember(index) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(index, px) {
            // Kaydırma sırasında gereksiz çizimi önlemek için kısa bekleme
            delay(40)
            doc.render(index, px)?.let { bmp = it }
        }
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = null, contentScale = ContentScale.FillBounds,
                colorFilter = filter, modifier = Modifier.fillMaxSize())
        } else {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp, color = Color(0xFF9A9284))
        }
    }
}

/* ---------------- Metin görünümü ---------------- */

@Composable
private fun TextModeContent(
    book: Book,
    doc: PdfDoc,
    settings: Settings,
    palette: ReaderPalette,
    player: PlayerState,
    page: Int,
    jumpTo: Int?,
    onJumpDone: () -> Unit,
    onPage: (Int) -> Unit,
    onTap: () -> Unit,
) {
    val state = AppGraph.state
    val list = rememberLazyListState(initialFirstVisibleItemIndex = page.coerceIn(0, doc.pageCount - 1))
    LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { onPage(it) } }
    LaunchedEffect(jumpTo) { jumpTo?.let { list.animateScrollToItem(it); onJumpDone() } }
    val fontSize = (14f + settings.textSizeStep * 1.5f).sp
    val family = when (settings.font) {
        ReaderFont.Serif -> FontFamily.Serif
        ReaderFont.Sans -> FontFamily.SansSerif
        ReaderFont.Mono -> FontFamily.Monospace
    }
    val highlight = if (settings.readerTheme == ReaderTheme.Dark || settings.readerTheme == ReaderTheme.Gray)
        Color(0x66F5A33A) else Color(0xFFFFE2BF)

    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) },
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 110.dp, bottom = 200.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        items(doc.pageCount, key = { it }) { i ->
            var text by remember(i) { mutableStateOf<String?>(null) }
            LaunchedEffect(i, book.focusArea, settings.readHeaders) {
                text = state.textIndex.readable(book, doc, i, allowOcr = settings.ocrOnImport, readHeaders = settings.readHeaders)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(S.pageUpper(i + 1), style = Type.overline, color = palette.muted)
                val t = text
                when {
                    t == null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.muted)
                    t.isBlank() -> Text(S.imageOnlyPage, style = Type.small, color = palette.muted)
                    else -> {
                        val active = settings.highlightSentence && player.bookId == book.id && player.page == i
                        val annotated = remember(t, active, player.sentenceIndex, highlight) {
                            buildAnnotatedString {
                                if (!active) { append(t); return@buildAnnotatedString }
                                val sentences = SentenceSplitter.split(t)
                                var cursor = 0
                                var hlStart = -1
                                var hlEnd = -1
                                sentences.forEachIndexed { si, s ->
                                    val probe = s.take(24)
                                    val at = t.indexOf(probe, cursor).takeIf { it >= 0 } ?: return@forEachIndexed
                                    if (si == player.sentenceIndex) { hlStart = at; hlEnd = minOf(t.length, at + s.length) }
                                    cursor = at + 1
                                }
                                if (hlStart < 0) append(t) else {
                                    append(t.substring(0, hlStart))
                                    withStyle(SpanStyle(background = highlight)) { append(t.substring(hlStart, hlEnd)) }
                                    append(t.substring(hlEnd))
                                }
                            }
                        }
                        Text(annotated, fontFamily = family, fontSize = fontSize,
                            lineHeight = fontSize * settings.lineHeight, color = palette.text)
                    }
                }
            }
        }
    }
}
