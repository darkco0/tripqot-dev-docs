import Foundation
import ImageIO

/// 写真の EXIF から撮影日時と GPS 座標を読み出す。
/// （Android の `ExifInterface` 相当を iOS の `ImageIO` で実現する）
enum PhotoMetadataReader {
    struct Metadata {
        let capturedAt: Date?
        let latitude: Double?
        let longitude: Double?
    }

    static func read(from url: URL) -> Metadata {
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any] else {
            return Metadata(capturedAt: nil, latitude: nil, longitude: nil)
        }

        var capturedAt: Date?
        if let exif = properties[kCGImagePropertyExifDictionary] as? [CFString: Any],
           let dateString = exif[kCGImagePropertyExifDateTimeOriginal] as? String {
            let formatter = DateFormatter()
            formatter.dateFormat = "yyyy:MM:dd HH:mm:ss"
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone.current
            capturedAt = formatter.date(from: dateString)
        }

        var latitude: Double?
        var longitude: Double?
        if let gps = properties[kCGImagePropertyGPSDictionary] as? [CFString: Any] {
            latitude = gps[kCGImagePropertyGPSLatitude] as? Double
            longitude = gps[kCGImagePropertyGPSLongitude] as? Double
        }

        return Metadata(capturedAt: capturedAt, latitude: latitude, longitude: longitude)
    }
}
