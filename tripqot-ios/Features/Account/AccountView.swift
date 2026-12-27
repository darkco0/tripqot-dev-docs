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
        // UserPageView と同じ構成（ScrollView + maxWidth で全幅・中央寄せ）に揃える。
        // GeometryReader で内容幅を固定すると横位置がずれて見えるため使わない。
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                ProfileHeader(app: app)

                // 現在のポイント（Web版 point-info.tsx）
                Text(t("account_points", app.myPoints ?? 0))
                    .font(.subheadline.weight(.bold))

                if let error = app.profileError, !error.isEmpty {
                    ErrorText(message: error)
                }

                Text(t("account_basic_info"))
                    .font(.headline.weight(.bold))

                StatisticsGrid(statistics: app.statistics, busy: app.profileBusy)

                VStack(spacing: 4) {
                    ProfileMenuRow(label: t("title_profile_edit")) { app.navigate(.profileEdit) }
                    ProfileMenuRow(label: t("title_liked")) { app.navigate(.likedPlans) }
                    ProfileMenuRow(label: t("title_commented")) { app.navigate(.commentedPlans) }
                    ProfileMenuRow(label: t("title_settings")) { app.navigate(.settings) }
                }

                if !sns.isEmpty {
                    Text(t("account_sns"))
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
                Text(t("account_my_trips"))
                    .font(.headline.weight(.bold))

                Button {
                    app.navigate(.tripCreate)
                } label: {
                    Text(t("home_create_trip")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)

                if app.profileBusy && app.myPlans.isEmpty {
                    LoadingRow()
                } else if app.myPlans.isEmpty {
                    Text(t("account_my_empty"))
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
                    Text(t("settings_logout")).frame(maxWidth: .infinity)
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
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .refreshable {
            await app.loadProfile()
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
                StatCell(label: t("stat_created"), value: statistics?.createdTripPlansCount, busy: busy)
                StatCell(label: t("stat_comments"), value: statistics?.commentsCount, busy: busy)
            }
            HStack(spacing: 8) {
                StatCell(label: t("stat_liked"), value: statistics?.likedTripPlansCount, busy: busy)
                StatCell(label: t("stat_quoted"), value: statistics?.quotedTripPlansCount, busy: busy)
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
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // 未ログイン時のログイン画面にも言語選択を出す（未設定時は既定で英語）。
                // 選んだ言語は配下の文言へ即反映され、ログイン成功時にユーザー設定へ同期される。
                Text(t("settings_language"))
                    .font(.headline.weight(.bold))
                LanguageChipsView(app: app)

                Text(t("signin_title"))
                    .font(.title2.weight(.bold))
                Text(t("signin_intro"))
                    .font(.footnote)

                TextField(t("signin_username"), text: $user)
                    .textFieldStyle(.roundedBorder)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)

                Text(t("signin_username_hint"))
                    .font(.caption2)
                    .foregroundStyle(.secondary)

                SecureFieldRow(label: t("signin_password"), text: $password)

                Text(t("signin_password_hint"))
                    .font(.caption2)
                    .foregroundStyle(.secondary)

                // メール欄は新規登録用。
                TextField(t("signin_email"), text: $email)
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
                            Text(t("common_processing"))
                        }
                        .frame(maxWidth: .infinity)
                    } else {
                        Text(t("signin_login")).frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)
                .disabled(app.authBusy)

                Toggle(isOn: $agreeTerms) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(t("signin_terms_agree"))
                            .font(.caption)
                        Link(t("signin_terms_read"), destination: URL(string: "https://tripqot.com/terms")!)
                            .font(.caption)
                    }
                }
                .toggleStyle(.switch)

                Button {
                    Task { await app.signUp(user: user, password: password, email: email) }
                } label: {
                    Text(t("signin_signup")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .disabled(app.authBusy || !agreeTerms)

                if app.needConfirm && !showReset {
                    TextField(t("signin_code"), text: $code)
                        .textFieldStyle(.roundedBorder)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    Button {
                        Task { await app.confirmSignUp(user: user, code: code, password: password) }
                    } label: {
                        Text(t("signin_confirm")).frame(maxWidth: .infinity)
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
                    Text(showReset ? t("signin_reset_close") : t("signin_forgot"))
                        .foregroundStyle(Theme.brand)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.plain)
                .disabled(app.authBusy)

                if showReset {
                    Text(t("signin_reset_title"))
                        .font(.headline.weight(.bold))

                    if !app.needConfirm {
                        Text(t("signin_reset_intro"))
                            .font(.footnote)
                        Button {
                            Task { await app.requestPasswordReset(userInput: user) }
                        } label: {
                            Text(app.authBusy ? t("common_sending") : t("signin_send_code"))
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Theme.brand)
                        .disabled(app.authBusy)
                    } else {
                        TextField(t("signin_code"), text: $code)
                            .textFieldStyle(.roundedBorder)
                            .autocorrectionDisabled()
                            .textInputAutocapitalization(.never)
                        SecureFieldRow(label: t("signin_new_password"), text: $newPassword)
                        Text(t("signin_password_hint"))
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
                            Text(app.authBusy ? t("common_changing") : t("signin_change_password"))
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
            .frame(maxWidth: .infinity, alignment: .leading)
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
