import Foundation
import Amplify
import AWSCognitoAuthPlugin

/// 認証状態を保持する ViewModel。Cognito セッションの監視を担当する。
@MainActor
final class AuthViewModel: ObservableObject {
    @Published private(set) var isSignedIn = false

    /// 現在の Cognito セッション状態を取得して更新する。
    func refreshSession() async {
        do {
            let session = try await Amplify.Auth.fetchAuthSession()
            isSignedIn = session.isSignedIn
        } catch {
            isSignedIn = false
        }
    }
}
