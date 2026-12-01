import Foundation

struct WidgetContainer: Sendable {
    private static let defaultGroup = "group.io.github.zeeynrs.senada"
    let root: URL

    static func open() -> Self? {
        // AltStore menulis ID App Group yang dipetakan ulang ke Info.plist tiap bundle.
        let altGroups = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String]
        let group = altGroups?.first ?? defaultGroup
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)
            .map { Self(root: $0) }
    }

    var snapshotFile: URL { root.appendingPathComponent("widget.json") }
    var covers: URL { root.appendingPathComponent("covers", isDirectory: true) }

    func coverFile(named name: String) -> URL? {
        guard !name.isEmpty, name == (name as NSString).lastPathComponent,
              name.hasSuffix(".jpg") else { return nil }
        return covers.appendingPathComponent(name)
    }

    func readSnapshot() -> WidgetSnapshot? {
        guard let data = try? Data(contentsOf: snapshotFile) else { return nil }
        return WidgetSnapshot.decode(data)
    }
}
