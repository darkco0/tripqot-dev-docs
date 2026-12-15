import SwiftUI

/// 通報・ブロックの共通 UI（Android 版 `ui/ModerationUi.kt` と同じ構成）。

// MARK: - 通報シート

/// 通報シート。理由・詳細を入力して運営へ送る。
/// 投稿者が特定できる場合は「このユーザーをブロックする」を同時に選べる。
struct ReportSheet: View {
    let app: AppState
    let target: ReportTarget
    let onClose: () -> Void

    @State private var reason = reportReasons[0]
    @State private var detail = ""
    @State private var alsoBlock = false
    @State private var error: String?

    private var canBlock: Bool {
        target.kind != .user && app.canModerateUser(target.ownerUsername)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    if app.username == nil {
                        Text("通報するにはログインしてください。")
                            .font(.footnote)
                            .foregroundStyle(.red)
                    }
                    Text("不適切な内容を運営へ報告します。運営が確認し、規約違反の投稿は非公開にします。")
                        .font(.footnote)
                }
                Section("理由") {
                    Picker("理由", selection: $reason) {
                        ForEach(reportReasons, id: \.self) { Text($0).tag($0) }
                    }
                    .pickerStyle(.inline)
                    .labelsHidden()
                }
                Section("詳細（任意）") {
                    TextField("詳細", text: $detail, axis: .vertical)
                        .lineLimit(2...6)
                }
                if canBlock {
                    Section {
                        Toggle("このユーザーをブロックする", isOn: $alsoBlock)
                    }
                }
                if target.kind == .user {
                    Section {
                        Text("通報したユーザーはブロックされ、投稿が表示されなくなります。")
                            .font(.footnote)
                    }
                }
                if let error {
                    Section {
                        Text(error).font(.footnote).foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("\(target.kind.label)を通報")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("キャンセル", action: onClose).disabled(app.reportBusy)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(app.reportBusy ? "送信中…" : "通報する") {
                        error = nil
                        Task {
                            let (ok, message) = await app.submitReport(
                                target: target,
                                reason: reason,
                                detail: String(detail.prefix(1000)),
                                alsoBlock: alsoBlock
                            )
                            if ok {
                                app.authMessage = message
                                onClose()
                            } else {
                                error = message
                            }
                        }
                    }
                    .disabled(app.username == nil || app.reportBusy)
                }
            }
        }
    }
}

// MARK: - 通報/ブロックの表示用モディファイア

extension View {
    /// 通報シートとブロック確認アラートをまとめて付ける。
    /// ブロック(非公開化)は旅程詳細でのみ管理者が行うため、block は既定で未指定(常に nil)。
    func moderationPresenters(
        app: AppState,
        report: Binding<ReportTarget?>,
        block: Binding<BlockTarget?> = .constant(nil)
    ) -> some View {
        modifier(ModerationPresenters(app: app, report: report, block: block))
    }
}

private struct ModerationPresenters: ViewModifier {
    let app: AppState
    @Binding var report: ReportTarget?
    @Binding var block: BlockTarget?

    func body(content: Content) -> some View {
        content
            .sheet(item: $report) { target in
                ReportSheet(app: app, target: target, onClose: { report = nil })
            }
            .alert(
                blockTitle,
                isPresented: Binding(get: { block != nil }, set: { if !$0 { block = nil } })
            ) {
                Button("ブロックする", role: .destructive) {
                    if let b = block {
                        app.blockUser(b.username, label: b.label)
                        app.authMessage = "\(displayName(b)) さんをブロックしました"
                    }
                    block = nil
                }
                Button("キャンセル", role: .cancel) { block = nil }
            } message: {
                Text("ブロックすると、このユーザーの旅程・コメント・掲示板投稿が表示されなくなります。設定の「ブロック中のユーザー」からいつでも解除できます。")
            }
    }

    private var blockTitle: String {
        guard let b = block else { return "ブロック" }
        return "\(displayName(b)) さんをブロック"
    }

    private func displayName(_ b: BlockTarget) -> String {
        if let label = b.label, !label.isEmpty { return label }
        return b.username
    }
}

// MARK: - 部品

/// 投稿者名の近くに置く「通報」「ブロック/屏蔽」リンク。
struct ModerationLinks: View {
    let onReport: () -> Void
    let onBlock: (() -> Void)?
    /// ブロックボタンのラベル。管理者の旅程非公開化では「非公開」を渡す。
    var blockLabel: String = "ブロック"

    var body: some View {
        HStack(spacing: 16) {
            Button("通報", action: onReport)
            if let onBlock {
                Button(blockLabel, action: onBlock)
            }
        }
        .font(.caption)
        .tint(.red)
        .buttonStyle(.borderless)
    }
}

/// ブロック中ユーザーのコンテンツ代わりに表示する案内。
struct BlockedNoticeView: View {
    let app: AppState
    let username: String
    let label: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("\((label?.isEmpty == false ? label : nil) ?? username) さんはブロック中のため、内容を表示していません。")
                .font(.subheadline)
            Button("ブロックを解除") { app.unblockUser(username) }
                .buttonStyle(.bordered)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - 設定 > ブロック中のユーザー

struct BlockedUsersView: View {
    let app: AppState

    var body: some View {
        let entries = app.blockedUsers.sorted { $0.value < $1.value }
        List {
            Section {
                Text("ブロックしたユーザーの旅程・コメント・掲示板投稿は表示されません。")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            if entries.isEmpty {
                Text("ブロック中のユーザーはいません。").font(.subheadline)
            }
            ForEach(entries, id: \.key) { entry in
                let user = entry.key
                let label = entry.value
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(label).font(.body)
                        if label != user {
                            Text("@\(user)").font(.caption2).foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Button("解除") { app.unblockUser(user) }
                        .buttonStyle(.bordered)
                }
            }
        }
        .listStyle(.insetGrouped)
    }
}
