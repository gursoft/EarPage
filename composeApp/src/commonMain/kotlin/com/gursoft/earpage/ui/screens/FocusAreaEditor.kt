package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.data.ReadArea
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.platform.PdfDoc
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type

private val AreaColor = Color(0xFFF5A33A)

/** Sayfada Odak Alanını gösterir: kenarlık çizer, istenirse dışını hafifçe karartır. */
fun Modifier.focusAreaOutline(area: ReadArea, dim: Boolean = false): Modifier = drawWithContent {
    drawContent()
    val l = area.x * size.width; val t = area.y * size.height
    val w = area.w * size.width; val h = area.h * size.height
    if (dim) {
        val shade = Color(0x1F000000)
        drawRect(shade, Offset.Zero, Size(size.width, t))
        drawRect(shade, Offset(0f, t + h), Size(size.width, size.height - t - h))
        drawRect(shade, Offset(0f, t), Size(l, h))
        drawRect(shade, Offset(l + w, t), Size(size.width - l - w, h))
    }
    drawRoundRect(AreaColor, Offset(l, t), Size(w, h), CornerRadius(4.dp.toPx()),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))))
}

/** Odak Alanı çizim ekranı: kullanıcı sayfanın üzerinde parmağıyla bir dikdörtgen çizer. */
@Composable
fun FocusAreaEditor(doc: PdfDoc, startPage: Int, current: ReadArea?, onSave: (ReadArea) -> Unit, onCancel: () -> Unit) {
    val state = AppGraph.state
    var page by remember { mutableIntStateOf(startPage.coerceIn(0, maxOf(0, doc.pageCount - 1))) }
    var draft by remember { mutableStateOf(current) }

    // Alttaki okuyucu dokunmaları almasın: bu katman dokunmayı "yakalar" ama tüketmez
    // (tüketirse sayfadaki çizim hareketi iptal olur).
    Box(Modifier.fillMaxSize().background(Color(0xF2140E22)).pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent() }
    }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(S.focusArea, style = Type.title.copy(fontSize = 22.sp), color = Color(0xFFF7F1FF))
            Text(S.focusAreaHint, style = Type.small, color = Color(0xFFC3B6DE), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val aspect = doc.pageAspect(page).coerceIn(0.2f, 5f)
                val w = if (maxWidth / maxHeight > aspect) maxHeight * aspect else maxWidth
                val px = with(LocalDensity.current) { w.toPx() }.toInt().coerceIn(64, 2000)
                var bmp by remember(page) { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(page, px) { bmp = doc.render(page, px) }
                Box(
                    Modifier.size(w, w / aspect).background(Color.White)
                        .pointerInput(page) { areaGestures({ draft }, { draft = it }) }
                        .then(draft?.let { Modifier.focusAreaEditing(it) } ?: Modifier),
                ) {
                    val b = bmp
                    if (b != null) Image(b, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                    else CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp, color = Color(0xFF9A9284))
                }
            }

            // Önizleme için sayfa değiştir: alan her sayfaya uygulanır
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { if (page > 0) page-- }, enabled = page > 0) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = Color(0xFFF7F1FF))
                }
                Text(S.pageOf(page + 1, doc.pageCount), style = Type.small, color = Color(0xFFC3B6DE),
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
                IconButton(onClick = { if (page < doc.pageCount - 1) page++ }, enabled = page < doc.pageCount - 1) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFF7F1FF))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EditorButton(S.cancel, Color(0xFFF7F1FF), Color.Transparent, Modifier.weight(1f), onCancel)
                EditorButton(S.save, C.onAccent, if (draft != null) C.listen else C.listen.copy(alpha = 0.4f), Modifier.weight(1f)) {
                    val a = draft ?: return@EditorButton
                    if (a.w < 0.06f || a.h < 0.04f) state.toast(I18n.current.focusAreaTooSmall) else onSave(a)
                }
            }
        }
    }
}

private enum class Grab { New, Move, TL, TR, BL, BR }

