import Foundation
import WidgetKit

enum WidgetStore {
    private static let queue = DispatchQueue(label: "senada.widgets.publish", qos: .utility)
    private static var latest: UUID?
    private static var worker: Task<Void, Never>?

    static func publish(_ json: String) {
        queue.async {
            let request = UUID()
            latest = request
            worker?.cancel()
            worker = Task.detached(priority: .utility) {
                // Gabungkan perubahan beruntun sebelum mulai membaca dan mengunduh sampul.
                do {
                    try await Task.sleep(nanoseconds: 150_000_000)
                } catch {
                    return
                }
                guard let container = WidgetContainer.open(),
                      var snapshot = WidgetSnapshot.decode(Data(json.utf8)) else { return }
                snapshot.dailyMixes = Array(snapshot.dailyMixes.prefix(3))
                let previous = container.readSnapshot()
                let covers = await WidgetArtwork.prepare(for: snapshot, previous: previous, in: container)
                let prepared = snapshot

                queue.async {
                    guard latest == request else { return }
                    worker = nil
                    save(prepared, covers: covers, previous: previous, in: container)
                }
            }
        }
    }

    private static func save(
        _ snapshot: WidgetSnapshot,
        covers: [String: WidgetArtwork],
        previous: WidgetSnapshot?,
        in container: WidgetContainer
    ) {
        var snapshot = snapshot
        let files = FileManager.default
        try? files.createDirectory(at: container.covers, withIntermediateDirectories: true)

        var available: [String: WidgetArtwork] = [:]
        for (source, cover) in covers {
            guard let file = container.coverFile(named: cover.filename) else { continue }
            if let jpeg = cover.jpeg {
                guard (try? jpeg.write(to: file, options: .atomic)) != nil else { continue }
            }
            available[source] = cover
        }

        if var track = snapshot.nowPlaying {
            let cover = track.artworkUrl.flatMap { available[$0] }
            track.artworkUrl = cover?.filename
            track.artworkTint = cover?.tint
            snapshot.nowPlaying = track
        }
        snapshot.dailyMixes = snapshot.dailyMixes.map { mix in
            var mix = mix
            let cover = mix.artworkUrl.flatMap { available[$0] }
            mix.artworkUrl = cover?.filename
            mix.artworkTint = cover?.tint
            return mix
        }

        if snapshot != previous {
            guard let data = try? JSONEncoder().encode(snapshot),
                  (try? data.write(to: container.snapshotFile, options: .atomic)) != nil else { return }
        }

        // Simpan JSON lebih dulu agar snapshot aktif tidak kehilangan sampulnya.
        let referenced = Set(available.values.map(\.filename))
        if let entries = try? files.contentsOfDirectory(at: container.covers, includingPropertiesForKeys: nil) {
            for entry in entries where entry.pathExtension == "jpg" && !referenced.contains(entry.lastPathComponent) {
                try? files.removeItem(at: entry)
            }
        }

        for kind in snapshot.changedKinds(from: previous ?? .empty) {
            WidgetCenter.shared.reloadTimelines(ofKind: kind)
        }
    }
}
