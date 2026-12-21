import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in NativeBridge.importOpened(url: url) }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .background { MainViewControllerKt.onAppBackground() }
        }
    }
}
