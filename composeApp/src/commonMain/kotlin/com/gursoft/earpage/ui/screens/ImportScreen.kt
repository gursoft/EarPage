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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.Screen
import com.gursoft.earpage.platform.rememberPdfPicker
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.AppSwitch
import com.gursoft.earpage.ui.components.RoundIcon
import com.gursoft.earpage.ui.components.TextInputDialog

@Composable
fun ImportScreen() {
    val state = AppGraph.state
    val data by state.repo.data.collectAsState()
    var urlDialog by remember { mutableStateOf(false) }
    val pick = rememberPdfPicker { files -> state.importFiles(files, openAfter = true) }

    Column(
        Modifier.fillMaxSize().background(C.paper).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, S.back, { state.back() })
            Text(S.addPdf, style = Type.title, color = C.ink, modifier = Modifier.padding(start = 4.dp))
        }

        val dashColor = C.read.copy(alpha = 0.45f)
        Column(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp)).background(C.readSoft)
                .drawBehind {
                    drawRoundRect(dashColor, cornerRadius = CornerRadius(22.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                }
                .clickable(role = Role.Button, onClick = pick),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(C.read), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.UploadFile, null, tint = C.onAccent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(S.chooseFile, style = Type.bodyStrong.copy(fontWeight = FontWeight.SemiBold), color = C.read)
            Text(S.chooseFileSub, style = Type.small, color = C.read.copy(alpha = 0.8f))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(S.elsewhere, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted)
            SourceRow(Icons.Rounded.Cloud, S.cloudDrives, S.cloudDrivesSub, pick)
            SourceRow(Icons.Rounded.Link, S.fromLink, S.fromLinkSub) { urlDialog = true }
        }

        if (state.imports.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S.uploading, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = C.muted)
                state.imports.forEach { job ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface)
                            .border(1.dp, C.line, RoundedCornerShape(16.dp))
                            .then(if (job.bookId != null) Modifier.clickable { state.navigate(Screen.Detail(job.bookId)) } else Modifier)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(32.dp, 40.dp).clip(RoundedCornerShape(4.dp)).background(if (job.error) C.danger else C.listen),
                                contentAlignment = Alignment.BottomCenter) {
                                Text("PDF", style = Type.caption.copy(fontWeight = FontWeight.Bold), color = Color.White,
                                    modifier = Modifier.padding(bottom = 3.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(job.name, style = Type.body, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(job.status, style = Type.caption, color = if (job.error) C.danger else C.muted)
                            }
                            IconButton(onClick = { if (job.error) state.dismissImport(job.id) else state.cancelImport(job.id) }) {
                                Icon(Icons.Rounded.Close, if (job.error) S.close else S.stop, tint = C.muted)
                            }
                        }
                        if (!job.error) LinearProgressIndicator(progress = { job.progress }, Modifier.fillMaxWidth(), color = C.read, trackColor = C.chip)
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                state.repo.updateSettings { it.copy(ocrOnImport = !it.ocrOnImport) }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(S.prepareAudio, style = Type.body, color = C.ink)
                Text(S.prepareAudioSub, style = Type.caption, color = C.muted)
            }
            AppSwitch(data.settings.ocrOnImport) { on -> state.repo.updateSettings { it.copy(ocrOnImport = on) } }
        }
    }

    if (urlDialog) TextInputDialog(S.fromLink, placeholder = "https://…/book.pdf", confirm = S.download,
        onConfirm = { state.importUrl(it) }, onDismiss = { urlDialog = false })
}

@Composable
private fun SourceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(C.surface)
            .border(1.dp, C.line, RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(C.chip), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = C.ink)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body.copy(fontWeight = FontWeight.Medium), color = C.ink)
            Text(sub, style = Type.caption, color = C.muted)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = C.muted)
    }
    Spacer(Modifier.width(0.dp))
}
