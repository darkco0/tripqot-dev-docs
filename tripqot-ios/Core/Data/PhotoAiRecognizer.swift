import Foundation

/// AI が写真から判定した地点情報。
struct RecognizedPlace: Codable, Sendable {
    var name: String?
    var address: String?
    var country: String?
    /// 既存の spotType に合わせた値。宿泊施設なら "hotel"、それ以外は ""。
    var spotType: String
    var latitude: Double?
    var longitude: Double?
    /// 写真内容から作成した旅行小記(場所が分かれば歴史・伝説を交えた風趣ある紹介)。
    var note: String?
    var confidence: Double
    /// 最寄り駅(分かれば)。不明なら nil。
    var nearestStation: String? = nil
    /// 営業開始時刻(例: 09:00)。不明なら nil。
    var businessHourOpen: String? = nil
    /// 営業終了時刻(例: 18:00)。不明なら nil。
    var businessHourClose: String? = nil
}

/// 写真(地点ごとの複数枚)を視覚モデル(OpenAI Chat Completions)へ送り、写っている場所を推定する。
/// EXIF に GPS が無い写真でも、画像の内容から地名・住所・国・旅行小記を補完するために使う。
///
/// API キーは Info.plist の `OpenAIApiKey`(xcconfig の `OPENAI_API_KEY` 由来)から読む。
/// 未設定の場合 `isConfigured` が false となり、呼び出し側は認識をスキップする。
enum PhotoAiRecognizer {

    /// 認識に使う画像の上限(圧縮済み JPEG でも肥大化を防ぐ)。
    private static let maxImageBytes = 1_500_000

    /// 1リクエストで送る画像の最大枚数(同じ地点の写真をまとめて旅行小記に反映する)。
    private static let maxImagesPerRequest = 3

    /// 一時的な通信失敗に備えた再試行回数。
    private static let maxAttempts = 2

    /// OpenAI Chat Completions エンドポイント(Android 版と同一)。
    private static var endpointURL: URL {
        URL(string: "https://api.openai.com/v1/chat/completions")!
    }

    /// 使用モデル(Info.plist の `OpenAIVisionModel` 由来。Android 版 `OPENAI_VISION_MODEL` と同一)。
    /// 未設定・空の場合は Android 版と同じ既定値にフォールバックする。
    private static var model: String {
        let raw = Bundle.main.object(forInfoDictionaryKey: "OpenAIVisionModel") as? String ?? ""
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "gpt-6-luna" : trimmed
    }

