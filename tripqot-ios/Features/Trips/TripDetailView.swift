import SwiftUI
import AVKit
import WebKit
import UIKit

/// 旅程の詳細画面。Android 版 `ui/TripDetailScreen.kt` を SwiftUI へ移植したもの。
/// 旅程サムネイル・翻訳・写真・ルート一覧・コメントなどを縦スクロールで表示する。
struct TripDetailView: View {
    let app: AppState
    let username: String
    let planId: String
    let accessCode: String?

    // Android の `remember { mutableStateOf(...) }` 相当のローカル状態。
    @State private var enlarge: EnlargeTarget?
    @State private var showShare = false
    @State private var showQuote = false
    @State private var showDeleteConfirm = false
    @State private var commentText = ""
    @State private var activityItem: ActivityShareItem?
    @State private var reportTarget: ReportTarget?
    @State private var blockTarget: BlockTarget?
    @State private var showAdminHide = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                if app.detailBusy {
                    LoadingRow(text: "旅程を読み込み中…")
                }
                ErrorText(message: app.detailError)
                ErrorText(message: app.detailMessage)

                if let plan = app.detailPlan {
                    // ブロック中ユーザーの旅程は内容を出さない
                    if let owner = plan.username, app.isBlocked(owner) {
                        BlockedNoticeView(app: app, username: owner, label: plan.displayName)
                    } else {
                        content(plan)
                    }
                } else {
                    Text("旅程が見つかりません。").font(.footnote)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        // 先頭で下に引っ張ると旅程の内容を最新の状態に更新する
        .refreshable { await app.refreshDetail() }
        // 表示/ルート変更時に詳細と旅程コメントを読み込む（Android の LaunchedEffect(route) 相当）
        .task(id: "\(username)#\(planId)#\(accessCode ?? "")") {
            await app.openTripDetail(owner: username, planId: planId, accessCode: accessCode)
            await app.loadPlanComments(owner: username, planId: planId)
        }
        // 写真の拡大表示
        .fullScreenCover(item: $enlarge) { target in
            EnlargePhotosView(
                app: app,
                planId: app.detailPlan?.tripPlanID,
                identityID: app.detailPlan?.identityID,
                photoIDs: target.photoIDs,
                title: target.title,
                initialIndex: target.initialIndex,
                onClose: { enlarge = nil }
            )
        }
        // 共有ダイアログ
        .sheet(isPresented: $showShare) {
            if let plan = app.detailPlan {
                ShareSheet(app: app, plan: plan, onClose: { showShare = false })
            }
        }
        // 引用ダイアログ
        .sheet(isPresented: $showQuote) {
            if let plan = app.detailPlan {
                QuoteSheet(app: app, plan: plan, onClose: { showQuote = false })
            }
        }
        // 地点のコメント & AI 質問ダイアログ（spotCommentTarget がある間だけ表示）
        .sheet(isPresented: spotCommentsPresented) {
            if let target = app.spotCommentTarget {
                SpotCommentsSheet(app: app, target: target)
            }
        }
        // エクスポートファイルの共有シート
        .sheet(item: $activityItem) { item in
            ActivityShareSheet(items: item.items)
        }
        // 通報シート・ブロック確認（App Store 1.2）
        .moderationPresenters(app: app, report: $reportTarget, block: $blockTarget)
        // 管理者: 非公開化の確認
        .alert("旅程を非公開にする", isPresented: $showAdminHide) {
            Button("非公開にする", role: .destructive) { app.adminHidePlan() }
            Button("キャンセル", role: .cancel) {}
        } message: {
            Text("「\(app.detailPlan?.tripPlanName ?? "(無題の旅程)")」を非公開にします。公開一覧・検索に表示されなくなります。")
        }
        // 削除確認
        .alert("旅程を削除", isPresented: $showDeleteConfirm) {
            Button("削除", role: .destructive) {
                Task { await app.deletePlan() }
            }
            Button("キャンセル", role: .cancel) {}
        } message: {
            Text("この旅程を削除します。よろしいですか？この操作は取り消せません。")
        }
    }

