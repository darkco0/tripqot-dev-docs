import Foundation

/// AppSync(GraphQL) のレスポンスをマッピングするためのデータモデル。
/// Android 版 `data/model/Models.kt` と同一のフィールド構成。
/// JSON キーは camelCase のため Swift のプロパティ名とそのまま一致する
/// （キー名が異なる項目のみ CodingKeys を定義する）。

// MARK: - 公開旅程タイムライン

struct TripPlanOverview: Codable, Identifiable, Sendable, Hashable {
    var username: String?
    var tripPlanID: String?
    var tripPlanName: String?
    var tripPlanTags: [String]?
    var tripPlanThumbnailID: String?
    var identityID: String?
    var likedCount: Int?
    var quotedCount: Int?
    var tripExpenses: Int?
    var tripExpensesUnit: String?
    var description: String?
    var displayName: String?
    var hasProfileImage: Bool?
    var accessLevel: String?
    var accessCode: String?
    var createdOn: String?
    var updatedOn: String?
    var firstPublishedOn: String?
    var commentCount: Int?
    var views: Int?

    var id: String { "\(username ?? "")#\(tripPlanID ?? "")" }
}

struct ListPublishedTripPlansResult: Codable, Sendable {
    var count: Int?
    var tripPlanOverviews: [TripPlanOverview]?

    enum CodingKeys: String, CodingKey {
        case count
        case tripPlanOverviews = "TripPlanOverviews"
    }
}

struct ListPublishedTripPlansData: Codable, Sendable {
    var listPublishedTripPlans: ListPublishedTripPlansResult?
}

/// 検索結果(searchPublishedTripPlans)
struct SearchPublishedTripPlansData: Codable, Sendable {
    var searchPublishedTripPlans: [TripPlanOverview]?
}

/// 引用情報の引用元への登録結果
struct AddTripPlanKeyToQuoteOriginData: Codable, Sendable {
    var addTripPlanKeyToQuoteOrigin: Bool?
}

// MARK: - ユーザ / プロフィール

struct TripPlanKey: Codable, Sendable, Hashable {
    var username: String?
    var tripPlanID: String?
}

/// Web版 User 型のうちプロフィール画面で使う項目
struct UserProfile: Codable, Sendable, Hashable {
    var username: String?
    var identityID: String?
    var displayName: String?
    var gainedTotalPoints: Int?
    var noMagazine: Bool?
    var readNotifications: [String]?
    var checkedLastNoticeOn: String?
    var isDisplayUnreadMark: Bool?
    var hasProfileImage: Bool?
    var linkToTwitter: String?
    var linkToFacebook: String?
    var linkToInstagram: String?
    var linkToTikTok: String?
    var linkToYouTube: String?
    var linkToNicoVideo: String?
    var linkToHomepage: String?
    var introduction: String?
    var createdOn: String?
    var updatedOn: String?
    var likedTripPlanKeys: [TripPlanKey]?
}

struct GetUserData: Codable, Sendable {
    var getUser: UserProfile?
}

struct UserStatistics: Codable, Sendable, Hashable {
    var createdTripPlansCount: Int?
    var stayedNightsCount: Int?
    var likedTripPlansCount: Int?
    var quotedTripPlansCount: Int?
    var commentsCount: Int?
    var gainedTotalPoints: Int?
}

struct GetUserStatisticsData: Codable, Sendable {
    var getUserStatistics: UserStatistics?
}

/// 現在ポイント(getUserPointResource)
struct UserPointResource: Codable, Sendable {
    var username: String?
    var currentPoints: Int?
    var owner: String?
}

struct GetUserPointResourceData: Codable, Sendable {
    var getUserPointResource: UserPointResource?
}

// MARK: - 自分の旅程一覧 / 旅程詳細

struct ListTripPlansResult: Codable, Sendable {
    var items: [TripPlan]?
    var nextToken: String?
}

