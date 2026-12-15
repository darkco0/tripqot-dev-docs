import SwiftUI

/// ユーザページ（他人・自分のプロフィール）。
/// Android 版 `ui/UserPageScreen.kt` の `UserPageScreen` を SwiftUI へ移植したもの。
///
/// 本体のみを描画する（上部バー / 下部タブはシェル `RootView` が持つ）。
struct UserPageView: View {
    let app: AppState
    let username: String

    @State private var reportTarget: ReportTarget?
    @State private var blockTarget: BlockTarget?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if app.userPageBusy {
                    LoadingRow(text: "ユーザー情報を読み込み中…")
                }
                ErrorText(message: app.userPageError)

                if let user = app.userPageUser, app.isBlocked(username) {
                    BlockedNoticeView(app: app, username: username, label: user.displayName)
                } else if let user = app.userPageUser {
                    UserPageHeader(app: app, user: user)

                    if let links = userSnsLinks(user) {
                        Text(links)
                            .font(.footnote)
                    }

                    // 他人のページ: 通報・ブロック（App Store 1.2）
                    if app.canModerateUser(username) && !app.isAdmin {
                        ModerationLinks(
                            onReport: {
                                let name = user.displayName.flatMap { $0.isEmpty ? nil : $0 } ?? username
                                reportTarget = ReportTarget(
                                    kind: .user,
                                    title: name,
                                    ownerUsername: username,
                                    ownerLabel: user.displayName,
                                    excerpt: user.introduction
                                )
                            },
                            onBlock: { blockTarget = BlockTarget(username: username, label: user.displayName) }
                        )
                    }

                    UserPageStatisticsCard(statistics: app.userPageStatistics)

                    Text("公開旅程")
                        .font(.subheadline.weight(.bold))

                    if app.userPagePlans.isEmpty {
                        Text("公開している旅程はありません。")
                            .font(.footnote)
                    }

                    ForEach(app.visiblePlans(app.userPagePlans)) { plan in
                        PlanOverviewCard(app: app, plan: plan)
                    }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        // 先頭で下に引っ張ると最新の状態に更新する(表示中の内容は保持する)
        .refreshable {
            app.openUserPage(username: username, clear: false)
        }
        .task(id: username) {
            app.openUserPage(username: username)
        }
        .moderationPresenters(app: app, report: $reportTarget, block: $blockTarget)
    }
}

// MARK: - ヘッダー（アイコン + 表示名 + 自己紹介）

private struct UserPageHeader: View {
    let app: AppState
    let user: UserProfile

    private var displayName: String {
        if let name = user.displayName?.trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty {
            return name
        }
        return user.username ?? ""
    }

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            if user.hasProfileImage == true {
                S3ImageView(
                    app: app,
                    key: "profile",
                    identityID: user.identityID,
                    contentDescription: user.username,
                )
                .frame(width: 64, height: 64)
                .clipShape(Circle())
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(displayName)
                    .font(.title3.weight(.bold))

                if let intro = user.introduction?.trimmingCharacters(in: .whitespacesAndNewlines), !intro.isEmpty {
                    Text(intro)
                        .font(.footnote)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - 統計情報カード

private struct UserPageStatisticsCard: View {
    let statistics: UserStatistics?

    var body: some View {
        if let statistics {
            VStack(alignment: .leading, spacing: 4) {
                Text("統計情報")
                    .font(.subheadline.weight(.bold))
                StatRow(label: "作成した旅程", value: statistics.createdTripPlansCount)
                StatRow(label: "宿泊数", value: statistics.stayedNightsCount)
                StatRow(label: "いいねした旅程", value: statistics.likedTripPlansCount)
                StatRow(label: "引用した旅程", value: statistics.quotedTripPlansCount)
                StatRow(label: "コメント数", value: statistics.commentsCount)
                StatRow(label: "獲得ポイント", value: statistics.gainedTotalPoints)
                Divider()
                    .padding(.vertical, 4)
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Theme.surfaceLight)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }
}

private struct StatRow: View {
    let label: String
    let value: Int?

    var body: some View {
        HStack {
            Text(label)
                .font(.footnote)
            Spacer()
            Text("\(value ?? 0)")
                .font(.footnote)
        }
        .frame(maxWidth: .infinity)
    }
}

/// 設定されている外部SNSリンクを1行にまとめる(未設定なら nil)。
private func userSnsLinks(_ user: UserProfile) -> String? {
    var links: [String] = []
    func add(_ label: String, _ value: String?) {
        if let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            links.append("\(label): \(value)")
        }
    }
    add("X", user.linkToTwitter)
    add("Facebook", user.linkToFacebook)
    add("Instagram", user.linkToInstagram)
    add("TikTok", user.linkToTikTok)
    add("YouTube", user.linkToYouTube)
    add("ニコ動", user.linkToNicoVideo)
    add("HP", user.linkToHomepage)
    return links.isEmpty ? nil : links.joined(separator: "\n")
}

#Preview {
    UserPageView(app: AppState.shared, username: "user")
}
