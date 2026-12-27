import Foundation
import Amplify

/// Android 版 `ui/AppViewModel.kt` の「通知・掲示板(BBS)・プロフィール編集・設定」機能を移植する。
extension AppState {

    /// Android の `e.message ?: fallback` 相当。Swift の localizedDescription が空なら fallback を使う。
    private func messageOr(_ error: Error, _ fallback: String) -> String {
        let text = error.localizedDescription
        return text.isEmpty ? fallback : text
    }

    private func isBlank(_ value: String) -> Bool {
        value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private func trimmed(_ value: String) -> String {
        value.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    // MARK: - 通知 (Android 3272-3337)

    /// 未読通知の有無を最新1件から判定する(Web版 header.tsx と同じ)。
    /// Android は viewModelScope.launch で非同期だが、基底の selectTab からは同期呼び出しのため、
    /// 先に同期でフラグをリセットしてから Task 内でネット取得する。
    func refreshNotificationBadge() {
        if username == nil {
            hasUnreadNotifications = false
            return
        }
        if profile?.isDisplayUnreadMark == false {
            hasUnreadNotifications = false
            return
        }
        Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                let latest = try await self.repo.listNotificationsFromApp(limit: 1).first?.notifiedOn
                if let latest {
                    if let checked = self.profile?.checkedLastNoticeOn {
                        self.hasUnreadNotifications = checked < latest
                    } else {
                        self.hasUnreadNotifications = true
                    }
                } else {
                    self.hasUnreadNotifications = false
                }
            } catch {
                // 未読判定の失敗は無視
            }
        }
    }

    /// 通知一覧を取得する。
    func loadNotifications() async {
        guard let user = username else { return }
        notificationsBusy = true
        notificationsError = nil
        defer { notificationsBusy = false }
        do {
            notifications = try await repo.listNotificationsFromApp(
                limit: AppState.notificationsLimit,
                username: user
            )
        } catch is CancellationError {
            return
        } catch {
            notificationsError = messageOr(error, "通知の読み込みに失敗しました")
        }
    }

    /// 通知一覧を既読にする。
    /// 未読判定 `refreshNotificationBadge()` と同じ「最新1件(limit=1)」を基準にし、
    /// 既存の `checkedLastNoticeOn` より古い値では絶対に上書きしない。
    /// (一覧(20件)の先頭だけを使うと判定側と食い違ったり、後から陳腐化した値で
    ///  上書きされて赤点が復活するため)
    func markNotificationsRead() async {
        guard let user = username else { return }
        // 判定と同じ取得(最新1件)を基準にする。取れなければ一覧の先頭で補う。
        let latest = (try? await repo.listNotificationsFromApp(limit: 1))?.first?.notifiedOn
        let listLatest = notifications.first?.notifiedOn

        var checked = profile?.checkedLastNoticeOn
        for candidate in [latest, listLatest] {
            guard let candidate else { continue }
            if checked == nil || checked! < candidate { checked = candidate }
        }

        guard let newChecked = checked else {
            // 既読にすべき通知が無い(判定側も未読にならない)
            hasUnreadNotifications = false
            return
        }
        do {
            _ = try await repo.markNotificationsRead(
                username: user,
                readNotifications: profile?.readNotifications ?? [],
                checkedLastNoticeOn: newChecked
            )
            if var p = profile {
                p.checkedLastNoticeOn = newChecked
                profile = p
            }
            hasUnreadNotifications = false
        } catch {
            // 既読保存の失敗は無視
        }
    }

    // MARK: - 掲示板(BBS) (Android 3336-3480)

    /// 掲示板トップ階層を取得する。
    func loadBbsHome() async {
        bbsBusy = true
        bbsError = nil
        defer { bbsBusy = false }
        do {
            let tops = try await repo.getBbsChannelsByParent(parentChannelId: "top")
            var assembled: [BbsTopChannel] = []
            for top in tops {
                var children: [BbsChannel] = []
                if let cid = top.channelId {
                    children = (try? await repo.getBbsChannelsByParent(parentChannelId: cid)) ?? []
                }
                assembled.append(BbsTopChannel(channel: top, children: children))
            }
            bbsTopChannels = assembled
        } catch is CancellationError {
            return
        } catch {
            bbsError = messageOr(error, "掲示板の読み込みに失敗しました")
        }
    }

