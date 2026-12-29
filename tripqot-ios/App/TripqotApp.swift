import SwiftUI
import FirebaseCore
import Amplify
import AWSCognitoAuthPlugin
import AWSS3StoragePlugin
import AWSAPIPlugin

@main
struct TripqotApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        // Firebase（Google Analytics による利用状況トラッキング）をアプリ起動時に初期化する。
        // 設定は App/GoogleService-Info.plist をバンドルから読み込む。
        FirebaseApp.configure()
        configureAmplify()
    }

    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }

    /// AWS Amplify（Cognito 認証 + S3 ストレージ + AppSync GraphQL API）を初期化する。
    /// 設定は Resources/amplifyconfiguration.json を読み込む。
    private func configureAmplify() {
        do {
            try Amplify.add(plugin: AWSCognitoAuthPlugin())
            try Amplify.add(plugin: AWSS3StoragePlugin())
            try Amplify.add(plugin: AWSAPIPlugin())
            try Amplify.configure()
        } catch {
            print("Amplify の初期化に失敗しました: \(error)")
        }
    }
}
