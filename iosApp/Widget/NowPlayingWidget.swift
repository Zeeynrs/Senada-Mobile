import AppIntents
import SwiftUI
import WidgetKit

struct SenadaNowPlayingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: SenadaWidgetKind.nowPlaying,
            provider: SenadaWidgetProvider(kind: SenadaWidgetKind.nowPlaying)
        ) { entry in
            NowPlayingView(entry: entry)
        }
        .configurationDisplayName("Sedang diputar")
        .description("Lihat lagu dan kontrol pemutaran Senada.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct NowPlayingView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SenadaWidgetEntry

    private var labels: WidgetSnapshot.Labels { entry.snapshot.labels }

    var body: some View {
        let track = entry.snapshot.nowPlaying
        Group {
            if let track {
                if family == .systemSmall {
                    small(track)
                } else {
                    medium(track)
                }
            } else {
                WidgetEmptyState(message: labels.nothingPlaying, openApp: labels.openApp)
            }
        }
        .modifier(WidgetSurface(tint: track?.artworkTint))
        .widgetURL(track.flatMap { URL(string: $0.url) })
    }

    private func small(_ track: WidgetSnapshot.NowPlaying) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .bottomTrailing) {
                WidgetCover(image: entry.cover(track.artworkUrl), size: 64)
                if #available(iOS 17.0, *) {
                    toggle(track).padding(4)
                }
            }
            trackText(track)
        }
    }

    private func medium(_ track: WidgetSnapshot.NowPlaying) -> some View {
        HStack(spacing: 12) {
            WidgetCover(image: entry.cover(track.artworkUrl), size: 86)
            VStack(alignment: .leading, spacing: 7) {
                trackText(track)
                if #available(iOS 17.0, *) {
                    HStack(spacing: 7) {
                        control("backward.end.fill", label: labels.previous,
                                intent: PreviousTrackIntent(), enabled: track.canPrevious)
                        toggle(track)
                        control("forward.end.fill", label: labels.next,
                                intent: NextTrackIntent(), enabled: track.canNext)
                    }
                }
            }
        }
    }

    private func trackText(_ track: WidgetSnapshot.NowPlaying) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(track.title).font(.subheadline.weight(.semibold))
            Text(track.artist).font(.caption).foregroundStyle(.white.opacity(0.76))
        }
        .lineLimit(1)
    }

    @available(iOS 17.0, *)
    private func toggle(_ track: WidgetSnapshot.NowPlaying) -> some View {
        control(track.isPlaying ? "pause.fill" : "play.fill",
                label: track.isPlaying ? labels.pause : labels.play,
                intent: TogglePlaybackIntent(), prominent: true)
    }

    @available(iOS 17.0, *)
    private func control<I: AppIntent>(
        _ symbol: String, label: String, intent: I, enabled: Bool = true, prominent: Bool = false
    ) -> some View {
        let icon = Image(systemName: symbol)
            .font(.system(size: 12, weight: .semibold))
            .foregroundStyle(prominent ? Color.black : Color.white)
            .frame(width: 32, height: 32)
            .background(prominent ? Color.white : Color.white.opacity(0.14), in: Circle())
            .contentShape(Circle())
        return Group {
            if enabled {
                Button(intent: intent) { icon }
                    .buttonStyle(.plain)
                    .accessibilityLabel(Text(label))
            } else {
                icon.opacity(0.35).accessibilityHidden(true)
            }
        }
    }
}