/**
 * Parmak değdiği anda başlar (sürükleme eşiği beklenmez):
 *  - köşe tutamağına yakınsa o köşeyi taşır,
 *  - alanın içindeyse alanı kaydırır,
 *  - başka yerdeyse dokunulan noktadan yeni bir dikdörtgen çizer.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.areaGestures(
    get: () -> ReadArea?,
    set: (ReadArea?) -> Unit,
) {
    val handle = 32.dp.toPx()
    val slop = 3.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val sw = size.width.toFloat().coerceAtLeast(1f); val sh = size.height.toFloat().coerceAtLeast(1f)
        val start = down.position
        val a0 = get()
        val grab = if (a0 == null) Grab.New else {
            val l = a0.x * sw; val t = a0.y * sh; val r = (a0.x + a0.w) * sw; val b = (a0.y + a0.h) * sh
            fun near(x: Float, y: Float) = (start - Offset(x, y)).getDistance() <= handle
            when {
                near(l, t) -> Grab.TL
                near(r, t) -> Grab.TR
                near(l, b) -> Grab.BL
                near(r, b) -> Grab.BR
                start.x in l..r && start.y in t..b -> Grab.Move
                else -> Grab.New
            }
        }
        down.consume()
        var moved = false
        while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!ch.pressed) break
            val p = ch.position
            if (!moved && (p - start).getDistance() < slop) { ch.consume(); continue }
            moved = true
            val px = (p.x / sw).coerceIn(0f, 1f); val py = (p.y / sh).coerceIn(0f, 1f)
            val sx = (start.x / sw).coerceIn(0f, 1f); val sy = (start.y / sh).coerceIn(0f, 1f)
            val next = when (grab) {
                Grab.New -> rectOf(sx, sy, px, py)
                Grab.Move -> a0!!.let { a ->
                    val nx = (a.x + px - sx).coerceIn(0f, 1f - a.w); val ny = (a.y + py - sy).coerceIn(0f, 1f - a.h)
                    ReadArea(nx, ny, a.w, a.h)
                }
                Grab.TL -> a0!!.let { rectOf(px, py, it.x + it.w, it.y + it.h) }
                Grab.TR -> a0!!.let { rectOf(it.x, py, px, it.y + it.h) }
                Grab.BL -> a0!!.let { rectOf(px, it.y, it.x + it.w, py) }
                Grab.BR -> a0!!.let { rectOf(it.x, it.y, px, py) }
            }
            set(next)
            ch.consume()
        }
    }
}

private fun rectOf(x0: Float, y0: Float, x1: Float, y1: Float) =
    ReadArea(minOf(x0, x1), minOf(y0, y1), kotlin.math.abs(x1 - x0), kotlin.math.abs(y1 - y0))

private fun Modifier.focusAreaEditing(area: ReadArea): Modifier = drawWithContent {
    drawContent()
    val l = area.x * size.width; val t = area.y * size.height
    val w = area.w * size.width; val h = area.h * size.height
    val shade = Color(0x80140E22)
    drawRect(shade, Offset.Zero, Size(size.width, t))
    drawRect(shade, Offset(0f, t + h), Size(size.width, size.height - t - h))
    drawRect(shade, Offset(0f, t), Size(l, h))
    drawRect(shade, Offset(l + w, t), Size(size.width - l - w, h))
    drawRect(AreaColor.copy(alpha = 0.10f), Offset(l, t), Size(w, h))
    drawRect(AreaColor, Offset(l, t), Size(w, h), style = Stroke(2.dp.toPx()))
    val r = 7.dp.toPx()
    for (c in listOf(Offset(l, t), Offset(l + w, t), Offset(l, t + h), Offset(l + w, t + h))) drawCircle(AreaColor, r, c)
}

@Composable
private fun EditorButton(text: String, fg: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(bg)
            .border(1.dp, if (bg == Color.Transparent) Color(0x66F7F1FF) else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.bodyStrong, color = fg) }
}
