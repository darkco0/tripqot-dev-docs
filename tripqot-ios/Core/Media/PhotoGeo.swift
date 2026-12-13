import Foundation

/// 写真の note に埋め込む GPS 情報のヘルパー。
/// Android 版 `ui/PhotoGeo.kt` と同一仕様（同じ目印・同じ正規表現・同じ合成規則）。
/// note 末尾の `__TQGEO__:lat,lng` を「撮影地点」として旅程作成時の位置推定に使う。
enum PhotoGeo {

    /// note に埋め込む目印（Web版・Android 版と共通の文字列）。
    static let geoPrefix = "__TQGEO__:"

    /// note の末尾に現れる `__TQGEO__:lat,lng` を抽出する正規表現。
    private static let geoRegex = try! NSRegularExpression(
        pattern: #"(?:^|\s)__TQGEO__:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)\s*$"#
    )

    /// note から GPS 座標を取り出す。無効なら nil。
    static func parsePhotoGeo(_ note: String?) -> (latitude: Double, longitude: Double)? {
        guard let note, !note.isEmpty else { return nil }
        let fullRange = NSRange(note.startIndex..<note.endIndex, in: note)
        guard let match = geoRegex.firstMatch(in: note, options: [], range: fullRange),
              match.numberOfRanges == 3,
              let latRange = Range(match.range(at: 1), in: note),
              let lngRange = Range(match.range(at: 2), in: note),
              let lat = Double(note[latRange]),
              let lng = Double(note[lngRange]),
              (-90.0...90.0).contains(lat),
              (-180.0...180.0).contains(lng)
        else { return nil }
        return (lat, lng)
    }

    /// 表示用に `__TQGEO__:...` の目印を取り除いた note を返す。
    static func photoNoteForDisplay(_ note: String?) -> String {
        guard let note, !note.isEmpty else { return "" }
        let fullRange = NSRange(note.startIndex..<note.endIndex, in: note)
        let stripped = geoRegex.stringByReplacingMatches(
            in: note,
            options: [],
            range: fullRange,
            withTemplate: ""
        )
        return stripped.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// ユーザーが入力した note に、既存 note の GEO 目印を保持したまま合成する。
    /// Android 版 `PhotoGeo.mergePhotoNoteWithGeo` と同一の規則。
    static func mergePhotoNoteWithGeo(userNote: String, existingNote: String?) -> String? {
        let geo = parsePhotoGeo(existingNote)
        let text = userNote.trimmingCharacters(in: .whitespacesAndNewlines)
        if geo == nil && text.isEmpty { return nil }
        if geo == nil { return text }
        guard let geo else { return text }
        let marker = "\(geoPrefix)\(geo.latitude),\(geo.longitude)"
        if text.isEmpty { return marker }
        return "\(text) \(marker)"
    }

    /// GPS 座標から note に埋め込む文字列を作る。無効座標なら nil。
    static func photoGeoNote(latitude: Double?, longitude: Double?) -> String? {
        guard let latitude, let longitude,
              (-90.0...90.0).contains(latitude),
              (-180.0...180.0).contains(longitude) else { return nil }
        return "\(geoPrefix)\(latitude),\(longitude)"
    }
}
