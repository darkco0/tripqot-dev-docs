import SwiftUI

/// 掲示板（BBS）画面群。Android 版 `ui/BbsScreen.kt` を SwiftUI へ移植したもの。
/// `BbsHomeScreen` / `BbsChannelScreen` / `BbsTopicScreen` に対応する。
/// 上部バー / 下部タブはシェル `RootView` が持つため、ここは本文のみを描画する。

// MARK: - 定数（Android BbsScreen.kt 冒頭の const に対応）

private let bbsAiName = "TripGPT"
private let bbsMaxTopicLength = 60

/// お知らせチャンネル。管理者のみ投稿可能（Web版 Constant.ts の cnlAnnounce と同じ）。
private let bbsCnlAnnounce = "announce"

/// 管理者系チャンネル（admin/announce/request）かどうか。
/// これらでは AI アシスタントの返信を行わない（Web版 isAdminChannel と同じ）。
private func bbsIsAdminChannel(_ channelId: String) -> Bool {
    channelId == AppState.adminUsername
        || channelId == AppState.cnlAnnounce
        || channelId == AppState.cnlRequest
}

/// 掲示板画像の公開 S3 バケット（Web版 NEXT_PUBLIC_BBS_FILE_URL と同じ）。
private let bbsFileUrl = "https://tqmaterial-net.s3.ap-northeast-1.amazonaws.com/bbs/"

/// AWSDateTime(ISO8601) を解析する（小数秒あり/なしの両対応）。
private func bbsParseIso(_ value: String?) -> Date? {
    guard let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
    let withFractional = ISO8601DateFormatter()
    withFractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
    if let date = withFractional.date(from: value) { return date }
    let plain = ISO8601DateFormatter()
    plain.formatOptions = [.withInternetDateTime]
    return plain.date(from: value)
}

/// Web版 components/utils.tsx の formatDateMdhs と同じ形式で整形する。
/// 同年は "mon/d h:min"、跨年は "y/mon/d h:min"。
private func bbsFormatDateMdhs(_ value: String?) -> String {
    guard let date = bbsParseIso(value) else { return "" }
    let cal = Calendar.current
    let y = cal.component(.year, from: date)
    let mon = cal.component(.month, from: date)
    let d = cal.component(.day, from: date)
    let h = cal.component(.hour, from: date)
    let min = cal.component(.minute, from: date)
    let prefix = y == cal.component(.year, from: Date()) ? "" : "\(y)/"
    return "\(prefix)\(mon)/\(d) \(h):" + String(format: "%02d", min)
}

/// 直近1週間以内に更新されたかどうか（チャンネルの高亮表示に使う）。
private func bbsUpdatedWithinAWeek(_ value: String?) -> Bool {
    guard let date = bbsParseIso(value) else { return false }
    return date > Date().addingTimeInterval(-7 * 24 * 60 * 60)
}

/// 本文中の画像プレースホルダ (img://filename) を実際の S3 URL に置換する（Web版 markdown.tsx と同じ）。
private func resolveBbsImages(_ content: String?, postId: String?) -> String? {
    guard let content else { return nil }
    guard let pid = postId, !pid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
        return content
    }
    guard let regex = try? NSRegularExpression(pattern: #"\(img://([^)]*)\)"#) else { return content }
    let ns = content as NSString
    var out = ""
    var last = 0
    for match in regex.matches(in: content, range: NSRange(location: 0, length: ns.length)) {
        if match.range.location > last {
            out += ns.substring(with: NSRange(location: last, length: match.range.location - last))
        }
        let filename = match.numberOfRanges > 1 ? ns.substring(with: match.range(at: 1)) : ""
        out += "(\(bbsFileUrl)\(pid)/\(filename))"
        last = match.range.location + match.range.length
    }
    if last < ns.length {
        out += ns.substring(from: last)
    }
    return out
}

/// Web版 getBbsChannelName と同じく指定言語の名称を返す（{{ai}} は TripGPT に置換）。
private func bbsChannelName(_ channel: BbsChannel) -> String {
    var value = channel.displayName(language: "ja")
    if value.isEmpty { value = channel.channelId ?? "" }
    return value.replacingOccurrences(of: "{{ai}}", with: bbsAiName)
}

/// 投稿の表示名。空の displayName は無視して username を使う（Android の takeIf { isNotBlank } 相当）。
private func bbsPostDisplayName(_ post: BbsPost) -> String {
    if let dn = post.displayName, !dn.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
        return dn
    }
    return post.username ?? ""
}

// ------------------------------------------------------------------ 掲示板トップ

/// 掲示板トップ画面。Android 版 `BbsHomeScreen` に対応。
struct BbsHomeView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 8) {
                Text(t("tab_bbs"))
                    .font(.title2.weight(.bold))
                Text(t("bbs_subtitle"))
                    .font(.footnote)

