import SwiftUI

/// アカウント画面。Android 版 `AuthScreen.kt`（AuthScreen / ProfileScreen / SignInScreen）を移植。
/// ログイン済みならプロフィール、未ログインならサインイン/登録フォームを表示する。
/// 上部バー/タブはシェルが持つため、ここは本文のみ。
struct AccountView: View {
    let app: AppState

    var body: some View {
        Group {
            if app.username != nil {
                AccountProfileContent(app: app)
            } else {
                AccountSignInContent(app: app)
            }
        }
        .onAppear {
            // iOS にはシステムパスワードマネージャ連携が無いため、保留値があれば破棄する。
            app.clearPendingPasswordSave()
        }
        .task {
            // ログイン済みならプロフィール・統計・自分の旅程を読み込む。
            // 未ログイン時は loadProfile() 側が早期 return する。
            await app.loadProfile()
        }
    }
}

// MARK: - 個人ページ（ログイン済み）

private struct AccountProfileContent: View {
    let app: AppState

    private var sns: [(label: String, url: String)] { snsLinks(app.profile) }

    var body: some View {
        // ScrollView の縦コンテンツは横方向が画面幅を超えると中央寄せされ左右が切れる。
        // コンテナ幅で明示的にクランプして横はみ出しを防ぐ。
        GeometryReader { geo in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    ProfileHeader(app: app)

                    // 現在のポイント（Web版 point-info.tsx）
                    Text("保有ポイント: \(app.myPoints ?? 0)pt")
                        .font(.subheadline.weight(.bold))

                    if let error = app.profileError, !error.isEmpty {
                        ErrorText(message: error)
                    }

                    Text("基本情報")
                        .font(.headline.weight(.bold))

                    StatisticsGrid(statistics: app.statistics, busy: app.profileBusy)

                    VStack(spacing: 4) {
                        ProfileMenuRow(label: "プロフィール編集") { app.navigate(.profileEdit) }
                        ProfileMenuRow(label: "いいねした旅程") { app.navigate(.likedPlans) }
                        ProfileMenuRow(label: "コメントした旅程") { app.navigate(.commentedPlans) }
                        ProfileMenuRow(label: "設定") { app.navigate(.settings) }
                    }

                    if !sns.isEmpty {
                        Text("SNS")
                            .font(.headline.weight(.bold))
                        VStack(spacing: 4) {
                            ForEach(Array(sns.enumerated()), id: \.offset) { _, item in
                                Button {
                                    openURLString(item.url)
                                } label: {
                                    Text("\(item.label): \(item.url)")
                                        .font(.footnote)
                                        .foregroundStyle(Theme.brand)
                                        .lineLimit(1)
                                        .truncationMode(.middle)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    // 自分の旅程は非公開のものも含めて全て表示する（Web版個人ページと同じ）
                    Text("自分の旅程")
                        .font(.headline.weight(.bold))

                    Button {
                        app.navigate(.tripCreate)
                    } label: {
                        Text("新しい旅程を作成").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Theme.brand)

                    if app.profileBusy && app.myPlans.isEmpty {
                        LoadingRow()
                    } else if app.myPlans.isEmpty {
                        Text("旅程がまだありません。")
                            .font(.footnote)
                    } else {
                        VStack(spacing: 12) {
                            ForEach(app.myPlans) { plan in
                                PlanOverviewCard(app: app, plan: plan)
                            }
                        }
                    }

                    Button {
                        Task { await app.signOut() }
                    } label: {
                        Text("ログアウト").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .disabled(app.authBusy)

                    if let message = app.authMessage, !message.isEmpty {
                        Text(message)
                            .font(.subheadline)
                            .foregroundStyle(Theme.brand)
                    }
                }
                .padding(16)
                .frame(width: geo.size.width, alignment: .leading)
            }
            .refreshable {
                await app.loadProfile()
            }
        }
    }
}

private struct ProfileHeader: View {
    let app: AppState

    private var displayName: String {
        if let name = app.profile?.displayName?
            .trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty {
            return name
        }
        return app.username ?? ""
    }

    var body: some View {
        VStack(spacing: 8) {
            avatarFrame
            Text(displayName)
                .font(.title2.weight(.bold))
            if let intro = app.profile?.introduction?
                .trimmingCharacters(in: .whitespacesAndNewlines), !intro.isEmpty {
                Text(intro)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private var avatarFrame: some View {
        Group {
            if let urlString = app.avatarUrl, let url = URL(string: urlString) {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    ProgressView()
                }
            } else {
                Image(systemName: "person.fill")
                    .font(.system(size: 44))
                    .foregroundStyle(.secondary)
            }
        }
        .frame(width: 96, height: 96)
        .background(Color(uiColor: .secondarySystemBackground))
        .clipShape(Circle())
    }
}

private struct ProfileMenuRow: View {
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack {
                Text(label)
                    .font(.body)
                Spacer()
                Image(systemName: "chevron.right")
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
            .padding(.vertical, 12)
        }
        .buttonStyle(.plain)
    }
}

private struct StatisticsGrid: View {
    let statistics: UserStatistics?
    let busy: Bool

    var body: some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                StatCell(label: "旅程作成数", value: statistics?.createdTripPlansCount, busy: busy)
                StatCell(label: "コメント数", value: statistics?.commentsCount, busy: busy)
            }
            HStack(spacing: 8) {
                StatCell(label: "いいねされた回数", value: statistics?.likedTripPlansCount, busy: busy)
                StatCell(label: "引用された回数", value: statistics?.quotedTripPlansCount, busy: busy)
            }
        }
    }
}

private struct StatCell: View {
    let label: String
    let value: Int?
    let busy: Bool

