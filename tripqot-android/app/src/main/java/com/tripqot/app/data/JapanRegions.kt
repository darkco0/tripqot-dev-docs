package com.tripqot.app.data

/**
 * Web 版 Constant.ts の PREFECTURES に相当する都道府県タグ。
 * 住所・地点名から旅程タグを付けるときに使う。
 */
object JapanRegions {
    val PREFECTURES: List<String> = listOf(
        "北海道",
        "青森県", "岩手県", "宮城県", "秋田県", "山形県", "福島県",
        "茨城県", "栃木県", "群馬県", "埼玉県", "千葉県", "東京都", "神奈川県",
        "新潟県", "富山県", "石川県", "福井県", "山梨県", "長野県",
        "岐阜県", "静岡県", "愛知県", "三重県",
        "滋賀県", "京都府", "大阪府", "兵庫県", "奈良県", "和歌山県",
        "鳥取県", "島根県", "岡山県", "広島県", "山口県",
        "徳島県", "香川県", "愛媛県", "高知県",
        "福岡県", "佐賀県", "長崎県", "熊本県", "大分県", "宮崎県", "鹿児島県", "沖縄県",
    )

    /** 検索 UI 用(北海道を地方区分した Web 互換リスト) */
    val SEARCH_PREFECTURES: List<String> = listOf(
        "道北(北海道)", "道東(北海道)", "道央(北海道)", "道南(北海道)",
    ) + PREFECTURES.filter { it != "北海道" }

    /** テキストから都道府県名を抽出(重複なし・出現順) */
    fun extractPrefectures(vararg texts: String?): List<String> {
        val found = linkedSetOf<String>()
        val haystack = texts.filterNotNull().joinToString("\n")
        if (haystack.isBlank()) return emptyList()
        for (pref in PREFECTURES) {
            if (haystack.contains(pref)) found.add(pref)
        }
        // 「東京」など接尾辞なし表記の簡易対応
        if ("東京都" !in found && Regex("""(?<!都)東京(?!都)""").containsMatchIn(haystack)) {
            found.add("東京都")
        }
        if ("北海道" !in found && haystack.contains("北海道")) found.add("北海道")
        return found.toList()
    }
}