    /// チャンネル内のトピック一覧を取得する(pinTop を先頭に)。
    func loadChannelTopics(channelId: String) async {
        bbsTopicsBusy = true
        bbsTopicsError = nil
        defer { bbsTopicsBusy = false }
        do {
            let topics = try await repo.listChannelTopics(
                channelId: channelId,
                member: username != nil
            )
            bbsTopics = topics.sorted { ($0.pinTop == true ? 0 : 1) < ($1.pinTop == true ? 0 : 1) }
        } catch is CancellationError {
            return
        } catch {
            bbsTopicsError = messageOr(error, "トピックの読み込みに失敗しました")
        }
    }

    /// トピック内の投稿一覧を取得する。
    func loadTopicPosts(ownername: String, topicId: String) async {
        bbsPostsBusy = true
        bbsPostsError = nil
        defer { bbsPostsBusy = false }
        do {
            bbsPosts = try await repo.listTopicPosts(
                ownername: ownername,
                topicId: topicId,
                member: username != nil
            )
        } catch is CancellationError {
            return
        } catch {
            bbsPostsError = messageOr(error, "投稿の読み込みに失敗しました")
        }
    }

    /// 通知から掲示板トピックを開く。通知には channelId が無いためトピック情報から解決する。
    func openBbsTopicFromNotification(ownername: String, topicId: String, topicTitle: String) async {
        let channelId: String
        do {
            let topics = try await repo.listChannelTopics(
                ownername: ownername,
                topicId: topicId,
                member: username != nil
            )
            channelId = topics.first?.channelId ?? ""
        } catch {
            channelId = ""
        }
        navigate(.bbsTopic(
            channelId: channelId,
            ownername: ownername,
            topicId: topicId,
            topicTitle: topicTitle
        ))
    }

    /// 新規トピックを作成する(ログイン必須)。
    func createBbsTopic(channelId: String, title: String, content: String, askAI: Bool, anonymous: Bool = false) async {
        guard username != nil else {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        let titleTrimmed = trimmed(title)
        if titleTrimmed.isEmpty || isBlank(content) {
            bbsPostMessage = "タイトルと本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            // 管理者系チャンネル(admin/announce/request)では AI アシスタントの返信を行わない
            let askAiFinal = askAI
                && channelId != AppState.adminUsername
                && channelId != AppState.cnlAnnounce
                && channelId != AppState.cnlRequest
            _ = try await repo.postBbs(
                channelId: channelId,
                topic: titleTrimmed,
                content: content,
                askAI: askAiFinal,
                anonymous: anonymous
            )
            bbsPostMessage = "トピックを作成しました"
            await loadChannelTopics(channelId: channelId)
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "トピックの作成に失敗しました")
        }
    }

