import SwiftUI

/// AI アドバイザーとのチャット画面。
/// Android 版 `ui/AiChatScreen.kt` の `AiChatScreen` / `StartForm` / `Conversation` / `FollowUpInput` を
/// SwiftUI へ移植したもの。
///
/// 本体のみを描画する（上部バー / 下部タブはシェル `RootView` が持つ）。
struct AiChatView: View {
    let app: AppState

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // ---- タイトル / 説明 ----
            Text("tripqot AIアドバイザー")
                .font(.title2.bold())
            Text("行き先と目的を入力すると、AIが旅の提案をします。")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(.top, 4)
                .padding(.bottom, 8)

            if app.messages.isEmpty {
                // ---- 初回入力フォーム ----
                StartForm { destination, purpose in
                    app.askFirst(destination: destination, purpose: purpose)
                }
                Spacer(minLength: 0)
            } else {
                // ---- 会話（残り領域を占有） ----
                Conversation(messages: app.messages)
            }

            ErrorText(message: app.chatError)
                .padding(.vertical, 4)

            if app.chatBusy {
                HStack(spacing: 8) {
                    ProgressView()
                    Text("AIが考えています…").font(.footnote)
                }
                .padding(.vertical, 8)
            }

            if !app.messages.isEmpty {
                FollowUpInput(enabled: !app.chatBusy) { prompt in
                    app.askFollowUp(prompt: prompt)
                }
                Button {
                    app.resetChat()
                } label: {
                    Text("新しい相談を始める")
                        .font(.footnote)
                        .foregroundStyle(Theme.brand)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - 初回入力フォーム（行き先 + 目的）

private struct StartForm: View {
    let onSubmit: (String, String) -> Void

    @State private var destination = ""
    @State private var purpose = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            TextField("行き先（例: 京都）", text: $destination)
                .textFieldStyle(.roundedBorder)
            TextField("目的（例: 紅葉を見たい）", text: $purpose)
                .textFieldStyle(.roundedBorder)
            Button {
                onSubmit(destination, purpose)
            } label: {
                Text("AIに相談する").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - 会話（吹き出しのスクロール一覧）

private struct Conversation: View {
    let messages: [ChatMessage]

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 8) {
                    ForEach(messages) { message in
                        MessageBubble(message: message)
                            .id(message.id)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .onAppear { scrollToBottom(proxy, animated: false) }
            .onChange(of: messages.count) { _, _ in
                scrollToBottom(proxy, animated: true)
            }
        }
    }

    /// 最新メッセージまでスクロールする（Android の `animateScrollToItem(size - 1)` 相当）。
    private func scrollToBottom(_ proxy: ScrollViewProxy, animated: Bool) {
        guard let last = messages.last else { return }
        if animated {
            withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
        } else {
            proxy.scrollTo(last.id, anchor: .bottom)
        }
    }
}

// MARK: - 1 メッセージの吹き出し

private struct MessageBubble: View {
    let message: ChatMessage

    var body: some View {
        // 幅の約 9 割に収め、ユーザーは右寄せ / AI は左寄せにする。
        HStack(spacing: 0) {
            if message.fromUser { Spacer(minLength: 32) }
            VStack(alignment: .leading, spacing: 4) {
                Text(message.fromUser ? "あなた" : "AIアドバイザー")
                    .font(.caption2.bold())
                if message.fromUser {
                    Text(message.text)
                        .font(.subheadline)
                } else {
                    // AI の回答は Markdown として描画する。
                    MarkdownText(text: message.text, font: .subheadline)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(Theme.surfaceLight)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            if !message.fromUser { Spacer(minLength: 32) }
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - 追加質問の入力欄

private struct FollowUpInput: View {
    let enabled: Bool
    let onSend: (String) -> Void

    @State private var text = ""

    private var canSend: Bool {
        enabled && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        HStack(alignment: .center, spacing: 8) {
            TextField("続けて質問する", text: $text)
                .textFieldStyle(.roundedBorder)
                .disabled(!enabled)
            Button {
                guard canSend else { return }
                onSend(text)
                text = ""
            } label: {
                Image(systemName: "paperplane.fill")
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            .disabled(!canSend)
            .accessibilityLabel("送信")
        }
    }
}