struct ListTripPlansData: Codable, Sendable {
    var listTripPlans: ListTripPlansResult?
}

struct PublicSettings: Codable, Sendable, Hashable {
    var isHideTime: Bool?
    var startSpotID: String?
    var startSpotName: String?
    var endSpotID: String?
    var endSpotName: String?
}

struct TripPlanPhoto: Codable, Sendable, Hashable {
    var photoID: String?
    var note: String?
    var lastModifiedOn: Int?
}

struct SpotModel: Codable, Sendable, Hashable {
    var spotId: String?
    var name: String?
    var departureTime: String?
    var note: String?
    var spotType: String?
    var arrivalTime: String?
    var transportation: String?
    var transportationNote: String?
    var thumbnailID: String?
    var photoIDs: [String]?
    var videos: String?
    var address: String?
    var nearestStation: String?
    var businessHourOpen: String?
    var businessHourClose: String?
    var budget: Int?
    var budgetUnit: String?
}

struct RouteModel: Codable, Sendable, Hashable {
    var routeID: String?
    var spots: [SpotModel]?
}

struct TripPlan: Codable, Sendable, Hashable {
    var username: String?
    var tripPlanID: String?
    var tripPlanName: String?
    var tripPlanTags: [String]?
    var tripPlanCategories: [String]?
    var tripPlanPhotoList: [TripPlanPhoto]?
    var tripPlanThumbnailID: String?
    var thumbnailURL: String?
    var identityID: String?
    var accessLevel: String?
    var accessCode: String?
    var publicSettings: PublicSettings?
    var likedUsernames: [String]?
    var likedCount: Int?
    var quoteOriginTripPlanKey: TripPlanKey?
    var quoteDestinationTripPlanKeys: [TripPlanKey]?
    var quotedCount: Int?
    var startAt: String?
    var startDayOfWeek: Int?
    var tripExpenses: Int?
    var tripExpensesUnit: String?
    var tripVideos: String?
    var searchString: String?
    var views: Int?
    var routes: [RouteModel]?
    var displayName: String?
    var hasProfileImage: Bool?
    var description: String?
    var createdOn: String?
    var updatedOn: String?
    var firstPublishedOn: String?
    var coEdit: Bool?
    var editingUser: String?
    // getTranslatedTripPlan(TripPlanNotOwner)のみ返す翻訳結果
    var translatedDesc: String?
    var translatedTags: [String]?
    var translatedRoutes: [TranslatedRoute]?

    var id: String { "\(username ?? "")#\(tripPlanID ?? "")" }
}

struct TranslatedSpot: Codable, Sendable, Hashable {
    var spotId: String?
    var name: String?
    var note: String?
    var transportationNote: String?
    var address: String?
    var nearestStation: String?
}

struct TranslatedRoute: Codable, Sendable, Hashable {
    var routeID: String?
    var spots: [TranslatedSpot]?
}

struct GetTranslatedTripPlanData: Codable, Sendable { var getTranslatedTripPlan: TripPlan? }
struct GetTripPlanData: Codable, Sendable { var getTripPlan: TripPlan? }
struct GetPublishedTripPlanData: Codable, Sendable { var getPublishedTripPlan: TripPlan? }

// MARK: - 位置情報 / ホテル検索

struct GeoLocation: Codable, Sendable, Hashable {
    var latitude: Double?
    var longitude: Double?
}

struct SearchLocationData: Codable, Sendable {
    var searchLocation: GeoLocation?
}

/// searchGeoCodes の戻り値(Web版 LocationInfo)
struct GeoCodeResult: Codable, Sendable, Hashable {
    var name: String?
    var address: String?
    var hourOpen: String?
    var hourClose: String?
    var country: String?
    var url: String?
    var type: String?
    var location: GeoLocation?
}

struct SearchGeoCodesData: Codable, Sendable {
    var searchGeoCodes: GeoCodeResult?
}

