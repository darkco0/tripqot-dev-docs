package com.tripqot.app.data

/**
 * AppSync に送信する GraphQL ドキュメント。
 * Web版(app/src/graphql/queries.ts)と同一のオペレーション。
 */
object GraphQLDocuments {

    // ------------------------------------------------------------------ AI アドバイザー
    //
    // Web版(/bbs/ai)と同じ newAIBbs フロー。newAIBbs で AI 用トピックを作成し、
    // AI の回答は listTopicPosts で BBS 投稿として取得する。
    val NEW_AI_BBS = """
        mutation NewAIBbs(${'$'}newTheme: FirstQuestion!, ${'$'}language: String, ${'$'}anonymous: Boolean) {
          newAIBbs(newTheme: ${'$'}newTheme, language: ${'$'}language, anonymous: ${'$'}anonymous) {
            channelId
            ownername
            topicId
            postId
          }
        }
    """.trimIndent()

    val LIST_PUBLISHED_TRIP_PLANS = """
        query ListPublishedTripPlans(${'$'}username: String, ${'$'}orderBy: String, ${'$'}page: Int) {
          listPublishedTripPlans(username: ${'$'}username, orderBy: ${'$'}orderBy, page: ${'$'}page) {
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
    """.trimIndent()

    /** Web版 graphql/queries.ts の searchPublishedTripPlans と同じ(キーワード/タグ/都道府県検索) */
    val SEARCH_PUBLISHED_TRIP_PLANS = """
        query SearchPublishedTripPlans(${'$'}searchType: String, ${'$'}searchQuery: String) {
          searchPublishedTripPlans(searchType: ${'$'}searchType, searchQuery: ${'$'}searchQuery) {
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
    """.trimIndent()

    /** Web版 Constant.ts の getOtherUser と同じフィールド */
    val GET_USER = """
        query GetUser(${'$'}username: ID!) {
          getUser(username: ${'$'}username) {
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
    """.trimIndent()

    /** Web版 graphql/queries.ts の getUserStatistics と同じフィールド */
    val GET_USER_STATISTICS = """
        query GetUserStatistics(${'$'}username: String) {
          getUserStatistics(username: ${'$'}username) {
            createdTripPlansCount
            stayedNightsCount
            likedTripPlansCount
            quotedTripPlansCount
            commentsCount
            gainedTotalPoints
          }
        }
    """.trimIndent()

    /** 自分の現在ポイントを取得(Web版 user-page/point-info.tsx の getUserPointResource / USER_POOLS) */
    val GET_USER_POINT_RESOURCE = """
        query GetUserPointResource(${'$'}username: ID!) {
          getUserPointResource(username: ${'$'}username) {
            username
            currentPoints
            owner
          }
        }
    """.trimIndent()

    /**
     * 自分の旅程一覧を取得(Web版 components/utils.tsx の fetchMyPlans / USER_POOLS)。
     * ホームの「マイ旅程」タブで使用。likedUsernames / quoteDestinationTripPlanKeys は
     * 件数を TripPlanOverview へ変換するために取得する。
     */
    val LIST_TRIP_PLANS = """
        query ListTripPlans(${'$'}username: ID!) {
          listTripPlans(username: ${'$'}username) {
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
    """.trimIndent()

    // ------------------------------------------------------------------ 旅程詳細

    /**
     * 旅程の詳細フィールド。getTripPlan / getPublishedTripPlan / createTripPlan /
     * updateTripPlan / updateUserTripPlan のいずれでも共通で選択できる項目のみを含む
     * （owner / coEditors は getPublishedTripPlan に無いため除外）。
     */
    private const val TRIP_PLAN_FIELDS =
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

    /** 他人の公開旅程の詳細(公開データ / AWS_IAM) */
    val GET_PUBLISHED_TRIP_PLAN = """
        query GetPublishedTripPlan(${'$'}username: String, ${'$'}tripPlanID: String, ${'$'}accessCode: String) {
          getPublishedTripPlan(username: ${'$'}username, tripPlanID: ${'$'}tripPlanID, accessCode: ${'$'}accessCode) {
            $TRIP_PLAN_FIELDS
          }
        }
    """.trimIndent()

    /**
     * 他人の公開旅程を指定言語へ翻訳して取得する(Web版 getTranslatedTripPlan / AWS_IAM)。
     * 戻り値は TripPlanNotOwner で、翻訳結果は translatedDesc/translatedTags/translatedRoutes に入る。
     */
    val GET_TRANSLATED_TRIP_PLAN = """
        query GetTranslatedTripPlan(${'$'}username: String, ${'$'}tripPlanID: String, ${'$'}accessCode: String, ${'$'}target: String) {
          getTranslatedTripPlan(username: ${'$'}username, tripPlanID: ${'$'}tripPlanID, accessCode: ${'$'}accessCode, target: ${'$'}target) {
            $TRIP_PLAN_FIELDS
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
    """.trimIndent()

