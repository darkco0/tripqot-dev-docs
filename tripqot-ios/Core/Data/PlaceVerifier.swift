import Foundation

/// ネット検索で照合した地点情報。source は照合元("openai" / "osm")。
struct VerifiedPlace: Codable, Sendable {
    var name: String?
    var address: String?
    var country: String?
    var source: String
    var nearestStation: String? = nil
    var businessHourOpen: String? = nil
    var businessHourClose: String? = nil
}

/// AI が写真から推定した地点を、ネット検索で照合する。
/// 1) OpenAI(ネット検索対応モデル)で照合 → 2) OpenStreetMap の地理コーディングで照合。
/// どちらも失敗した場合は nil を返し、呼び出し側は AI 推定値のまま使う。
enum PlaceVerifier {

    private static let nominatimSearch = "https://nominatim.openstreetmap.org/search"
    private static let nominatimReverse = "https://nominatim.openstreetmap.org/reverse"
    private static let userAgent = "tripqot-app/1.0 (+https://tripqot.com)"
    private static let maxAddressLength = 120

    /// OpenAI Chat Completions エンドポイント(Android 版と同一)。
    private static var endpointURL: URL {
        URL(string: "https://api.openai.com/v1/chat/completions")!
    }

    /// 使用モデル(Info.plist の `OpenAIVisionModel` 由来。Android 版は
    /// `OPENAI_SEARCH_MODEL` 空欄時に `OPENAI_VISION_MODEL` へフォールバックするため、同じ視覚モデルを使う)。
    /// 未設定・空の場合は Android 版と同じ既定値にフォールバックする。
    private static var model: String {
        let raw = Bundle.main.object(forInfoDictionaryKey: "OpenAIVisionModel") as? String ?? ""
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "gpt-6-luna" : trimmed
    }

    /// Nominaim は 1req/s 制限があるため、呼び出しを直列化するゲート。
    private static let osmGate = NominatimGate()

    /// `web_search_options` 対応状況などの可変状態を保持するストア。
    private static let store = PlaceVerifierStore()

    /// Info.plist の `OpenAIApiKey`(空白なら nil)。
    private static var apiKey: String? {
        guard let key = Bundle.main.object(forInfoDictionaryKey: "OpenAIApiKey") as? String else {
            return nil
        }
        let trimmed = key.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    /// 地点をネット検索で照合する。照合できなければ nil。
    static func verify(place: RecognizedPlace) async -> VerifiedPlace? {
        var byOpenAi: VerifiedPlace?
        if apiKey != nil {
            byOpenAi = await verifyByOpenAi(place: place)
        }
        // OpenAI の照合で名称が得られなかった場合は、地理コーディング(名称検索 → 座標の逆引き)でも照合する
        var byOsm: VerifiedPlace?
        if (byOpenAi?.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            byOsm = await verifyByGeocoding(place: place)
        }
        if let byOpenAi, !(byOpenAi.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return byOpenAi
        }
        return byOsm ?? byOpenAi
    }

    // MARK: - OpenAI(ネット検索)

    private static let systemPrompt =
        "あなたは旅行地点の情報をネット検索で照合する専門家です。指定されたJSONのみを返します。"

    /// OpenAI の照合リクエストボディを構築する。
    private static func buildOpenAiBody(place: RecognizedPlace, useWebSearch: Bool) -> [String: Any] {
        var prompt = ""
        prompt += "次の地点情報をネット検索で確認し、正しい名称・住所・国名・最寄り駅・営業時間に直してください。\n"
        prompt += "名称: \(place.name ?? "")\n"
        prompt += "住所: \(place.address ?? "")\n"
        prompt += "国名: \(place.country ?? "")\n"
        prompt += "最寄り駅(参考): \(place.nearestStation ?? "")\n"
        if let latitude = place.latitude, let longitude = place.longitude {
            prompt += "緯度経度: \(latitude),\(longitude)\n"
        }
        prompt += "出力は次のJSONのみで、前後に説明文やコードブロックを付けないでください。\n"
        prompt += "{\"placeName\":\"正式名称(日本語。特定できなければ空文字)\","
        prompt += "\"address\":\"住所(日本語。不明なら空文字)\",\"country\":\"国名(日本語。不明なら空文字)\","
        prompt += "\"nearestStation\":\"最寄り駅名(日本語。不明なら空文字)\","
        prompt += "\"businessHourOpen\":\"営業開始(HH:mm。不明なら空文字)\","
        prompt += "\"businessHourClose\":\"営業終了(HH:mm。不明なら空文字)\"}"

        var body: [String: Any] = ["model": model]
        if useWebSearch {
            body["web_search_options"] = [String: Any]()
        }
        body["messages"] = [
            ["role": "system", "content": systemPrompt],
            ["role": "user", "content": prompt],
        ]
        return body
    }

    /// OpenAI で地点を照合する。web_search_options 未対応(400)の環境ではパラメータを外して再試行する。
    private static func verifyByOpenAi(place: RecognizedPlace) async -> VerifiedPlace? {
        let webSearchSupported = await store.webSearchSupported
        let first = await postOpenAI(body: buildOpenAiBody(place: place, useWebSearch: webSearchSupported != false))

        let response: (code: Int, text: String)
        if !(200...299).contains(first.code) {
            if webSearchSupported != false {
                await store.setWebSearchSupported(false)
            }
            response = await postOpenAI(body: buildOpenAiBody(place: place, useWebSearch: false))
        } else {
            response = first
        }

        guard (200...299).contains(response.code) else { return nil }
        if await store.webSearchSupported == nil {
            await store.setWebSearchSupported(true)
        }

        guard let data = response.text.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let choices = root["choices"] as? [[String: Any]],
              let firstChoice = choices.first,
              let message = firstChoice["message"] as? [String: Any],
              let content = message["content"] as? String,
              let json = extractJsonObject(content),
              let jsonData = json.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: jsonData) as? [String: Any] else {
            return nil
        }

        let name = str(obj, "placeName") ?? str(obj, "name") ?? place.name
        let address = (str(obj, "address") ?? place.address).map { String($0.prefix(maxAddressLength)) }
        if name == nil && address == nil { return nil }
        return VerifiedPlace(
            name: name,
            address: address,
            country: str(obj, "country") ?? place.country,
            source: "openai",
            nearestStation: str(obj, "nearestStation") ?? str(obj, "station") ?? place.nearestStation,
            businessHourOpen: str(obj, "businessHourOpen") ?? place.businessHourOpen,
            businessHourClose: str(obj, "businessHourClose") ?? place.businessHourClose
        )
    }

