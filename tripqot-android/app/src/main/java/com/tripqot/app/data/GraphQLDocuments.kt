package com.tripqot.app.data

/**
 * AppSync に送信する GraphQL ドキュメント。
 * Web版(app/src/graphql/queries.ts)と同一のオペレーション。
 */
object GraphQLDocuments {

    val TALK_TO_CHATBOT = """
        query TalkToChatbot(${'$'}queryID: String!, ${'$'}conversationID: String!, ${'$'}prompt: String, ${'$'}firstQuestion: FirstQuestion, ${'$'}language: String) {
          talkToChatbot(queryID: ${'$'}queryID, conversationID: ${'$'}conversationID, prompt: ${'$'}prompt, firstQuestion: ${'$'}firstQuestion, language: ${'$'}language)
        }
    """.trimIndent()

    val GET_CHATBOT_EVENT_UNAUTH = """
        query GetChatbotEventUnauth(${'$'}queryID: String!) {
          getChatbotEventUnauth(queryID: ${'$'}queryID) {
            username
            queryID
            prompt
            choices
            conversationID
            error
            nextId
          }
        }
    """.trimIndent()

    val GET_CHATBOT_EVENT = """
        query GetChatbotEvent(${'$'}username: String!, ${'$'}queryID: String!) {
          getChatbotEvent(username: ${'$'}username, queryID: ${'$'}queryID) {
            username
            queryID
            prompt
            choices
            conversationID
            error
            nextId
          }
        }
    """.trimIndent()

    val GET_PRE_QUERY_ID = """
        query GetPreQueryId(${'$'}conversationID: String!) {
          getPreQueryId(conversationID: ${'$'}conversationID)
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
            }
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
            readNotifications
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
}
