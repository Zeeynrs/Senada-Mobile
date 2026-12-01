import AppIntents
import Foundation

@MainActor
enum WidgetCommandBridge {
    static var handler: ((String) -> Void)?

    static func perform(_ command: String) {
        handler?(command)
    }
}

// AudioPlaybackIntent dijalankan di proses aplikasi, tempat handler didaftarkan.
@available(iOS 17.0, *)
struct TogglePlaybackIntent: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Putar atau jeda"

    func perform() async throws -> some IntentResult {
        await WidgetCommandBridge.perform("toggle")
        return .result()
    }
}

@available(iOS 17.0, *)
struct NextTrackIntent: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Lagu berikutnya"

    func perform() async throws -> some IntentResult {
        await WidgetCommandBridge.perform("next")
        return .result()
    }
}

@available(iOS 17.0, *)
struct PreviousTrackIntent: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Lagu sebelumnya"

    func perform() async throws -> some IntentResult {
        await WidgetCommandBridge.perform("previous")
        return .result()
    }
}
