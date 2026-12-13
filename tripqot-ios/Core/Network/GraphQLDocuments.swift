import Foundation

/// AppSync に送信する GraphQL ドキュメント。
/// Android 版 `data/GraphQLDocuments.kt` / Web版 graphql オペレーションと同一。
enum GraphQLDocuments {

    // MARK: - AI アドバイザー
    // Web版(/bbs/ai)と同じ newAIBbs フロー。newAIBbs で AI 用トピックを作成し、
    // AI の回答は listTopicPosts で BBS 投稿として取得する。
    static let newAIBbs = """
    mutation NewAIBbs($newTheme: FirstQuestion!, $language: String, $anonymous: Boolean) {
      newAIBbs(newTheme: $newTheme, language: $language, anonymous: $anonymous) {
        channelId
        ownername
        topicId
        postId
      }
    }
    """

    static let listPublishedTripPlans = """
    query ListPublishedTripPlans($username: String, $orderBy: String, $page: Int) {
      listPublishedTripPlans(username: $username, orderBy: $orderBy, page: $page) {
        count
        TripPlanOverviews {
          username
          tripPlanID
          tripPlanName
          tripPlanTags
          tripPlanThumbnailID
          identityID
          likedCount
          quotedCount
          tripExpenses
          tripExpensesUnit
          description
          displayName
          hasProfileImage
          accessLevel
          accessCode
          createdOn
          updatedOn
          firstPublishedOn
          commentCount
          views
        }
      }
    }
    """

    /// Web版 searchPublishedTripPlans(キーワード/タグ/都道府県検索)
    static let searchPublishedTripPlans = """
    query SearchPublishedTripPlans($searchType: String, $searchQuery: String) {
      searchPublishedTripPlans(searchType: $searchType, searchQuery: $searchQuery) {
        username
        tripPlanID
        tripPlanName
        tripPlanTags
        tripPlanThumbnailID
        identityID
        likedCount
        quotedCount
        tripExpenses
        tripExpensesUnit
        description
        displayName
        hasProfileImage
        accessLevel
        accessCode
        createdOn
        updatedOn
        firstPublishedOn
        commentCount
        views
      }
    }
    """

    /// Web版 getOtherUser と同一フィールド
    static let getUser = """
    query GetUser($username: ID!) {
      getUser(username: $username) {
        username
        identityID
        displayName
        gainedTotalPoints
        noMagazine
        readNotifications
        checkedLastNoticeOn
        isDisplayUnreadMark
        hasProfileImage
        linkToTwitter
        linkToFacebook
        linkToInstagram
        linkToTikTok
        linkToYouTube
        linkToNicoVideo
        linkToHomepage
        introduction
        createdOn
        updatedOn
        likedTripPlanKeys { username tripPlanID }
        owner
      }
    }
    """

    static let getUserStatistics = """
    query GetUserStatistics($username: String) {
      getUserStatistics(username: $username) {
        createdTripPlansCount
        stayedNightsCount
        likedTripPlansCount
        quotedTripPlansCount
        commentsCount
        gainedTotalPoints
      }
    }
    """

    /// 自分の現在ポイント(Web版 point-info.tsx)
    static let getUserPointResource = """
    query GetUserPointResource($username: ID!) {
      getUserPointResource(username: $username) {
        username
        currentPoints
        owner
      }
    }
    """

    /// 自分の旅程一覧(Web版 fetchMyPlans)
    static let listTripPlans = """
    query ListTripPlans($username: ID!) {
      listTripPlans(username: $username) {
        items {
          username
          tripPlanID
          tripPlanName
          tripPlanTags
          tripPlanPhotoList { photoID note lastModifiedOn }
          tripPlanThumbnailID
          identityID
          accessLevel
          accessCode
          likedUsernames
          likedCount
          quoteDestinationTripPlanKeys { username tripPlanID }
          quotedCount
          tripExpenses
          tripExpensesUnit
          tripVideos
          displayName
          hasProfileImage
          description
          createdOn
          updatedOn
          firstPublishedOn
          views
        }
        nextToken
      }
    }
    """

    // MARK: - 旅程詳細

    /// 旅程の詳細フィールド(各クエリ/ミューテーションで共通選択できる項目のみ)
    private static let tripPlanFields =
        "username tripPlanID tripPlanName tripPlanTags tripPlanCategories " +
        "tripPlanPhotoList { photoID note lastModifiedOn } " +
        "tripPlanThumbnailID thumbnailURL identityID accessLevel accessCode " +
        "publicSettings { isHideTime startSpotID startSpotName endSpotID endSpotName } " +
        "likedUsernames likedCount " +
        "quoteOriginTripPlanKey { username tripPlanID } " +
        "quoteDestinationTripPlanKeys { username tripPlanID } quotedCount " +
        "startAt startDayOfWeek tripExpenses tripExpensesUnit tripVideos searchString views " +
        "routes { routeID spots { spotId name departureTime note spotType arrivalTime " +
        "transportation transportationNote thumbnailID photoIDs videos address nearestStation " +
        "businessHourOpen businessHourClose budget budgetUnit } } " +
        "displayName hasProfileImage description createdOn updatedOn firstPublishedOn " +
        "coEdit editingUser"

