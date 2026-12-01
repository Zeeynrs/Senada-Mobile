import CoreGraphics
import CryptoKit
import Foundation
import ImageIO
import UniformTypeIdentifiers

struct WidgetArtwork: Sendable {
    let filename: String
    let tint: UInt32
    let jpeg: Data?

    private static let session: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 4
        config.timeoutIntervalForResource = 6
        config.httpCookieStorage = nil
        config.urlCredentialStorage = nil
        return URLSession(configuration: config)
    }()

    static func prepare(for snapshot: WidgetSnapshot, previous: WidgetSnapshot?, in container: WidgetContainer)
        async -> [String: Self]
    {
        let sources = Set(([snapshot.nowPlaying?.artworkUrl] + snapshot.dailyMixes.map(\.artworkUrl))
            .compactMap { $0 })
        var cachedTints: [String: UInt32] = [:]
        if let previous {
            let playing = (previous.nowPlaying?.artworkUrl, previous.nowPlaying?.artworkTint)
            for (filename, tint) in [playing] + previous.dailyMixes.map({ ($0.artworkUrl, $0.artworkTint) }) {
                if let filename, let tint {
                    cachedTints[filename] = tint
                }
            }
        }
        let tints = cachedTints

        return await withTaskGroup(of: (String, Self?).self) { group in
            for source in sources {
                group.addTask {
                    (source, await load(source, cachedTints: tints, in: container))
                }
            }
            var result: [String: Self] = [:]
            for await (source, cover) in group {
                result[source] = cover
            }
            return result
        }
    }

    private static func load(_ source: String, cachedTints: [String: UInt32], in container: WidgetContainer)
        async -> Self?
    {
        guard !Task.isCancelled, let url = URL(string: source) else { return nil }
        let hash = SHA256.hash(data: Data(source.utf8)).map { String(format: "%02x", $0) }.joined()
        let filename = "\(hash).jpg"
        if let tint = cachedTints[filename], let file = container.coverFile(named: filename),
           FileManager.default.fileExists(atPath: file.path) {
            return Self(filename: filename, tint: tint, jpeg: nil)
        }
        switch url.scheme?.lowercased() {
        case "file":
            return thumbnail(url, filename: filename)
        case "http", "https":
            // Unduh ke file sementara agar foto besar tidak memenuhi memori.
            guard let (file, response) = try? await session.download(from: url) else { return nil }
            defer { try? FileManager.default.removeItem(at: file) }
            guard !Task.isCancelled, let response = response as? HTTPURLResponse,
                  (200..<300).contains(response.statusCode) else { return nil }
            return thumbnail(file, filename: filename)
        default:
            return nil
        }
    }

    private static func thumbnail(_ url: URL, filename: String) -> Self? {
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: 300
        ]
        guard !Task.isCancelled, let source = CGImageSourceCreateWithURL(url as CFURL, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }

        let jpeg = NSMutableData()
        guard let destination = CGImageDestinationCreateWithData(jpeg as CFMutableData, UTType.jpeg.identifier as CFString, 1, nil)
        else { return nil }
        CGImageDestinationAddImage(destination, image, [kCGImageDestinationLossyCompressionQuality: 0.82] as CFDictionary)
        guard CGImageDestinationFinalize(destination) else { return nil }
        return Self(filename: filename, tint: averageTint(of: image), jpeg: jpeg as Data)
    }

    private static func averageTint(of image: CGImage) -> UInt32 {
        var pixel = [UInt8](repeating: 0, count: 4)
        return pixel.withUnsafeMutableBytes { bytes in
            guard let context = CGContext(
                data: bytes.baseAddress,
                width: 1,
                height: 1,
                bitsPerComponent: 8,
                bytesPerRow: 4,
                space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue
            ) else { return 0 }
            context.interpolationQuality = .high
            context.draw(image, in: CGRect(x: 0, y: 0, width: 1, height: 1))
            return (UInt32(bytes[0]) << 16) | (UInt32(bytes[1]) << 8) | UInt32(bytes[2])
        }
    }
}
