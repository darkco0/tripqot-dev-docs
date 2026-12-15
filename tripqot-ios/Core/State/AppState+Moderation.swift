import Foundation

// MARK: - 通報・ブロック（App Store ガイドライン 1.2）
// Android 版 AppViewModel の「通報・ブロック」節と同じ仕様。
// 通報 = 運営（admin）へのメッセージ。既存の createUserRequest（機能要望と同じ受付）へ
//        abstract「【通報】…」で送る。運営は内容を確認し、旅程を非公開にする。
// ブロック = 端末内のリスト（ModerationStore）。該当ユーザーの旅程・コメント・掲示板投稿を非表示にする。

/// 通報対象の種類。
enum ReportKind: String, Sendable {
    case plan = "旅程"
    case comment = "コメント"
    case bbsPost = "掲示板投稿"
    case user = "ユーザー"

    var label: String { rawValue }
}

/// 通報対象。運営が特定できるよう ID と URL を持たせる。
struct ReportTarget: Identifiable, Sendable {
    let id = UUID()
    let kind: ReportKind
    /// 通報の件名に入る短い見出し
    let title: String
    let ownerUsername: String?
    var ownerLabel: String?
    var planId: String?
    var planName: String?
    var postId: String?
    var topicId: String?
    var url: String?
    var excerpt: String?
}

/// ブロック確認の対象。
struct BlockTarget: Identifiable, Sendable {
    var id: String { username }
    let username: String
    let label: String?
}

/// 通報理由（Android 版と同じ文言）。
let reportReasons = [
    "スパム・宣伝",
    "性的・暴力的な内容",
    "誹謗中傷・嫌がらせ",
    "個人情報・著作権などの権利侵害",
    "その他",
]

func planReportUrl(owner: String?, planId: String?) -> String? {
    guard let owner, !owner.isEmpty, let planId, !planId.isEmpty else { return nil }
    return "https://app.tripqot.com/\(owner)/trips/\(planId)"
}

extension AppState {

    func isBlocked(_ user: String?) -> Bool {
        guard let user, !user.isEmpty else { return false }
        return blockedUsers[user] != nil
    }

    /// ブロック・通報で非表示にした旅程を除く。
    func visiblePlans(_ list: [TripPlanOverview]) -> [TripPlanOverview] {
        list.filter {
            !isBlocked($0.username)
                && !hiddenContent.contains(ModerationStore.planKey(owner: $0.username, planId: $0.tripPlanID))
        }
    }

    /// ブロック・通報で非表示にしたコメント/掲示板投稿を除く。
    func visiblePosts(_ list: [BbsPost]) -> [BbsPost] {
        list.filter { post in
            if isBlocked(post.username) { return false }
            if let postId = post.postId, hiddenContent.contains(ModerationStore.postKey(postId)) { return false }
            return true
        }
    }

    /// ブロック/通報の対象にできるユーザーか（自分・匿名投稿は除く）。
    func canModerateUser(_ user: String?) -> Bool {
        guard let user, !user.isEmpty else { return false }
        return user != username
    }

    func blockUser(_ user: String, label: String? = nil) {
        guard canModerateUser(user) else { return }
        let name = (label?.isEmpty == false ? label : nil) ?? user
        blockedUsers[user] = name
        ModerationStore.saveBlockedUsers(blockedUsers)
    }

    func unblockUser(_ user: String) {
        blockedUsers.removeValue(forKey: user)
        ModerationStore.saveBlockedUsers(blockedUsers)
    }

    private func hideContent(_ key: String) {
        hiddenContent.insert(key)
        ModerationStore.saveHiddenContent(hiddenContent)
    }

