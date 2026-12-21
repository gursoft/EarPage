package com.gursoft.earpage.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.data.Book
import com.gursoft.earpage.i18n.I18n
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.CoverStyles
import com.gursoft.earpage.ui.Serif
import com.gursoft.earpage.ui.Type

/* ---------------- Butonlar ---------------- */

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = C.read,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = C.onAccent,
            disabledContainerColor = C.chip, disabledContentColor = C.muted,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = C.onAccent, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Type.button, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, C.ink),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = C.ink),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = Type.button)
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, container: Color, content: Color, icon: ImageVector? = null) {
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = content)
        Text(text, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = content)
    }
}

/** Yuvarlak ikon butonu (44 dp dokunma alanı). */
@Composable
fun RoundIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = C.ink,
    background: Color = Color.Transparent,
    size: Dp = 44.dp,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(size).clip(CircleShape).background(background),
    ) { Icon(icon, contentDescription = label, tint = tint) }
}

/** İkon + etiketli kare eylem kutusu (İndir, Yer imleri, Notlar, Kaldır). */
@Composable
fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) {
    val color = if (danger) C.danger else C.ink
    Column(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(C.surface)
            .border(1.dp, if (danger) C.danger.copy(alpha = 0.35f) else C.line, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = color)
        Spacer(Modifier.height(4.dp))
        Text(label, style = Type.caption, color = color)
    }
}

@Composable
fun FilterChipPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .height(40.dp)
            .clip(shape)
            .background(if (selected) C.ink else Color.Transparent)
            .border(1.dp, if (selected) C.ink else C.line, shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Type.small.copy(fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) C.paper else C.ink,
            maxLines = 1,
        )
    }
}

/** Bölümlü seçici (ör. Sayfa | Kaydır). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(C.chip)
            .padding(4.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) C.surface else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.small.copy(fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) C.ink else C.muted)
            }
        }
    }
}

@Composable
fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.surface, checkedTrackColor = C.read, checkedBorderColor = C.read,
            uncheckedThumbColor = C.surface, uncheckedTrackColor = C.line, uncheckedBorderColor = C.line,
        ),
    )
}

/* ---------------- Kitap kapağı ---------------- */

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier, badge: String? = null, titleSize: Int = 12) {
    val state = AppGraph.state
    LaunchedEffect(book.id) { state.requestThumbnail(book) }
    val thumb = state.thumbnails[book.id]
    val (bg, fg) = CoverStyles[book.coverStyle.mod(CoverStyles.size)]
    val shape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)
    Box(modifier.aspectRatio(2f / 3f).clip(shape).background(bg).border(1.dp, C.line.copy(alpha = 0.6f), shape)) {
        if (thumb != null) {
            Image(thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                book.title,
                style = Type.bookTitle.copy(fontSize = titleSize.sp, lineHeight = (titleSize * 1.18).sp),
                color = fg, maxLines = 5, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            )
        }
        if (badge != null) {
            Text(
                badge,
                style = Type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = Color(0xFF1E1C19),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color(0xEBFFFDF8)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, color: Color = C.read) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = color, trackColor = C.chip, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
    )
}

/* ---------------- Bölüm başlıkları, satırlar ---------------- */

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = Type.overline, color = C.muted, modifier = modifier.padding(start = 4.dp))
}

@Composable
fun SettingsGroup(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface)
            .border(1.dp, C.line, RoundedCornerShape(16.dp))
    ) { content() }
}

@Composable
fun SettingsRow(
    label: String,
    value: String? = null,
    sub: String? = null,
    divider: Boolean = true,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column {
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = Type.body, color = if (danger) C.danger else C.ink)
                if (sub != null) Text(sub, style = Type.caption, color = C.muted)
            }
            if (value != null) Text(value, style = Type.small.copy(fontSize = 14.sp), color = C.muted)
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
}

/* ---------------- Diyaloglar ---------------- */

@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Type.title.copy(fontSize = 20.sp)) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(options.size) { i ->
                    val (v, label) = options[i]
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSelect(v); onDismiss() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = v == selected, onClick = { onSelect(v); onDismiss() })
                        Text(label, style = Type.body, color = C.ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(S.close) } },
        containerColor = C.surface,
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    placeholder: String = "",
    confirm: String? = null,
    singleLine: Boolean = true,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Type.title.copy(fontSize = 20.sp)) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = singleLine, minLines = if (singleLine) 1 else 4,
                keyboardOptions = KeyboardOptions.Default,
                keyboardActions = KeyboardActions(onDone = { onConfirm(text); onDismiss() }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }, enabled = text.isNotBlank()) { Text(confirm ?: S.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.cancel) } },
        containerColor = C.surface,
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Type.title.copy(fontSize = 20.sp)) },
        text = { Text(message, style = Type.body, color = C.muted) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (danger) C.danger else C.read, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.cancel) } },
        containerColor = C.surface,
    )
}

/* ---------------- Biçimlendirme ---------------- */

fun formatDuration(ms: Long): String {
    val totalMin = (ms / 60_000).toInt()
    val h = totalMin / 60
    val m = totalMin % 60
    val t = I18n.current
    return when {
        h > 0 && m > 0 -> t.hoursMinutes(h, m)
        h > 0 -> t.hours(h)
        else -> t.minutes(maxOf(m, 1))
    }
}

fun formatClock(ms: Long): String {
    val s = (ms / 1000).toInt()
    val m = s / 60
    val sec = s % 60
    return "$m:" + sec.toString().padStart(2, '0')
}

fun formatSize(bytes: Long): String {
    val v = when {
        bytes >= 1_000_000_000 -> "${(bytes / 100_000_000) / 10.0} GB"
        bytes >= 1_000_000 -> "${(bytes / 100_000) / 10.0} MB"
        else -> "${maxOf(1, bytes / 1000)} KB"
    }
    return if (I18n.current.code == "tr") v.replace('.', ',') else v
}

fun formatRate(r: Float): String {
    val s = ((r * 100).toInt() / 100.0).toString().trimEnd('0').trimEnd('.')
    return (if (I18n.current.code == "tr") s.replace('.', ',') else s) + "×"
}

fun formatDate(millis: Long, now: Long): String {
    val days = ((now - millis) / 86_400_000L).toInt()
    val t = I18n.current
    return when {
        days <= 0 -> t.today
        days == 1 -> t.yesterday
        days < 7 -> t.daysAgo(days)
        days < 30 -> t.weeksAgo(days / 7)
        else -> t.monthsAgo(days / 30)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(C.chip), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(32.dp), tint = C.muted)
        }
        Text(title, style = Type.bookTitle, color = C.ink)
        Text(text, style = Type.body, color = C.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(6.dp)); action() }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Type.display.copy(fontFamily = Serif), color = C.ink, modifier = modifier)
}