    /// OpenAI へ POST し (HTTPステータス, レスポンス本文) を返す。
    private static func postOpenAI(body: [String: Any]) async -> (code: Int, text: String) {
        guard let key = apiKey else { return (0, "") }
        var request = URLRequest(url: endpointURL)
        request.httpMethod = "POST"
        // Android 版の readTimeout(90秒)相当
        request.timeoutInterval = 90
        request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        do {
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
            let (data, response) = try await URLSession.shared.data(for: request)
            let code = (response as? HTTPURLResponse)?.statusCode ?? 0
            return (code, String(data: data, encoding: .utf8) ?? "")
        } catch {
            return (0, "")
        }
    }

    // MARK: - OpenStreetMap(地理コーディング)

    private static func verifyByGeocoding(place: RecognizedPlace) async -> VerifiedPlace? {
        if let name = place.name, !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            var components = URLComponents(string: nominatimSearch)!
            components.queryItems = [
                URLQueryItem(name: "q", value: name),
                URLQueryItem(name: "format", value: "jsonv2"),
                URLQueryItem(name: "limit", value: "1"),
                URLQueryItem(name: "addressdetails", value: "1"),
                URLQueryItem(name: "accept-language", value: "ja"),
            ]
            if let url = components.url?.absoluteString,
               let body = await get(url),
               let data = body.data(using: .utf8),
               let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
               let first = arr.first {
                let display = (str(first, "display_name")).map { String($0.prefix(maxAddressLength)) }
                let country = (first["address"] as? [String: Any]).flatMap { str($0, "country") }
                return VerifiedPlace(
                    name: str(first, "name") ?? name,
                    address: display ?? place.address,
                    country: country ?? place.country,
                    source: "osm"
                )
            }
        }
        return await verifyByReverse(place: place)
    }

    /// 地名/住所から緯度経度を取得(Nominatim search)。旅程全体マップ用。失敗時は nil。
    static func geocodeQuery(_ query: String) async -> (latitude: Double, longitude: Double)? {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        var components = URLComponents(string: nominatimSearch)!
        components.queryItems = [
            URLQueryItem(name: "q", value: trimmed),
            URLQueryItem(name: "format", value: "jsonv2"),
            URLQueryItem(name: "limit", value: "1"),
            URLQueryItem(name: "accept-language", value: "ja"),
        ]
        guard let url = components.url?.absoluteString,
              let body = await get(url),
              let data = body.data(using: .utf8),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]],
              let first = arr.first,
              let latitude = coordinate(first["lat"]),
              let longitude = coordinate(first["lon"]) else {
            return nil
        }
        return (latitude, longitude)
    }

    private static func verifyByReverse(place: RecognizedPlace) async -> VerifiedPlace? {
        guard let lat = place.latitude, let lon = place.longitude else { return nil }
        var components = URLComponents(string: nominatimReverse)!
        components.queryItems = [
            URLQueryItem(name: "lat", value: String(lat)),
            URLQueryItem(name: "lon", value: String(lon)),
            URLQueryItem(name: "format", value: "jsonv2"),
            URLQueryItem(name: "addressdetails", value: "1"),
            URLQueryItem(name: "accept-language", value: "ja"),
        ]
        guard let url = components.url?.absoluteString,
              let body = await get(url),
              let data = body.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let displayRaw = str(obj, "display_name") else {
            return nil
        }
        let display = String(displayRaw.prefix(maxAddressLength))
        let country = (obj["address"] as? [String: Any]).flatMap { str($0, "country") }
        // AI が地点名を出せなかった場合でも、座標から地名(施設名 → 市町村 → 都道府県…)を補う
        let derived = place.name
            ?? str(obj, "name")
            ?? nameFromAddress(obj["address"] as? [String: Any])
            ?? (display.components(separatedBy: ",").first ?? display)
        return VerifiedPlace(
            name: derived,
            address: display,
            country: country ?? place.country,
            source: "osm"
        )
    }

    /// Nominatim の address から地点名として使える最も具体的な要素を取り出す。
    private static func nameFromAddress(_ address: [String: Any]?) -> String? {
        guard let address else { return nil }
        let keys = [
            "tourism", "attraction", "historic", "building", "amenity", "leisure", "shop",
            "city", "town", "village", "municipality", "county", "state",
        ]
        for key in keys {
            if let value = str(address, key) { return value }
        }
        return nil
    }

    /// Nominatim へ GET(直列 + レート制限配慮)。
    private static func get(_ urlString: String) async -> String? {
        await osmGate.acquire()
        // Nominatim の 1req/s 制限に配慮した待機
        try? await Task.sleep(nanoseconds: 300_000_000)
        defer { Task { await osmGate.release() } }

        guard let url = URL(string: urlString) else { return nil }
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        // Android 版の readTimeout(30秒)相当
        request.timeoutInterval = 30
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                return nil
            }
            return String(data: data, encoding: .utf8)
        } catch {
            return nil
        }
    }

    // MARK: - ユーティリティ

    /// JSON オブジェクトから文字列を取り出す(数値/真偽値は不可。空/`"null"` は nil)。
    private static func str(_ obj: [String: Any], _ key: String) -> String? {
        guard let el = obj[key], !(el is NSNull), let value = el as? String else { return nil }
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        return (trimmed.isEmpty || trimmed == "null") ? nil : trimmed
    }

    /// Nominatim の lat/lon(文字列 or 数値)を Double へ変換する。
    private static func coordinate(_ value: Any?) -> Double? {
        if let string = value as? String { return Double(string) }
        if let number = value as? NSNumber { return number.doubleValue }
        return nil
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
}

/// Nominatim のレート制限に配慮し、呼び出しを 1 件ずつ直列化する軽量セマフォ。
private actor NominatimGate {
    private var isBusy = false
    private var waiters: [CheckedContinuation<Void, Never>] = []

    func acquire() async {
        if !isBusy {
            isBusy = true
            return
        }
        await withCheckedContinuation { continuation in
            waiters.append(continuation)
        }
    }

    func release() {
        if waiters.isEmpty {
            isBusy = false
        } else {
            let next = waiters.removeFirst()
            next.resume()
        }
    }
}

/// `web_search_options` 対応状況(null = 未判定)を保持するストア。
private actor PlaceVerifierStore {
    private(set) var webSearchSupported: Bool?

    func setWebSearchSupported(_ value: Bool) {
        webSearchSupported = value
    }
}
