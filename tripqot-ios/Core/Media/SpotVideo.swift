import Foundation

/// 地点（spot）に紐づく動画の参照。Android 版 `ui/ImageUtils.kt` の
/// `SpotVideoRef` / `parseSpotVideos` / `parseSpotVideoRef` / `resolveSpotVideoStorageKey` /
/// `spotVideoLabel` を移植したもの。
///
/// `videos` フィールド（改行区切り）の 1 件を表す。外部 URL（YouTube / TikTok 等）または
/// アップロード動画の ID / S3 キー。
enum SpotVideoRef: Equatable {
    /// YouTube（埋め込み URL）。
    case youtube(embedUrl: String)
    /// TikTok（埋め込み URL）。
    case tiktok(embedUrl: String)
    /// それ以外の外部 URL。
    case web(url: String)
    /// アップロード動画。`stored` は Web 互換の videoID、または旧 Android の `planId/videoId`。
    case s3(stored: String)
}

/// 動画リスト・動画参照のユーティリティ。
enum SpotVideo {
    /// 地点動画の最大長（秒）。アップロード時に強制する（Android `MAX_SPOT_VIDEO_SECONDS`）。
    static let maxSeconds = 30

    /// 1 地点あたり登録できる動画は 1 件まで（外部 URL / アップロード共通）。
    static let maxVideos = 1

    private static let youtubeRegex =
        try! NSRegularExpression(pattern: #"(?:youtube\.com/(?:watch\?v=|embed/|shorts/|live/)|youtu\.be/)([A-Za-z0-9_-]{6,})"#)
    private static let tiktokRegex =
        try! NSRegularExpression(pattern: #"tiktok\.com/(?:@[^/]+/)?(?:video|embed/v2)/(\d+)"#)

    /// 動画リスト（改行区切り文字列）を個別の動画（外部 URL or S3 キー）へ分解する。
    static func parseList(_ videos: String?) -> [String] {
        guard let videos else { return [] }
        return videos
            .split(separator: "\n", omittingEmptySubsequences: false)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
    }

    /// 動画リストを改行区切り文字列へ変換する（空要素は除去）。
    static func join(_ videos: [String]) -> String {
        videos
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: "\n")
    }

    /// 動画文字列（外部 URL or S3 キー）を再生種別へ分類する。
    static func parse(_ video: String) -> SpotVideoRef {
        let v = video.trimmingCharacters(in: .whitespacesAndNewlines)
        let lower = v.lowercased()
        if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
            if let id = firstCapture(youtubeRegex, in: v) {
                return .youtube(embedUrl: "https://www.youtube.com/embed/\(id)")
            }
            if let id = firstCapture(tiktokRegex, in: v) {
                return .tiktok(embedUrl: "https://www.tiktok.com/embed/v2/\(id)")
            }
            return .web(url: v)
        }
        return .s3(stored: v)
    }

    /// S3 protected 上の実キーを返す。
    /// Web は videoID のみ保存し取得時に `tripPlanID/videoID` を組み立てる。
    /// 旧 Android は既に `planId/videoId` を保存している場合がある。
    static func resolveStorageKey(planId: String?, stored: String) -> String {
        let key = stored.trimmingCharacters(in: .whitespacesAndNewlines)
        if key.isEmpty { return key }
        if key.contains("/") { return key }
        if let planId, !planId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return "\(planId)/\(key)"
        }
        return key
    }

    /// 動画一覧に表示するラベル（Android `spotVideoLabel`）。
    static func label(_ video: String) -> String {
        switch parse(video) {
        case .youtube: return "YouTube"
        case .tiktok: return "TikTok"
        case .web(let url): return url
        case .s3: return "アップロード動画"
        }
    }

    private static func firstCapture(_ regex: NSRegularExpression, in text: String) -> String? {
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        guard let match = regex.firstMatch(in: text, options: [], range: range), match.numberOfRanges > 1,
              let captureRange = Range(match.range(at: 1), in: text) else { return nil }
        return String(text[captureRange])
    }
}
