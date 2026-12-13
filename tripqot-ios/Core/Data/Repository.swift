import Foundation
import Amplify

/// tripqot のデータアクセス(旅程・掲示板・AI アドバイザー等)を扱うリポジトリ。
/// Android 版 `data/AiChatRepository.kt` と同一の GraphQL 操作・API 認証モード。
final class Repository {

    static let shared = Repository()
    private init() {}

    private let api = GraphQLClientSelf()

    /// nanoid(14) 相当の ID を生成する。
    func newId() -> String {
        String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(14))
    }

    // MARK: - AI アドバイザー

    /// 新規 AI 相談トピックを作成する(Web版 create-aitheme.tsx の newAIBbs と同じ)。
    func newAIBbs(
        destination: String,
        purpose: String,
        language: String = "ja",
        anonymous: Bool = false
    ) async throws -> PostBbsResult? {
        let data: NewAIBbsData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.newAIBbs,
            variables: [
                "newTheme": ["destination": destination, "purpose": purpose],
                "language": language,
                "anonymous": anonymous,
            ]
        )
        return data.newAIBbs
    }

    /// 新規相談の AI 回答が書き込まれるまでポーリングする。
    func waitForNewThemeAnswer(
        ownername: String,
        topicId: String,
        postId: String,
        maxAttempts: Int = 60,
        intervalMs: UInt64 = 1000
    ) async throws -> String {
        for _ in 0..<maxAttempts {
            try await Task.sleep(nanoseconds: intervalMs * 1_000_000)
            let posts = try await listTopicPosts(ownername: ownername, topicId: topicId, member: true)
            if let content = posts.first(where: { $0.postId == postId })?.content, !content.isEmpty {
                return content
            }
        }
        throw GraphQLClientError.graphQL("タイムアウトしました。時間をおいて再度お試しください。")
    }

    /// AI 相談トピックへの追加質問。postBbs(askAI=true) で投稿し AI 回答をポーリングする。
    func askFollowUp(
        channelId: String,
        ownername: String,
        topicId: String,
        prompt: String,
        maxAttempts: Int = 60,
        intervalMs: UInt64 = 1000
    ) async throws -> String {
        guard let userPost = try await postBbs(
            channelId: channelId,
            topicId: topicId,
            content: prompt,
            askAI: true,
            anonymous: false
        ), let userPostId = userPost.postId else {
            throw GraphQLClientError.graphQL("質問の投稿に失敗しました")
        }
        for _ in 0..<maxAttempts {
            try await Task.sleep(nanoseconds: intervalMs * 1_000_000)
            let posts = try await listTopicPosts(ownername: ownername, topicId: topicId, member: true)
            if let content = posts.first(where: { $0.replyPostId == userPostId })?.content, !content.isEmpty {
                return content
            }
        }
        throw GraphQLClientError.graphQL("タイムアウトしました。時間をおいて再度お試しください。")
    }

    // MARK: - 公開旅程タイムライン

    /// 公開された旅程の一覧を総件数つきで取得(ページング用)。管理者は非公開も含む。
    func listPublishedTripPlansPage(
        page: Int = 1,
        orderBy: String = "firstPublishedOn",
        asAdmin: Bool = false
    ) async throws -> ListPublishedTripPlansResult? {
        let data: ListPublishedTripPlansData = try await GraphQLClient.query(
            apiName: asAdmin ? APIName.userPools : APIName.iam,
            document: GraphQLDocuments.listPublishedTripPlans,
            variables: ["page": page, "orderBy": orderBy]
        )
        return data.listPublishedTripPlans
    }

    /// 特定ユーザの旅程一覧。管理者は非公開も含む。
    /// NOTE: バックエンドは username 指定時に orderBy を併用できないため page/orderBy は渡さない。
    func listUserTripPlans(username: String, asAdmin: Bool = false) async throws -> [TripPlanOverview] {
        let data: ListPublishedTripPlansData = try await GraphQLClient.query(
            apiName: asAdmin ? APIName.userPools : APIName.iam,
            document: GraphQLDocuments.listPublishedTripPlans,
            variables: ["username": username]
        )
        return data.listPublishedTripPlans?.tripPlanOverviews ?? []
    }

    /// 自分の旅程一覧(Web版 fetchMyPlans / USER_POOLS)。更新日時の降順に並べ替えて返す。
    func listMyTripPlans(username: String) async throws -> [TripPlanOverview] {
        let data: ListTripPlansData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.listTripPlans,
            variables: ["username": username]
        )
        let items = data.listTripPlans?.items ?? []
        return items.map { $0.toOverview() }.sorted { ($0.updatedOn ?? "") > ($1.updatedOn ?? "") }
    }

    // MARK: - ユーザ / プロフィール

    /// ユーザ情報を取得(Web版 getOtherUser と同じ / AWS_IAM)
    func getUser(username: String) async throws -> UserProfile? {
        let data: GetUserData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.getUser,
            variables: ["username": username]
        )
        return data.getUser
    }

    /// 会員登録直後の User 初期レコード作成(USER_POOLS)。
    func createUser(input: [String: Any?]) async throws -> UserProfile? {
        let data: CreateUserData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.createUser,
            variables: ["input": input]
        )
        return data.createUser
    }

    /// ユーザ統計情報を取得(AWS_IAM)
    func getUserStatistics(username: String) async throws -> UserStatistics? {
        let data: GetUserStatisticsData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.getUserStatistics,
            variables: ["username": username]
        )
        return data.getUserStatistics
    }

    /// 自分の現在ポイントを取得(USER_POOLS)
    func getUserPointResource(username: String) async throws -> UserPointResource? {
        let data: GetUserPointResourceData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.getUserPointResource,
            variables: ["username": username]
        )
        return data.getUserPointResource
    }

    /// メールマガジン配信の拒否設定を保存(USER_POOLS)
    func updateUserNoMagazine(username: String, noMagazine: Bool) async throws {
        let _: UpdateUserData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.updateUser,
            variables: ["input": ["username": username, "noMagazine": noMagazine]]
        )
    }

    /// プロフィール(表示名/自己紹介/SNSリンク等)を更新(USER_POOLS)
    func updateUserProfile(input: [String: Any?]) async throws -> UpdateUserProfileResult? {
        let data: UpdateUserProfileData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.updateUserProfile,
            variables: ["input": input]
        )
        return data.updateUser
    }

    // MARK: - 画像(S3 protected)

    /// S3(protected)の画像URLを取得する(失敗時は nil)。
    func getImageUrl(key: String, identityId: String? = nil) async throws -> String {
        let options = StorageGetURLRequest.Options(
            accessLevel: .protected,
            targetIdentityId: identityId
        )
        let url = try await Amplify.Storage.getURL(key: key, options: options)
        return url.absoluteString
    }

    /// S3(protected)へ画像をアップロードする。最大3回リトライ(2秒×試行回数のバックオフ)。
    /// Android 版 `AiChatRepository.uploadImage` と同じ挙動。アップロード後の key を返す。
    @discardableResult
    func uploadImage(
        key: String,
        localFile: URL,
        contentType: String = "image/jpeg"
    ) async throws -> String {
        var lastError: Error?
        for attempt in 1...Self.uploadMaxAttempts {
            do {
                return try await uploadImageOnce(key: key, localFile: localFile, contentType: contentType)
            } catch {
                lastError = error
                if attempt < Self.uploadMaxAttempts {
                    try? await Task.sleep(nanoseconds: UInt64(attempt) * 2_000_000_000)
                }
            }
        }
        throw lastError ?? GraphQLClientError.graphQL("アップロードに失敗しました")
    }

    /// アップロード1回分(Android 版 `uploadImageOnce` 相当)。
    private func uploadImageOnce(
        key: String,
        localFile: URL,
        contentType: String
    ) async throws -> String {
        let options = StorageUploadFileRequest.Options(
            accessLevel: .protected,
            contentType: contentType
        )
        let task = Amplify.Storage.uploadFile(key: key, local: localFile, options: options)
        let result = try await task.value
        return result.key
    }

    /// S3(protected)から画像をダウンロードして Data で返す。
    /// Android 版 `AiChatRepository.downloadImage` は URL 経由でファイルへ保存するが、
    /// iOS では Storage API の downloadData で直接 Data を取得する(意味は等価)。
    func downloadImage(key: String, identityId: String? = nil) async throws -> Data {
        let options = StorageDownloadDataRequest.Options(
            accessLevel: .protected,
            targetIdentityId: identityId
        )
        let task = Amplify.Storage.downloadData(key: key, options: options)
        return try await task.value
    }

    /// S3(protected)の画像を削除する(Android 版 `AiChatRepository.removeImage` 相当)。
    func removeImage(key: String) async throws {
        let options = StorageRemoveRequest.Options(accessLevel: .protected)
        _ = try await Amplify.Storage.remove(key: key, options: options)
    }

    /// アップロードの最大試行回数(Android 版 UPLOAD_MAX_ATTEMPTS と同一)。
    private static let uploadMaxAttempts = 3

    // MARK: - 旅程詳細/作成/編集

    /// 他人の旅程詳細を取得。管理者は USER_POOLS で非公開・全地点を取得。
    func getPublishedTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String? = nil,
        asAdmin: Bool = false
    ) async throws -> TripPlan? {
        let data: GetPublishedTripPlanData = try await GraphQLClient.query(
            apiName: asAdmin ? APIName.userPools : APIName.iam,
            document: GraphQLDocuments.getPublishedTripPlan,
            variables: ["username": username, "tripPlanID": tripPlanID, "accessCode": accessCode]
        )
        return data.getPublishedTripPlan
    }

    /// 自分の旅程の詳細を取得(AMAZON_COGNITO_USER_POOLS)
    func getTripPlan(username: String, tripPlanID: String) async throws -> TripPlan? {
        let data: GetTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.getTripPlan,
            variables: ["username": username, "tripPlanID": tripPlanID]
        )
        return data.getTripPlan
    }

    /// 公開旅程を指定言語へ翻訳して取得(AWS_IAM)
    func getTranslatedTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String? = nil,
        target: String
    ) async throws -> TripPlan? {
        let data: GetTranslatedTripPlanData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.getTranslatedTripPlan,
            variables: [
                "username": username,
                "tripPlanID": tripPlanID,
                // nil だと変数自体が落ちるため空文字を送る
                "accessCode": accessCode ?? "",
                "target": target,
            ]
        )
        return data.getTranslatedTripPlan
    }

    /// 場所名から緯度経度を取得(USER_POOLS)
    func searchLocation(location: String, language: String = "ja") async throws -> GeoLocation? {
        let data: SearchLocationData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.searchLocation,
            variables: ["location": location, "language": language]
        )
        return data.searchLocation
    }

    /// 写真の EXIF(GPS/日時)から場所を推定する(AWS_IAM)
    func searchGeoCodes(
        tripPlanID: String?,
        geocodes: [[String: Any?]],
        language: String = "ja",
        weekday: Int? = nil
    ) async throws -> GeoCodeResult? {
        let data: SearchGeoCodesData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.searchGeoCodes,
            variables: [
                "tripPlanID": tripPlanID,
                "geocodes": geocodes,
                "language": language,
                "weekday": weekday,
            ]
        )
        return data.searchGeoCodes
    }

    /// 新規旅程を作成(USER_POOLS)
    func createTripPlan(input: [String: Any?]) async throws -> TripPlan? {
        let data: CreateTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.createTripPlan,
            variables: ["input": input]
        )
        return data.createTripPlan
    }

    /// 公開設定の保存(USER_POOLS)
    func updateTripPlan(input: [String: Any?]) async throws -> TripPlan? {
        let data: UpdateTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.updateTripPlan,
            variables: ["input": input]
        )
        return data.updateTripPlan
    }

    /// 旅程の編集(地点・日程・属性の追加/変更/削除)。Web版 useUpdateTripPlan と同じ。
    func updateUserTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String?,
        type: Int,
        attributes: [String: Any?]? = nil,
        route: [String: Any?]? = nil,
        spot: [String: Any?]? = nil,
        categoryName: String? = nil
    ) async throws -> TripPlan? {
        let data: UpdateUserTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.updateUserTripPlan,
            variables: [
                "username": username,
                "tripPlanID": tripPlanID,
                "accessCode": accessCode,
                "type": type,
                "attributes": attributes,
                "route": route,
                "spot": spot,
                "categoryName": categoryName,
            ]
        )
        return data.updateUserTripPlan
    }

    /// 初回公開日を設定(public で初公開時のみ)
    func addFirstPublishedOn(username: String, tripPlanID: String) async throws -> Bool? {
        let data: AddFirstPublishedOnData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.addFirstPublishedOn,
            variables: ["tripPlanKey": ["username": username, "tripPlanID": tripPlanID]]
        )
        return data.addFirstPublishedOn
    }

    func addLikeToTripPlan(username: String, tripPlanID: String) async throws -> Bool? {
        let data: AddLikeToTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.addLikeToTripPlan,
            variables: ["tripPlanKey": ["username": username, "tripPlanID": tripPlanID]]
        )
        return data.addLikeToTripPlan
    }

    func removeLikeToTripPlan(username: String, tripPlanID: String) async throws -> Bool? {
        let data: RemoveLikeToTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.removeLikeToTripPlan,
            variables: ["tripPlanKey": ["username": username, "tripPlanID": tripPlanID]]
        )
        return data.removeLikeToTripPlan
    }

    /// 旅程の閲覧数を1増やす(AWS_IAM)。加算後の閲覧数を返す。
    func addTripPlanViews(username: String, tripPlanID: String) async throws -> Int? {
        let data: AddTripPlanViewsData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.addTripPlanViews,
            variables: ["tripPlanKey": ["username": username, "tripPlanID": tripPlanID]]
        )
        return data.addTripPlanViews
    }

    /// 引用元の旅程に引用先の旅程キーを登録する(USER_POOLS)
    func addTripPlanKeyToQuoteOrigin(
        originUsername: String,
        originTripPlanID: String,
        destinationUsername: String,
        destinationTripPlanID: String
    ) async throws -> Bool? {
        let data: AddTripPlanKeyToQuoteOriginData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.addTripPlanKeyToQuoteOrigin,
            variables: [
                "quoteOriginTripPlanKey": ["username": originUsername, "tripPlanID": originTripPlanID],
                "quoteDestinationTripPlanKey": ["username": destinationUsername, "tripPlanID": destinationTripPlanID],
            ]
        )
        return data.addTripPlanKeyToQuoteOrigin
    }

    /// 旅程を削除する(USER_POOLS)
    func deleteTripPlan(username: String, tripPlanID: String) async throws -> TripPlan? {
        let data: DeleteTripPlanData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.deleteTripPlan,
            variables: ["input": ["username": username, "tripPlanID": tripPlanID]]
        )
        return data.deleteTripPlan
    }

    /// いいねした旅程一覧(USER_POOLS)
    func listLikedTripPlans(likedTripPlanKeys: [[String: Any?]]) async throws -> [TripPlanOverview] {
        let data: ListLikedTripPlansData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.listLikedTripPlans,
            variables: ["likedTripPlanKeys": likedTripPlanKeys]
        )
        return data.listLikedTripPlans ?? []
    }

    /// コメントした旅程一覧(USER_POOLS)
    func listUserComments() async throws -> [UserComment] {
        let data: ListUserCommentsData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.listUserComments
        )
        return data.listUserComments ?? []
    }

    /// キーワード/タグ/都道府県で公開旅程を検索(AWS_IAM)
    func searchPublishedTripPlans(searchType: String, searchQuery: String) async throws -> [TripPlanOverview] {
        let data: SearchPublishedTripPlansData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.searchPublishedTripPlans,
            variables: ["searchType": searchType, "searchQuery": searchQuery]
        )
        return data.searchPublishedTripPlans ?? []
    }

    /// 分類済みの公開旅程一覧(AWS_IAM)
    func listCategorizedTripPlans(categoryName: String?, refresh: Bool? = nil) async throws -> [TripPlanOverview] {
        let data: ListCategorizedTripPlansData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.listCategorizedTripPlans,
            variables: ["categoryName": categoryName, "refresh": refresh]
        )
        return data.listCategorizedTripPlans ?? []
    }

    // MARK: - 通知

    /// アプリ内通知を取得(getType="latest" で最新、指定なしで一覧)。
    func listNotificationsFromApp(
        limit: Int = 20,
        getType: String? = nil,
        username: String? = nil,
        notificationID: String? = nil,
        notifiedOn: String? = nil
    ) async throws -> [AppNotification] {
        let data: ListNotificationsFromAppData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.listNotificationsFromApp,
            variables: [
                "limit": limit,
                "getType": getType,
                "username": username,
                "notificationID": notificationID,
                "notifiedOn": notifiedOn,
            ]
        )
        return data.listNotificationsFromApp?.notifications ?? []
    }

    /// 通知の既読状態を保存
    func markNotificationsRead(
        username: String,
        readNotifications: [String],
        checkedLastNoticeOn: String?
    ) async throws -> UpdateUserResult? {
        let data: UpdateUserData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.updateUser,
            variables: [
                "input": [
                    "username": username,
                    "readNotifications": readNotifications,
                    "checkedLastNoticeOn": checkedLastNoticeOn,
                ]
            ]
        )
        return data.updateUser
    }

    // MARK: - 掲示板(BBS)

    /// 指定チャンネルの子チャンネルを取得(parentChannelId="top" でトップ階層)
    func getBbsChannelsByParent(parentChannelId: String) async throws -> [BbsChannel] {
        let data: GetBbsChannelsByParentData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.getBbsChannelsByParent,
            variables: ["parentChannelId": parentChannelId]
        )
        return (data.getBbsChannelsByParent?.items ?? []).filter { ($0.deletedOn ?? "").isEmpty }
    }

    /// チャンネル内のトピック一覧を取得(チャンネルID または 投稿者+トピックID)
    func listChannelTopics(
        channelId: String? = nil,
        ownername: String? = nil,
        topicId: String? = nil,
        member: Bool = false
    ) async throws -> [BbsTopic] {
        let data: ListChannelTopicsData = try await GraphQLClient.query(
            apiName: member ? APIName.userPools : APIName.iam,
            document: GraphQLDocuments.listChannelTopics,
            variables: ["channelId": channelId, "ownername": ownername, "topicId": topicId]
        )
        return data.listChannelTopics ?? []
    }

    /// トピック内の投稿一覧を取得(旅程のコメントは tripPlanID/routeID/spotId で指定)
    func listTopicPosts(
        ownername: String,
        topicId: String? = nil,
        tripPlanID: String? = nil,
        routeID: String? = nil,
        spotId: String? = nil,
        member: Bool = false
    ) async throws -> [BbsPost] {
        let data: ListTopicPostsData = try await GraphQLClient.query(
            apiName: member ? APIName.userPools : APIName.iam,
            document: GraphQLDocuments.listTopicPosts,
            variables: [
                "ownername": ownername,
                "topicId": topicId,
                "tripPlanID": tripPlanID,
                "routeID": routeID,
                "spotId": spotId,
            ]
        )
        return data.listTopicPosts ?? []
    }

    /// 掲示板へ投稿(トピック作成・返信・旅程へのコメント)
    func postBbs(
        channelId: String? = nil,
        topicId: String? = nil,
        topic: String? = nil,
        topicModifyType: Int? = nil,
        content: String? = nil,
        replyPostId: String? = nil,
        postId: String? = nil,
        askAI: Bool? = nil,
        anonymous: Bool? = nil,
        ownername: String? = nil,
        tripPlanID: String? = nil,
        routeID: String? = nil,
        spotId: String? = nil
    ) async throws -> PostBbsResult? {
        let data: PostBbsData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.postBbs,
            variables: [
                "channelId": channelId,
                "topicId": topicId,
                "topic": topic,
                "topicModifyType": topicModifyType,
                "content": content,
                "replyPostId": replyPostId,
                "postId": postId,
                "askAI": askAI,
                "anonymous": anonymous,
                "ownername": ownername,
                "tripPlanID": tripPlanID,
                "routeID": routeID,
                "spotId": spotId,
            ]
        )
        return data.postBbs
    }

    /// 地点(spot)ごとのコメント数を取得(AWS_IAM)
    func listCommentCounts(ownername: String, tripPlanID: String) async throws -> [SpotCommentCount] {
        let data: ListCommentCountsData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.listCommentCounts,
            variables: ["ownername": ownername, "tripPlanID": tripPlanID]
        )
        return data.listCommentCounts ?? []
    }

    /// spot のコメント欄で AI へ質問する(postBbs(askAI=true) → AI 回答投稿をポーリング)。
    func askSpotAI(
        ownername: String,
        tripPlanID: String,
        routeID: String,
        spotId: String,
        prompt: String,
        anonymous: Bool = false,
        maxAttempts: Int = 60,
        intervalMs: UInt64 = 1000
    ) async throws -> String {
        guard let userPost = try await postBbs(
            content: prompt,
            askAI: true,
            anonymous: anonymous,
            ownername: ownername,
            tripPlanID: tripPlanID,
            routeID: routeID,
            spotId: spotId
        ), let userPostId = userPost.postId else {
            throw GraphQLClientError.graphQL("質問の投稿に失敗しました")
        }
        for _ in 0..<maxAttempts {
            try await Task.sleep(nanoseconds: intervalMs * 1_000_000)
            let posts = try await listTopicPosts(
                ownername: ownername,
                tripPlanID: tripPlanID,
                routeID: routeID,
                spotId: spotId,
                member: true
            )
            if let content = posts.first(where: { $0.replyPostId == userPostId })?.content, !content.isEmpty {
                return content
            }
        }
        throw GraphQLClientError.graphQL("タイムアウトしました。時間をおいて再度お試しください。")
    }

    /// 不適切な投稿を通報する(USER_POOLS)
    func reportInappropriate(ownername: String, postId: String) async throws -> Bool? {
        let data: ReportInappropriateData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.reportInappropriate,
            variables: ["ownername": ownername, "postId": postId]
        )
        return data.reportInappropriate
    }

    // MARK: - その他(設定・お知らせ・要望・退会)

    /// 公開旅程の国/都道府県一覧(AWS_IAM)
    func listPublishedCountries(countries: Bool, language: String?, refresh: Bool? = nil) async throws -> [String] {
        let data: ListPublishedCountriesData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.listPublishedCountries,
            variables: ["countries": countries, "language": language, "refresh": refresh]
        )
        return data.listPublishedCountries ?? []
    }

    /// 機能要望を送信する(USER_POOLS)
    func createUserRequest(input: [String: Any?]) async throws -> UserRequestResult? {
        let data: CreateUserRequestData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.createUserRequest,
            variables: ["input": input]
        )
        return data.createUserRequest
    }

    /// 退会リクエストを送信する(USER_POOLS)
    func createWithdrawalRequest(username: String) async throws -> WithdrawalRequestResult? {
        let data: CreateWithdrawalRequestData = try await GraphQLClient.query(
            apiName: APIName.userPools,
            document: GraphQLDocuments.createWithdrawalRequest,
            variables: ["input": ["username": username]]
        )
        return data.createWithdrawalRequest
    }

    /// 運営からのお知らせ一覧(AWS_IAM)
    func listTranslatedNtfsFromMng(target: String? = nil) async throws -> [TranslatedNtfFromMng] {
        let data: ListTranslatedNtfsFromMngData = try await GraphQLClient.query(
            apiName: APIName.iam,
            document: GraphQLDocuments.listTranslatedNtfsFromMng,
            variables: ["target": target]
        )
        return data.listTranslatedNtfsFromMng ?? []
    }
}

/// 補助: Repository 内部でのみ使う薄いラッパー(将来のモック差し替え用のプレースホルダ)。
private struct GraphQLClientSelf {}

private extension TripPlan {
    /// TripPlan(listTripPlans の item)を一覧表示用の TripPlanOverview へ変換する。
    func toOverview() -> TripPlanOverview {
        var o = TripPlanOverview()
        o.username = username
        o.tripPlanID = tripPlanID
        o.tripPlanName = tripPlanName
        o.tripPlanTags = tripPlanTags
        o.tripPlanThumbnailID = tripPlanThumbnailID ?? tripPlanPhotoList?.first?.photoID
        o.identityID = identityID
        o.likedCount = likedCount ?? likedUsernames?.count ?? 0
        o.quotedCount = quotedCount ?? quoteDestinationTripPlanKeys?.count ?? 0
        o.tripExpenses = tripExpenses
        o.tripExpensesUnit = tripExpensesUnit
        o.description = description
        o.displayName = displayName
        o.hasProfileImage = hasProfileImage
        o.accessLevel = accessLevel
        o.accessCode = accessCode
        o.createdOn = createdOn
        o.updatedOn = updatedOn
        o.firstPublishedOn = firstPublishedOn
        o.views = views
        return o
    }
}
