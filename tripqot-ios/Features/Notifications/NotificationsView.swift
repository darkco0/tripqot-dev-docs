import SwiftUI

/// アプリ内通知一覧画面。
/// Android 版 `ui/NotificationsScreen.kt` の `NotificationsScreen` を SwiftUI へ移植したもの。
/// 上部バー / 下部タブはシェル `RootView` が持つため、ここは本文のみを描画する。
struct NotificationsView: View {
    let app: AppState

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 8) {
                // ---- タイトル ----
                Text(t("title_notifications"))
                    .font(.title2.bold())

                if app.notificationsBusy {
                    LoadingRow(text: t("notif_loading"))
                }
                ErrorText(message: app.notificationsError)

                if app.username == nil {
                    // 未ログイン時は以降の一覧を表示しない（Android の return@LazyColumn 相当）。
                    Text(t("notif_login"))
                        .font(.footnote)
                } else {
                    if !app.notificationsBusy && app.notifications.isEmpty {
                        Text(t("notif_empty"))
                            .font(.footnote)
                    }

                    ForEach(app.notifications) { n in
                        NotificationCard(app: app, notification: n)
                    }

                    Button {
                        Task { await app.loadNotifications() }
                    } label: {
                        Text(t("notif_reload")).frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .disabled(app.notificationsBusy)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        // 先頭で下に引っ張ると通知を再読み込みする。
        .refreshable {
            await app.loadNotifications()
        }
        .task {
            // 画面表示時に既読化し、続けて一覧を読み込む(Android の LaunchedEffect(Unit) 相当)。
            // 既読化を先に行うことで、すぐ戻っても確実に保存される
            // (既読化は一覧の状態に依存せず、自身で最新1件を取得する)。
            await app.markNotificationsRead()
            await app.loadNotifications()
        }
    }
}

// MARK: - 通知カード

/// 通知 1 件分のカード。タップ可能な場合はタップで遷移する。
private struct NotificationCard: View {
    let app: AppState
    let notification: AppNotification

    var body: some View {
        if let tap = notificationTap(notification) {
            Button {
                perform(tap)
            } label: {
                cardBody
            }
            .buttonStyle(.plain)
        } else {
            cardBody
        }
    }

    private var cardBody: some View {
        HStack(alignment: .top, spacing: 10) {
            ZStack {
                Circle()
                    .fill(notificationColor(notification.type))
                    .frame(width: 32, height: 32)
                Image(systemName: notificationIcon(notification.type))
                    .font(.system(size: 18))
                    .foregroundStyle(.white)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(notificationTitle(notification))
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(notificationColor(notification.type))
                Text(notificationBody(notification))
                    .font(.subheadline)
                let detail = notificationDetail(notification)
                if !detail.isEmpty {
                    Text(detail)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                Text(formatNotifiedOn(notification.notifiedOn))
                    .font(.caption2)
            }
            Spacer(minLength: 0)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - 遷移先の計算（Web版 user-notification.tsx と同じ）

    /// 通知種別ごとの遷移先。nil ならタップ不可。
    private func notificationTap(_ n: AppNotification) -> NotificationTap? {
        switch n.type {
        case "like", "quote":
            guard let u = nonBlank(n.username), let id = nonBlank(n.tripPlanID) else { return nil }
            return .trip(username: u, planId: id)
        case "comment":
            let parts = splitKey(n.fromTripPlanID)
            guard let u = nonBlank(parts[safe: 0]), let id = nonBlank(parts[safe: 1]) else { return nil }
            return .trip(username: u, planId: id)
        case "bbs":
            let parts = splitKey(n.fromTripPlanID)
            guard let u = nonBlank(parts[safe: 0]), let id = nonBlank(parts[safe: 1]) else { return nil }
            return .bbs(ownername: u, topicId: id, title: n.fromTripPlanName ?? "")
        case "block":
            // 運営による非公開化。自分の旅程(非公開)の詳細へ遷移する。
            guard let u = nonBlank(n.username), let id = nonBlank(n.tripPlanID) else { return nil }
            return .trip(username: u, planId: id)
        case "report":
            // 通報通知(運営 admin 宛)。被通報旅程の詳細へ遷移する。
            let parts = splitKey(n.fromTripPlanID)
            guard let u = nonBlank(parts[safe: 0]), let id = nonBlank(parts[safe: 1]) else { return nil }
            return .trip(username: u, planId: id)
        default:
            return nil
        }
    }

    private func perform(_ tap: NotificationTap) {
        switch tap {
        case .trip(let username, let planId):
            app.navigate(.tripDetail(username: username, tripPlanID: planId, accessCode: nil))
        case .bbs(let ownername, let topicId, let title):
            Task { await app.openBbsTopicFromNotification(ownername: ownername, topicId: topicId, topicTitle: title) }
        }
    }
}

/// 通知カードのタップ先。
private enum NotificationTap {
    case trip(username: String, planId: String)
    case bbs(ownername: String, topicId: String, title: String)
}

// MARK: - 通知の文言組み立て（Web版 user-notification.tsx と同じ）

/// 通知の種類（短いラベル）。
@MainActor
private func notificationTitle(_ n: AppNotification) -> String {
    switch n.type {
    case "like": return t("notif_type_like")
    case "quote": return t("notif_type_quote")
    case "comment": return t("notif_type_comment")
    case "bbs": return t("tab_bbs")
    case "block": return t("title_notices")
    case "report": return t("common_report")
    default: return t("title_notifications")
    }
}

/// 通知の本文。type と関連データから組み立てる。
@MainActor
private func notificationBody(_ n: AppNotification) -> String {
    let from = notificationFrom(n)
    let plan = nonBlank(n.tripPlanName) ?? nonBlank(n.fromTripPlanName) ?? t("title_trip")
    switch n.type {
    case "like":
        return t("notif_body_like", from, plan)
    case "quote":
        return t("notif_body_quote", from, nonBlank(n.fromTripPlanName) ?? plan)
    case "comment":
        return t("notif_body_comment", from, plan)
    case "bbs":
        return t("notif_body_bbs", from)
    case "block":
        return t("notif_body_block", plan)
    case "report":
        let target = nonBlank(n.fromTripPlanName) ?? t("title_trip")
        return t("notif_body_report", from, target)
    default:
        return t("notif_body_default", from, plan)
    }
}

/// 補足の詳細（引用先の旅程名など）。quote 以外は空。
@MainActor
private func notificationDetail(_ n: AppNotification) -> String {
    if n.type != "quote" { return "" }
    guard let quoted = nonBlank(n.tripPlanName) else { return "" }
    return t("notif_detail_quote", quoted)
}

@MainActor
private func notificationFrom(_ n: AppNotification) -> String {
    nonBlank(n.fromDisplayName) ?? nonBlank(n.fromUsername) ?? t("notif_someone")
}

private func notificationIcon(_ type: String?) -> String {
    switch type {
    case "like": return "heart.fill"
    case "quote": return "text.quote"
    case "comment": return "bubble.left"
    case "bbs": return "bubble.left.and.bubble.right"
    case "block": return "lock.fill"
    case "report": return "exclamationmark.triangle.fill"
    default: return "bell.fill"
    }
}

private func notificationColor(_ type: String?) -> Color {
    switch type {
    case "like": return Color(hex: 0xE53935)
    case "quote": return Color(hex: 0x424242)
    case "comment": return Color(hex: 0x1E88E5)
    case "bbs": return Color(hex: 0x1E88E5)
    case "block": return Color(hex: 0xE53935)
    case "report": return Color(hex: 0xF57C00)
    default: return Color(hex: 0x616161)
    }
}

// MARK: - 日時整形 / 文字列補助

/// AWSDateTime(ISO8601) を端末ローカルの "yyyy/MM/dd HH:mm" に整形する。
/// パースできない場合は元の値をそのまま返す。
private func formatNotifiedOn(_ value: String?) -> String {
    guard let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return "" }
    if let date = parseIsoDateTime(value) {
        return notifiedOnFormatter.string(from: date)
    }
    return value
}

private func parseIsoDateTime(_ value: String) -> Date? {
    let withFractional = ISO8601DateFormatter()
    withFractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
    if let date = withFractional.date(from: value) { return date }
    let plain = ISO8601DateFormatter()
    plain.formatOptions = [.withInternetDateTime]
    return plain.date(from: value)
}

private let notifiedOnFormatter: DateFormatter = {
    let f = DateFormatter()
    f.dateFormat = "yyyy/MM/dd HH:mm"
    f.locale = Locale(identifier: "ja_JP")
    return f
}()

/// 空白のみの文字列を nil に正規化する（Android の `takeIf { it.isNotBlank() }` 相当）。
private func nonBlank(_ value: String?) -> String? {
    guard let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
    return value
}

/// "username:tripPlanID" 形式のキーを分割する（空要素も保持）。
private func splitKey(_ value: String?) -> [String] {
    guard let value else { return [] }
    return value.split(separator: ":", omittingEmptySubsequences: false).map(String.init)
}

private extension Array {
    /// 範囲外なら nil を返す安全な添字アクセス（Android の `getOrNull` 相当）。
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}

#Preview {
    NotificationsView(app: AppState.shared)
}
