import Foundation

/// ブロック中ユーザーと「通報して非表示にした投稿」を端末内に保存する（App Store ガイドライン 1.2 対応）。
/// Android 版 `data/ModerationStore.kt` と同じ構成。
///
/// バックエンドにブロック用 API が無いため端末ローカル（UserDefaults）で管理する。
/// - blockedUsers: username → 表示名（設定画面の一覧表示用）
/// - hiddenContent: 通報済みで非表示にしたコンテンツのキー（`plan:<owner>/<id>` / `post:<postId>`）
enum ModerationStore {
    private static let keyBlocked = "tripqot.moderation.blockedUsers.v1"
    private static let keyHidden = "tripqot.moderation.hiddenContent.v1"

    static func loadBlockedUsers() -> [String: String] {
        UserDefaults.standard.dictionary(forKey: keyBlocked) as? [String: String] ?? [:]
    }

    static func saveBlockedUsers(_ users: [String: String]) {
        UserDefaults.standard.set(users, forKey: keyBlocked)
    }

    static func loadHiddenContent() -> Set<String> {
        Set(UserDefaults.standard.stringArray(forKey: keyHidden) ?? [])
    }

    static func saveHiddenContent(_ keys: Set<String>) {
        UserDefaults.standard.set(Array(keys), forKey: keyHidden)
    }

    static func planKey(owner: String?, planId: String?) -> String {
        "plan:\(owner ?? "")/\(planId ?? "")"
    }

    static func postKey(_ postId: String?) -> String {
        "post:\(postId ?? "")"
    }
}
