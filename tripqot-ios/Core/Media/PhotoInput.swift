import Foundation

/// 写真1枚分の入力情報。
/// Android 版 `ui/ImageUtils.kt` の `PhotoInput`（File / lastModifiedSec / dateTime / latitude / longitude）に対応する。
/// 選択した写真は一時ファイルへ書き出してから `URL` で保持する（Amplify Storage の uploadFile が URL を要求するため）。
struct PhotoInput: Sendable {
    /// アップロード対象のローカル一時ファイル URL（Android の File に相当）。
    let file: URL
    /// ファイル更新日時（秒）。EXIF 撮影日時が無い場合の代替に使う。
    let lastModifiedSec: Int64
    /// EXIF の撮影日時（無ければ nil）。
    let dateTime: Date?
    /// EXIF の緯度（無ければ nil）。
    let latitude: Double?
    /// EXIF の経度（無ければ nil）。
    let longitude: Double?
}