    /// 他人の公開旅程の詳細(公開データ / AWS_IAM)
    static let getPublishedTripPlan = """
    query GetPublishedTripPlan($username: String, $tripPlanID: String, $accessCode: String) {
      getPublishedTripPlan(username: $username, tripPlanID: $tripPlanID, accessCode: $accessCode) {
        \(tripPlanFields)
      }
    }
    """

    /// 他人の公開旅程を指定言語へ翻訳して取得(Web版 getTranslatedTripPlan / AWS_IAM)
    static let getTranslatedTripPlan = """
    query GetTranslatedTripPlan($username: String, $tripPlanID: String, $accessCode: String, $target: String) {
      getTranslatedTripPlan(username: $username, tripPlanID: $tripPlanID, accessCode: $accessCode, target: $target) {
        \(tripPlanFields)
        translatedDesc
        translatedTags
        translatedRoutes {
          routeID
          spots {
            spotId
            name
            note
            transportationNote
            address
            nearestStation
          }
        }
      }
    }
    """

    /// 自分の旅程の詳細(AMAZON_COGNITO_USER_POOLS)
    static let getTripPlan = """
    query GetTripPlan($username: ID!, $tripPlanID: ID!) {
      getTripPlan(username: $username, tripPlanID: $tripPlanID) {
        \(tripPlanFields)
      }
    }
    """

    // MARK: - 旅程作成/編集

    static let createTripPlan = """
    mutation CreateTripPlan($input: CreateTripPlanInput!, $condition: ModelTripPlanConditionInput) {
      createTripPlan(input: $input, condition: $condition) {
        \(tripPlanFields)
      }
    }
    """

    static let updateTripPlan = """
    mutation UpdateTripPlan($input: UpdateTripPlanInput!, $condition: ModelTripPlanConditionInput) {
      updateTripPlan(input: $input, condition: $condition) {
        \(tripPlanFields)
      }
    }
    """

    static let updateUserTripPlan = """
    mutation UpdateUserTripPlan($username: ID!, $tripPlanID: ID!, $accessCode: String, $type: Int!, $attributes: UserTripPlanInput, $route: UserRouteInput, $spot: UserSpotInput, $categoryName: String) {
      updateUserTripPlan(username: $username, tripPlanID: $tripPlanID, accessCode: $accessCode, type: $type, attributes: $attributes, route: $route, spot: $spot, categoryName: $categoryName) {
        \(tripPlanFields)
      }
    }
    """

    /// 場所名から緯度経度を取得(Web版 searchLocation / USER_POOLS)
    static let searchLocation = """
    query SearchLocation($location: String!, $language: String) {
      searchLocation(location: $location, language: $language) {
        latitude
        longitude
      }
    }
    """

    /// 写真の EXIF(GPS/日時)から場所を推定(Web版 searchGeoCodes / AWS_IAM)
    /// 変数 geocodes は [{photoID, latitude, longitude}] 形式。
    static let searchGeoCodes = """
    query SearchGeoCodes($tripPlanID: String, $geocodes: [GeoCodesInput!], $language: String, $weekday: Int) {
      searchGeoCodes(tripPlanID: $tripPlanID, geocodes: $geocodes, language: $language, weekday: $weekday) {
        name
        address
        hourOpen
        hourClose
        country
        url
        type
        location {
          latitude
          longitude
        }
      }
    }
    """

    static let addFirstPublishedOn = """
    mutation AddFirstPublishedOn($tripPlanKey: TripPlanKeyInput) {
      addFirstPublishedOn(tripPlanKey: $tripPlanKey)
    }
    """

    static let addLikeToTripPlan = """
    mutation AddLikeToTripPlan($tripPlanKey: TripPlanKeyInput) {
      addLikeToTripPlan(tripPlanKey: $tripPlanKey)
    }
    """

    static let removeLikeToTripPlan = """
    mutation RemoveLikeToTripPlan($tripPlanKey: TripPlanKeyInput) {
      removeLikeToTripPlan(tripPlanKey: $tripPlanKey)
    }
    """