                if app.bbsBusy {
                    LoadingRow(text: t("bbs_loading"))
                }
                ErrorText(message: app.bbsError)

                if !app.bbsBusy && app.bbsTopChannels.isEmpty {
                    Text(t("bbs_no_channels"))
                        .font(.footnote)
                }

                ForEach(app.bbsTopChannels) { top in
                    Text(bbsChannelName(top.channel))
                        .font(.headline.weight(.bold))
                        .padding(.top, 8)

                    if top.children.isEmpty {
                        BbsChannelRow(app: app, channel: top.channel)
                    } else {
                        ForEach(top.children) { child in
                            BbsChannelRow(app: app, channel: child)
                        }
                    }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .refreshable {
            await app.loadBbsHome()
        }
        .task {
            await app.loadBbsHome()
        }
    }
}

/// チャンネル1行。Android 版 `ChannelRow` に対応。タップでチャンネルへ遷移する。
private struct BbsChannelRow: View {
    let app: AppState
    let channel: BbsChannel

    /// 直近1週間で更新があったチャンネルは高亮（淡い赤背景 + 赤丸）で目立たせる。
    private var recent: Bool { bbsUpdatedWithinAWeek(channel.lastPostedOn) }

    var body: some View {
        Button {
            guard let id = channel.channelId else { return }
            app.navigate(.bbsChannel(channelId: id, channelName: bbsChannelName(channel)))
        } label: {
            HStack {
                if recent {
                    Circle()
                        .fill(Color.red)
                        .frame(width: 8, height: 8)
                }
                Text(bbsChannelName(channel))
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity, alignment: .leading)
                // Web版 channel-row.tsx と同じく最終更新日時を表示する
                let date = bbsFormatDateMdhs(channel.lastPostedOn)
                if !date.isEmpty {
                    Text(date)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                Text(t("bbs_topic_unit", channel.topicCount ?? 0))
                    .font(.caption2)
            }
            .padding(12)
            .frame(maxWidth: .infinity)
            .background(recent ? Color.red.opacity(0.12) : Theme.surfaceLight)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

// ------------------------------------------------------------------ チャンネル

/// チャンネル内のトピック一覧。Android 版 `BbsChannelScreen` に対応。
struct BbsChannelView: View {
    let app: AppState
    let channelId: String
    let channelName: String

    @State private var showCreate = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 8) {
                // パンくずリスト（Web版の breadcrumb 相当）
                Text(t("bbs_breadcrumb", channelName))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Text(channelName)
                    .font(.title2.weight(.bold))

                // 子チャンネル一覧
                if !app.bbsChildChannels.isEmpty {
                    Text(t("bbs_subchannels"))
                        .font(.caption)
                    ForEach(app.bbsChildChannels) { child in
                        BbsChannelRow(app: app, channel: child)
                    }
                    Divider()
                }

                // お知らせチャンネルは管理者のみ投稿可能（Web版 canCreateTopic と同じ）
                let canCreateTopic = app.username != nil && (channelId != bbsCnlAnnounce || app.isAdmin)
                Button {
                    showCreate = true
                } label: {
                    Text(t("bbs_new_topic")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .disabled(!canCreateTopic)
                if !canCreateTopic {
                    Text(app.username == nil ? t("bbs_login_to_post") : t("bbs_admin_only"))
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                if app.bbsTopicsBusy {
                    LoadingRow(text: t("bbs_loading_topics"))
                }
                ErrorText(message: app.bbsTopicsError)
                if let message = app.bbsPostMessage {
                    Text(message)
                        .font(.footnote)
                }

                if !app.bbsTopicsBusy && app.bbsTopics.isEmpty {
                    Text(t("bbs_no_topics"))
                        .font(.footnote)
                }

                ForEach(app.bbsTopics) { topic in
                    BbsTopicRow(app: app, channelId: channelId, topic: topic)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .refreshable {
            await app.loadChannelTopics(channelId: channelId)
        }
        .task(id: channelId) {
            await app.loadChannelTopics(channelId: channelId)
            await app.loadBbsChildChannels(channelId: channelId)
        }
        // 新規トピックをリアルタイム購読し、画面離脱時に解除する
        .onAppear {
            app.subscribeChannelTopics(channelId: channelId)
        }
        .onDisappear {
            app.stopChannelTopicsSubscription()
        }
        .sheet(isPresented: $showCreate) {
            BbsCreateTopicSheet(
                allowAi: !bbsIsAdminChannel(channelId),
                onCreate: { title, content, askAI, anonymous in
                    Task {
                        await app.createBbsTopic(
                            channelId: channelId,
                            title: title,
                            content: content,
                            askAI: askAI,
                            anonymous: anonymous
                        )
                    }
                    showCreate = false
                },
                onDismiss: { showCreate = false }
            )
        }
    }
}

/// トピック1行。Android 版 `TopicRow` に対応。タップでトピックへ遷移する。
private struct BbsTopicRow: View {
    let app: AppState
    let channelId: String
    let topic: BbsTopic

    var body: some View {
        if let ownername = topic.ownername, let topicId = topic.topicId {
            Button {
                app.navigate(.bbsTopic(
                    channelId: channelId,
                    ownername: ownername,
                    topicId: topicId,
                    topicTitle: topic.topic ?? ""
                ))
            } label: {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(alignment: .center, spacing: 4) {
                        if topic.pinTop == true {
                            Image(systemName: "pin.fill")
                                .font(.caption)
                                .accessibilityLabel(t("bbs_pin"))
                        }
                        Text(topic.topic ?? t("bbs_untitled"))
                            .font(.subheadline.weight(.semibold))
                    }
                    HStack(spacing: 8) {
                        // Web版 topic-row.tsx と同じく最終更新日時を表示する（作者名ではない）
                        let date = bbsFormatDateMdhs(topic.lastPostedOn)
                        if !date.isEmpty {
                            Text(date)
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        Text(t("bbs_post_unit", topic.postCount ?? 0))
                            .font(.caption2)
                    }
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Theme.surfaceLight)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }
}

/// 新規トピック作成フォーム。Android 版 `CreateTopicDialog` に対応。
private struct BbsCreateTopicSheet: View {
    /// AI アシスタント返信の可否。管理者系チャンネル(admin/announce/request)では false。
    let allowAi: Bool
    let onCreate: (_ title: String, _ content: String, _ askAI: Bool, _ anonymous: Bool) -> Void
    let onDismiss: () -> Void

    @State private var title = ""
    @State private var content = ""
    @State private var askAI = true
    @State private var anonymous = false

    private var titleError: Bool { title.count > bbsMaxTopicLength }
    private var canCreate: Bool {
        !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !titleError
            && !content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    TextField(t("topic_title_ph", bbsMaxTopicLength), text: $title)
                        .textFieldStyle(.roundedBorder)
                        .overlay(
                            RoundedRectangle(cornerRadius: 6)
                                .stroke(titleError ? Color.red : Color.clear, lineWidth: 1)
                        )

                    Text(t("topic_body_ph"))
                        .font(.caption)
                    TextEditor(text: $content)
                        .frame(minHeight: 140)
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(Color.gray.opacity(0.35), lineWidth: 1)
                        )

                    // 管理者系チャンネルでは AI アシスタント返信を行わないため、トグルを表示しない
                    if allowAi {
                        Toggle(t("topic_ask_ai"), isOn: $askAI)
                    }
                    Toggle(t("topic_anonymous"), isOn: $anonymous)
                }
                .padding(16)
            }
            .navigationTitle(t("bbs_new_topic"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(t("common_cancel")) { onDismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("common_create")) {
                        onCreate(title.trimmingCharacters(in: .whitespacesAndNewlines), content, allowAi ? askAI : false, anonymous)
                    }
                    .disabled(!canCreate)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ トピック

/// トピック内の投稿一覧。Android 版 `BbsTopicScreen` に対応。
struct BbsTopicView: View {
    let app: AppState
    let channelId: String
    let ownername: String
    let topicId: String
    let topicTitle: String

    @State private var reply = ""
    @State private var replyTo: BbsPost?
    @State private var anonymous = false
    @State private var editing: BbsPost?
    @State private var editText = ""
    @State private var reportTarget: ReportTarget?

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 8) {
                // パンくずリスト（Web版の breadcrumb 相当）
                Text(t("bbs_breadcrumb", channelId))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Text(topicTitle.isEmpty ? t("title_topic") : topicTitle)
                    .font(.title2.weight(.bold))

                if app.bbsPostsBusy {
                    LoadingRow(text: t("bbs_loading_posts"))
                }
                ErrorText(message: app.bbsPostsError)

                ForEach(app.bbsPosts) { post in
                    BbsPostCard(
                        post: post,
                        isMine: app.username != nil && post.username == app.username,
                        onReply: {
                            replyTo = post
                            reply = ""
                        },
                        onEdit: {
                            editing = post
                            editText = post.content ?? ""
                        },
                        onDelete: {
                            guard let pid = post.postId else { return }
                            Task { await app.deleteBbsPost(ownername: ownername, topicId: topicId, postId: pid) }
                        },
                        onReport: {
                            reportTarget = ReportTarget(
                                kind: .bbsPost,
                                title: topicTitle.isEmpty ? t("title_topic") : topicTitle,
                                ownerUsername: post.username,
                                ownerLabel: post.displayName,
                                postId: post.postId,
                                topicId: topicId,
                                excerpt: post.content
                            )
                        }
                    )
                }

                // ---- 返信欄 ----
                if let target = replyTo {
                    HStack {
                        Text(t("bbs_reply_to", bbsPostDisplayName(target)))
                            .font(.caption)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Button(t("bbs_reply_release")) { replyTo = nil }
                            .font(.footnote)
                    }
                }

                Text(replyTo == nil ? t("bbs_reply_ph") : t("bbs_reply_ph_short"))
                    .font(.caption)
                TextEditor(text: $reply)
                    .frame(minHeight: 90)
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(Color.gray.opacity(0.35), lineWidth: 1)
                    )
                    .disabled(app.username == nil)

                Toggle(t("topic_anonymous"), isOn: $anonymous)

                Button {
                    if let target = replyTo {
                        guard let pid = target.postId else { return }
                        let content = reply
                        let anon = anonymous
                        Task { await app.replyBbsPost(ownername: ownername, topicId: topicId, replyPostId: pid, content: content, anonymous: anon) }
                    } else {
                        let content = reply
                        let anon = anonymous
                        Task { await app.replyBbsTopic(ownername: ownername, topicId: topicId, channelId: channelId, content: content, anonymous: anon) }
                    }
                    reply = ""
                    replyTo = nil
                } label: {
                    Text(app.bbsPostBusy ? t("bbs_sending") : t("bbs_reply_action")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)
                .disabled(app.username == nil || reply.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || app.bbsPostBusy)

                if app.username == nil {
                    Text(t("bbs_login_to_reply"))
                        .font(.footnote)
                        .foregroundStyle(.red)
                }
                if let message = app.bbsPostMessage {
                    Text(message)
                        .font(.footnote)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .refreshable {
            await app.loadTopicPosts(ownername: ownername, topicId: topicId)
        }
        .task(id: topicId) {
            await app.loadTopicPosts(ownername: ownername, topicId: topicId)
        }
        // 新規投稿をリアルタイム購読し、画面離脱時に解除する
        .onAppear {
            app.subscribeTopicPosts(topicId: topicId)
        }
        .onDisappear {
            app.stopTopicPostsSubscription()
        }
        // 通報シート（App Store 1.2）
        .moderationPresenters(app: app, report: $reportTarget)
        .sheet(item: $editing) { target in
            BbsEditPostSheet(
                app: app,
                ownername: ownername,
                topicId: topicId,
                postId: target.postId ?? "",
                text: $editText,
                onDismiss: { editing = nil }
            )
        }
    }
}

/// 投稿1件のカード。Android 版 `PostCard` に対応。
private struct BbsPostCard: View {
    let post: BbsPost
    let isMine: Bool
    let onReply: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onReport: () -> Void

    private var author: String {
        if let dn = post.displayName, !dn.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return dn
        }
        return post.username ?? t("bbs_anon_name")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .center) {
                Text(author)
                    .font(.caption.weight(.semibold))
                    .frame(maxWidth: .infinity, alignment: .leading)
                if post.postId != nil {
                    Menu {
                        Button(t("bbs_reply"), action: onReply)
                        if isMine {
                            Button(t("common_edit"), action: onEdit)
                            Button(t("common_delete"), action: onDelete)
                        } else {
                            Button(t("common_report"), action: onReport)
                        }
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.body)
                            .foregroundStyle(.secondary)
                            .accessibilityLabel(t("bbs_menu"))
                    }
                }
            }
            MarkdownText(
                text: resolveBbsImages(post.content, postId: post.postId),
                onLinkClick: { openURLString($0) }
            )
            Text(post.createdOn ?? "")
                .font(.caption2)
            if post.replyPostId != nil {
                Text(t("bbs_reply_mark"))
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            Divider()
                .padding(.top, 4)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

/// 投稿の編集フォーム。Android 版 `PostCard` の編集 AlertDialog に対応。
private struct BbsEditPostSheet: View {
    let app: AppState
    let ownername: String
    let topicId: String
    let postId: String
    @Binding var text: String
    let onDismiss: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                TextEditor(text: $text)
                    .frame(minHeight: 160)
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(Color.gray.opacity(0.35), lineWidth: 1)
                    )
                    .padding(16)
            }
            .navigationTitle(t("bbs_edit_post"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(t("common_cancel")) { onDismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("common_save")) {
                        let content = text
                        Task { await app.updateBbsPost(ownername: ownername, topicId: topicId, postId: postId, content: content) }
                        onDismiss()
                    }
                    .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || app.bbsPostBusy)
                }
            }
        }
    }
}

#Preview {
    BbsHomeView(app: AppState.shared)
}