    var body: some View {
        VStack(spacing: 4) {
            Text(label)
                .font(.caption2)
                .foregroundStyle(.secondary)
            if let value {
                Text("\(value)")
                    .font(.title2.weight(.bold))
            } else if busy {
                ProgressView()
            } else {
                Text("-")
                    .font(.title2)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(12)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

/// Web版 SNSLinks 相当。設定済みの外部リンクのみ返す。
private func snsLinks(_ profile: UserProfile?) -> [(label: String, url: String)] {
    guard let profile else { return [] }
    var out: [(label: String, url: String)] = []
    func add(_ label: String, _ url: String?) {
        if let url, !url.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            out.append((label, url))
        }
    }
    add("Twitter", profile.linkToTwitter)
    add("Facebook", profile.linkToFacebook)
    add("Instagram", profile.linkToInstagram)
    add("TikTok", profile.linkToTikTok)
    add("YouTube", profile.linkToYouTube)
    add("ニコニコ動画", profile.linkToNicoVideo)
    add("ホームページ", profile.linkToHomepage)
    return out
}

// MARK: - 未ログイン（サインイン / 登録 / パスワード再設定）

private struct AccountSignInContent: View {
    let app: AppState

    @State private var user = ""
    @State private var password = ""
    @State private var email = ""
    @State private var code = ""
    @State private var newPassword = ""
    @State private var showReset = false
    /// 新規登録時の利用規約同意（App Store 1.2: 不適切な投稿を許容しない規約への同意）
    @State private var agreeTerms = false

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("tripqot アカウント")
                        .font(.title2.weight(.bold))
                    Text("ログインすると旅程の作成・編集や掲示板への投稿ができます。新規の方はメールアドレスを入力して「新規登録」を押してください。")
                        .font(.footnote)

                    TextField("ユーザー名", text: $user)
                        .textFieldStyle(.roundedBorder)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)

                    SecureFieldRow(label: "パスワード", text: $password)

                    Text("パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください。")
                        .font(.caption2)
                        .foregroundStyle(.secondary)

                    // メール欄は新規登録用。
                    TextField("メールアドレス（新規登録時・必須）", text: $email)
                        .textFieldStyle(.roundedBorder)
                        .keyboardType(.emailAddress)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)

                    if !showReset, let message = app.authMessage, !message.isEmpty {
                        Text(message)
                            .font(.subheadline)
                            .foregroundStyle(.red)
                    }

                    Button {
                        Task { await app.signIn(user: user, password: password) }
                    } label: {
                        if app.authBusy {
                            HStack(spacing: 8) {
                                ProgressView().tint(.white)
                                Text("処理中…")
                            }
                            .frame(maxWidth: .infinity)
                        } else {
                            Text("ログイン").frame(maxWidth: .infinity)
                        }
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Theme.brand)
                    .disabled(app.authBusy)

                    Toggle(isOn: $agreeTerms) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("利用規約に同意し、不適切な投稿（誹謗中傷・わいせつ・暴力・スパム等）を行いません（新規登録時・必須）")
                                .font(.caption)
                            Link("利用規約を読む", destination: URL(string: "https://tripqot.com/terms")!)
                                .font(.caption)
                        }
                    }
                    .toggleStyle(.switch)

