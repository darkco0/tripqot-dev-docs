import Foundation

/// Web版 affiliate/affiliate.tsx の HotelInfo 相当。
struct HotelInfo: Codable, Sendable {
    var name: String
    var link: String
    var image: String?
    var score: Double?
    var reviewLink: String?
    var minCharge: String?
    var address: String?
    var nearestStation: String?
}

/// Web版 affiliate/affiliate.tsx の HotelsInfo 相当。
struct HotelsInfo: Codable, Sendable {
    var recordCount: Int
    var pageCount: Int
    var page: Int
    var hotels: [HotelInfo]
}

/// 楽天トラベル簡易ホテル検索 API(Web版 affiliate/rakuten.tsx と同じ)。
/// 連盟ID(affiliateId)を付与して予約リンクを生成する。
enum RakutenHotels {

    private static let apiURL =
        "https://app.rakuten.co.jp/services/api/Travel/SimpleHotelSearch/20170426"
    private static let appID = "1089347018261398276"
    private static let affID = "36a49abb.66d5ea48.36a49abc.f0465066"

    /// 半径は km。Web版 RadiusItems と同じ "0.3"/"0.5"/"1.0"/"2.0"/"3.0"。
    static func search(lat: Double, lng: Double, radius: String, page: Int = 1) async -> HotelsInfo {
        var components = URLComponents(string: apiURL)
        components?.queryItems = [
            URLQueryItem(name: "applicationId", value: appID),
            URLQueryItem(name: "format", value: "json"),
            URLQueryItem(name: "affiliateId", value: affID),
            URLQueryItem(name: "datumType", value: "1"),
            URLQueryItem(name: "latitude", value: String(lat)),
            URLQueryItem(name: "longitude", value: String(lng)),
            URLQueryItem(name: "sort", value: "standard"),
            URLQueryItem(name: "responseType", value: "small"),
            URLQueryItem(name: "searchRadius", value: radius),
            URLQueryItem(name: "page", value: String(page)),
        ]
        guard let url = components?.url else {
            return HotelsInfo(recordCount: 0, pageCount: 0, page: page, hotels: [])
        }

        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        // Android 版の readTimeout(20秒)相当
        request.timeoutInterval = 20

        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
                return HotelsInfo(recordCount: 0, pageCount: 0, page: page, hotels: [])
            }
            return parse(data: data, page: page)
        } catch {
            return HotelsInfo(recordCount: 0, pageCount: 0, page: page, hotels: [])
        }
    }

    /// 楽天 API の JSON を解析する(nested `hotels[].hotel[].hotelBasicInfo`)。
    private static func parse(data: Data, page: Int) -> HotelsInfo {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return HotelsInfo(recordCount: 0, pageCount: 0, page: page, hotels: [])
        }
        let paging = root["pagingInfo"] as? [String: Any]
        let recordCount = paging?["recordCount"] as? Int ?? 0
        let pageCount = paging?["pageCount"] as? Int ?? 0
        let curPage = paging?["page"] as? Int ?? page

        var hotels: [HotelInfo] = []
        if let hotelsArray = root["hotels"] as? [[String: Any]] {
            for element in hotelsArray {
                guard let inner = element["hotel"] as? [[String: Any]] else { continue }
                for entry in inner {
                    guard let basic = entry["hotelBasicInfo"] as? [String: Any] else { continue }
                    let address = ((basic["address1"] as? String ?? "") + (basic["address2"] as? String ?? ""))
                        .trimmingCharacters(in: .whitespacesAndNewlines)
                    hotels.append(
                        HotelInfo(
                            name: basic["hotelName"] as? String ?? "",
                            link: basic["hotelInformationUrl"] as? String ?? "",
                            image: basic["hotelImageUrl"] as? String,
                            score: (basic["reviewAverage"] as? NSNumber)?.doubleValue,
                            reviewLink: basic["reviewUrl"] as? String,
                            minCharge: (basic["hotelMinCharge"] as? NSNumber)
                                .map { "¥" + formatThousands($0.intValue) },
                            address: address.isEmpty ? nil : address,
                            nearestStation: basic["nearestStation"] as? String
                        )
                    )
                }
            }
        }
        return HotelsInfo(recordCount: recordCount, pageCount: pageCount, page: curPage, hotels: hotels)
    }

    /// `¥` + 3桁区切りの数値文字列(Locale.JAPAN の `"%,d"` 相当)。
    private static func formatThousands(_ value: Int) -> String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.locale = Locale(identifier: "ja_JP")
        return formatter.string(from: NSNumber(value: value)) ?? String(value)
    }
}
