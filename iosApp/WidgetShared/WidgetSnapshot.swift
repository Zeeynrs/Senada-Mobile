import Foundation

enum SenadaWidgetKind {
    static let nowPlaying = "SenadaNowPlaying"
    static let dailyMix = "SenadaDailyMix"
}

struct WidgetSnapshot: Codable, Equatable {
    let version: Int
    let labels: Labels
    var nowPlaying: NowPlaying?
    var dailyMixes: [DailyMix]

    struct Labels: Codable, Equatable {
        let nothingPlaying: String
        let openApp: String
        let dailyMixes: String
        let noDailyMixes: String
        let play: String
        let pause: String
        let next: String
        let previous: String
    }

    struct NowPlaying: Codable, Equatable {
        let title: String
        let artist: String
        var artworkUrl: String?
        var artworkTint: UInt32?
        let isPlaying: Bool
        let canPrevious: Bool
        let canNext: Bool
        let url: String
    }

    struct DailyMix: Codable, Equatable {
        let number: Int
        let title: String
        let subtitle: String
        var artworkUrl: String?
        var artworkTint: UInt32?
        let url: String
    }

    static let empty = WidgetSnapshot(
        version: 1,
        labels: Labels(
            nothingPlaying: "Belum ada lagu diputar",
            openApp: "Buka Senada",
            dailyMixes: "Mix harian",
            noDailyMixes: "Putar beberapa lagu untuk mendapatkan mix harian",
            play: "Putar",
            pause: "Jeda",
            next: "Berikutnya",
            previous: "Sebelumnya"
        ),
        nowPlaying: nil,
        dailyMixes: []
    )

    static func decode(_ data: Data) -> Self? {
        guard let snapshot = try? JSONDecoder().decode(Self.self, from: data),
              snapshot.version == 1 else { return nil }
        return snapshot
    }

    func changedKinds(from previous: Self) -> [String] {
        var kinds: [String] = []
        let playbackLabelsChanged: Bool
        if nowPlaying == nil {
            playbackLabelsChanged = labels.nothingPlaying != previous.labels.nothingPlaying ||
                labels.openApp != previous.labels.openApp
        } else {
            playbackLabelsChanged = labels.play != previous.labels.play ||
                labels.pause != previous.labels.pause ||
                labels.next != previous.labels.next ||
                labels.previous != previous.labels.previous
        }
        if nowPlaying != previous.nowPlaying || playbackLabelsChanged {
            kinds.append(SenadaWidgetKind.nowPlaying)
        }

        let mixLabelsChanged = dailyMixes.isEmpty
            ? labels.noDailyMixes != previous.labels.noDailyMixes || labels.openApp != previous.labels.openApp
            : labels.dailyMixes != previous.labels.dailyMixes
        if dailyMixes != previous.dailyMixes || mixLabelsChanged {
            kinds.append(SenadaWidgetKind.dailyMix)
        }
        return kinds
    }
}