                    Button {
                        Task { await app.signUp(user: user, password: password, email: email) }
                    } label: {
                        Text("新規登録").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .disabled(app.authBusy || !agreeTerms)

                    if app.needConfirm && !showReset {
                        TextField("確認コード", text: $code)
                            .textFieldStyle(.roundedBorder)
                            .autocorrectionDisabled()
                            .textInputAutocapitalization(.never)
                        Button {
                            Task { await app.confirmSignUp(user: user, code: code, password: password) }
                        } label: {
                            Text("確認する").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Theme.brand)
                        .disabled(app.authBusy)
                    }

                    // ---- パスワード再設定（Web版 reset-password.tsx） ----
                    Button {
                        showReset.toggle()
                        app.clearPasswordReset()
                    } label: {
                        Text(showReset ? "パスワード再設定を閉じる" : "パスワードをお忘れですか")
                            .foregroundStyle(Theme.brand)
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.plain)
                    .disabled(app.authBusy)

                    if showReset {
                        Text("パスワード再設定")
                            .font(.headline.weight(.bold))

                        if !app.needConfirm {
                            Text("登録したユーザー名を入力してください。確認コードをメールで送信します。")
                                .font(.footnote)
                            Button {
                                Task { await app.requestPasswordReset(userInput: user) }
                            } label: {
                                Text(app.authBusy ? "送信中…" : "確認コードを送信")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Theme.brand)
                            .disabled(app.authBusy)
                        } else {
                            TextField("確認コード", text: $code)
                                .textFieldStyle(.roundedBorder)
                                .autocorrectionDisabled()
                                .textInputAutocapitalization(.never)
                            SecureFieldRow(label: "新しいパスワード", text: $newPassword)
                            Text("パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください。")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                            Button {
                                Task {
                                    await app.confirmPasswordReset(
                                        userInput: user,
                                        code: code,
                                        newPassword: newPassword
                                    )
                                }
                            } label: {
                                Text(app.authBusy ? "変更中…" : "パスワードを変更")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Theme.brand)
                            .disabled(app.authBusy)
                        }

                        if let message = app.authMessage, !message.isEmpty {
                            Text(message)
                                .font(.subheadline)
                                .foregroundStyle(Theme.brand)
                        }
                    }
                }
                .padding(16)
                .frame(width: geo.size.width, alignment: .leading)
            }
        }
    }
}

/// パスワード入力欄（マスク/表示の切り替え付き）。
private struct SecureFieldRow: View {
    let label: String
    @Binding var text: String
    @State private var revealed = false

    var body: some View {
        HStack(spacing: 8) {
            Group {
                if revealed {
                    TextField(label, text: $text)
                } else {
                    SecureField(label, text: $text)
                }
            }
            .textFieldStyle(.roundedBorder)
            .autocorrectionDisabled()
            .textInputAutocapitalization(.never)

            Button {
                revealed.toggle()
            } label: {
                Image(systemName: revealed ? "eye.slash" : "eye")
                    .foregroundStyle(.secondary)
            }
        }
    }
}

#Preview {
    AccountView(app: AppState.shared)
}