    /// 地点コメント欄の表示状態。閉じたときに AppState 側もクリアする。
    private var spotCommentsPresented: Binding<Bool> {
        Binding(
            get: { app.spotCommentTarget != nil },
            set: { if !$0 { app.closeSpotComments() } }
        )
    }

    // MARK: - 本体（plan が取得できている場合）

    @ViewBuilder
    private func content(_ plan: TripPlan) -> some View {
        TripPlanThumbnail(
            app: app,
            planId: plan.tripPlanID,
            thumbnailId: plan.tripPlanThumbnailID,
            identityID: plan.identityID,
            expenses: plan.tripExpenses,
            expensesUnit: plan.tripExpensesUnit,
            contentDescription: plan.tripPlanName
        )

        Text(plan.tripPlanName ?? "(無題の旅程)")
            .font(.title2.weight(.bold))

        // 投稿者（タップでユーザページへ）
        Text("by \(plan.displayName?.takeIfNotBlank ?? plan.username ?? "unknown")")
            .font(.caption)
            .onTapGesture {
                if let u = plan.username?.takeIfNotBlank {
                    app.navigate(.userPage(username: u))
                }
            }

        // 他人の旅程: 通報・ブロック（App Store 1.2）
        if !app.isMyPlan(plan) && !app.isAdmin && app.canModerateUser(plan.username) {
            ModerationLinks(
                onReport: {
                    reportTarget = ReportTarget(
                        kind: .plan,
                        title: plan.tripPlanName ?? "(無題の旅程)",
                        ownerUsername: plan.username,
                        ownerLabel: plan.displayName,
                        planId: plan.tripPlanID,
                        planName: plan.tripPlanName,
                        url: planReportUrl(owner: plan.username, planId: plan.tripPlanID),
                        excerpt: plan.description
                    )
                },
                onBlock: {
                    if let u = plan.username { blockTarget = BlockTarget(username: u, label: plan.displayName) }
                }
            )
        }
        // 管理者: 通報された旅程を非公開にする
        if app.isAdmin && !app.isMyPlan(plan) && plan.accessLevel != "private" {
            Button {
                showAdminHide = true
            } label: {
                Text("非公開にする（管理者）").frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .tint(.red)
            .disabled(app.detailBusy)
        }

        // タグ（翻訳があれば翻訳タグを優先）
        let shownTags = app.translatedPlan?.translatedTags ?? plan.tripPlanTags
        let tagText = shownTags?.map { "#\($0)" }.joined(separator: " ")
        if let tagText, !tagText.isEmpty {
            Text(tagText).font(.caption)
        }

        // 説明（翻訳があれば翻訳説明を優先・URL はリンク化）
        let shownDesc = app.translatedPlan?.translatedDesc ?? plan.description
        if let shownDesc, !shownDesc.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            Text(linkified(shownDesc)).font(.footnote)
        }

        // Web 版「ルート」相当: 折りたたみ地点一覧 + Google マップへ行程を渡す
        TripRouteOverviewMap(plan: plan)

        // ---- 翻訳(Web版 getTranslatedTripPlan 相当) ----
        HStack(spacing: 8) {
            Menu {
                ForEach(translateLanguages, id: \.code) { item in
                    Button(item.label) {
                        app.translatePlan(
                            owner: plan.username ?? username,
                            planId: plan.tripPlanID ?? planId,
                            accessCode: accessCode ?? plan.accessCode,
                            target: item.code
                        )
                    }
                }
            } label: {
                Text(app.translateBusy ? "…" : "Language")
            }
            .buttonStyle(.bordered)
            .disabled(app.translateBusy)

            if app.translatedPlan != nil {
                Button("原文表示") { app.clearTranslation() }
                    .buttonStyle(.bordered)
            }
        }
        ErrorText(message: app.translateError)
        if app.translatedPlan != nil {
            let targetLabel = translateLanguages.first { $0.code == app.translateTarget }?.label
                ?? app.translateTarget ?? ""
            Text("翻訳言語: \(targetLabel)").font(.caption2)
        }

        // 引用元リンク
        if let key = plan.quoteOriginTripPlanKey,
           let owner = key.username?.takeIfNotBlank,
           let id = key.tripPlanID?.takeIfNotBlank {
            Text("引用元: \(owner) の旅程")
                .font(.caption)
                .foregroundStyle(Theme.brand)
                .onTapGesture {
                    app.navigate(.tripDetail(username: owner, tripPlanID: id, accessCode: nil))
                }
        }

        // 旅程の写真一覧(Web版 TripPlanPhotoPage 相当)
        let planPhotos = plan.tripPlanPhotoList?.compactMap { $0.photoID?.takeIfNotBlank } ?? []
        if !planPhotos.isEmpty {
            PlanPhotoGallery(app: app, plan: plan, photoIDs: planPhotos) { enlarge = $0 }
        }

        Text("いいね \(plan.likedCount ?? 0)  引用 \(plan.quotedCount ?? 0)  閲覧 \(plan.views ?? 0)")
            .font(.caption2)

        actionButtons(plan)

        ErrorText(message: app.deletePlanError)

        Text("旅程").font(.headline.weight(.bold))

        let routes = plan.routes ?? []
        let owner = plan.username ?? username
        let pid = plan.tripPlanID ?? planId
        ForEach(Array(routes.enumerated()), id: \.offset) { index, route in
            RouteCard(
                index: index,
                route: route,
                app: app,
                plan: plan,
                owner: owner,
                planId: pid,
                translatedPlan: app.translatedPlan,
                onEnlarge: { enlarge = $0 }
            )
        }

        // ---- コメント(Web版の旅程コメント = 掲示板システムを tripPlanID で流用) ----
        Divider().padding(.top, 8)
        Text("コメント (\(app.planComments.filter { $0.deleted != true }.count))")
            .font(.headline.weight(.bold))

        if app.planCommentsBusy {
            LoadingRow(text: "コメントを読み込み中…")
        }
        ErrorText(message: app.planCommentsError)
        if !app.planCommentsBusy && app.planComments.isEmpty {
            Text("まだコメントはありません。").font(.footnote)
        }
        ForEach(app.visiblePosts(app.planComments.filter { $0.deleted != true })) { post in
            CommentRow(
                app: app,
                post: post,
                onReport: {
                    reportTarget = commentReportTarget(
                        post, planOwner: plan.username, planId: plan.tripPlanID, planName: plan.tripPlanName
                    )
                },
                onBlock: { u in blockTarget = BlockTarget(username: u, label: post.displayName) }
            )
        }

        TextField("コメントを入力", text: $commentText, axis: .vertical)
            .lineLimit(3...6)
            .textFieldStyle(.roundedBorder)
            .disabled(app.username == nil)
            .frame(maxWidth: .infinity)

        Button {
            let content = commentText
            app.postPlanComment(owner: username, planId: planId, content: content)
            commentText = ""
        } label: {
            Text(app.planCommentSending ? "送信中…" : "コメントする").frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .tint(Theme.brand)
        .disabled(app.username == nil || commentText.trimmed.isEmpty || app.planCommentSending)

        if app.username == nil {
            Text("コメントするにはログインしてください。")
                .font(.footnote)
                .foregroundStyle(.red)
        }
        if let message = app.planCommentMessage {
            Text(message).font(.footnote)
        }
    }

    // MARK: - 操作ボタン行

    @ViewBuilder
    private func actionButtons(_ plan: TripPlan) -> some View {
        HStack(spacing: 6) {
            if app.isAdmin {
                // おすすめは公開旅程のみ表示(非公開には付けない)
                if plan.accessLevel == "public" {
                    let recommended = plan.tripPlanCategories?.contains(AppState.recommendCategory) == true
                    ActionButton(title: recommended ? "★おすすめ" : "☆おすすめ", enabled: !app.detailBusy) {
                        app.toggleRecommendCategory()
                    }
                }
            } else {
                let liked = app.isLiked(plan)
                ActionButton(title: liked ? "いいね解除" : "いいね") {
                    app.toggleLike()
                }
                ActionButton(title: "共有") {
                    showShare = true
                }
                if !app.isMyPlan(plan) {
                    ActionButton(title: "引用") {
                        showQuote = true
                    }
                }
            }

            // エクスポートメニュー
            Menu {
                Button("Excel (CSV)") {
                    if let url = writeTripCSVFile(plan) {
                        activityItem = ActivityShareItem(items: [url])
                    }
                }
                Button("PDF") {
                    if let url = writeTripPDFFile(plan) {
                        activityItem = ActivityShareItem(items: [url])
                    }
                }
            } label: {
                Text("出力")
                    .font(.caption)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .frame(maxWidth: .infinity)

            if app.isMyPlan(plan) {
                ActionButton(title: "編集") {
                    app.navigate(.tripEdit(username: username, tripPlanID: planId))
                }
                ActionButton(title: "削除") {
                    showDeleteConfirm = true
                }
            }
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - 翻訳対応言語(Web版の target 言語コードに合わせる)

/// 翻訳先の言語。`ForEach` の id に使うため Identifiable にする。
private struct TranslateLanguage: Identifiable {
    let code: String
    let label: String
    var id: String { code }
}

private let translateLanguages: [TranslateLanguage] = [
    TranslateLanguage(code: "ja", label: "日本語"),
    TranslateLanguage(code: "en", label: "English"),
    TranslateLanguage(code: "zh-CN", label: "简体中文"),
    TranslateLanguage(code: "zh-TW", label: "繁體中文"),
    TranslateLanguage(code: "ko", label: "한국어"),
    TranslateLanguage(code: "es", label: "Español"),
]

/// Web版の旅程URL(app.tripqot.com/[username]/trips/[tripPlanID])。
private func planShareUrl(_ plan: TripPlan) -> String {
    let owner = plan.username ?? ""
    let id = plan.tripPlanID ?? ""
    let base = "https://app.tripqot.com/\(owner)/trips/\(id)"
    let code = plan.accessCode?.takeIfNotBlank
    return code.map { "\(base)?accessCode=\($0)" } ?? base
}

// MARK: - 拡大表示の対象

private struct EnlargeTarget: Identifiable {
    let id = UUID()
    let title: String?
    let photoIDs: [String]
    var initialIndex: Int = 0
}

// MARK: - 操作ボタン

private struct ActionButton: View {
    let title: String
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.caption)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .disabled(!enabled)
        .frame(maxWidth: .infinity)
    }
}

// MARK: - 旅程の写真ギャラリー

private struct PlanPhotoGallery: View {
    let app: AppState
    let plan: TripPlan
    let photoIDs: [String]
    let onEnlarge: (EnlargeTarget) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("写真 (\(photoIDs.count))").font(.subheadline.weight(.bold))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(Array(photoIDs.enumerated()), id: \.offset) { index, photoId in
                        S3ImageView(
                            app: app,
                            key: plan.tripPlanID.map { "\($0)/\(photoId)" },
                            identityID: plan.identityID,
                            contentDescription: plan.tripPlanName,
                            contentMode: .fill,
                            fill: false
                        )
                        .frame(width: 104, height: 104)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        .onTapGesture {
                            onEnlarge(
                                EnlargeTarget(title: plan.tripPlanName, photoIDs: photoIDs, initialIndex: index)
                            )
                        }
                    }
                }
            }
        }
    }
}

