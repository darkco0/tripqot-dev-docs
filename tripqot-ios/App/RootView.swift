import SwiftUI

/// アプリのルートビュー。Android 版 `MainActivity.kt` の `TripqotApp` に対応する。
/// 上部バー / 本文 / 下部タブを 1 つのシェルで構成し、`AppState.route` で本文を切り替える。
struct RootView: View {
    @State private var app = AppState.shared

    var body: some View {
        Group {
            if !app.authChecked {
                // 起動時の認証状態を判定中。未判定のうちにログイン画面を出すと
                // ログイン済みユーザーにも一瞬ちらつくため、待機表示を出す。
                ZStack {
                    Theme.backgroundLight.ignoresSafeArea()
                    ProgressView()
                }
            } else if app.username == nil {
                // 未ログイン時は上部バー・下部タブを出さず、ログイン画面のみを表示する。
                AccountView(app: app)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                VStack(spacing: 0) {
                    TopBar(app: app)
                    ContentHost(app: app)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    if app.route.isTab {
                        BottomTabs(app: app)
                    }
                }
            }
        }
        .background(Theme.backgroundLight)
        // 本アプリの配色はライト固定（Theme.backgroundLight / surfaceLight を各所で使用）。
        // 端末がダークモードの時に Color.primary/.secondary 等が白系になり
        // 背景と同化して読めなくなるため、アプリ全体をライト表示に固定する。
        .preferredColorScheme(.light)
        .overlay(alignment: .bottom) {
            if let message = app.authMessage {
                SnackbarView(message: message)
                    .padding(.bottom, 24)
                    .onTapGesture { app.clearAuthMessage() }
                    .task(id: message) {
                        try? await Task.sleep(nanoseconds: 3_500_000_000)
                        app.clearAuthMessage()
                    }
            }
        }
    }
}

// MARK: - 上部バー

private struct TopBar: View {
    let app: AppState

    var body: some View {
        HStack {
            if app.route.isTab {
                Spacer()
                Text("tripqot")
                    .font(.title2.bold())
                    .foregroundStyle(Theme.brand)
                Spacer()
            } else {
                Button {
                    app.goBack()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.body.weight(.semibold))
                }
                .disabled(!app.canGoBack)
                // UI テスト（審査提出用の操作録画）が戻るボタンを特定できるようにする。
                .accessibilityIdentifier("backButton")
                Text(app.route.title ?? "tripqot")
                    .font(.headline)
                    .lineLimit(1)
                Spacer()
            }
            if app.route.isTab && app.username != nil {
                Button {
                    app.navigate(.notifications)
                } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(systemName: "bell")
                            .font(.title3)
                        if app.hasUnreadNotifications {
                            // Android 版の Badge(size 12dp) に合わせて大きめの赤丸にする。
                            // 白い縁取りを付けて視認性を高める。
                            Circle()
                                .fill(Color.red)
                                .frame(width: 12, height: 12)
                                .overlay(
                                    Circle().stroke(Theme.surfaceLight, lineWidth: 2)
                                )
                                .offset(x: 5, y: -5)
                        }
                    }
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity)
        .background(Theme.surfaceLight)
    }
}

// MARK: - 下部タブ

private struct BottomTabs: View {
    let app: AppState

    var body: some View {
        HStack {
            TabButton(app: app, route: .home, systemImage: "house", label: t("tab_home"))
            TabButton(app: app, route: .bbs, systemImage: "bubble.left.and.bubble.right", label: t("tab_bbs"))
            TabButton(app: app, route: .account, systemImage: "person", label: t("tab_account"))
        }
        .padding(.top, 6)
        .padding(.bottom, 2)
        .background(Theme.surfaceLight)
    }
}

private struct TabButton: View {
    let app: AppState
    let route: AppRoute
    let systemImage: String
    let label: String

    private var selected: Bool { app.route == route }

    var body: some View {
        Button {
            app.selectTab(route)
        } label: {
            VStack(spacing: 2) {
                Image(systemName: systemImage)
                    .font(.system(size: 20))
                Text(label)
                    .font(.caption2)
            }
            .frame(maxWidth: .infinity)
            .foregroundStyle(selected ? Theme.brand : Color.secondary)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 本文ホスト

private struct ContentHost: View {
    let app: AppState

    var body: some View {
        switch app.route {
        case .home:
            HomeView(app: app)
        case .bbs:
            BbsHomeView(app: app)
        case .account:
            AccountView(app: app)
        case .notifications:
            NotificationsView(app: app)
        case .tripCreate:
            TripCreateView(app: app)
        case .bbsChannel(let channelId, let channelName):
            BbsChannelView(app: app, channelId: channelId, channelName: channelName)
        case .bbsTopic(let channelId, let ownername, let topicId, let topicTitle):
            BbsTopicView(app: app, channelId: channelId, ownername: ownername, topicId: topicId, topicTitle: topicTitle)
        case .tripDetail(let username, let tripPlanID, let accessCode):
            TripDetailView(app: app, username: username, planId: tripPlanID, accessCode: accessCode)
        case .tripEdit(let username, let tripPlanID):
            TripEditView(app: app, username: username, planId: tripPlanID)
        case .aiChat:
            AiChatView(app: app)
        case .userPage(let username):
            UserPageView(app: app, username: username)
        case .likedPlans:
            LikedPlansView(app: app)
        case .commentedPlans:
            CommentedPlansView(app: app)
        case .profileEdit:
            ProfileEditView(app: app)
        case .settings:
            SettingsView(app: app)
        case .notices:
            NoticesView(app: app)
        case .featureRequest:
            FeatureRequestView(app: app)
        case .withdrawal:
            WithdrawalView(app: app)
        }
    }
}

// MARK: - スナックバー

private struct SnackbarView: View {
    let message: String

    var body: some View {
        Text(message)
            .font(.footnote)
            .foregroundStyle(.white)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .background(Color(white: 0.15))
            .clipShape(RoundedRectangle(cornerRadius: 10))
            .padding(.horizontal, 24)
            .transition(.opacity)
    }
}

#Preview {
    RootView()
}