    /** 自分の旅程の詳細(AMAZON_COGNITO_USER_POOLS) */
    val GET_TRIP_PLAN = """
        query GetTripPlan(${'$'}username: ID!, ${'$'}tripPlanID: ID!) {
          getTripPlan(username: ${'$'}username, tripPlanID: ${'$'}tripPlanID) {
            $TRIP_PLAN_FIELDS
          }
        }
    """.trimIndent()

    // ------------------------------------------------------------------ 旅程作成/編集

    val CREATE_TRIP_PLAN = """
        mutation CreateTripPlan(${'$'}input: CreateTripPlanInput!, ${'$'}condition: ModelTripPlanConditionInput) {
          createTripPlan(input: ${'$'}input, condition: ${'$'}condition) {
            $TRIP_PLAN_FIELDS
          }
        }
    """.trimIndent()

    val UPDATE_TRIP_PLAN = """
        mutation UpdateTripPlan(${'$'}input: UpdateTripPlanInput!, ${'$'}condition: ModelTripPlanConditionInput) {
          updateTripPlan(input: ${'$'}input, condition: ${'$'}condition) {
            $TRIP_PLAN_FIELDS
          }
        }
    """.trimIndent()

    val UPDATE_USER_TRIP_PLAN = """
        mutation UpdateUserTripPlan(${'$'}username: ID!, ${'$'}tripPlanID: ID!, ${'$'}accessCode: String, ${'$'}type: Int!, ${'$'}attributes: UserTripPlanInput, ${'$'}route: UserRouteInput, ${'$'}spot: UserSpotInput, ${'$'}categoryName: String) {
          updateUserTripPlan(username: ${'$'}username, tripPlanID: ${'$'}tripPlanID, accessCode: ${'$'}accessCode, type: ${'$'}type, attributes: ${'$'}attributes, route: ${'$'}route, spot: ${'$'}spot, categoryName: ${'$'}categoryName) {
            $TRIP_PLAN_FIELDS
          }
        }
    """.trimIndent()

    /** 場所名から緯度経度を取得(Web版 affiliate/hotel-search.tsx の searchLocation / USER_POOLS) */
    val SEARCH_LOCATION = """
        query SearchLocation(${'$'}location: String!, ${'$'}language: String) {
          searchLocation(location: ${'$'}location, language: ${'$'}language) {
            latitude
            longitude
          }
        }
    """.trimIndent()

    /**
     * 写真の EXIF(GPS/日時)から場所を推定する(Web版 create-button.tsx の searchGeoCodes / AWS_IAM)。
     * 変数 geocodes は [{photoID, latitude, longitude}] 形式。
     */
    val SEARCH_GEO_CODES = """
        query SearchGeoCodes(${'$'}tripPlanID: String, ${'$'}geocodes: [GeoCodesInput!], ${'$'}language: String, ${'$'}weekday: Int) {
          searchGeoCodes(tripPlanID: ${'$'}tripPlanID, geocodes: ${'$'}geocodes, language: ${'$'}language, weekday: ${'$'}weekday) {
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
    """.trimIndent()

    val ADD_FIRST_PUBLISHED_ON = """
        mutation AddFirstPublishedOn(${'$'}tripPlanKey: TripPlanKeyInput) {
          addFirstPublishedOn(tripPlanKey: ${'$'}tripPlanKey)
        }
    """.trimIndent()

    val ADD_LIKE_TO_TRIP_PLAN = """
        mutation AddLikeToTripPlan(${'$'}tripPlanKey: TripPlanKeyInput) {
          addLikeToTripPlan(tripPlanKey: ${'$'}tripPlanKey)
        }
    """.trimIndent()

    val REMOVE_LIKE_TO_TRIP_PLAN = """
        mutation RemoveLikeToTripPlan(${'$'}tripPlanKey: TripPlanKeyInput) {
          removeLikeToTripPlan(tripPlanKey: ${'$'}tripPlanKey)
        }
    """.trimIndent()

    val ADD_TRIP_PLAN_KEY_TO_QUOTE_ORIGIN = """
        mutation AddTripPlanKeyToQuoteOrigin(${'$'}quoteOriginTripPlanKey: TripPlanKeyInput, ${'$'}quoteDestinationTripPlanKey: TripPlanKeyInput) {
          addTripPlanKeyToQuoteOrigin(quoteOriginTripPlanKey: ${'$'}quoteOriginTripPlanKey, quoteDestinationTripPlanKey: ${'$'}quoteDestinationTripPlanKey)
        }
    """.trimIndent()