// MARK: - ルート1日分のカード

private struct RouteCard: View {
    let index: Int
    let route: RouteModel
    let app: AppState
    let plan: TripPlan
    let owner: String
    let planId: String
    let translatedPlan: TripPlan?
    let onEnlarge: (EnlargeTarget) -> Void

    var body: some View {
        let routeId = route.routeID ?? ""
        // 翻訳結果(translatedRoutes)には routeID/spotId が含まれないため、Web版と同様に
        // 元の並び(order)と一致する前提でインデックスで対応付ける。
        let translatedRoute = translatedPlan?.translatedRoutes?.safe(index)
        let spots = route.spots ?? []

        VStack(alignment: .leading, spacing: 8) {
            Text("\(index + 1)日目").font(.subheadline.weight(.bold))

            ForEach(Array(spots.enumerated()), id: \.offset) { i, spot in
                let translatedSpot = translatedRoute?.spots?.safe(i)
                if i > 0 {
                    let transport = transportationLabel(spot.transportation)
                    if !transport.isEmpty {
                        Text("　↓ \(transport)").font(.caption2)
                        let note = translatedSpot?.transportationNote ?? spot.transportationNote
                        if let note, !note.trimmed.isEmpty {
                            Text(linkified("　　　\(note)")).font(.caption2)
                        }
                    }
                }
                SpotRow(
                    spot: spot,
                    translatedSpot: translatedSpot,
                    routeId: routeId,
                    owner: owner,
                    planId: planId,
                    app: app,
                    plan: plan,
                    onEnlarge: onEnlarge
                )
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

// MARK: - 地点1件

private struct SpotRow: View {
    let spot: SpotModel
    let translatedSpot: TranslatedSpot?
    let routeId: String
    let owner: String
    let planId: String
    let app: AppState
    let plan: TripPlan
    let onEnlarge: (EnlargeTarget) -> Void

    @State private var placeInfoExpanded = false
    @State private var playingVideo: VideoPlayTarget?

    var body: some View {
        let spotId = spot.spotId ?? ""
        let commentCount = app.spotCommentCounts["\(routeId)/\(spotId)"] ?? 0
        let canComment = !routeId.trimmed.isEmpty && !spotId.trimmed.isEmpty

        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .center) {
                Text(translatedSpot?.name ?? spot.name ?? "(名称未設定)")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity, alignment: .leading)
                if canComment {
                    if commentCount > 0 {
                        Text("\(commentCount)").font(.caption2)
                    }
                    Button {
                        app.openSpotComments(
                            owner: owner, planId: planId, routeId: routeId, spotId: spotId,
                            spotName: spot.name ?? ""
                        )
                    } label: {
                        Image(systemName: "bubble.left")
                            .font(.caption)
                            .accessibilityLabel("コメント")
                    }
                    .buttonStyle(.borderless)
                }
            }

            let time = spotTime
            if !time.isEmpty {
                Text(time).font(.caption2).foregroundStyle(.secondary)
            }

            // 住所・最寄り駅・営業時間は折りたたみ表示(情報があるときのみ)
            let addressText = (translatedSpot?.address ?? spot.address)?.takeIfNotBlank
            let stationText = (translatedSpot?.nearestStation ?? spot.nearestStation)?.takeIfNotBlank
            let businessHour = businessHourText
            let hasPlaceInfo = addressText != nil || stationText != nil || businessHour != nil
            if hasPlaceInfo {
                Button {
                    placeInfoExpanded.toggle()
                } label: {
                    HStack {
                        Text("住所・駅・営業時間").font(.caption.weight(.semibold))
                        Spacer()
                        Image(systemName: placeInfoExpanded ? "chevron.up" : "chevron.down")
                            .font(.caption)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                if placeInfoExpanded {
                    VStack(alignment: .leading, spacing: 4) {
                        if let addressText {
                            Text("住所").font(.caption2)
                            Text(linkified(addressText)).font(.footnote)
                        }
                        if let stationText {
                            Text("最寄り駅: \(stationText)").font(.footnote)
                        }
                        if let businessHour {
                            Text("営業時間: \(businessHour)").font(.footnote)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }

            // 各地点で常に地図ボタンを出す(折りたたみの外)
            if let mapQuery = mapQueryText(addressText: addressText) {
                Button("地図で開く") {
                    let encoded = mapQuery.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? mapQuery
                    openURLString("https://www.google.com/maps/search/?api=1&query=\(encoded)")
                }
                .buttonStyle(.bordered)
            }

            let note = translatedSpot?.note ?? spot.note
            if let note, !note.trimmed.isEmpty {
                Text(linkified(note)).font(.footnote)
            }

            if let budget = spot.budget, budget > 0 {
                Text("予算 \(budget.decimalFormatted)\(spot.budgetUnit ?? "")").font(.caption2)
            }

            // 地点の写真(Web版 spot-thumbnail.tsx 相当)
            let spotPhotoIDs = spotPhotoIDs
            if !spotPhotoIDs.isEmpty {
                SpotThumbnail(
                    app: app,
                    planId: plan.tripPlanID,
                    identityID: plan.identityID,
                    name: spot.name,
                    thumbnailID: spotPhotoIDs.first,
                    photoIDs: spotPhotoIDs,
                    onClick: { onEnlarge(EnlargeTarget(title: spot.name, photoIDs: spotPhotoIDs)) }
                )
            }

            // 地点の動画(Web版 spot.tsx 相当: YouTube/TikTok or アップロード動画を再生)
            let spotVideos = SpotVideo.parseList(spot.videos)
            if !spotVideos.isEmpty {
                Text("動画").font(.caption.weight(.semibold))
                ForEach(spotVideos, id: \.self) { video in
                    Button("▶ \(SpotVideo.label(video))") {
                        playingVideo = VideoPlayTarget(video: video)
                    }
                    .font(.footnote)
                    .buttonStyle(.bordered)
                }
            }

            Divider().padding(.vertical, 4)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sheet(item: $playingVideo) { target in
            VideoPlayerSheet(
                app: app,
                planId: planId,
                identityID: plan.identityID,
                video: target.video,
                onClose: { playingVideo = nil }
            )
        }
    }

    private var spotTime: String {
        var parts: [String] = []
        if let arrival = spot.arrivalTime?.takeIfNotBlank { parts.append(arrival) }
        if let departure = spot.departureTime?.takeIfNotBlank {
            parts.append(parts.isEmpty ? departure : "-\(departure)")
        }
        return parts.joined()
    }

    private var businessHourText: String? {
        let open = spot.businessHourOpen?.takeIfNotBlank
        let close = spot.businessHourClose?.takeIfNotBlank
        guard open != nil || close != nil else { return nil }
        var text = open ?? ""
        if open != nil && close != nil { text += " - " }
        text += close ?? ""
        return text.isEmpty ? nil : text
    }

    private var spotPhotoIDs: [String] {
        let fromList = (spot.photoIDs ?? []).filter { !$0.trimmed.isEmpty }
        if !fromList.isEmpty { return fromList }
        if let thumbnail = spot.thumbnailID?.takeIfNotBlank {
            return [thumbnail]
        }
        return []
    }

    /// 地図検索用のクエリ。住所末尾の "(http...)" を除去し、空なら地点名を使う。
    private func mapQueryText(addressText: String?) -> String? {
        if let addressText {
            let cleaned = addressText
                .replacingOccurrences(of: #"\s*\(https?://[^)]+\)\s*$"#, with: "", options: .regularExpression)
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if !cleaned.isEmpty { return cleaned }
        }
        return spot.name?.takeIfNotBlank
    }
}

// MARK: - 動画再生の対象

private struct VideoPlayTarget: Identifiable {
    let id = UUID()
    let video: String
}

// MARK: - コメント1件

private struct CommentRow: View {
    let app: AppState
    let post: BbsPost
    let onReport: () -> Void
    let onBlock: (String) -> Void

    /// 投稿者をブロックできる場合のみ「ブロック」を出す（自分・匿名投稿は対象外）。
    private var blockAction: (() -> Void)? {
        guard let author = post.username, app.canModerateUser(author) else { return nil }
        let action = onBlock
        return { action(author) }
    }

    var body: some View {
        let isMine = app.username != nil && post.username == app.username
        VStack(alignment: .leading, spacing: 4) {
            Text(post.displayName?.takeIfNotBlank ?? post.username ?? "")
                .font(.caption.weight(.semibold))
            Text(post.content ?? "").font(.footnote)
            Text(post.createdOn ?? "").font(.caption2).foregroundStyle(.secondary)
            if !isMine && post.postId != nil {
                ModerationLinks(onReport: onReport, onBlock: blockAction)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}

/// コメントの通報対象を作る。
private func commentReportTarget(
    _ post: BbsPost, planOwner: String?, planId: String?, planName: String?
) -> ReportTarget {
    let content = post.content ?? ""
    let head = String(content.prefix(30))
    return ReportTarget(
        kind: .comment,
        title: head.isEmpty ? "コメント" : head,
        ownerUsername: post.username,
        ownerLabel: post.displayName,
        planId: planId,
        planName: planName,
        postId: post.postId,
        topicId: post.topicId,
        url: planReportUrl(owner: planOwner, planId: planId),
        excerpt: post.content
    )
}

// MARK: - 地点コメント & AI 質問ダイアログ

private struct SpotCommentsSheet: View {
    let app: AppState
    let target: SpotCommentTarget

    @State private var text = ""
    @State private var askAI = false
    @State private var anonymous = false
    @State private var reportTarget: ReportTarget?
    @State private var blockTarget: BlockTarget?

    var body: some View {
        // 地点名が空なら "地点" とする
        let title = target.spotName.trimmed.isEmpty ? "地点" : target.spotName
        let visible = app.visiblePosts(app.spotComments.filter { $0.deleted != true })

        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("\(title) のコメント").font(.headline)
                Spacer()
                Button("閉じる") { app.closeSpotComments() }
                    .font(.footnote)
            }

            if app.spotCommentsBusy {
                LoadingRow(text: "コメントを読み込み中…")
            }
            ErrorText(message: app.spotCommentsError)

            if !app.spotCommentsBusy && visible.isEmpty {
                Text("まだコメントはありません。").font(.footnote)
            }
            if !visible.isEmpty {
                ScrollView {
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(visible) { post in
                            CommentRow(
                                app: app,
                                post: post,
                                onReport: {
                                    reportTarget = commentReportTarget(
                                        post,
                                        planOwner: app.detailPlan?.username,
                                        planId: app.detailPlan?.tripPlanID,
                                        planName: app.detailPlan?.tripPlanName
                                    )
                                },
                                onBlock: { u in blockTarget = BlockTarget(username: u, label: post.displayName) }
                            )
                        }
                    }
                }
                .frame(maxHeight: 240)
            }

            Divider()

            HStack {
                Toggle("AIに質問", isOn: $askAI).disabled(app.spotCommentSending)
                Toggle("匿名", isOn: $anonymous).disabled(app.spotCommentSending)
            }
            .font(.footnote)

            TextField(askAI ? "AIへの質問" : "コメントを入力", text: $text, axis: .vertical)
                .lineLimit(2...5)
                .textFieldStyle(.roundedBorder)
                .disabled(app.username == nil || app.spotCommentSending)
                .frame(maxWidth: .infinity)

            Button {
                let content = text
                app.postSpotComment(content: content, askAI: askAI, anonymous: anonymous)
                text = ""
            } label: {
                Text(buttonTitle).frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            .disabled(app.username == nil || text.trimmed.isEmpty || app.spotCommentSending)

            if let message = app.spotCommentMessage {
                Text(message).font(.footnote)
            }
            if app.username == nil {
                Text("コメントするにはログインしてください。")
                    .font(.footnote)
                    .foregroundStyle(.red)
            }
        }
        .padding(16)
        .moderationPresenters(app: app, report: $reportTarget, block: $blockTarget)
    }

    private var buttonTitle: String {
        if app.spotCommentSending { return "送信中…" }
        if askAI { return "AIに質問" }
        return "コメントする"
    }
}

// MARK: - 共有ダイアログ(Web版 share-button.tsx 相当)

private struct ShareSheet: View {
    let app: AppState
    let plan: TripPlan
    let onClose: () -> Void

    @State private var copied = false
    @State private var activity: ActivityShareItem?

    private var url: String { planShareUrl(plan) }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("旅程を共有").font(.headline)
            Text(url).font(.footnote)

            Button {
                UIPasteboard.general.string = url
                copied = true
            } label: {
                Text("リンクをコピー").frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)

            if copied {
                Text("コピーしました").font(.caption2)
            }

            Button {
                activity = ActivityShareItem(items: [url])
            } label: {
                Text("他のアプリで共有").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)

            Button("閉じる", action: onClose)
        }
        .padding(20)
        .presentationDetents([.medium])
        .sheet(item: $activity) { item in
            ActivityShareSheet(items: item.items)
        }
    }
}

// MARK: - 引用ダイアログ(Web版 execute-quote-button)

private struct QuoteSheet: View {
    let app: AppState
    let plan: TripPlan
    let onClose: () -> Void

    @State private var startId = ""
    @State private var endId = ""

    private var spots: [SpotModel] {
        plan.routes?.flatMap { $0.spots ?? [] } ?? []
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("旅程を引用").font(.headline)
            Text("引用する範囲の開始地点と終了地点を選択してください。").font(.footnote)
            SpotSelectMenu(label: "開始地点", spots: spots, selectedId: startId) { startId = $0 }
            SpotSelectMenu(label: "終了地点", spots: spots, selectedId: endId) { endId = $0 }

            HStack {
                Button("キャンセル", action: onClose)
                    .buttonStyle(.bordered)
                Spacer()
                Button("引用する") {
                    app.quotePlan(origin: plan, startSpotId: startId, endSpotId: endId)
                    onClose()
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)
                .disabled(startId.trimmed.isEmpty || endId.trimmed.isEmpty)
            }
        }
        .padding(20)
        .presentationDetents([.medium])
    }
}

/// 地点を選ぶドロップダウン（Android `SpotDropdown` 相当）。
private struct SpotSelectMenu: View {
    let label: String
    let spots: [SpotModel]
    let selectedId: String
    let onSelect: (String) -> Void

    private var selectedName: String {
        spots.first { $0.spotId == selectedId }?.name ?? "未選択"
    }

    var body: some View {
        Menu {
            ForEach(spots, id: \.spotId) { spot in
                Button(spot.name ?? "(名称未設定)") { onSelect(spot.spotId ?? "") }
            }
        } label: {
            Text("\(label): \(selectedName)").frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
    }
}

// MARK: - 動画再生ダイアログ

/// 再生ソース(埋め込みURL or S3署名付き直リンク)を非同期に解決して再生する。
private struct VideoPlayerSheet: View {
    let app: AppState
    let planId: String
    let identityID: String?
    let video: String
    let onClose: () -> Void

    @State private var embedURL: String?
    @State private var directURL: String?
    @State private var loadError: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(SpotVideo.label(video)).font(.subheadline.weight(.semibold))
                Spacer()
                Button("閉じる", action: onClose)
            }

            ZStack {
                Color.black
                if let loadError {
                    Text(loadError).foregroundStyle(.white).font(.footnote).padding(16)
                } else if let embedURL {
                    WebViewRepresentable(urlString: embedURL)
                } else if let directURL, let url = URL(string: directURL) {
                    VideoPlayer(player: AVPlayer(url: url))
                } else {
                    ProgressView()
                }
            }
            .aspectRatio(16.0 / 9.0, contentMode: .fit)
            .background(Color.black)
            .frame(maxWidth: .infinity)
        }
        .padding(16)
        .task(id: video) { await resolveSource() }
    }

    /// YouTube/TikTok/Web は埋め込みURL、アップロード動画は署名付き直リンクを取得する。
    private func resolveSource() async {
        loadError = nil
        embedURL = nil
        directURL = nil
        switch SpotVideo.parse(video) {
        case .youtube(let url), .tiktok(let url):
            embedURL = url
        case .web(let url):
            embedURL = url
        case .s3(let stored):
            let key = SpotVideo.resolveStorageKey(planId: planId, stored: stored)
            if let url = await app.imageUrl(key: key, identityId: identityID) {
                directURL = url
            } else {
                loadError = "動画URLの取得に失敗しました"
            }
        }
    }
}

// MARK: - WebView ラッパー（YouTube/TikTok/Web の埋め込み再生用）

private struct WebViewRepresentable: UIViewRepresentable {
    let urlString: String

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        guard let url = URL(string: urlString) else { return }
        if webView.url != url {
            webView.load(URLRequest(url: url))
        }
    }
}

// MARK: - 共有シート(UIActivityViewController ラッパー)

private struct ActivityShareItem: Identifiable {
    let id = UUID()
    let items: [Any]
}

private struct ActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - ローカル補助

private extension Array {
    /// 範囲外なら nil を返す安全な添字アクセス（Android `getOrNull` 相当）。
    func safe(_ index: Int) -> Element? {
        guard index >= 0, index < count else { return nil }
        return self[index]
    }
}

private extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }

    /// 空白（または nil）なら nil を返す（Android `takeIf { it.isNotBlank() }` 相当）。
    var takeIfNotBlank: String? { trimmed.isEmpty ? nil : self }
}

private extension Int {
    /// 3桁区切りの文字列（Android `"%,d".format` 相当）。
    var decimalFormatted: String {
        NumberFormatter.localizedString(from: NSNumber(value: self), number: .decimal)
    }
}

#Preview {
    TripDetailView(app: AppState.shared, username: "", planId: "", accessCode: nil)
}
