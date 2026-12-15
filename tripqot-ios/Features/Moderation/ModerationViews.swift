import SwiftUI

/// 通報の共通 UI（Android 版 `ui/ModerationUi.kt` と同じ構成）。

// MARK: - 通報シート

/// 通報シート。理由・詳細を入力して運営（admin）へ送る。
struct ReportSheet: View {
    let app: AppState
    let target: ReportTarget
    let onClose: () -> Void

    @State private var reason = reportReasons[0]
    @State private var detail = ""
    @State private var error: String?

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
                                detail: String(detail.prefix(1000))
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

// MARK: - 通報シートの表示用モディファイア

extension View {
    /// 通報シートを付ける。
    func moderationPresenters(
        app: AppState,
        report: Binding<ReportTarget?>
    ) -> some View {
        modifier(ModerationPresenters(app: app, report: report))
    }
}

private struct ModerationPresenters: ViewModifier {
    let app: AppState
    @Binding var report: ReportTarget?

    func body(content: Content) -> some View {
        content
            .sheet(item: $report) { target in
                ReportSheet(app: app, target: target, onClose: { report = nil })
            }
    }
}

// MARK: - 部品

/// 投稿者名の近くに置く「通報」リンク。
/// onSecondary は管理者による旅程の非公開化などの補助操作に使う（通常ユーザーには表示しない）。
struct ModerationLinks: View {
    let onReport: () -> Void
    var onSecondary: (() -> Void)? = nil
    /// 補助ボタンのラベル。管理者の旅程非公開化では「非公開」を渡す。
    var secondaryLabel: String = "非公開"

    var body: some View {
        HStack(spacing: 16) {
            Button("通報", action: onReport)
            if let onSecondary {
                Button(secondaryLabel, action: onSecondary)
            }
        }
        .font(.caption)
        .tint(.red)
        .buttonStyle(.borderless)
    }
}
