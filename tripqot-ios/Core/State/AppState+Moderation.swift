import Foundation

// MARK: - 通報（App Store ガイドライン 1.2）
// Android 版 AppViewModel の「通報」節と同じ仕様。
// 通報 = 運営（admin）へのメッセージ。既存の createUserRequest（機能要望と同じ受付）へ
//        username=admin、abstract「【通報】…」で送る。運営は内容を確認し、旅程を非公開にする。
//        メッセージ本文には被通報旅程の URL を含める。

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

    /// 通報の対象にできるユーザーか（自分・匿名投稿は除く）。
    func canModerateUser(_ user: String?) -> Bool {
        guard let user, !user.isEmpty else { return false }
        return user != username
    }

    /// 通報を運営（admin）へ送る。メッセージ本文には被通報旅程の URL を含める。
    /// 掲示板投稿は従来の reportInappropriate（InapproReport）にも記録する。
    /// - Returns: (成功したか, 表示メッセージ)
    func submitReport(target: ReportTarget, reason: String, detail: String) async -> (Bool, String) {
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
                "username": AppState.adminUsername,
                "requestID": repo.newId(),
                "abstract": String("【通報】\(target.kind.label): \(target.title)".prefix(100)),
                "detail": lines.joined(separator: "\n"),
            ])
            if target.kind == .bbsPost, let postId = target.postId, let owner = target.ownerUsername {
                _ = try? await repo.reportInappropriate(ownername: owner, postId: postId)
            }
            return (true, "通報を受け付けました。運営が内容を確認し、規約違反の投稿は非公開にします。")
        } catch is CancellationError {
            return (false, "通報を中断しました")
        } catch {
            let msg = error.localizedDescription
            return (false, msg.isEmpty ? "通報に失敗しました" : msg)
        }
    }

    /// 管理者: 通報された旅程を非公開にする（作者へ運営からの通知も送る）。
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
                // 管理者専用の updateUserTripPlan(type=13) で非公開化する。
                // バックエンド側で accessLevel=private への変更と作者への通知をまとめて行う。
                guard let updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: accessCode,
                    type: AppState.uptypeAdminHide,
                    attributes: nil
                ), updated.accessLevel == "private" else {
                    self.detailMessage = "非公開への変更に失敗しました"
                    return
                }
                self.detailPlan = updated
                self.persistDetailCache(plan: updated)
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
