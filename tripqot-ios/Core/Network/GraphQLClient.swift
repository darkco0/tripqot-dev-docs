import Foundation
import Amplify

/// AppSync(GraphQL) へ任意のドキュメントを送るヘルパー。
/// Android 版 `data/ApiClient.kt` と同じ役割を持つ。
///
/// amplifyconfiguration.json には同一 AppSync エンドポイントに対して
/// 2 つの API 設定を登録している:
///  - tripqotUserPools : AMAZON_COGNITO_USER_POOLS (ログイン済みユーザー)
///  - tripqotIam       : AWS_IAM                     (未ログイン/公開データ)
enum APIName {
    static let userPools = "tripqotUserPools"
    static let iam = "tripqotIam"
}

/// GraphQL 実行時のエラー。呼び出し側が原因を区別できるようにする。
enum GraphQLClientError: Error, LocalizedError {
    case graphQL(String)
    case emptyResponse

    var errorDescription: String? {
        switch self {
        case .graphQL(let message):
            return message
        case .emptyResponse:
            return "GraphQL レスポンスが空でした"
        }
    }
}

/// Amplify の API カテゴリ経由で GraphQL を実行する薄いクライアント。
enum GraphQLClient {

    /// 一時的なネットワーク失敗(タイムアウト等)に備えた再試行回数。
    private static let maxAttempts = 3

    /// GraphQL クエリを実行する。
    ///
    /// mutation は再実行すると二重登録になり得るため再試行しない(query のみ再試行)。
    static func query<R: Decodable & Sendable>(
        apiName: String,
        document: String,
        variables: [String: Any?] = [:]
    ) async throws -> R {
        let request = GraphQLRequest<R>(
            apiName: apiName,
            document: document,
            variables: cleanVariables(variables),
            responseType: R.self
        )

        let isMutation = document.trimmingCharacters(in: .whitespacesAndNewlines).hasPrefix("mutation")
        let attempts = isMutation ? 1 : maxAttempts
        var lastError: Error?

        for attempt in 0..<attempts {
            do {
                return try await execute(request, isMutation: isMutation)
            } catch {
                lastError = error
                if attempt < attempts - 1 {
                    // 800ms * (attempt+1) 待って再試行
                    try? await Task.sleep(nanoseconds: UInt64(800_000_000) * UInt64(attempt + 1))
                }
            }
        }
        throw lastError ?? GraphQLClientError.emptyResponse
    }

    private static func execute<R: Decodable & Sendable>(
        _ request: GraphQLRequest<R>,
        isMutation: Bool
    ) async throws -> R {
        if isMutation {
            let result = try await Amplify.API.mutate(request: request)
            switch result {
            case .success(let data):
                return data
            case .failure(let error):
                throw GraphQLClientError.graphQL(error.errorDescription)
            }
        } else {
            let result = try await Amplify.API.query(request: request)
            switch result {
            case .success(let data):
                return data
            case .failure(let error):
                throw GraphQLClientError.graphQL(error.errorDescription)
            }
        }
    }

    /// GraphQL Subscription を開始する。
    ///
    /// 戻り値のシーケンスを `for try await` で消費し、`break` または `cancel()` で停止する。
    /// 接続状態は `.connection`、データ受信は `.data` として届く。
    static func subscribe<R: Decodable & Sendable>(
        apiName: String,
        document: String,
        variables: [String: Any?] = [:]
    ) -> AmplifyAsyncThrowingSequence<GraphQLSubscriptionEvent<R>> {
        let request = GraphQLRequest<R>(
            apiName: apiName,
            document: document,
            variables: cleanVariables(variables),
            responseType: R.self
        )
        return Amplify.API.subscribe(request: request)
    }

    /// nil / NSNull の値を取り除いて `[String: Any]` に変換する。
    private static func cleanVariables(_ variables: [String: Any?]) -> [String: Any] {
        var clean: [String: Any] = [:]
        for (key, value) in variables {
            if let value {
                clean[key] = value
            }
        }
        return clean
    }
}
