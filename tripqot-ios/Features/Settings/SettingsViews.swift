import SwiftUI

// Android 版 `ui/SettingsScreens.kt` を SwiftUI へ移植したもの。
// 設定 / 運営からのお知らせ / 機能のご要望 / 退会 の 4 画面をまとめる。
// 上部バー・下部タブはシェル `RootView` が持つため、ここは本文のみを描画する。

// MARK: - 対応言語（Web版 i18n のロケール）

/// 対応言語の 1 件（code は Web版 i18n のロケール）。
struct LanguageOption: Identifiable {
    let code: String
    let label: String
    var id: String { code }
}

/// 対応言語の一覧（Android `APP_LANGUAGES` 相当）。
let languageOptions: [LanguageOption] = [
    LanguageOption(code: "ja", label: "日本語"),
    LanguageOption(code: "en", label: "English"),
    LanguageOption(code: "zh-CN", label: "简体中文"),
    LanguageOption(code: "zh-TW", label: "繁體中文"),
    LanguageOption(code: "ko", label: "한국어"),
    LanguageOption(code: "es", label: "Español"),
]

/// 言語選択チップの並び。設定画面とログイン画面で共用する。
struct LanguageChipsView: View {
    let app: AppState

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                ForEach(Array(languageOptions.prefix(3))) { languageChip($0) }
            }
            HStack(spacing: 8) {
                ForEach(Array(languageOptions.dropFirst(3))) { languageChip($0) }
            }
        }
    }

    /// FilterChip 相当（選択状態の言語チップ）。
    @ViewBuilder
    private func languageChip(_ option: LanguageOption) -> some View {
        let selected = app.appLanguage == option.code
        Button {
            app.changeAppLanguage(code: option.code)
        } label: {
            Text(option.label)
                .font(.footnote)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(selected ? Theme.primaryContainerLight : Theme.surfaceLight)
                .foregroundStyle(selected ? Theme.brand : Color.primary)
                .clipShape(Capsule())
                .overlay(
                    Capsule().stroke(selected ? Theme.brand : Color.gray.opacity(0.35), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }
}

// ------------------------------------------------------------------ 設定

/// 設定画面。Android 版 `SettingsScreen` を移植。
struct SettingsView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // ---- 言語 ----
                Text(t("settings_language"))
                    .font(.headline.weight(.bold))

                LanguageChipsView(app: app)

                Divider()

                // ---- アカウント ----
                Text(t("settings_account"))
                    .font(.headline.weight(.bold))

                // 現在のポイント（Web版 point-info.tsx）
                HStack {
                    Text(t("settings_points"))
                    Spacer()
                    Text("\(app.myPoints ?? 0)pt")
                        .font(.body.weight(.bold))
                }
                .padding(.vertical, 8)

                SettingRow(label: t("title_profile_edit")) { app.navigate(.profileEdit) }
                SettingRow(label: t("title_liked")) { app.navigate(.likedPlans) }
                SettingRow(label: t("title_commented")) { app.navigate(.commentedPlans) }

                HStack {
                    Text(t("settings_show_unread"))
                    Spacer()
                    Toggle("", isOn: Binding(
                        get: { app.profile?.isDisplayUnreadMark != false },
                        set: { value in Task { await app.setDisplayUnreadMark(enabled: value) } },
                    ))
                    .labelsHidden()
                }
                .padding(.vertical, 8)

                // メールマガジン配信の拒否（Web版 edit-magazine.tsx:「配信を拒否」）
                HStack {
                    Text(t("settings_no_magazine"))
                    Spacer()
                    Toggle("", isOn: Binding(
                        get: { app.profile?.noMagazine == true },
                        set: { value in Task { await app.setNoMagazine(refuse: value) } },
                    ))
                    .labelsHidden()
                }
                .padding(.vertical, 8)

                Divider()

                // ---- サポート ----
                Text(t("settings_support"))
                    .font(.headline.weight(.bold))

                SettingRow(label: t("title_notices")) { app.navigate(.notices) }
                SettingRow(label: t("title_feature_request")) { app.navigate(.featureRequest) }
                SettingRow(label: t("title_withdrawal")) { app.navigate(.withdrawal) }

                Divider()

                Button {
                    Task { await app.signOut() }
                } label: {
                    Text(t("settings_logout")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .disabled(app.authBusy)
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .task {
            // LaunchedEffect(Unit) { if (vm.profile == null) vm.loadProfile() }
            if app.profile == nil {
                await app.loadProfile()
            }
        }
    }
}

/// 設定の 1 行（タップで遷移）。Android `SettingRow` 相当。
private struct SettingRow: View {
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
            .padding(.vertical, 14)
        }
        .buttonStyle(.plain)
    }
}

// ------------------------------------------------------------ 運営からのお知らせ