// MARK: - 旅程 CRUD の戻り値

struct CreateTripPlanData: Codable, Sendable { var createTripPlan: TripPlan? }
struct UpdateTripPlanData: Codable, Sendable { var updateTripPlan: TripPlan? }
struct UpdateUserTripPlanData: Codable, Sendable { var updateUserTripPlan: TripPlan? }
struct AddFirstPublishedOnData: Codable, Sendable { var addFirstPublishedOn: Bool? }
struct AddLikeToTripPlanData: Codable, Sendable { var addLikeToTripPlan: Bool? }
struct AddTripPlanViewsData: Codable, Sendable { var addTripPlanViews: Int? }
struct RemoveLikeToTripPlanData: Codable, Sendable { var removeLikeToTripPlan: Bool? }
struct DeleteTripPlanData: Codable, Sendable { var deleteTripPlan: TripPlan? }

// MARK: - 通知

struct AppNotification: Codable, Sendable, Identifiable, Hashable {
    var username: String?
    var notificationID: String?
    var notifiedOn: String?
    var type: String?
    var tripPlanID: String?
    var tripPlanName: String?
    var fromUsername: String?
    var fromDisplayName: String?
    var fromIdentityID: String?
    var fromHasProfileImage: Bool?
    var fromTripPlanID: String?
    var fromTripPlanName: String?

    var id: String { notificationID ?? UUID().uuidString }
}

struct ListNotificationsFromAppResult: Codable, Sendable {
    var notifications: [AppNotification]?
}

struct ListNotificationsFromAppData: Codable, Sendable {
    var listNotificationsFromApp: ListNotificationsFromAppResult?
}

struct UpdateUserResult: Codable, Sendable {
    var username: String?
    var readNotifications: [String]?
    var checkedLastNoticeOn: String?
    var isDisplayUnreadMark: Bool?
}

struct UpdateUserData: Codable, Sendable { var updateUser: UpdateUserResult? }

// MARK: - 掲示板(BBS)

struct MultiLang: Codable, Sendable, Hashable {
    var language: String?
    var value: String?
}

struct BbsChannel: Codable, Sendable, Identifiable, Hashable {
    var channelId: String?
    var channelName: [MultiLang]?
    var parentChannelId: String?
    var order: Int?
    var createdOn: String?
    var deletedOn: String?
    var topicCount: Int?
    var lastPostedOn: String?

    var id: String { channelId ?? UUID().uuidString }

    /// 指定言語の表示名（無ければ先頭の値）
    func displayName(language: String = "ja") -> String {
        if let list = channelName, !list.isEmpty {
            if let match = list.first(where: { $0.language == language }), let v = match.value, !v.isEmpty {
                return v
            }
            return list.first?.value ?? ""
        }
        return ""
    }
}

struct BbsChannelList: Codable, Sendable {
    var items: [BbsChannel]?
    var nextToken: String?
}

struct GetBbsChannelsByParentData: Codable, Sendable {
    var getBbsChannelsByParent: BbsChannelList?
}

struct BbsTopic: Codable, Sendable, Identifiable, Hashable {
    var ownername: String?
    var topicId: String?
    var topic: String?
    var channelId: String?
    var postCount: Int?
    var lastPostedOn: String?
    var closedOn: String?
    var pinTop: Bool?
    var ownerOnly: Bool?

    var id: String { topicId ?? UUID().uuidString }
}

struct ListChannelTopicsData: Codable, Sendable {
    var listChannelTopics: [BbsTopic]?
}

struct BbsPost: Codable, Sendable, Identifiable, Hashable {
    var username: String?
    var displayName: String?
    var profileId: String?
    var postId: String?
    var topicId: String?
    var content: String?
    var replyPostId: String?
    var deleted: Bool?
    var createdOn: String?
    var updatedOn: String?

    var id: String { postId ?? UUID().uuidString }
}