    static let addTripPlanKeyToQuoteOrigin = """
    mutation AddTripPlanKeyToQuoteOrigin($quoteOriginTripPlanKey: TripPlanKeyInput, $quoteDestinationTripPlanKey: TripPlanKeyInput) {
      addTripPlanKeyToQuoteOrigin(quoteOriginTripPlanKey: $quoteOriginTripPlanKey, quoteDestinationTripPlanKey: $quoteDestinationTripPlanKey)
    }
    """

    /// 旅程の閲覧数を1つ増やす(Web版 addTripPlanViews / AWS_IAM)
    static let addTripPlanViews = """
    mutation AddTripPlanViews($tripPlanKey: TripPlanKeyInput) {
      addTripPlanViews(tripPlanKey: $tripPlanKey)
    }
    """

    /// 旅程を削除(Web版 delete-trip-plan.tsx / @model delete ミューテーション)
    static let deleteTripPlan = """
    mutation DeleteTripPlan($input: DeleteTripPlanInput!, $condition: ModelTripPlanConditionInput) {
      deleteTripPlan(input: $input, condition: $condition) {
        username
        tripPlanID
      }
    }
    """

    /// 自分の「いいねした旅程」一覧(Web版 liked-trip-plans.tsx)
    static let listLikedTripPlans = """
    query ListLikedTripPlans($likedTripPlanKeys: [TripPlanKeyInput]) {
      listLikedTripPlans(likedTripPlanKeys: $likedTripPlanKeys) {
        username
        tripPlanID
        tripPlanName
        tripPlanTags
        tripPlanThumbnailID
        identityID
        likedCount
        quotedCount
        tripExpenses
        tripExpensesUnit
        description
        displayName
        hasProfileImage
        accessLevel
        accessCode
        createdOn
        updatedOn
        firstPublishedOn
        commentCount
      }
    }
    """

    /// 自分の「コメントした旅程」一覧(Web版 commented-trip-plans.tsx)
    static let listUserComments = """
    query ListUserComments {
      listUserComments {
        ownername
        tripPlanID
        tripPlanName
        identityID
        tripPlanThumbnailID
        commentCount
      }
    }
    """

    /// ユーザ情報を更新(プロフィール編集)
    static let updateUserProfile = """
    mutation UpdateUserProfile($input: UpdateUserInput!) {
      updateUser(input: $input) {
        username
        displayName
        introduction
        hasProfileImage
        linkToTwitter
        linkToFacebook
        linkToInstagram
        linkToTikTok
        linkToYouTube
        linkToNicoVideo
        linkToHomepage
        isDisplayUnreadMark
      }
    }
    """

    /// 通報(Web版 reportInappropriate)
    static let reportInappropriate = """
    mutation ReportInappropriate($ownername: String!, $postId: String!) {
      reportInappropriate(ownername: $ownername, postId: $postId)
    }
    """

    /// 公開旅程の国/都道府県一覧(Web版 listPublishedCountries)
    static let listPublishedCountries = """
    query ListPublishedCountries($refresh: Boolean, $countries: Boolean, $language: String) {
      listPublishedCountries(refresh: $refresh, countries: $countries, language: $language)
    }
    """

    /// 分類済み旅程一覧(Web版 listCategorizedTripPlans)
    static let listCategorizedTripPlans = """
    query ListCategorizedTripPlans($categoryName: String, $refresh: Boolean) {
      listCategorizedTripPlans(categoryName: $categoryName, refresh: $refresh) {
        username
        tripPlanID
        tripPlanName
        tripPlanTags
        tripPlanThumbnailID
        identityID
        likedCount
        quotedCount
        tripExpenses
        tripExpensesUnit
        description
        displayName
        hasProfileImage
        accessLevel
        accessCode
        createdOn
        updatedOn
        firstPublishedOn
        commentCount
      }
    }
    """

    /// 機能要望の送信(Web版 feature-request.tsx)
    static let createUserRequest = """
    mutation CreateUserRequest($input: CreateUserRequestInput!) {
      createUserRequest(input: $input) { username requestID }
    }
    """

    /// 運営からのお知らせ(Web版 notification-list.tsx / AWS_IAM)
    static let listTranslatedNtfsFromMng = """
    query ListTranslatedNtfsFromMng($target: String) {
      listTranslatedNtfsFromMng(target: $target) {
        type title bodies notifyOn isMain translatedTitle translatedBody
      }
    }
    """

    /// 退会リクエスト(Web版 /withdrawal)
    static let createWithdrawalRequest = """
    mutation CreateWithdrawalRequest($input: CreateWithdrawalRequestInput!) {
      createWithdrawalRequest(input: $input) { username requestID }
    }
    """

    // MARK: - 通知