    /** 旅程の閲覧数を1つ増やす(Web版 mutations.ts の addTripPlanViews と同じ / AWS_IAM) */
    val ADD_TRIP_PLAN_VIEWS = """
        mutation AddTripPlanViews(${'$'}tripPlanKey: TripPlanKeyInput) {
          addTripPlanViews(tripPlanKey: ${'$'}tripPlanKey)
        }
    """.trimIndent()

    /** 旅程を削除する(Web版 delete-trip-plan.tsx と同じ @model の delete ミューテーション) */
    val DELETE_TRIP_PLAN = """
        mutation DeleteTripPlan(${'$'}input: DeleteTripPlanInput!, ${'$'}condition: ModelTripPlanConditionInput) {
          deleteTripPlan(input: ${'$'}input, condition: ${'$'}condition) {
            username
            tripPlanID
          }
        }
    """.trimIndent()

    /** 自分の「いいねした旅程」一覧(Web版 liked-trip-plans.tsx / AWS_USER_POOLS) */
    val LIST_LIKED_TRIP_PLANS = """
        query ListLikedTripPlans(${'$'}likedTripPlanKeys: [TripPlanKeyInput]) {
          listLikedTripPlans(likedTripPlanKeys: ${'$'}likedTripPlanKeys) {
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
    """.trimIndent()

    /** 自分の「コメントした旅程」一覧(Web版 commented-trip-plans.tsx / AWS_USER_POOLS) */
    val LIST_USER_COMMENTS = """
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
    """.trimIndent()

    /** ユーザ情報を更新(プロフィール編集)。Web版 edit-display-name / edit-introduction / edit-sns 相当 */
    val UPDATE_USER_PROFILE = """
        mutation UpdateUserProfile(${'$'}input: UpdateUserInput!) {
          updateUser(input: ${'$'}input) {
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
    """.trimIndent()

    /** 通報(Web版 reportInappropriate) */
    val REPORT_INAPPROPRIATE = """
        mutation ReportInappropriate(${'$'}ownername: String!, ${'$'}postId: String!) {
          reportInappropriate(ownername: ${'$'}ownername, postId: ${'$'}postId)
        }
    """.trimIndent()

    /** 公開旅程の国/都道府県一覧(Web版 listPublishedCountries) */
    val LIST_PUBLISHED_COUNTRIES = """
        query ListPublishedCountries(${'$'}refresh: Boolean, ${'$'}countries: Boolean, ${'$'}language: String) {
          listPublishedCountries(refresh: ${'$'}refresh, countries: ${'$'}countries, language: ${'$'}language)
        }
    """.trimIndent()

    /** 分類済み旅程一覧(Web版 listCategorizedTripPlans) */
    val LIST_CATEGORIZED_TRIP_PLANS = """
        query ListCategorizedTripPlans(${'$'}categoryName: String, ${'$'}refresh: Boolean) {
          listCategorizedTripPlans(categoryName: ${'$'}categoryName, refresh: ${'$'}refresh) {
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
    """.trimIndent()

    /** 機能要望の送信(Web版 feature-request.tsx) */
    val CREATE_USER_REQUEST = """
        mutation CreateUserRequest(${'$'}input: CreateUserRequestInput!) {
          createUserRequest(input: ${'$'}input) { username requestID }
        }
    """.trimIndent()

    /** 運営からのお知らせ(Web版 notification-list.tsx / AWS_IAM) */
    val LIST_TRANSLATED_NTFS_FROM_MNG = """
        query ListTranslatedNtfsFromMng(${'$'}target: String) {
          listTranslatedNtfsFromMng(target: ${'$'}target) {
            type title bodies notifyOn isMain translatedTitle translatedBody
          }
        }
    """.trimIndent()

    /** 退会リクエスト(Web版 /withdrawal) */
    val CREATE_WITHDRAWAL_REQUEST = """
        mutation CreateWithdrawalRequest(${'$'}input: CreateWithdrawalRequestInput!) {
          createWithdrawalRequest(input: ${'$'}input) { username requestID }
        }
    """.trimIndent()

    // ------------------------------------------------------------------ 通知

    val LIST_NOTIFICATIONS_FROM_APP = """
        query ListNotificationsFromApp(${'$'}limit: Int, ${'$'}getType: String, ${'$'}username: String, ${'$'}notificationID: String, ${'$'}notifiedOn: String) {
          listNotificationsFromApp(limit: ${'$'}limit, getType: ${'$'}getType, username: ${'$'}username, notificationID: ${'$'}notificationID, notifiedOn: ${'$'}notifiedOn) {
            lastEvaluatedKey { notifiedOn notificationID username }
            notifications {
              username notificationID notifiedOn type tripPlanID tripPlanName
              fromUsername fromDisplayName fromIdentityID fromHasProfileImage
              fromTripPlanID fromTripPlanName
            }
          }
        }
    """.trimIndent()