    /// Info.plist の `OpenAIApiKey`(空白なら nil)。
    private static var apiKey: String? {
        guard let key = Bundle.main.object(forInfoDictionaryKey: "OpenAIApiKey") as? String else {
            return nil
        }
        let trimmed = key.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    /// API キーが設定されているか。
    static var isConfigured: Bool { apiKey != nil }

    private static let systemPrompt =
        "あなたは旅行写真を解析し、場所の歴史や伝説を風趣ある言葉で語る旅行案内人です。" +
            "写真に写っている場所を特定し、旅行小記を作成して、指定されたJSONのみを返します。" +
            "アプリが扱う旅程は最大14泊(15日間)までです。1地点の紹介として書いてください。"

    private static let userPromptText =
        "これらの写真に写っている観光地・施設・場所を特定し、旅行小記を作成してください。" +
            "旅程全体は最大14泊(15日間)想定で、地点名・小記は1スポット分として書いてください。" +
            "最重要: placeName / address / nearestStation を空にしないこと。" +
            "看板・標識・建物・風景・料理の店名などから推測し、施設名が不明でも市区町村や地域名を placeName に入れてください。" +
            "最寄り駅が分からなくても、地域の代表駅や写真から推測できる駅名を nearestStation に入れてください。\n" +
            "出力は次のJSON形式のみで、前後に説明文やコードブロックを付けないでください。\n" +
            "{\"placeName\":\"場所名(日本語。必須)\",\"address\":\"住所(日本語。分かる範囲で必須)\"," +
            "\"country\":\"国名(日本語。不明なら空文字)\",\"category\":\"観光|食事|宿泊|自然|買い物|その他\"," +
            "\"latitude\":緯度(数値。不明ならnull),\"longitude\":経度(数値。不明ならnull)," +
            "\"nearestStation\":\"最寄り駅名(日本語。路線名があれば併記可)\"," +
            "\"businessHourOpen\":\"営業開始(HH:mm。不明なら空文字)\"," +
            "\"businessHourClose\":\"営業終了(HH:mm。不明なら空文字)\"," +
            "\"note\":\"旅行小記(日本語・風趣ある文体。3〜6文程度)\",\"confidence\":0.0〜1.0の数値}\n" +
            "placeName は施設名 > 観光地名 > 市区町村 > 都道府県 の優先で最も具体的な名称を入れてください。" +
            "人物や料理の接写でも、店名・背景の標識から推測できる名称を書いてください。\n" +
            "address は都道府県から始まる日本語住所を優先。nearestStation は駅名のみでも可。\n" +
            "note は場所が特定できたかどうかに関わらず必ず記入してください。\n" +
            "【noteの書き方】場所が特定できた場合は最優先で次を書いてください:" +
            "(1)その場所の歴史的背景の簡潔な紹介、" +
            "(2)関連する名所・見どころと、そこにまつわる歴史エピソード、" +
            "(3)分かれば野史・伝承・伝説・逸話。" +
            "文体は堅い教科書調ではなく、旅の案内人が語るような風趣・ユーモアを交えた日本語で。" +
            "事実と伝承は混ぜず、伝承は「伝わるところでは」「伝説では」などと明示すること。" +
            "場所が特定できない場合のみ、写っている風景・料理・その場の様子を一人称の日記調で2〜3文書いてください。"

    /// 撮影地点の座標が分かっている場合は、その情報も手がかりとして与える。
    private static func userPrompt(latitude: Double?, longitude: Double?) -> String {
        if let latitude, let longitude {
            return "この写真は緯度 \(latitude) ・経度 \(longitude) 付近で撮影されました。この座標も参考にしてください。\n"
                + userPromptText
        }
        return userPromptText
    }

    /// 写真から組み立てた地点一覧をもとに、旅程の短い説明文を生成する。
    /// 目的・日程・特徴を含め、日本語 2〜4 文。失敗時は nil。
    static func summarizeTrip(
        daysLabel: String,
        startAt: String,
        spotLines: [String],
        prefectures: [String]
    ) async -> String? {
        guard isConfigured, !spotLines.isEmpty else { return nil }
        let spotsText = spotLines.prefix(40).map { "- \($0)" }.joined(separator: "\n")
        let prefJoined = prefectures.joined(separator: "、")
        let prefText = prefJoined.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "不明" : prefJoined
        let prompt =
            "次の旅程情報から、旅行プランの短い説明文を日本語で作成してください。" +
                "目的・日程の概要・旅の特徴を含め、2〜4文で書いてください。" +
                "誇張や事実にない情報は避け、地点名から自然に要約してください。\n" +
                "日程:\(daysLabel) / 出発日:\(startAt) / 都道府県:\(prefText)\n" +
                "地点一覧:\n\(spotsText)\n" +
                "出力は次のJSONのみ:\n" +
                "{\"description\":\"説明文\"}"

        let body = buildTextBody(userText: prompt)
        for attempt in 1...maxAttempts {
            if let content = await requestCompletion(body: body),
               let json = extractJsonObject(content),
               let data = json.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let description = (obj["description"] as? String)?
                   .trimmingCharacters(in: .whitespacesAndNewlines),
               !description.isEmpty {
                return String(description.prefix(800))
            }
            if attempt < maxAttempts {
                try? await Task.sleep(nanoseconds: 400_000_000 * UInt64(attempt))
            }
        }
        return nil
    }

    /// テキストのみの Chat Completions リクエストボディを構築する。
    private static func buildTextBody(userText: String) -> [String: Any] {
        [
            "model": model,
            "messages": [
                [
                    "role": "system",
                    "content": "あなたは旅行プランの説明文を書く編集者です。指定JSONのみ返します。",
                ],
                ["role": "user", "content": userText],
            ],
        ]
    }

    /// 圧縮済み JPEG(同じ地点の複数枚)から地点と旅行小記を推定する。
    /// 失敗・未設定時は nil を返す(呼び出し側は EXIF 由来の情報をそのまま使う)。
    /// - Parameters:
    ///   - latitude: EXIF の GPS 緯度(あれば AI の手がかりとして使う)。
    ///   - longitude: EXIF の GPS 経度(あれば AI の手がかりとして使う)。
    static func recognize(
        files: [URL],
        latitude: Double? = nil,
        longitude: Double? = nil
    ) async -> RecognizedPlace? {
        guard isConfigured else { return nil }
        let usable = files.filter { url in
            guard let size = fileSize(url) else { return false }
            return size > 0 && size <= maxImageBytes
        }.prefix(maxImagesPerRequest)
        let images = usable.compactMap { url -> String? in
            guard let data = try? Data(contentsOf: url) else { return nil }
            return data.base64EncodedString()
        }
        guard !images.isEmpty else { return nil }

        let body = buildMultimodalBody(base64Images: images, latitude: latitude, longitude: longitude)
        for attempt in 1...maxAttempts {
            if let content = await requestCompletion(body: body) {
                return parsePlace(raw: content)
            }
            if attempt < maxAttempts {
                try? await Task.sleep(nanoseconds: 600_000_000 * UInt64(attempt))
            }
        }
        return nil
    }

    /// マルチモーダル(テキスト + 最大3枚の base64 JPEG)リクエストボディを構築する。
    private static func buildMultimodalBody(
        base64Images: [String],
        latitude: Double?,
        longitude: Double?
    ) -> [String: Any] {
        var userContent: [[String: Any]] = [
            ["type": "text", "text": userPrompt(latitude: latitude, longitude: longitude)]
        ]
        for base64 in base64Images {
            userContent.append([
                "type": "image_url",
                "image_url": ["url": "data:image/jpeg;base64,\(base64)"],
            ])
        }
        return [
            "model": model,
            "messages": [
                ["role": "system", "content": systemPrompt],
                ["role": "user", "content": userContent],
            ],
        ]
    }

    /// Chat Completions を呼び出し、assistant の content を返す(失敗時は nil)。
    private static func requestCompletion(body: [String: Any]) async -> String? {
        guard let key = apiKey else { return nil }
        var request = URLRequest(url: endpointURL)
        request.httpMethod = "POST"
        // Android 版の readTimeout(120秒)相当
        request.timeoutInterval = 120
        request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        do {
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                return nil
            }
            guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let choices = root["choices"] as? [[String: Any]],
                  let first = choices.first,
                  let message = first["message"] as? [String: Any] else {
                return nil
            }
            let content = message["content"]
            if let text = content as? String { return text }
            // 一部モデルは content を配列で返す
            if let parts = content as? [Any] {
                var joined = ""
                for part in parts {
                    if let text = part as? String {
                        joined += text
                    } else if let dict = part as? [String: Any], let text = dict["text"] as? String {
                        joined += text
                    }
                }
                return joined.isEmpty ? nil : joined
            }
            return nil
        } catch {
            return nil
        }
    }

