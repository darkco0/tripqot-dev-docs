import SwiftUI

// Android 版 `ui/SettingsScreens.kt` を SwiftUI へ移植したもの。
// 設定 / 運営からのお知らせ / 機能のご要望 / 退会 の 4 画面をまとめる。
// 上部バー・下部タブはシェル `RootView` が持つため、ここは本文のみを描画する。

// MARK: - 対応言語（Web版 i18n のロケール）

/// 対応言語の 1 件（code は Web版 i18n のロケール）。
private struct LanguageOption: Identifiable {
    let code: String
    let label: String
    var id: String { code }
}

/// 対応言語の一覧（Android `LANGUAGES` 相当）。
private let languageOptions: [LanguageOption] = [
    LanguageOption(code: "ja", label: "日本語"),
    LanguageOption(code: "en", label: "English"),
    LanguageOption(code: "zh-CN", label: "简体中文"),
    LanguageOption(code: "zh-TW", label: "繁體中文"),
    LanguageOption(code: "ko", label: "한국어"),
]

// ------------------------------------------------------------------ 設定

/// 設定画面。Android 版 `SettingsScreen` を移植。
struct SettingsView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // ---- 言語 ----
                Text("言語")
                    .font(.headline.weight(.bold))

                HStack(spacing: 8) {
                    ForEach(Array(languageOptions.prefix(3))) { option in
                        languageChip(option)
                    }
                }
                HStack(spacing: 8) {
                    ForEach(Array(languageOptions.dropFirst(3))) { option in
                        languageChip(option)
                    }
                }

                Divider()

                // ---- アカウント ----
                Text("アカウント")
                    .font(.headline.weight(.bold))

                // 現在のポイント（Web版 point-info.tsx）
                HStack {
                    Text("保有ポイント")
                    Spacer()
                    Text("\(app.myPoints ?? 0)pt")
                        .font(.body.weight(.bold))
                }
                .padding(.vertical, 8)

                SettingRow(label: "プロフィール編集") { app.navigate(.profileEdit) }
                SettingRow(label: "いいねした旅程") { app.navigate(.likedPlans) }
                SettingRow(label: "コメントした旅程") { app.navigate(.commentedPlans) }

                HStack {
                    Text("未読マークを表示する")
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
                    Text("メールマガジンを配信しない")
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
                Text("サポート")
                    .font(.headline.weight(.bold))

                SettingRow(label: "運営からのお知らせ") { app.navigate(.notices) }
                SettingRow(label: "機能のご要望") { app.navigate(.featureRequest) }
                SettingRow(label: "ブロック中のユーザー") { app.navigate(.blockedUsers) }
                SettingRow(label: "アカウント削除（退会）") { app.navigate(.withdrawal) }

                Divider()

                Button {
                    Task { await app.signOut() }
                } label: {
                    Text("ログアウト").frame(maxWidth: .infinity)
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
struct NoticesView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                if app.noticesBusy && app.notices.isEmpty {
                    LoadingRow(text: "読み込み中…")
                }
                ErrorText(message: app.noticesError)

                if !app.noticesBusy && app.notices.isEmpty && app.noticesError == nil {
                    Text("お知らせはありません。")
                        .font(.footnote)
                }

                ForEach(app.notices) { notice in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(noticeTitle(notice))
                            .font(.headline.weight(.bold))
                        if let notifyOn = notice.notifyOn {
                            Text(notifyOn)
                                .font(.caption2)
                        }
                        if let body = noticeBody(notice), !body.isBlank {
                            MarkdownText(text: body)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(Theme.surfaceLight)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .task {
            // LaunchedEffect(Unit) { vm.loadNotices() }
            await app.loadNotices()
        }
    }

    /// 表示タイトル（翻訳があれば優先）。
    private func noticeTitle(_ notice: TranslatedNtfFromMng) -> String {
        if let translated = notice.translatedTitle, !translated.isBlank {
            return translated
        }
        return notice.title ?? ""
    }

    /// 本文（翻訳があれば優先し、無ければ原文を連結）。
    private func noticeBody(_ notice: TranslatedNtfFromMng) -> String? {
        if let translated = notice.translatedBody, !translated.isEmpty {
            return translated.joined(separator: "\n")
        }
        if let bodies = notice.bodies {
            return bodies.joined(separator: "\n")
        }
        return nil
    }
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
                Text("tripqot への機能のご要望をお送りください。")
                    .font(.body)

                TextField("件名", text: $subject)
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
                            Text("詳細")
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
                        Text("送信").frame(maxWidth: .infinity)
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
                Text("アカウントを削除（退会）すると、アカウントと作成した旅程・コメント・掲示板投稿などのデータが削除されます。申請後はログアウトされ、運営が削除処理を行います。")
                    .font(.body)
                    .foregroundStyle(.red)

                Button {
                    confirming = true
                } label: {
                    Text("退会する").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(.red)
                .disabled(app.withdrawalBusy)
                .alert("本当に退会しますか？この操作は取り消せません。", isPresented: $confirming) {
                    Button("キャンセル", role: .cancel) {}
                    Button("退会を申請", role: .destructive) {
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

// MARK: - 文字列補助

private extension String {
    /// nil または空白のみでないかどうか（Kotlin の `isNotBlank()` 相当）。
    var isBlank: Bool {
        trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

#Preview {
    SettingsView(app: AppState.shared)
}
