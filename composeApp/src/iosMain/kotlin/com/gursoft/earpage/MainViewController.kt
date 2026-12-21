package com.gursoft.earpage

import androidx.compose.ui.window.ComposeUIViewController
import com.gursoft.earpage.platform.IncomingFiles
import com.gursoft.earpage.platform.IosNative
import com.gursoft.earpage.platform.IosPlatform
import com.gursoft.earpage.platform.PickedFile
import com.gursoft.earpage.platform.RemoteCommand
import com.gursoft.earpage.platform.RemoteCommands
import platform.UIKit.UIViewController

/** Swift: MainViewControllerKt.MainViewController(native: NativeBridge()) */
fun MainViewController(native: IosNative): UIViewController {
    IosPlatform.native = native
    return ComposeUIViewController { App() }
}

/** Swift, "Birlikte aç" ile gelen ve books klasörüne kopyalanmış dosyayı bildirir. */
fun handleOpenedFile(path: String, name: String, size: Long) {
    IncomingFiles.offer(PickedFile(path, name, size))
}

/** Kilit ekranı / kulaklık düğmeleri: "play", "pause", "toggle", "forward", "back" */
fun remoteCommand(name: String) {
    val cmd = when (name) {
        "play" -> RemoteCommand.Play
        "pause" -> RemoteCommand.Pause
        "forward" -> RemoteCommand.Forward
        "back" -> RemoteCommand.Back
        "stop" -> RemoteCommand.Stop
        else -> RemoteCommand.Toggle
    }
    RemoteCommands.send(cmd)
}

/** Uygulama arka plana geçerken verileri diske yaz. */
fun onAppBackground() {
    AppGraph.state.repo.flush()
}