    /// モデルが返した JSON(コードブロック等を含む場合あり)から地点情報を取り出す。
    private static func parsePlace(raw: String) -> RecognizedPlace? {
        guard let json = extractJsonObject(raw),
              let data = json.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }

        func str(_ key: String) -> String? {
            guard let el = obj[key], !(el is NSNull) else { return nil }
            let value: String?
            if let s = el as? String {
                value = s
            } else if let b = el as? Bool {
                // JSONSerialization は真偽値も NSNumber で返すため、Bool を先に判定する
                value = b ? "true" : "false"
            } else if let n = el as? NSNumber {
                value = n.stringValue
            } else {
                value = nil
            }
            guard let trimmed = value?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !trimmed.isEmpty else { return nil }
            return (trimmed == "null" || trimmed == "不明" || trimmed == "なし") ? nil : trimmed
        }

        func dbl(_ key: String) -> Double? {
            guard let el = obj[key], !(el is NSNull) else { return nil }
            if let n = el as? NSNumber { return n.doubleValue }
            if let s = el as? String { return Double(s) }
            return nil
        }

        // モデルによって placeName / name のキーが揺れるため両方受ける
        let name = str("placeName") ?? str("name")
        let category = str("category")
        let spotType: String
        if let category, category.contains("宿泊") || category.contains("ホテル") {
            spotType = "hotel"
        } else {
            spotType = ""
        }
        let note = str("note")
        let address = str("address")
        let country = str("country")
        let station = str("nearestStation") ?? str("station")
        if name == nil && note == nil && address == nil { return nil }

        // 名称が空でも住所の先頭から仮の地点名を補う(編集画面で名称が空のまま残るのを防ぐ)
        let resolvedName: String?
        if let name {
            resolvedName = name
        } else if let head = address?.components(separatedBy: ",").first {
            let trimmed = head.trimmingCharacters(in: .whitespacesAndNewlines)
            resolvedName = trimmed.isEmpty ? nil : trimmed
        } else {
            resolvedName = nil
        }

        return RecognizedPlace(
            name: resolvedName,
            address: address,
            country: country,
            spotType: spotType,
            latitude: dbl("latitude"),
            longitude: dbl("longitude"),
            note: note,
            confidence: dbl("confidence") ?? 0.0,
            nearestStation: station,
            businessHourOpen: normalizeHour(str("businessHourOpen")),
            businessHourClose: normalizeHour(str("businessHourClose"))
        )
    }

    /// 営業時間を HH:mm っぽい文字列に正規化(取れなければ nil)。
    private static func normalizeHour(_ raw: String?) -> String? {
        guard let raw, !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let regex = try? NSRegularExpression(pattern: "(\\d{1,2})\\s*[:：]\\s*(\\d{2})") else {
            return nil
        }
        let ns = trimmed as NSString
        guard let match = regex.firstMatch(in: trimmed, range: NSRange(location: 0, length: ns.length)),
              let hour = Int(ns.substring(with: match.range(at: 1))),
              let minute = Int(ns.substring(with: match.range(at: 2))) else {
            return nil
        }
        guard (0...23).contains(hour), (0...59).contains(minute) else { return nil }
        return String(format: "%02d:%02d", hour, minute)
    }

    /// ```json ... ``` などの装飾を取り除き、最初の `{` から最後の `}` までを返す。
    private static func extractJsonObject(_ raw: String) -> String? {
        guard let start = raw.firstIndex(of: "{"),
              let end = raw.lastIndex(of: "}"),
              start < end else {
            return nil
        }
        return String(raw[start...end])
    }

    /// ファイルサイズ(バイト)。取得できなければ nil。
    private static func fileSize(_ url: URL) -> Int? {
        guard let attributes = try? FileManager.default.attributesOfItem(atPath: url.path),
              let size = attributes[.size] as? Int else {
            return nil
        }
        return size
    }
}
