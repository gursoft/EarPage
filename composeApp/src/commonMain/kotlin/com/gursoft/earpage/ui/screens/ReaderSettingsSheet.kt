package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.data.PageMode
import com.gursoft.earpage.data.ReaderFont
import com.gursoft.earpage.data.ReaderTheme
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.readerPalette
import com.gursoft.earpage.ui.components.AppSwitch
import com.gursoft.earpage.ui.components.Segmented

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    onDismiss: () -> Unit,
    bookId: String? = null,
    /** PDF kitapta sayfa görünümündeyse Odak Alanı çizilebilir. */
    canDrawArea: Boolean = false,
    onDrawArea: () -> Unit = {},
) {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    val s = data.settings
    val update = state.repo::updateSettings

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(S.appearance, style = Type.title.copy(fontSize = 22.sp), color = C.ink, modifier = Modifier.weight(1f))
                Text(S.done, style = Type.bodyStrong, color = C.read,
                    modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 12.dp))
            }

            Labeled(S.theme) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ReaderTheme.Light to S.themeLight, ReaderTheme.Sepia to S.themeSepia, ReaderTheme.Gray to S.themeGray, ReaderTheme.Dark to S.themeDark)
                        .forEach { (t, name) ->
                            val p = readerPalette(t)
                            val on = s.readerTheme == t
                            Column(
                                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp)).background(p.bg)
                                    .border(if (on) 2.5.dp else 1.dp, if (on) C.read else C.line, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.RadioButton) { update { it.copy(readerTheme = t) } },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Text("Aa", fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = p.text)
                                Text(name, style = Type.caption, color = p.text)
                            }
                        }
                }
            }

            Labeled(S.display) {
                Segmented(listOf(false to S.originalPdf, true to S.text), s.textMode, { v -> update { it.copy(textMode = v) } }, Modifier.fillMaxWidth())
            }

            if (s.textMode) {
                Labeled(S.textSize) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepButton("A−", 15) { update { it.copy(textSizeStep = (it.textSizeStep - 1).coerceAtLeast(0)) } }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(7) { i ->
                                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= s.textSizeStep) C.read else C.line))
                            }
                        }
                        StepButton("A+", 21) { update { it.copy(textSizeStep = (it.textSizeStep + 1).coerceAtMost(6)) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Labeled(S.font, Modifier.weight(1f)) {
                        Segmented(listOf(ReaderFont.Serif to "Serif", ReaderFont.Sans to "Sans", ReaderFont.Mono to "Mono"),
                            s.font, { f -> update { it.copy(font = f) } }, Modifier.fillMaxWidth())
                    }
                }
                Labeled(S.lineSpacing) {
                    Segmented(listOf(1.35f to S.lineTight, 1.6f to S.lineNormal, 1.9f to S.lineWide), s.lineHeight,
                        { v -> update { it.copy(lineHeight = v) } }, Modifier.fillMaxWidth())
                }
            } else {
                Labeled(S.zoom((s.pdfZoom * 100).toInt())) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepButton("−", 20) { update { it.copy(pdfZoom = (it.pdfZoom - 0.25f).coerceAtLeast(1f)) } }
                        Slider(
                            value = s.pdfZoom, onValueChange = { v -> update { it.copy(pdfZoom = v) } }, valueRange = 1f..2.5f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = C.read, activeTrackColor = C.read, inactiveTrackColor = C.line),
                        )
                        StepButton("+", 20) { update { it.copy(pdfZoom = (it.pdfZoom + 0.25f).coerceAtMost(2.5f)) } }
                    }
                    Text(S.zoomHint, style = Type.caption, color = C.muted)
                }
                Labeled(S.pageLayout) {
                    Segmented(listOf(PageMode.Paged to S.layoutPaged, PageMode.Scroll to S.layoutScroll), s.pageMode,
                        { m -> update { it.copy(pageMode = m) } }, Modifier.fillMaxWidth())
                }
            }

            Labeled(S.brightness) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.LightMode, null, Modifier.size(18.dp), tint = C.muted)
                    Slider(
                        value = if (s.brightness < 0) 0.6f else s.brightness,
                        onValueChange = { v -> update { it.copy(brightness = v) } },
                        valueRange = 0.05f..1f, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = C.ink, activeTrackColor = C.ink, inactiveTrackColor = C.line),
                    )
                    Icon(Icons.Rounded.LightMode, null, Modifier.size(24.dp), tint = C.ink)
                }
                ToggleRow(S.useSystemBrightness, null, s.brightness < 0) { on ->
                    update { it.copy(brightness = if (on) -1f else 0.6f) }
                }
            }

            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                Spacer(Modifier.height(14.dp))
                Text(S.readingSection, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted)
                ToggleRow(S.readHeaders, S.readHeadersSub, s.readHeaders) { on ->
                    update { it.copy(readHeaders = on) }
                    state.player.onReadingAreaChanged()
                }
                val book = bookId?.let { id -> data.books.firstOrNull { it.id == id } }
                if (book != null) {
                    val area = book.focusArea
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(S.focusArea, style = Type.body, color = C.ink)
                            Text(
                                when {
                                    !canDrawArea && area == null -> S.focusAreaPdfOnly
                                    area != null -> S.focusAreaOn
                                    else -> S.focusAreaOff
                                },
                                style = Type.caption, color = C.muted,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (area != null) {
                            SmallAction(S.focusAreaRemove, C.muted) {
                                state.repo.updateBook(book.id) { it.copy(focusArea = null) }
                                state.player.onReadingAreaChanged()
                                state.toast(com.gursoft.earpage.i18n.I18n.current.focusAreaRemoved)
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        if (canDrawArea) SmallAction(if (area != null) S.focusAreaRedraw else S.focusAreaDraw, C.read) { onDrawArea() }
                    }
                }
                ToggleRow(S.highlightSentence, S.highlightSentenceSub, s.highlightSentence) { on ->
                    update { it.copy(highlightSentence = on) }
                }
                ToggleRow(S.keepScreenOn, S.keepScreenOnSub, s.keepScreenOn) { on ->
                    update { it.copy(keepScreenOn = on) }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(text, style = Type.bodyStrong.copy(fontSize = 14.sp), color = color,
        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
            .border(1.dp, C.line, RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp))
}

@Composable
private fun Labeled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted)
        content()
    }
}

@Composable
private fun StepButton(text: String, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp, 48.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, C.line, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontFamily = FontFamily.Serif, fontSize = size.sp, color = C.ink) }
}

@Composable
private fun ToggleRow(label: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.body, color = C.ink)
            if (sub != null) Text(sub, style = Type.caption, color = C.muted)
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(checked, onChange)
    }
}