/// 運営からのお知らせ一覧。Android 版 `NoticesScreen` を移植。
/// 掲示板(BBS)の「お知らせ」チャンネルのトピックを表示する（admin のみ投稿可）。
struct NoticesView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                if app.announceBusy && app.announceTopics.isEmpty {
                    LoadingRow(text: t("common_loading"))
                }
                ErrorText(message: app.announceError)

                if !app.announceBusy && app.announceTopics.isEmpty && app.announceError == nil {
                    Text(t("notices_empty"))
                        .font(.footnote)
                }

                ForEach(app.announceTopics) { topic in
                    Button {
                        app.navigate(.bbsTopic(
                            channelId: AppState.cnlAnnounce,
                            ownername: topic.ownername ?? "",
                            topicId: topic.topicId ?? "",
                            topicTitle: topic.topic ?? ""
                        ))
                    } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(topicTitle(topic))
                                .font(.headline.weight(.bold))
                                .foregroundStyle(Color.primary)
                            let date = announceFormatDateMdhs(topic.lastPostedOn)
                            if !date.isEmpty {
                                Text(date)
                                    .font(.caption2)
                                    .foregroundStyle(Color.secondary)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(Theme.surfaceLight)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .task {
            // LaunchedEffect(Unit) { vm.loadAnnounceTopics() }
            await app.loadAnnounceTopics()
        }
    }

    /// 表示タイトル（無題ならプレースホルダ）。
    private func topicTitle(_ topic: BbsTopic) -> String {
        if let name = topic.topic, !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return name
        }
        return t("bbs_untitled")
    }
}

/// AWSDateTime(ISO8601) を Web版 formatDateMdhs と同じ形式で整形する。
/// 同年は "mon/d h:min"、跨年は "y/mon/d h:min"。
private func announceFormatDateMdhs(_ value: String?) -> String {
    guard let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return "" }
    let withFractional = ISO8601DateFormatter()
    withFractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
    let plain = ISO8601DateFormatter()
    plain.formatOptions = [.withInternetDateTime]
    guard let date = withFractional.date(from: value) ?? plain.date(from: value) else { return "" }
    let cal = Calendar.current
    let y = cal.component(.year, from: date)
    let mon = cal.component(.month, from: date)
    let d = cal.component(.day, from: date)
    let h = cal.component(.hour, from: date)
    let min = cal.component(.minute, from: date)
    let prefix = y == cal.component(.year, from: Date()) ? "" : "\(y)/"
    return "\(prefix)\(mon)/\(d) \(h):" + String(format: "%02d", min)
}

// ---------------------------------------------------------------- 機能のご要望

/// 機能のご要望フォーム。Android 版 `FeatureRequestScreen` を移植。
struct FeatureRequestView: View {
    let app: AppState

    @State private var subject = ""
    @State private var detail = ""

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text(t("feature_request_hint"))
                    .font(.body)

                TextField(t("feature_request_subject"), text: $subject)
                    .textFieldStyle(.roundedBorder)

                TextEditor(text: $detail)
                    .frame(minHeight: 120)
                    .padding(4)
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(Color.gray.opacity(0.35), lineWidth: 1)
                    )
                    .overlay(alignment: .topLeading) {
                        if detail.isEmpty {
                            Text(t("feature_request_detail"))
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 12)
                                .allowsHitTesting(false)
                        }
                    }

                Button {
                    Task { await app.sendFeatureRequest(abstract: subject, detail: detail) }
                } label: {
                    if app.featureRequestBusy {
                        ProgressView().frame(maxWidth: .infinity)
                    } else {
                        Text(t("common_send")).frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)
                .disabled(app.featureRequestBusy)

                if let message = app.featureRequestMessage {
                    Text(message)
                        .font(.body)
                        .foregroundStyle(Theme.brand)
                        .onTapGesture { app.clearFeatureRequestMessage() }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// ---------------------------------------------------------------------- 退会

/// 退会リクエスト画面。Android 版 `WithdrawalScreen` を移植。
struct WithdrawalView: View {
    let app: AppState

    @State private var confirming = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text(t("withdrawal_warning"))
                    .font(.body)
                    .foregroundStyle(.red)

                Button {
                    confirming = true
                } label: {
                    Text(t("withdrawal_do")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(.red)
                .disabled(app.withdrawalBusy)
                .alert(t("withdrawal_confirm"), isPresented: $confirming) {
                    Button(t("common_cancel"), role: .cancel) {}
                    Button(t("withdrawal_submit"), role: .destructive) {
                        Task { await app.requestWithdrawal() }
                    }
                }

                if let message = app.withdrawalMessage {
                    Text(message)
                        .font(.body)
                        .foregroundStyle(Theme.brand)
                        .onTapGesture { app.clearWithdrawalMessage() }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// MARK: - プレビュー

#Preview {
    SettingsView(app: AppState.shared)
}
