import SwiftUI
import WidgetKit

struct SenadaDailyMixWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: SenadaWidgetKind.dailyMix,
            provider: SenadaWidgetProvider(kind: SenadaWidgetKind.dailyMix)
        ) { entry in
            DailyMixView(entry: entry)
        }
        .configurationDisplayName("Daily mixes")
        .description("Your daily mixes, one tap to play")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct DailyMixView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SenadaWidgetEntry

    var body: some View {
        let mixes = entry.snapshot.dailyMixes.prefix(3)
        let labels = entry.snapshot.labels
        Group {
            if let first = mixes.first {
                if family == .systemSmall {
                    tile(first, coverSize: 61)
                } else {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(labels.dailyMixes)
                            .font(.caption.weight(.semibold))
                            .lineLimit(1)
                        HStack(alignment: .top, spacing: 8) {
                            ForEach(mixes, id: \.number) { mix in
                                Group {
                                    if let url = URL(string: mix.url) {
                                        Link(destination: url) { tile(mix, coverSize: 46) }
                                    } else {
                                        tile(mix, coverSize: 46)
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                            }
                        }
                    }
                }
            } else {
                WidgetEmptyState(message: labels.noDailyMixes, openApp: labels.openApp)
            }
        }
        .modifier(WidgetSurface(tint: mixes.first?.artworkTint))
        .widgetURL(family == .systemSmall ? mixes.first.flatMap { URL(string: $0.url) } : nil)
    }

    private func tile(_ mix: WidgetSnapshot.DailyMix, coverSize: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            WidgetCover(image: entry.cover(mix.artworkUrl), size: coverSize, symbol: "music.note.list")
            Text(mix.title).font(.caption.weight(.semibold))
            Text(mix.subtitle).font(.caption2).foregroundStyle(.white.opacity(0.76))
        }
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}
