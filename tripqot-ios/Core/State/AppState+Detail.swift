import Foundation

/// 旅程詳細・コメント・翻訳・ユーザページ・作成まわりの操作。
/// Android 版 `ui/AppViewModel.kt` の該当メソッドを忠実に移植したもの。
extension AppState {

    // MARK: - 旅程詳細（バックグラウンド更新）

    /// 詳細画面をブロックせずにネットから差し替える。
    /// キャッシュ表示中の失敗は握りつぶし、画面上の旅程は残す。
    func refreshDetailInBackground(
        owner: String,
        planId: String,
        accessCode: String?,
        countView: Bool
    ) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                guard let loaded = try await self.fetchDetailPlan(
                    owner: owner, planId: planId, accessCode: accessCode
                ) else { return }
                // 別の旅程を開いていたら結果を捨てる
                if let current = self.detailPlan?.tripPlanID, current != planId { return }
                self.detailPlan = loaded
                self.persistDetailCache(plan: loaded)
                await self.loadSpotCommentCounts(owner: owner, planId: planId)
                self.maybeAutoTranslate(owner: owner, planId: planId, accessCode: accessCode, plan: loaded)
                if countView && owner != self.username {
                    _ = try? await self.repo.addTripPlanViews(username: owner, tripPlanID: planId)
                }
            } catch {
                // キャッシュ表示を維持
            }
        }
    }

    /// 表示中の旅程詳細をネットから再読み込みする（プル・トゥ・リフレッシュ用）。
    /// 成功時は詳細・ルート概要キャッシュを更新する。
    func refreshDetail() {
        guard let plan = detailPlan,
              let owner = plan.username,
              let planId = plan.tripPlanID else { return }
        detailBusy = true
        detailError = nil
        let accessCode = detailAccessCode
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.detailBusy = false }
            do {
                let loaded = try await self.fetchDetailPlan(
                    owner: owner, planId: planId, accessCode: accessCode
                )
                self.detailPlan = loaded
                if let loaded {
                    self.persistDetailCache(plan: loaded)
                    // 旅程が変わったのでルート概要は作り直す
                    TripLocalCache.invalidateMap(planId: planId)
                    await self.loadSpotCommentCounts(owner: owner, planId: planId)
                    self.maybeAutoTranslate(owner: owner, planId: planId, accessCode: accessCode, plan: loaded)
                }
            } catch is CancellationError {
                return
            } catch {
                self.detailError = self.localizedPlanError(error, fallback: "旅程の読み込みに失敗しました")
            }
        }
    }

    /// 自分の旅程は getTripPlan、他人の旅程は getPublishedTripPlan（管理者は非公開も取得）。
    func fetchDetailPlan(owner: String, planId: String, accessCode: String?) async throws -> TripPlan? {
        if owner == username {
            return try await repo.getTripPlan(username: owner, tripPlanID: planId)
        } else if isAdmin {
            return try await repo.getPublishedTripPlan(
                username: owner, tripPlanID: planId, accessCode: accessCode, asAdmin: true
            )
        } else {
            return try await repo.getPublishedTripPlan(
                username: owner, tripPlanID: planId, accessCode: accessCode, asAdmin: false
            )
        }
    }

    /// 旅程を端末キャッシュへ保存。ルート変更時は概要マップも無効化する。
    func persistDetailCache(plan: TripPlan, invalidateMap: Bool = false) {
        TripLocalCache.saveDetail(plan: plan)
        if invalidateMap, let id = plan.tripPlanID {
            TripLocalCache.invalidateMap(planId: id)
        }
    }

    /// 編集後の旅程を詳細・編集状態へ反映し、キャッシュを更新する。
    func applyUpdatedPlan(plan: TripPlan, asEdit: Bool = true) {
        if asEdit { editPlan = plan }
        if detailPlan?.tripPlanID == plan.tripPlanID { detailPlan = plan }
        persistDetailCache(plan: plan, invalidateMap: true)
    }

    func isMyPlan(_ plan: TripPlan?) -> Bool {
        guard let owner = plan?.username else { return false }
        return owner == username
    }

    func isLiked(_ plan: TripPlan?) -> Bool {
        guard let username else { return false }
        return plan?.likedUsernames?.contains(username) == true
    }

    // MARK: - おすすめ / いいね

    /// おすすめカテゴリの追加/削除（管理者のみ・公開旅程向け）。
    func toggleRecommendCategory() {
        guard let plan = detailPlan else { return }
        guard isAdmin else {
            detailMessage = "管理者のみおすすめを設定できます"
            return
        }
        guard plan.accessLevel == "public" else {
            detailMessage = "非公開の旅程にはおすすめを付けられません"
            return
        }
        guard let owner = plan.username, let planId = plan.tripPlanID else { return }
        let has = plan.tripPlanCategories?.contains(AppState.recommendCategory) == true
        detailBusy = true
        let accessCode = detailAccessCode
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.detailBusy = false }
            do {
                let updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: accessCode,
                    type: has ? AppState.uptypeCtgrDel : AppState.uptypeCtgrAdd,
                    categoryName: AppState.recommendCategory
                )
                if let updated {
                    self.detailPlan = updated
                    self.persistDetailCache(plan: updated)
                }
                self.detailMessage = has ? "おすすめから外しました" : "おすすめに追加しました"
            } catch is CancellationError {
                return
            } catch {
                self.detailMessage = self.localizedPlanError(error, fallback: "おすすめの更新に失敗しました")
            }
        }
    }

    /// いいねの追加/解除（ログイン必須）。成功時は詳細を更新する。
    func toggleLike() {
        guard let plan = detailPlan else { return }
        guard let user = username else {
            detailMessage = "いいねするにはログインしてください"
            return
        }
        guard let owner = plan.username, let planId = plan.tripPlanID else { return }
        Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                let liked = self.isLiked(plan)
                var updated = plan
                if liked {
                    _ = try await self.repo.removeLikeToTripPlan(username: owner, tripPlanID: planId)
                    updated.likedUsernames = plan.likedUsernames?.filter { $0 != user } ?? []
                    updated.likedCount = max((plan.likedCount ?? 1) - 1, 0)
                } else {
                    _ = try await self.repo.addLikeToTripPlan(username: owner, tripPlanID: planId)
                    updated.likedUsernames = (plan.likedUsernames ?? []) + [user]
                    updated.likedCount = (plan.likedCount ?? 0) + 1
                }
                self.detailPlan = updated
                self.detailMessage = nil
            } catch is CancellationError {
                return
            } catch {
                self.detailMessage = self.localizedPlanError(error, fallback: "いいねの更新に失敗しました")
            }
        }
    }

    // MARK: - 旅程のコメント

    /// 旅程のコメント（掲示板システムを tripPlanID で流用）を読み込む。
    func loadPlanComments(owner: String, planId: String) {
        planCommentsBusy = true
        planCommentsError = nil
        let member = username != nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.planCommentsBusy = false }
            do {
                self.planComments = try await self.repo.listTopicPosts(
                    ownername: owner, tripPlanID: planId, member: member
                )
            } catch is CancellationError {
                return
            } catch {
                self.planCommentsError = self.localizedPlanError(error, fallback: "コメントの読み込みに失敗しました")
            }
        }
    }

    /// 旅程へコメントを投稿する（ログイン必須）。
    func postPlanComment(owner: String, planId: String, content: String) {
        guard username != nil else {
            planCommentMessage = "コメントするにはログインしてください"
            return
        }
        if content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            planCommentMessage = "コメントを入力してください"
            return
        }
        planCommentSending = true
        planCommentMessage = nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.planCommentSending = false }
            do {
                _ = try await self.repo.postBbs(
                    content: content, askAI: false, anonymous: false,
                    ownername: owner, tripPlanID: planId
                )
                self.planCommentMessage = "コメントを投稿しました"
                self.loadPlanComments(owner: owner, planId: planId)
            } catch is CancellationError {
                return
            } catch {
                self.planCommentMessage = self.localizedPlanError(error, fallback: "コメントの投稿に失敗しました")
            }
        }
    }

    // MARK: - 地点(spot)のコメント & AI

    /// 旅程内の各地点のコメント数を取得して保持する（件数は補助情報なので失敗は無視）。
    func loadSpotCommentCounts(owner: String, planId: String) async {
        do {
            let counts = try await repo.listCommentCounts(ownername: owner, tripPlanID: planId)
            var mapped: [String: Int] = [:]
            for c in counts {
                guard let r = c.routeID?.trimmingCharacters(in: .whitespacesAndNewlines), !r.isEmpty,
                      let s = c.spotId?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty else {
                    continue
                }
                mapped["\(r)/\(s)"] = c.count ?? 0
            }
            spotCommentCounts = mapped
        } catch {
            // 件数取得の失敗は無視
        }
    }

    /// 地点のコメント欄を開く。
    func openSpotComments(
        owner: String,
        planId: String,
        routeId: String,
        spotId: String,
        spotName: String
    ) {
        spotCommentTarget = SpotCommentTarget(
            ownername: owner, tripPlanID: planId, routeID: routeId, spotId: spotId, spotName: spotName
        )
        loadSpotComments()
    }

    func closeSpotComments() {
        spotCommentTarget = nil
        spotComments = []
        spotCommentsError = nil
        spotCommentMessage = nil
    }

    /// 開いている地点のコメント一覧を取得。
    func loadSpotComments() {
        guard let t = spotCommentTarget else { return }
        spotCommentsBusy = true
        spotCommentsError = nil
        let member = username != nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.spotCommentsBusy = false }
            do {
                let posts = try await self.repo.listTopicPosts(
                    ownername: t.ownername,
                    tripPlanID: t.tripPlanID,
                    routeID: t.routeID,
                    spotId: t.spotId,
                    member: member
                )
                self.spotComments = posts
                let visible = posts.filter { $0.deleted != true }.count
                self.spotCommentCounts["\(t.routeID)/\(t.spotId)"] = visible
            } catch is CancellationError {
                return
            } catch {
                self.spotCommentsError = self.localizedPlanError(error, fallback: "コメントの読み込みに失敗しました")
            }
        }
    }

    /// 地点へコメント（または AI への質問）を投稿する（ログイン必須）。
    func postSpotComment(content: String, askAI: Bool, anonymous: Bool) {
        guard let t = spotCommentTarget else { return }
        guard username != nil else {
            spotCommentMessage = "コメントするにはログインしてください"
            return
        }
        if content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            spotCommentMessage = "コメントを入力してください"
            return
        }
        spotCommentSending = true
        spotCommentMessage = nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.spotCommentSending = false }
            do {
                if askAI {
                    _ = try await self.repo.askSpotAI(
                        ownername: t.ownername,
                        tripPlanID: t.tripPlanID,
                        routeID: t.routeID,
                        spotId: t.spotId,
                        prompt: content,
                        anonymous: anonymous
                    )
                    self.spotCommentMessage = "AIが回答しました"
                } else {
                    _ = try await self.repo.postBbs(
                        content: content,
                        askAI: false,
                        anonymous: anonymous,
                        ownername: t.ownername,
                        tripPlanID: t.tripPlanID,
                        routeID: t.routeID,
                        spotId: t.spotId
                    )
                    self.spotCommentMessage = "コメントを投稿しました"
                }
                self.loadSpotComments()
            } catch is CancellationError {
                return
            } catch {
                self.spotCommentMessage = self.localizedPlanError(error, fallback: "投稿に失敗しました")
            }
        }
    }

    // MARK: - 旅程の翻訳

    /// 公開旅程を指定言語へ翻訳する（target: ja / en / zh-CN / zh-TW / ko / es）。
    func translatePlan(owner: String, planId: String, accessCode: String?, target: String) {
        translateBusy = true
        translateError = nil
        translateTarget = target
        let code: String
        if let a = accessCode, !a.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            code = a
        } else if let d = detailPlan?.accessCode, !d.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            code = d
        } else {
            code = ""
        }
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.translateBusy = false }
            do {
                guard let translated = try await self.repo.getTranslatedTripPlan(
                    username: owner, tripPlanID: planId, accessCode: code, target: target
                ) else {
                    throw GraphQLClientError.graphQL(
                        "翻訳結果を取得できませんでした。公開旅程のみ翻訳できます。しばらくして再試行してください。"
                    )
                }
                self.translatedPlan = translated
                // 翻訳結果を端末に保存し、次回同じ言語で開いた時にそのまま表示する
                TripLocalCache.saveTranslation(owner: owner, planId: planId, lang: target, plan: translated)
            } catch is CancellationError {
                return
            } catch {
                let msg = (error as NSError).localizedDescription
                let display = msg.isEmpty ? "翻訳に失敗しました" : msg
                let lower = display.lowercased()
                if lower.contains("timeout") || lower.contains("okhttp") {
                    self.translateError = "翻訳がタイムアウトしました。旅程が大きい場合は時間をおいて再試行してください。"
                } else {
                    self.translateError = display
                }
                self.translatedPlan = nil
                self.translateTarget = nil
            }
        }
    }

    /// 翻訳表示を解除して原文に戻す。
    func clearTranslation() {
        translatedPlan = nil
        translateTarget = nil
        translateError = nil
    }

    // MARK: - 公開旅程の引用

    /// 公開旅程を引用して自分の旅程を作成する（Web版 execute-quote-button.tsx と同じ）。
    /// 開始/終了地点で範囲を切り出し、写真/サムネイルの紐づけを外して新規の非公開旅程を作成する。
    func quotePlan(origin: TripPlan, startSpotId: String, endSpotId: String) {
        guard let user = username else {
            detailMessage = "引用するにはログインしてください"
            return
        }
        if startSpotId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
            endSpotId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            detailMessage = "開始地点と終了地点を選択してください"
            return
        }
        guard let originOwner = origin.username,
              !originOwner.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let originPlanId = origin.tripPlanID,
              !originPlanId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            detailMessage = "引用元の旅程情報が不正です"
            return
        }
        detailBusy = true
        detailMessage = nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.detailBusy = false }
            do {
                let routes = origin.routes ?? []
                let spotAt: (Int, Int) -> SpotModel? = { ri, si in
                    guard ri >= 0, ri < routes.count,
                          let spots = routes[ri].spots,
                          si >= 0, si < spots.count else { return nil }
                    return spots[si]
                }
                var flat: [(Int, Int)] = []
                for (ri, r) in routes.enumerated() {
                    if let spots = r.spots {
                        for (si, _) in spots.enumerated() { flat.append((ri, si)) }
                    }
                }
                guard let startIdx = flat.firstIndex(where: { spotAt($0.0, $0.1)?.spotId == startSpotId }),
                      let endIdx = flat.firstIndex(where: { spotAt($0.0, $0.1)?.spotId == endSpotId }),
                      startIdx <= endIdx else {
                    throw GraphQLClientError.graphQL("引用範囲の指定が正しくありません")
                }
                var grouped: [(Int, [SpotModel])] = []
                for i in startIdx...endIdx {
                    let (ri, si) = flat[i]
                    guard let spot = spotAt(ri, si) else { continue }
                    var adjusted = spot
                    adjusted.thumbnailID = ""
                    adjusted.photoIDs = []
                    if let existing = grouped.firstIndex(where: { $0.0 == ri }) {
                        grouped[existing].1.append(adjusted)
                    } else {
                        grouped.append((ri, [adjusted]))
                    }
                }
                let newRoutes: [[String: Any?]] = grouped.map { (_, spots) in
                    ["routeID": self.repo.newId(), "spots": spots.map { self.spotToMap($0) }]
                }
                var me = self.profile
                if me == nil {
                    me = try await self.repo.getUser(username: user)
                    self.profile = me
                }
                let newPlanId = self.repo.newId()
                let input: [String: Any?] = [
                    "username": user,
                    "tripPlanID": newPlanId,
                    "tripPlanName": origin.tripPlanName,
                    "tripPlanTags": origin.tripPlanTags ?? [String](),
                    "accessLevel": "private",
                    "identityID": me?.identityID,
                    "publicSettings": [
                        "endSpotID": "",
                        "startSpotName": "",
                        "endSpotName": "",
                        "isHideTime": false,
                        "startSpotID": "",
                    ] as [String: Any?],
                    "quoteOriginTripPlanKey": [
                        "username": originOwner,
                        "tripPlanID": originPlanId,
                    ] as [String: Any?],
                    "quoteDestinationTripPlanKeys": [String](),
                    "likedUsernames": [String](),
                    "startAt": Self.todayYYYYMMDD(),
                    "displayName": me?.displayName,
                    "hasProfileImage": me?.hasProfileImage ?? false,
                    "routes": newRoutes,
                ]
                guard let created = try await self.repo.createTripPlan(input: input) else {
                    throw GraphQLClientError.graphQL("引用した旅程の作成に失敗しました")
                }
                // 引用元に引用先キーを登録（失敗しても致命的ではない）
                _ = try? await self.repo.addTripPlanKeyToQuoteOrigin(
                    originUsername: originOwner,
                    originTripPlanID: originPlanId,
                    destinationUsername: user,
                    destinationTripPlanID: newPlanId
                )
                self.navigate(.tripDetail(username: user, tripPlanID: created.tripPlanID ?? newPlanId, accessCode: nil))
                await self.loadProfile()
                await self.loadPlans()
            } catch is CancellationError {
                return
            } catch {
                self.detailMessage = self.localizedPlanError(error, fallback: "引用に失敗しました")
            }
        }
    }

    // MARK: - ユーザページ

    /// 他人（または自分）のプロフィール・統計・公開旅程を読み込む。
    /// clear が false の場合は表示中の内容を保持したまま再取得する（プル・トゥ・リフレッシュ用）。
    func openUserPage(username: String, clear: Bool = true) {
        if username.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return }
        userPageBusy = true
        userPageError = nil
        if clear {
            userPageUser = nil
            userPageStatistics = nil
            userPagePlans = []
            userPageAvatar = nil
        }
        let admin = isAdmin
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.userPageBusy = false }
            do {
                guard let u = try await self.repo.getUser(username: username) else {
                    throw GraphQLClientError.graphQL("ユーザーが見つかりません")
                }
                self.userPageUser = u
                self.userPageStatistics = try await self.repo.getUserStatistics(username: username)
                self.userPagePlans = try await self.repo.listUserTripPlans(username: username, asAdmin: admin)
                if u.hasProfileImage == true {
                    self.userPageAvatar = await self.imageUrl(key: "profile", identityId: u.identityID)
                } else {
                    self.userPageAvatar = nil
                }
            } catch is CancellationError {
                return
            } catch {
                self.userPageError = self.localizedPlanError(error, fallback: "ユーザー情報の読み込みに失敗しました")
            }
        }
    }

    // MARK: - 旅程作成

    /// 新規旅程を作成し、作成した旅程の詳細画面へ遷移する。
    func createTripPlan(req: NewTripPlanRequest) {
        guard let user = username else {
            createError = "旅程を作成するにはログインしてください"
            return
        }
        if req.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            createError = "旅程の名前を入力してください"
            return
        }
        if req.days < 0 || req.days > AppState.maxDayNum {
            createError = "日程は0(日帰り)〜\(AppState.maxDayNum)泊で指定してください"
            return
        }
        if !isValidDate(req.startAt) {
            createError = "出発日を選択してください（形式: YYYY-MM-DD）"
            return
        }
        createBusy = true
        createError = nil
        Task { @MainActor [weak self] in
            guard let self else { return }
            defer { self.createBusy = false }
            do {
                let me = await self.ensureCurrentUserProfile()
                let planId = self.repo.newId()
                let days = req.days
                let routes = self.buildRoutes(days: days)
                let editingName: String
                if let dn = me?.displayName, !dn.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    editingName = dn
                } else {
                    editingName = user
                }
                let input: [String: Any?] = [
                    "username": user,
                    "tripPlanID": planId,
                    "tripPlanName": req.name.trimmingCharacters(in: .whitespacesAndNewlines),
                    "tripPlanTags": [self.daysTag(days)],
                    "accessLevel": "private",
                    "publicSettings": [
                        "endSpotID": "",
                        "startSpotName": "",
                        "endSpotName": "",
                        "isHideTime": false,
                        "startSpotID": "",
                    ] as [String: Any?],
                    "identityID": me?.identityID,
                    "quoteOriginTripPlanKey": [String: Any?](),
                    "quoteDestinationTripPlanKeys": [String](),
                    "likedUsernames": [String](),
                    "startAt": req.startAt.trimmingCharacters(in: .whitespacesAndNewlines),
                    "displayName": me?.displayName,
                    "hasProfileImage": me?.hasProfileImage ?? false,
                    "routes": routes,
                    "description": req.description,
                    "tripVideos": "",
                    "tripExpenses": req.expenses ?? 0,
                    "tripExpensesUnit": req.expensesUnit,
                    "editingUser": editingName,
                ]
                guard let created = try await self.repo.createTripPlan(input: input) else {
                    throw GraphQLClientError.graphQL("旅程の作成に失敗しました")
                }
                self.navigate(.tripDetail(username: user, tripPlanID: created.tripPlanID ?? planId, accessCode: nil))
                await self.loadProfile()
                await self.loadPlans()
            } catch is CancellationError {
                return
            } catch {
                self.createError = self.localizedPlanError(error, fallback: "旅程の作成に失敗しました")
            }
        }
    }

    // MARK: - 内部補助

    /// 旅程が設定言語と異なる場合のみバックグラウンドで AI 翻訳する。
    /// 同一言語（誤翻訳防止含む）や既に訳がある場合は何もしない。
    func maybeAutoTranslate(owner: String, planId: String, accessCode: String?, plan: TripPlan?) {
        guard let plan else { return }
        if translateBusy { return }
        if translatedPlan != nil { return }
        if !shouldAutoTranslate(plan) { return }
        translatePlan(owner: owner, planId: planId, accessCode: accessCode, target: appLanguage)
    }

    /// zh 系は全て zh に正規化する。
    private func normalizeLang(_ code: String) -> String {
        code.hasPrefix("zh") ? "zh" : code
    }

    /// 本文の言語を簡易判定する（クライアント側のみ、バックエンドは変更しない）。
    /// かな→ja、ハングル→ko、漢字のみ/空→ja（正文は日本語中心）、それ以外→en。
    private func detectLang(_ text: String) -> String {
        if text.isEmpty { return "ja" }
        if text.unicodeScalars.contains(where: { (0x3040...0x30FF).contains($0.value) }) { return "ja" }
        if text.unicodeScalars.contains(where: { (0xAC00...0xD7A3).contains($0.value) }) { return "ko" }
        if text.unicodeScalars.contains(where: { (0x4E00...0x9FFF).contains($0.value) }) { return "ja" }
        return "en"
    }

    /// 旅程本文をサンプリングして、設定言語と異なる場合のみ翻訳対象とする。
    private func shouldAutoTranslate(_ plan: TripPlan) -> Bool {
        var sample = ""
        if let name = plan.tripPlanName { sample += name + "\n" }
        if let desc = plan.description { sample += desc + "\n" }
        plan.routes?.forEach { route in
            route.spots?.forEach { spot in
                if let name = spot.name { sample += name + "\n" }
                if let note = spot.note { sample += note + "\n" }
            }
        }
        return detectLang(sample) != normalizeLang(appLanguage)
    }

    /// エラーから表示用メッセージを取り出す。空ならフォールバックを返す（Android の `e.message ?: fallback`）。
    private func localizedPlanError(_ error: Error, fallback: String) -> String {
        let msg = (error as NSError).localizedDescription
        return msg.isEmpty ? fallback : msg
    }

    /// 今日の日付を "yyyy-MM-dd" で返す（Android SimpleDateFormat 相当）。
    private static func todayYYYYMMDD() -> String {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
        return String(format: "%04d-%02d-%02d", comps.year ?? 0, comps.month ?? 0, comps.day ?? 0)
    }
}
