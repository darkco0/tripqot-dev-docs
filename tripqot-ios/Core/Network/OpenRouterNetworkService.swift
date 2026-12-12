import Foundation

/// OpenRouter API を介したマルチモーダル地点核对サービス。
///
/// 端点の規約に注意: ベース URL は `https://openrouter.ai/api` とし、
/// `/v1/chat/completions` を後置する（`/v1` を二重に付与すると 404 になる）。
public actor OpenRouterNetworkService {
    public static let shared = OpenRouterNetworkService()

    private let baseURL = URL(string: "https://openrouter.ai/api")!

    private init() {}

    public func verifyLocationConsistency(
        imageData: Data,
        exifCoordinates: (latitude: Double, longitude: Double),
        candidatePlaceName: String,
        apiKey: String
    ) async throws -> String {
        let endpoint = baseURL.appendingPathComponent("v1/chat/completions")

        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("https://tripqot.com", forHTTPHeaderField: "HTTP-Referer")
        request.setValue("tripqot-ios", forHTTPHeaderField: "X-Title")

        let base64Image = imageData.base64EncodedString()
        let promptText = """
        写真の撮影 GPS 座標は (\(exifCoordinates.latitude), \(exifCoordinates.longitude)) です。
        ユーザーが申告した撮影地は「\(candidatePlaceName)」です。
        画像内の視覚的なランドマーク・建築物がこの地点と整合するか核对し、結論を返してください。
        """

        let payload: [String: Any] = [
            "model": "google/gemini-2.5-flash",
            "messages": [
                [
                    "role": "user",
                    "content": [
                        ["type": "text", "text": promptText],
                        [
                            "type": "image_url",
                            "image_url": ["url": "data:image/jpeg;base64,\(base64Image)"],
                        ],
                    ],
                ]
            ],
        ]

        request.httpBody = try JSONSerialization.data(withJSONObject: payload)

        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse,
              (200...299).contains(httpResponse.statusCode) else {
            let errorBody = String(data: data, encoding: .utf8) ?? "Unknown Error"
            throw URLError(.badServerResponse, userInfo: [NSLocalizedDescriptionKey: errorBody])
        }

        return String(data: data, encoding: .utf8) ?? ""
    }
}
