import Foundation

/// Web 版 Constant.ts の PREFECTURES に相当する都道府県タグ。
/// 住所・地点名から旅程タグを付けるときに使う。
/// Android 版 `data/JapanRegions.kt` と同一の順序・判定。
enum JapanRegions {

    /// 47 都道府県(北から南の順)
    static let prefectures: [String] = [
        "北海道",
        "青森県", "岩手県", "宮城県", "秋田県", "山形県", "福島県",
        "茨城県", "栃木県", "群馬県", "埼玉県", "千葉県", "東京都", "神奈川県",
        "新潟県", "富山県", "石川県", "福井県", "山梨県", "長野県",
        "岐阜県", "静岡県", "愛知県", "三重県",
        "滋賀県", "京都府", "大阪府", "兵庫県", "奈良県", "和歌山県",
        "鳥取県", "島根県", "岡山県", "広島県", "山口県",
        "徳島県", "香川県", "愛媛県", "高知県",
        "福岡県", "佐賀県", "長崎県", "熊本県", "大分県", "宮崎県", "鹿児島県", "沖縄県",
    ]

    /// 検索 UI 用(北海道を地方区分した Web 互換リスト)
    static let searchPrefectures: [String] = [
        "道北(北海道)", "道東(北海道)", "道央(北海道)", "道南(北海道)",
    ] + prefectures.filter { $0 != "北海道" }

    /// テキストから都道府県名を抽出(重複なし・出現順)
    static func extractPrefectures(_ texts: String?...) -> [String] {
        let haystack = texts.compactMap { $0 }.joined(separator: "\n")
        if haystack.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return [] }

        var found: [String] = []
        var seen = Set<String>()
        for pref in prefectures where haystack.contains(pref) {
            if seen.insert(pref).inserted { found.append(pref) }
        }
        // 「東京」など接尾辞なし表記の簡易対応(前後が「都」でない「東京」)
        if !seen.contains("東京都"), containsStandaloneTokyo(haystack) {
            if seen.insert("東京都").inserted { found.append("東京都") }
        }
        if !seen.contains("北海道"), haystack.contains("北海道") {
            if seen.insert("北海道").inserted { found.append("北海道") }
        }
        return found
    }

    /// 前後が「都」でない「東京」を含むか(Kotlin の `(?<!都)東京(?!都)` 相当)
    private static func containsStandaloneTokyo(_ text: String) -> Bool {
        guard let regex = try? NSRegularExpression(pattern: "(?<!都)東京(?!都)") else {
            return false
        }
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        return regex.firstMatch(in: text, options: [], range: range) != nil
    }
}