    /// トピックへ返信する(ログイン必須)。
    func replyBbsTopic(ownername: String, topicId: String, channelId: String?, content: String, anonymous: Bool = false) async {
        guard username != nil else {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        if isBlank(content) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            _ = try await repo.postBbs(
                channelId: channelId,
                topicId: topicId,
                content: content,
                askAI: false,
                anonymous: anonymous
            )
            bbsPostMessage = nil
            await loadTopicPosts(ownername: ownername, topicId: topicId)
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "返信に失敗しました")
        }
    }

    // MARK: - 旅程削除 (Android 3482-3522)

    /// 自分の旅程を削除する(Web版 delete-trip-plan.tsx)。
    func deletePlan() async {
        guard let plan = detailPlan ?? editPlan,
              let owner = plan.username,
              let planId = plan.tripPlanID else { return }
        deletePlanBusy = true
        deletePlanError = nil
        defer { deletePlanBusy = false }
        do {
            _ = try await repo.deleteTripPlan(username: owner, tripPlanID: planId)
            detailPlan = nil
            await loadPlans()
            await loadProfile()
            goBack()
        } catch is CancellationError {
            return
        } catch {
            deletePlanError = messageOr(error, "旅程の削除に失敗しました")
        }
    }

    func clearDeletePlanError() {
        deletePlanError = nil
    }

    // MARK: - プロフィール編集 (Android 3515-3642)

    /// 表示名/自己紹介/SNSリンクを更新する(Web版 edit-display-name / edit-introduction / edit-sns)。
    func saveProfile(
        displayName: String,
        introduction: String,
        twitter: String,
        facebook: String,
        instagram: String,
        tiktok: String,
        youtube: String,
        nicoVideo: String,
        homepage: String
    ) async {
        guard let user = username else {
            profileEditMessage = "ログインしてください"
            return
        }
        let displayTrimmed = trimmed(displayName)
        if displayTrimmed.isEmpty {
            profileEditMessage = "表示名を入力してください"
            return
        }
        profileEditBusy = true
        profileEditMessage = nil
        defer { profileEditBusy = false }
        do {
            _ = try await repo.updateUserProfile(input: [
                "username": user,
                "displayName": displayTrimmed,
                "introduction": trimmed(introduction),
                "linkToTwitter": trimmed(twitter),
                "linkToFacebook": trimmed(facebook),
                "linkToInstagram": trimmed(instagram),
                "linkToTikTok": trimmed(tiktok),
                "linkToYouTube": trimmed(youtube),
                "linkToNicoVideo": trimmed(nicoVideo),
                "linkToHomepage": trimmed(homepage),
            ])
            profileEditMessage = "プロフィールを更新しました"
            await loadProfile()
        } catch is CancellationError {
            return
        } catch {
            profileEditMessage = messageOr(error, "プロフィールの更新に失敗しました")
        }
    }

    /// プロフィールアイコンをアップロードする(キーは Web版と同じ "profile")。
    func uploadProfileImage(file: URL) async {
        guard let me = profile, let user = me.username else { return }
        profileEditBusy = true
        profileEditMessage = nil
        defer { profileEditBusy = false }
        do {
            _ = try await repo.uploadImage(key: "profile", localFile: file)
            _ = try await repo.updateUserProfile(input: ["username": user, "hasProfileImage": true])
            do {
                avatarUrl = try await repo.getImageUrl(key: "profile", identityId: me.identityID)
            } catch {
                // URL 取得失敗時は既存の avatarUrl を維持
            }
            if var p = profile {
                p.hasProfileImage = true
                profile = p
            }
            profileEditMessage = "アイコンを更新しました"
        } catch is CancellationError {
            return
        } catch {
            profileEditMessage = messageOr(error, "アイコンの更新に失敗しました")
        }
    }

    /// 未読マーク表示設定の切り替え(Web版 confirm-hidden-unread-mark.tsx)。
    func setDisplayUnreadMark(enabled: Bool) async {
        guard let user = username else { return }
        if var p = profile {
            p.isDisplayUnreadMark = enabled
            profile = p
        }
        if !enabled { hasUnreadNotifications = false }
        do {
            _ = try await repo.updateUserProfile(input: ["username": user, "isDisplayUnreadMark": enabled])
        } catch {
            // 設定保存の失敗は無視
        }
    }

    /// メールマガジン配信の可否を切り替える(Web版 edit-magazine.tsx)。true で配信拒否。
    func setNoMagazine(refuse: Bool) async {
        guard let user = username else { return }
        if var p = profile {
            p.noMagazine = refuse
            profile = p
        }
        do {
            try await repo.updateUserNoMagazine(username: user, noMagazine: refuse)
        } catch {
            // 設定保存の失敗は無視
        }
    }

    func clearProfileEditMessage() {
        profileEditMessage = nil
    }

    // MARK: - 国 / 言語 / 設定 (Android 3757-3872)

    /// 公開旅程に含まれる国(ハッシュタグ)一覧を取得する。
    func loadPublishedCountries() async {
        if !publishedCountries.isEmpty || countriesBusy { return }
        countriesBusy = true
        defer { countriesBusy = false }
        do {
            publishedCountries = try await repo.listPublishedCountries(countries: true, language: appLanguage)
        } catch {
            // 取得失敗は無視
        }
    }

    func changeAppLanguage(code: String) {
        appLanguage = code
        UserDefaults.standard.set(code, forKey: "app_language")
        publishedCountries = []
        // 言語が変わったら翻訳表示を解除し、表示中の旅程を新言語で翻訳し直す
        clearTranslation()
        if let plan = detailPlan, let owner = plan.username, let planId = plan.tripPlanID {
            maybeAutoTranslate(owner: owner, planId: planId, accessCode: detailAccessCode, plan: plan)
        }
    }

    /// ログイン成功時に、ログイン画面で選択中の言語を端末の設定へ確定保存する。
    /// 未ログイン時のログイン画面は既定で英語（未保存なら "en"）のため、
    /// 何も選ばずログインした場合も英語がユーザー設定として保存される。
    func syncAppLanguageOnLogin() {
        UserDefaults.standard.set(appLanguage, forKey: "app_language")
    }

    /// 機能要望を送信する。匿名で掲示板の機能要望（改善）チャンネルへ投稿する。
    func sendFeatureRequest(abstract: String, detail: String) async {
        guard username != nil else {
            featureRequestMessage = "ログインしてください"
            return
        }
        let abstractTrimmed = trimmed(abstract)
        if abstractTrimmed.isEmpty {
            featureRequestMessage = "件名を入力してください"
            return
        }
        featureRequestBusy = true
        featureRequestMessage = nil
        defer { featureRequestBusy = false }
        do {
            _ = try await repo.postBbs(
                channelId: AppState.cnlRequest,
                topic: abstractTrimmed,
                content: trimmed(detail),
                askAI: false,
                anonymous: true
            )
            featureRequestMessage = "送信しました。ありがとうございます。"
        } catch is CancellationError {
            return
        } catch {
            featureRequestMessage = messageOr(error, "送信に失敗しました")
        }
    }

    func clearFeatureRequestMessage() {
        featureRequestMessage = nil
    }

    /// 退会リクエストを送信する(Web版 /withdrawal)。
    func requestWithdrawal() async {
        guard let user = username else {
            withdrawalMessage = "ログインしてください"
            return
        }
        withdrawalBusy = true
        withdrawalMessage = nil
        defer { withdrawalBusy = false }
        do {
            _ = try await repo.createWithdrawalRequest(username: user)
            let done = "アカウント削除（退会）のリクエストを受け付けました。アカウントと投稿データは運営が削除します。ログアウトしました。"
            withdrawalMessage = done
            // 申請後はログイン状態を残さない（App Store 5.1.1(v) アカウント削除）。
            // signOut はホームへ戻るため、結果はスナックバーにも表示する。
            await signOut()
            authMessage = done
        } catch is CancellationError {
            return
        } catch {
            withdrawalMessage = messageOr(error, "送信に失敗しました")
        }
    }

    func clearWithdrawalMessage() {
        withdrawalMessage = nil
    }

    /// 運営からのお知らせ（掲示板 announce チャンネルのトピック）を取得する。
    /// pinTop を先頭に、更新日時の新しい順で並べる。
    func loadAnnounceTopics() async {
        announceBusy = true
        announceError = nil
        defer { announceBusy = false }
        do {
            let topics = try await repo.listChannelTopics(
                channelId: AppState.cnlAnnounce,
                member: username != nil
            )
            announceTopics = topics.sorted { a, b in
                let ap = a.pinTop == true ? 0 : 1
                let bp = b.pinTop == true ? 0 : 1
                if ap != bp { return ap < bp }
                return (a.lastPostedOn ?? "") > (b.lastPostedOn ?? "")
            }
        } catch is CancellationError {
            return
        } catch {
            announceError = messageOr(error, "お知らせの読み込みに失敗しました")
        }
    }

    // MARK: - 掲示板(BBS) 拡張 (Android 3874-3979)

    /// チャンネル直下の子チャンネル一覧を取得する。
    func loadBbsChildChannels(channelId: String) async {
        do {
            bbsChildChannels = try await repo.getBbsChannelsByParent(parentChannelId: channelId)
        } catch {
            bbsChildChannels = []
        }
    }

    /// 投稿の編集(Web版 postBbs(postId, content))。
    func updateBbsPost(ownername: String, topicId: String, postId: String, content: String) async {
        if isBlank(content) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            _ = try await repo.postBbs(content: content, postId: postId)
            bbsPostMessage = "投稿を更新しました"
            await loadTopicPosts(ownername: ownername, topicId: topicId)
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "投稿の更新に失敗しました")
        }
    }

    /// 投稿の削除(Web版 postBbs(postId, content=null))。
    func deleteBbsPost(ownername: String, topicId: String, postId: String) async {
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            // 主貼(先頭の投稿)を削除すると、トピック(タイトル)と後続の跟贴ごと削除される
            let isMainPost = bbsPosts.first?.postId == postId
            _ = try await repo.postBbs(postId: postId)
            if isMainPost {
                bbsPostMessage = "トピックを削除しました"
                goBack()
            } else {
                bbsPostMessage = "投稿を削除しました"
                await loadTopicPosts(ownername: ownername, topicId: topicId)
            }
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "投稿の削除に失敗しました")
        }
    }

    /// 投稿へ返信する(replyPostId を指定)。
    func replyBbsPost(ownername: String, topicId: String, replyPostId: String, content: String, anonymous: Bool) async {
        guard username != nil else {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        if isBlank(content) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            _ = try await repo.postBbs(
                topicId: topicId,
                content: content,
                replyPostId: replyPostId,
                anonymous: anonymous
            )
            bbsPostMessage = nil
            await loadTopicPosts(ownername: ownername, topicId: topicId)
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "返信に失敗しました")
        }
    }

    /// 投稿を通報する(Web版 reportInappropriate)。
    func reportBbsPost(ownername: String?, postId: String) async {
        guard let owner = ownername else { return }
        bbsPostBusy = true
        bbsPostMessage = nil
        defer { bbsPostBusy = false }
        do {
            _ = try await repo.reportInappropriate(ownername: owner, postId: postId)
            bbsPostMessage = "通報しました。ご協力ありがとうございます。"
        } catch is CancellationError {
            return
        } catch {
            bbsPostMessage = messageOr(error, "通報に失敗しました")
        }
    }

    // MARK: - 掲示板 リアルタイム購読 (Android 3981-4038)

    // Android は GraphQL subscribe(onCreateBbsPost / onCreateBbsTopic) を購読し、
    // 新規投稿・新規トピックが届いたら一覧へ自動追記する。iOS も GraphQLClient.subscribe
    // (Amplify の API subscription) を使い、同じ挙動を移植する。画面離脱時に cancel する。

    /// トピックの新規投稿を購読して一覧へ自動追記する。
    func subscribeTopicPosts(topicId: String) {
        stopTopicPostsSubscription()
        topicPostsSubscriptionTask = Task { @MainActor [weak self] in
            guard let self else { return }
            let sequence: AmplifyAsyncThrowingSequence<GraphQLSubscriptionEvent<OnCreateBbsPostData>> =
                GraphQLClient.subscribe(
                    apiName: self.username != nil ? APIName.userPools : APIName.iam,
                    document: GraphQLDocuments.onCreateBbsPost,
                    variables: ["topicId": topicId]
                )
            do {
                for try await event in sequence {
                    if Task.isCancelled { break }
                    guard case .data(let result) = event,
                          case .success(let payload) = result,
                          let post = payload.onCreateBbsPost else { continue }
                    if post.deleted != true && !self.bbsPosts.contains(where: { $0.postId == post.postId }) {
                        self.bbsPosts.append(post)
                    }
                }
            } catch {
                // 購読終了(キャンセル含む)は無視
            }
        }
    }

    func stopTopicPostsSubscription() {
        topicPostsSubscriptionTask?.cancel()
        topicPostsSubscriptionTask = nil
    }

    /// チャンネルの新規トピックを購読して一覧へ自動追記する。
    func subscribeChannelTopics(channelId: String) {
        stopChannelTopicsSubscription()
        channelTopicsSubscriptionTask = Task { @MainActor [weak self] in
            guard let self else { return }
            let sequence: AmplifyAsyncThrowingSequence<GraphQLSubscriptionEvent<OnCreateBbsTopicData>> =
                GraphQLClient.subscribe(
                    apiName: self.username != nil ? APIName.userPools : APIName.iam,
                    document: GraphQLDocuments.onCreateBbsTopic,
                    variables: ["channelId": channelId]
                )
            do {
                for try await event in sequence {
                    if Task.isCancelled { break }
                    guard case .data(let result) = event,
                          case .success(let payload) = result,
                          let topic = payload.onCreateBbsTopic else { continue }
                    if !self.bbsTopics.contains(where: { $0.ownername == topic.ownername && $0.topicId == topic.topicId }) {
                        self.bbsTopics.insert(topic, at: 0)
                    }
                }
            } catch {
                // 購読終了(キャンセル含む)は無視
            }
        }
    }

    func stopChannelTopicsSubscription() {
        channelTopicsSubscriptionTask?.cancel()
        channelTopicsSubscriptionTask = nil
    }
}
