package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.ConfirmDialog
import com.gursoft.earpage.ui.components.PillButton
import com.gursoft.earpage.ui.components.ProgressLine
import com.gursoft.earpage.ui.components.RoundIcon
import com.gursoft.earpage.ui.components.ScreenTitle
import com.gursoft.earpage.ui.components.SectionLabel
import com.gursoft.earpage.ui.components.formatSize
import com.gursoft.earpage.voice.VoiceCatalog
import com.gursoft.earpage.voice.VoiceEntry
import com.gursoft.earpage.voice.VoiceManager
import com.gursoft.earpage.voice.createPcmOut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** İndirilebilir sesler: indir, dinle, sil. */
@Composable
fun VoicesScreen() {
    val state = AppGraph.state
    val t = S
    val installed by VoiceManager.installed.collectAsState()
    val downloads by VoiceManager.downloads.collectAsState()
    val player by state.player.state.collectAsState()
    var confirmDelete by remember { mutableStateOf<VoiceEntry?>(null) }
    var previewing by remember { mutableStateOf<String?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val pcm = remember { createPcmOut() }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { pcm.stop() } }

    fun preview(e: VoiceEntry) {
        previewJob?.cancel()
        pcm.stop()
        if (previewing == e.id) { previewing = null; return }
        previewing = e.id
        previewJob = scope.launch {
            val engine = VoiceManager.engine(e.id)
            val sample = if (e.language.startsWith("tr")) "Merhaba! Kitabınızı bu sesle okuyabilirim." else "Hello! I can read your book in this voice."
            val audio = engine?.let { en -> withContext(Dispatchers.Default) { runCatching { en.synthesize(sample, 1f) }.getOrNull() } }
            if (audio == null) { previewing = null; state.toast(t.voiceLoadFailed); return@launch }
            pcm.play(audio, engine.sampleRate) { previewing = null }
        }
    }

    Column(
        Modifier.fillMaxSize().background(C.paper).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, t.back, { state.back() }, Modifier.padding(end = 4.dp))
            ScreenTitle(t.voiceLibrary)
        }
        Text(t.voiceLibraryNote, style = Type.small, color = C.muted)

        val groups = VoiceCatalog.all.groupBy { if (it.language.startsWith("tr")) t.langTurkish else t.langEnglish }
            .toList().sortedByDescending { (k, _) -> (k == t.langTurkish) == (t.code == "tr") }
        for ((lang, list) in groups) {
            SectionLabel(lang, Modifier.padding(top = 6.dp))
            for (e in list) {
                VoiceCard(
                    e, installed = e.id in installed, download = downloads[e.id],
                    selected = player.voiceId == e.speechId, previewing = previewing == e.id,
                    onDownload = { VoiceManager.download(e) },
                    onCancel = { VoiceManager.cancel(e.id) },
                    onDelete = { confirmDelete = e },
                    onPreview = { preview(e) },
                    onUse = { state.player.setVoice(e.speechId) },
                )
            }
        }
        Box(Modifier.padding(bottom = 12.dp))
    }

    confirmDelete?.let { e ->
        ConfirmDialog(t.deleteVoiceTitle, t.deleteVoiceText(e.name), t.delete, onConfirm = {
            if (player.voiceId == e.speechId) state.player.setVoice(null)
            VoiceManager.delete(e.id)
        }, onDismiss = { confirmDelete = null })
    }
}

@Composable
private fun VoiceCard(
    e: VoiceEntry, installed: Boolean, download: com.gursoft.earpage.voice.DownloadState?, selected: Boolean, previewing: Boolean,
    onDownload: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit, onPreview: () -> Unit, onUse: () -> Unit,
) {
    val t = S
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) C.read else C.line, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.name, style = Type.bodyStrong, color = C.ink)
                Text("${t.voiceDesc(e.engine)} · ${e.language}", style = Type.caption, color = C.muted)
                Text("${formatSize(e.totalBytes)} · ${e.license}", style = Type.caption, color = C.muted)
            }
            if (installed) Icon(Icons.Rounded.CheckCircle, t.installed, Modifier.size(22.dp), tint = C.read)
        }
        when {
            download != null && !download.failed -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${t.voiceDownloading} · ${(download.fraction * 100).toInt()}% · ${formatSize(download.bytes)}",
                            style = Type.caption, color = C.muted)
                        ProgressLine(download.fraction)
                    }
                    RoundIcon(Icons.Rounded.Close, t.cancel, onCancel, tint = C.muted)
                }
            }
            installed -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(if (selected) t.inUse else t.useVoice, onUse, if (selected) C.read else C.paper, if (selected) C.onAccent else C.ink)
                PillButton(t.voiceTryIt, onPreview, C.paper, C.ink, if (previewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow)
                if (previewing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = C.read)
                Box(Modifier.weight(1f))
                RoundIcon(Icons.Rounded.Delete, t.delete, onDelete, tint = C.muted)
            }
            else -> {
                if (download?.failed == true) Text(t.voiceDownloadFailed, style = Type.caption, color = C.danger)
                PillButton(t.voiceDownload, onDownload, C.read, C.onAccent, Icons.Rounded.Download)
            }
        }
    }
}