    static let listNotificationsFromApp = """
    query ListNotificationsFromApp($limit: Int, $getType: String, $username: String, $notificationID: String, $notifiedOn: String) {
      listNotificationsFromApp(limit: $limit, getType: $getType, username: $username, notificationID: $notificationID, notifiedOn: $notifiedOn) {
        lastEvaluatedKey { notifiedOn notificationID username }
        notifications {
          username notificationID notifiedOn type tripPlanID tripPlanName
          fromUsername fromDisplayName fromIdentityID fromHasProfileImage
          fromTripPlanID fromTripPlanName
        }
      }
    }
    """

    static let updateUser = """
    mutation UpdateUser($input: UpdateUserInput!, $condition: ModelUserConditionInput) {
      updateUser(input: $input, condition: $condition) {
        username identityID displayName readNotifications checkedLastNoticeOn isDisplayUnreadMark
      }
    }
    """

    /// 会員登録直後に DynamoDB User を初期化(Web版 confirm-sign-up.tsx の createUser)
    static let createUser = """
    mutation CreateUser($input: CreateUserInput!, $condition: ModelUserConditionInput) {
      createUser(input: $input, condition: $condition) {
        username
        identityID
        displayName
        gainedTotalPoints
        readNotifications
        hasProfileImage
        isDisplayUnreadMark
        createdOn
        updatedOn
        noMagazine
        likedTripPlanKeys { username tripPlanID }
        owner
      }
    }
    """

    // MARK: - 掲示板(BBS)

    static let getBbsChannelsByParent = """
    query GetBbsChannelsByParent($parentChannelId: ID!) {
      getBbsChannelsByParent(parentChannelId: $parentChannelId) {
        items {
          channelId
          channelName { language value }
          parentChannelId
          order
          createdOn
          deletedOn
          topicCount
          lastPostedOn
        }
        nextToken
      }
    }
    """

    static let listChannelTopics = """
    query ListChannelTopics($channelId: String, $ownername: String, $topicId: String) {
      listChannelTopics(channelId: $channelId, ownername: $ownername, topicId: $topicId) {
        ownername
        topicId
        topic
        channelId
        postCount
        lastPostedOn
        closedOn
        pinTop
        ownerOnly
      }
    }
    """

    static let listTopicPosts = """
    query ListTopicPosts($ownername: String!, $topicId: String, $tripPlanID: String, $routeID: String, $spotId: String) {
      listTopicPosts(ownername: $ownername, topicId: $topicId, tripPlanID: $tripPlanID, routeID: $routeID, spotId: $spotId) {
        username
        displayName
        profileId
        postId
        topicId
        content
        replyPostId
        deleted
        createdOn
        updatedOn
      }
    }
    """

    /// 旅程内の各地点(spot)ごとのコメント数(Web版 listCommentCounts / AWS_IAM)
    static let listCommentCounts = """
    query ListCommentCounts($ownername: String!, $tripPlanID: String!) {
      listCommentCounts(ownername: $ownername, tripPlanID: $tripPlanID) {
        ownername
        tripPlanID
        routeID
        spotId
        count
      }
    }
    """

    static let postBbs = """
    mutation PostBbs($channelId: String, $topicId: String, $topic: String, $topicModifyType: Int, $content: String, $replyPostId: String, $postId: String, $askAI: Boolean, $anonymous: Boolean, $ownername: String, $tripPlanID: String, $routeID: String, $spotId: String) {
      postBbs(channelId: $channelId, topicId: $topicId, topic: $topic, topicModifyType: $topicModifyType, content: $content, replyPostId: $replyPostId, postId: $postId, askAI: $askAI, anonymous: $anonymous, ownername: $ownername, tripPlanID: $tripPlanID, routeID: $routeID, spotId: $spotId) {
        channelId
        ownername
        topicId
        postId
      }
    }
    """

    // MARK: - 掲示板 リアルタイム購読
    // Web版 graphql/subscriptions.ts と同じ。onCreateBbsTopic / onCreateBbsPost は
    // triggerBbsTopic / triggerBbsPost を @aws_subscribe しており、IAM / UserPools 双方で購読可能。

    /// トピックの新規投稿を購読(Web版 topic-body.tsx 相当)
    static let onCreateBbsPost = """
    subscription OnCreateBbsPost($topicId: String!) {
      onCreateBbsPost(topicId: $topicId) {
        username
        displayName
        profileId
        postId
        topicId
        content
        replyPostId
        deleted
        createdOn
        updatedOn
      }
    }
    """

    /// チャンネルの新規トピックを購読(Web版 channel 画面相当)
    static let onCreateBbsTopic = """
    subscription OnCreateBbsTopic($channelId: String!) {
      onCreateBbsTopic(channelId: $channelId) {
        ownername
        topicId
        topic
        channelId
        postCount
        lastPostedOn
        closedOn
        pinTop
        ownerOnly
      }
    }
    """
}
