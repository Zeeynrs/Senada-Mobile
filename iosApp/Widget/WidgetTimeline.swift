import UIKit
import WidgetKit

struct SenadaWidgetEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot
    let covers: [String: UIImage]

    func cover(_ filename: String?) -> UIImage? {
        filename.flatMap { covers[$0] }
    }
}

struct SenadaWidgetProvider: TimelineProvider {
    let kind: String

    func placeholder(in context: Context) -> SenadaWidgetEntry {
        SenadaWidgetEntry(date: Date(), snapshot: .empty, covers: [:])
    }

    func getSnapshot(in context: Context, completion: @escaping (SenadaWidgetEntry) -> Void) {
        completion(readEntry(in: context))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<SenadaWidgetEntry>) -> Void) {
        completion(Timeline(entries: [readEntry(in: context)], policy: .never))
    }

    private func readEntry(in context: Context) -> SenadaWidgetEntry {
        guard let container = WidgetContainer.open(), let snapshot = container.readSnapshot() else {
            return placeholder(in: context)
        }

        let filenames: [String?]
        if kind == SenadaWidgetKind.nowPlaying {
            filenames = [snapshot.nowPlaying?.artworkUrl]
        } else {
            let limit = context.family == .systemSmall ? 1 : 3
            filenames = snapshot.dailyMixes.prefix(limit).map(\.artworkUrl)
        }
        var covers: [String: UIImage] = [:]
        for filename in Set(filenames.compactMap({ $0 })) {
            if let file = container.coverFile(named: filename) {
                covers[filename] = UIImage(contentsOfFile: file.path)
            }
        }
        return SenadaWidgetEntry(date: Date(), snapshot: snapshot, covers: covers)
    }
}