struct ListTopicPostsData: Codable, Sendable {
    var listTopicPosts: [BbsPost]?
}

// ---- 掲示板 リアルタイム購読(onCreateBbsPost / onCreateBbsTopic) ----

struct OnCreateBbsPostData: Codable, Sendable { var onCreateBbsPost: BbsPost? }
struct OnCreateBbsTopicData: Codable, Sendable { var onCreateBbsTopic: BbsTopic? }

struct PostBbsResult: Codable, Sendable {
    var channelId: String?
    var ownername: String?
    var topicId: String?
    var postId: String?
}

struct PostBbsData: Codable, Sendable { var postBbs: PostBbsResult? }

/// 地点(spot)ごとのコメント数(Web版 listCommentCounts)
struct SpotCommentCount: Codable, Sendable {
    var ownername: String?
    var tripPlanID: String?
    var routeID: String?
    var spotId: String?
    var count: Int?
}

struct ListCommentCountsData: Codable, Sendable {
    var listCommentCounts: [SpotCommentCount]?
}

/// newAIBbs の戻り値(BbsKeys と同形)
struct NewAIBbsData: Codable, Sendable { var newAIBbs: PostBbsResult? }

// MARK: - 追加機能(削除/プロフィール/一覧など)

struct ListLikedTripPlansData: Codable, Sendable { var listLikedTripPlans: [TripPlanOverview]? }

/// コメントした旅程(listUserComments)
struct UserComment: Codable, Sendable, Identifiable, Hashable {
    var ownername: String?
    var tripPlanID: String?
    var tripPlanName: String?
    var identityID: String?
    var tripPlanThumbnailID: String?
    var commentCount: Int?

    var id: String { "\(ownername ?? "")#\(tripPlanID ?? "")" }
}

struct ListUserCommentsData: Codable, Sendable { var listUserComments: [UserComment]? }

/// プロフィール更新(updateUser)の戻り値
struct UpdateUserProfileResult: Codable, Sendable {
    var username: String?
    var displayName: String?
    var introduction: String?
    var hasProfileImage: Bool?
    var linkToTwitter: String?
    var linkToFacebook: String?
    var linkToInstagram: String?
    var linkToTikTok: String?
    var linkToYouTube: String?
    var linkToNicoVideo: String?
    var linkToHomepage: String?
    var isDisplayUnreadMark: Bool?
}

struct UpdateUserProfileData: Codable, Sendable { var updateUser: UpdateUserProfileResult? }

struct ReportInappropriateData: Codable, Sendable { var reportInappropriate: Bool? }

struct ListPublishedCountriesData: Codable, Sendable { var listPublishedCountries: [String]? }

struct ListCategorizedTripPlansData: Codable, Sendable { var listCategorizedTripPlans: [TripPlanOverview]? }

struct UserRequestResult: Codable, Sendable {
    var username: String?
    var requestID: String?
}

struct CreateUserRequestData: Codable, Sendable { var createUserRequest: UserRequestResult? }

/// Web版 confirm-sign-up.tsx の createUser 応答
struct CreateUserData: Codable, Sendable { var createUser: UserProfile? }

struct WithdrawalRequestResult: Codable, Sendable {
    var username: String?
}

struct CreateWithdrawalRequestData: Codable, Sendable { var createWithdrawalRequest: WithdrawalRequestResult? }

/// 運営からのお知らせ(listTranslatedNtfsFromMng)
struct TranslatedNtfFromMng: Codable, Sendable, Identifiable, Hashable {
    var type: String?
    var title: String?
    var bodies: [String]?
    var notifyOn: String?
    var isMain: Bool?
    var translatedTitle: String?
    var translatedBody: [String]?

    var id: String { "\(notifyOn ?? "")#\(title ?? "")" }
}

struct ListTranslatedNtfsFromMngData: Codable, Sendable {
    var listTranslatedNtfsFromMng: [TranslatedNtfFromMng]?
}