    val UPDATE_USER = """
        mutation UpdateUser(${'$'}input: UpdateUserInput!, ${'$'}condition: ModelUserConditionInput) {
          updateUser(input: ${'$'}input, condition: ${'$'}condition) {
            username identityID displayName readNotifications checkedLastNoticeOn isDisplayUnreadMark
          }
        }
    """.trimIndent()

    /**
     * 会員登録直後に DynamoDB User を初期化する(Web版 confirm-sign-up.tsx の createUser と同じ)。
     * Android でもサインアップ後に呼ばないと identityID が無く旅程作成に失敗する。
     */
    val CREATE_USER = """
        mutation CreateUser(${'$'}input: CreateUserInput!, ${'$'}condition: ModelUserConditionInput) {
          createUser(input: ${'$'}input, condition: ${'$'}condition) {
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
    """.trimIndent()

    // ------------------------------------------------------------------ 掲示板(BBS)

    val GET_BBS_CHANNELS_BY_PARENT = """
        query GetBbsChannelsByParent(${'$'}parentChannelId: ID!) {
          getBbsChannelsByParent(parentChannelId: ${'$'}parentChannelId) {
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
    """.trimIndent()

    val LIST_CHANNEL_TOPICS = """
        query ListChannelTopics(${'$'}channelId: String, ${'$'}ownername: String, ${'$'}topicId: String) {
          listChannelTopics(channelId: ${'$'}channelId, ownername: ${'$'}ownername, topicId: ${'$'}topicId) {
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
    """.trimIndent()

    val LIST_TOPIC_POSTS = """
        query ListTopicPosts(${'$'}ownername: String!, ${'$'}topicId: String, ${'$'}tripPlanID: String, ${'$'}routeID: String, ${'$'}spotId: String) {
          listTopicPosts(ownername: ${'$'}ownername, topicId: ${'$'}topicId, tripPlanID: ${'$'}tripPlanID, routeID: ${'$'}routeID, spotId: ${'$'}spotId) {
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
    """.trimIndent()

    /** 旅程内の各地点(spot)ごとのコメント数を取得(Web版 listCommentCounts / AWS_IAM) */
    val LIST_COMMENT_COUNTS = """
        query ListCommentCounts(${'$'}ownername: String!, ${'$'}tripPlanID: String!) {
          listCommentCounts(ownername: ${'$'}ownername, tripPlanID: ${'$'}tripPlanID) {
            ownername
            tripPlanID
            routeID
            spotId
            count
          }
        }
    """.trimIndent()

    val POST_BBS = """
        mutation PostBbs(${'$'}channelId: String, ${'$'}topicId: String, ${'$'}topic: String, ${'$'}topicModifyType: Int, ${'$'}content: String, ${'$'}replyPostId: String, ${'$'}postId: String, ${'$'}askAI: Boolean, ${'$'}anonymous: Boolean, ${'$'}ownername: String, ${'$'}tripPlanID: String, ${'$'}routeID: String, ${'$'}spotId: String) {
          postBbs(channelId: ${'$'}channelId, topicId: ${'$'}topicId, topic: ${'$'}topic, topicModifyType: ${'$'}topicModifyType, content: ${'$'}content, replyPostId: ${'$'}replyPostId, postId: ${'$'}postId, askAI: ${'$'}askAI, anonymous: ${'$'}anonymous, ownername: ${'$'}ownername, tripPlanID: ${'$'}tripPlanID, routeID: ${'$'}routeID, spotId: ${'$'}spotId) {
            channelId
            ownername
            topicId
            postId
          }
        }
    """.trimIndent()

    // -------------------------------------------------------------- 掲示板 リアルタイム購読
    // Web版 graphql/subscriptions.ts と同じ。onCreateBbsTopic / onCreateBbsPost は
    // triggerBbsTopic / triggerBbsPost を @aws_subscribe しており、IAM / UserPools 双方で購読可能。

    /** トピックの新規投稿を購読(Web版 topic-body.tsx 相当) */
    val ON_CREATE_BBS_POST = """
        subscription OnCreateBbsPost(${'$'}topicId: String!) {
          onCreateBbsPost(topicId: ${'$'}topicId) {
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
    """.trimIndent()

    /** チャンネルの新規トピックを購読(Web版 channel 画面相当) */
    val ON_CREATE_BBS_TOPIC = """
        subscription OnCreateBbsTopic(${'$'}channelId: String!) {
          onCreateBbsTopic(channelId: ${'$'}channelId) {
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
    """.trimIndent()
}
