import SwiftUI
import UIKit
import WidgetKit

struct WidgetSurface: ViewModifier {
    let tint: UInt32?

    private var background: Color {
        let rgb = tint ?? 0x30443C
        return Color(
            red: 0.035 + 0.22 * Double((rgb >> 16) & 255) / 255,
            green: 0.045 + 0.22 * Double((rgb >> 8) & 255) / 255,
            blue: 0.05 + 0.22 * Double(rgb & 255) / 255
        )
    }

    func body(content: Content) -> some View {
        let foreground = content
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .foregroundStyle(.white)
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
        if #available(iOS 17.0, *) {
            foreground.containerBackground(for: .widget) { background }
        } else {
            foreground.padding(12).background(background)
        }
    }
}

struct WidgetCover: View {
    let image: UIImage?
    let size: CGFloat
    var symbol = "music.note"

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                ZStack {
                    Color.white.opacity(0.12)
                    Image(systemName: symbol)
                        .font(.system(size: size * 0.35, weight: .medium))
                        .foregroundStyle(.white.opacity(0.7))
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.16))
        .accessibilityHidden(true)
    }
}

struct WidgetEmptyState: View {
    let message: String
    let openApp: String

    private static let appIcon = UIImage(named: "AppIcon.png", in: .main, compatibleWith: nil)

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 6) {
                WidgetCover(image: Self.appIcon, size: 23)
                Text("Senada").font(.caption.weight(.semibold))
            }
            Text(message)
                .font(.caption)
                .foregroundStyle(.white.opacity(0.78))
                .lineLimit(3)
            Text(openApp)
                .font(.caption2.weight(.semibold))
                .lineLimit(1)
        }
    }
}
