import SenadaShared
import SwiftUI

private struct SenadaView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main
struct SenadaApp: App {
    @MainActor
    init() {
        WidgetCommandBridge.handler = { command in
            SenadaWidgets.shared.perform(command: command)
        }
        SenadaWidgets.shared.setPublisher(publisher: { json in
            WidgetStore.publish(json)
            return KotlinUnit()
        })
    }

    var body: some Scene {
        WindowGroup {
            SenadaView().ignoresSafeArea()
                .onOpenURL { url in
                    _ = SenadaWidgets.shared.openUrl(url: url.absoluteString)
                }
        }
    }
}