    /// 通報を運営へ送る。成功時は通報したコンテンツを端末で非表示にし、alsoBlock なら投稿者もブロックする。
    /// 掲示板投稿は従来の reportInappropriate（InapproReport）にも記録する。
    /// - Returns: (成功したか, 表示メッセージ)
    func submitReport(target: ReportTarget, reason: String, detail: String, alsoBlock: Bool) async -> (Bool, String) {
        guard let reporter = username else { return (false, "通報するにはログインしてください") }
        guard !reportBusy else { return (false, "送信中です") }
        reportBusy = true
        defer { reportBusy = false }

        var lines: [String] = []
        lines.append("種別: \(target.kind.label)")
        let ownerSuffix = target.ownerLabel.map { " (\($0))" } ?? ""
        lines.append("対象ユーザー: \(target.ownerUsername ?? "(匿名)")\(ownerSuffix)")
        if let v = target.planId { lines.append("旅程ID: \(v)") }
        if let v = target.planName { lines.append("旅程名: \(v)") }
        if let v = target.postId { lines.append("投稿ID: \(v)") }
        if let v = target.topicId { lines.append("トピックID: \(v)") }
        if let v = target.url { lines.append("URL: \(v)") }
        lines.append("理由: \(reason)")
        let detailTrimmed = detail.trimmingCharacters(in: .whitespacesAndNewlines)
        if !detailTrimmed.isEmpty { lines.append("詳細: \(detailTrimmed)") }
        if let ex = target.excerpt, !ex.isEmpty { lines.append("抜粋: \(String(ex.prefix(300)))") }
        lines.append("通報者: \(reporter)")
        lines.append("送信元: iOS")

        do {
            _ = try await repo.createUserRequest(input: [
                "username": reporter,
                "requestID": repo.newId(),
                "abstract": String("【通報】\(target.kind.label): \(target.title)".prefix(100)),
                "detail": lines.joined(separator: "\n"),
            ])
            if target.kind == .bbsPost, let postId = target.postId, let owner = target.ownerUsername {
                _ = try? await repo.reportInappropriate(ownername: owner, postId: postId)
            }
            switch target.kind {
            case .plan:
                hideContent(ModerationStore.planKey(owner: target.ownerUsername, planId: target.planId))
            case .comment, .bbsPost:
                if let postId = target.postId { hideContent(ModerationStore.postKey(postId)) }
            case .user:
                break
            }
            if alsoBlock || target.kind == .user, let owner = target.ownerUsername {
                blockUser(owner, label: target.ownerLabel)
            }
            return (true, "通報を受け付けました。運営が内容を確認し、規約違反の投稿は非公開にします。")
        } catch is CancellationError {
            return (false, "通報を中断しました")
        } catch {
            let msg = error.localizedDescription
            return (false, msg.isEmpty ? "通報に失敗しました" : msg)
        }
    }

    /// 管理者: 通報された旅程を非公開にする。
    func adminHidePlan() {
        guard let plan = detailPlan else { return }
        guard isAdmin else {
            detailMessage = "管理者のみ実行できます"
            return
        }
        guard let owner = plan.username, let planId = plan.tripPlanID else { return }
        detailBusy = true
        let accessCode = detailAccessCode
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.detailBusy = false }
            do {
                // 管理者が他人の旅程を更新できる updateUserTripPlan（おすすめ設定と同じ経路）で accessLevel を変更。
                // 受け付けられない場合は updateTripPlan で再試行する。
                var updated: TripPlan?
                do {
                    updated = try await self.repo.updateUserTripPlan(
                        username: owner,
                        tripPlanID: planId,
                        accessCode: accessCode,
                        type: AppState.uptypeAttrUpd,
                        attributes: ["accessLevel": "private"]
                    )
                } catch is CancellationError {
                    return
                } catch {
                    updated = nil
                }
                if updated?.accessLevel != "private" {
                    updated = try await self.repo.updateTripPlan(input: [
                        "username": owner,
                        "tripPlanID": planId,
                        "accessLevel": "private",
                        "searchString": "",
                    ])
                }
                guard let result = updated else {
                    self.detailMessage = "非公開への変更に失敗しました"
                    return
                }
                self.detailPlan = result
                self.persistDetailCache(plan: result)
                let isTarget: (TripPlanOverview) -> Bool = { $0.username == owner && $0.tripPlanID == planId }
                self.plans.removeAll(where: isTarget)
                self.recommendPlans.removeAll(where: isTarget)
                self.searchResults.removeAll(where: isTarget)
                self.persistPlansCache()
                self.detailMessage = "旅程を非公開にしました"
            } catch is CancellationError {
                return
            } catch {
                let msg = error.localizedDescription
                self.detailMessage = msg.isEmpty ? "非公開への変更に失敗しました" : msg
            }
        }
    }
}
