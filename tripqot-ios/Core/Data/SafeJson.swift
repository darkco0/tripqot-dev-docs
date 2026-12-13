import Foundation

/// 端末キャッシュ用の JSON コーデック。
/// Android 版 `data/SafeGson.kt` に相当するが、Swift の Codable は
/// 数値を Int / Double へよしなに落とせるためカスタムアダプタは不要。
enum SafeJson {
    /// 共有デコーダ。JSONDecoder は Sendable ではないため `nonisolated(unsafe)` で
    /// 明示する(encode / decode はスレッドセーフに使う前提)。
    nonisolated(unsafe) static let decoder = JSONDecoder()

    /// 共有エンコーダ。
    nonisolated(unsafe) static let encoder = JSONEncoder()
}
