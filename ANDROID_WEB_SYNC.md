# Web / Android / iOS 三端功能对照（同步文档）

更新日期: 2026-12-13（第 15 版：升级为 Web / Android / iOS **三端**对照，新增 iOS 列；确立「Web 只修 bug、新功能只更新 Android+iOS」原则；Android↔iOS 版本对照作为项目规则维护）。历史：第 14 版为 Web↔Android 对照（写真から作成の画面に「地点のメモを AI で自動生成する」チェックを追加（既定オン、外すと AI はメモを生成せず地点名・住所のみ補完）、AI 翻訳にスペイン語（es）を追加；第 13 版：修正通知 icon 未读小圆点不显示的刷新时机（`selectTab`/`ON_RESUME` 重新判定）、每日地点上限 10→50 对齐 Web、编辑地点将「地点のメモ」与「移動のメモ」分列保存；第 12 版：地点节点支持视频（YouTube/TikTok 外链 或 上传自己的视频，旅程中作为可播放状态显示；APK + Web + 后端 schema/`videos` 字段同步）、编辑地点时选中照片后自动调用 AI 生成该节点的旅行小记（写回 `note`）、AI 照片生成旅程时相邻照片地理位置超过 1km 自动新建下一个节点；第 11 版：全页面下拉刷新、进入主页即加载最新旅程、修复翻译功能、编辑页追加「保存してプレビュー」按钮、AI 按节点照片生成旅行小记、安装时申请相册权限且改用文件选择器读取原图、自己的个人页显示含非公开的全部旅程、主页/旅程详情显示浏览次数（APK + Web 同步）；第 10 版：修复 AI 照片生成时 OkHttp 超时中断/延长 GraphQL 超时并加重试、新建旅程默认改为「写真から作成」、强化照片地点识别（EXIF 无 GPS 也尽量给出具体地名，不再总是「思い出の場所」）、修复 `web_search_options` 400 导致 OpenAI 核对失败；第 9 版：AI 检索时并行网络核对地点信息 → 后台生成 → 自动保存为非公开、可后续编辑删除；第 8 版：照片一次性导入 → AI 地点识别 → 保存前可编辑预览；第 7 版：移除 PR 横幅/移除预设检索标签/外部地图 App/酒店联盟检索/照片快速创建/AI 翻译/链接可点击/图片捏合缩放）
对象:
- Web（网页版）: `app/src/`（Next.js / React / TypeScript）
- Android（APK）: `tripqot-android/app/src/main/java/com/tripqot/app/`（Kotlin / Jetpack Compose）
- iOS（App）: `tripqot-ios/`（Swift / SwiftUI / Amplify；画面 `Features/`，逻辑 `Core/`）

> **维护原则**（完整版见 [`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) §0）：
> - **Web 原则上不再新增功能**（仅修复 bug）；
> - **新功能仅在 Android 与 iOS 实现**，且两端功能/操作**除系统差异外必须保持一致**；
> - **Android ↔ iOS 版本对照表**见 [`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) §0.1，发版须同步维护。
> 说明：本表按「实际读到的代码」编写；未在代码中确认的项标注为「未验证」。Web 列保留既有对照（多属历史），功能以 Android/iOS 为准。

---

## 1. 页面 / 路由对照（三端）

> 三端路由**完全一致**：iOS `Core/Navigation/AppRoute.swift`（`enum`）与 Android `ui/AppRoute.kt`（`sealed class`）为同一组 18 个迁移先。

| 页面 | Web（路由 / 文件） | Android（画面 / 文件） | iOS（画面 / 文件） | 状态 |
|---|---|---|---|---|
| 首页（公开旅程时间线） | `/` (`pages/index.tsx`) | `ui/HomeScreen.kt` | `HomeView.swift` | 三端已实现 |
| 旅程详情 | `/[username]/trips/[tripPlanID]` | `ui/TripDetailScreen.kt` | `TripDetailView.swift` | 三端已实现（评论/引用/分享/翻译/浏览数/视频） |
| 用户页（自己） | `/[username]` | `ui/AuthScreen.kt`(ProfileScreen) | `AccountView.swift` | 三端已实现 |
| 用户页（他人） | `/[username]` | `ui/UserPageScreen.kt` | `UserPageView.swift` | 三端已实现 |
| 揭板首页 | `/bbs` | `ui/BbsScreen.kt`(BbsHomeScreen) | `BbsViews.swift` | 三端已实现 |
| 揭板频道 | `/bbs/[channel]` | `ui/BbsScreen.kt`(BbsChannelScreen) | `BbsViews.swift` | 三端已实现 |
| 揭板话题 | `/[username]/bbs/[topic]` | `ui/BbsScreen.kt`(BbsTopicScreen) | `BbsViews.swift` | 三端已实现 |
| 搜索 | `/search` | `ui/HomeScreen.kt`（搜索框） | `HomeView.swift`（搜索框） | 三端已实现 |
| 联系/运营通知 | `/contact` | `ui/SettingsScreens.kt`(NoticesScreen) | `SettingsViews.swift`(NoticesView) | 三端已实现 |
| 退会 | `/withdrawal` | `ui/SettingsScreens.kt`(WithdrawalScreen) | `SettingsViews.swift`(WithdrawalView) | 三端已实现（退会リクエスト送信）。Android/iOS は「アカウント削除（退会）」表記、申請後に自動ログアウト |
| 通報・ブロック（App Store 1.2） | Web は掲示板の通報のみ | `ui/ModerationUi.kt` + `AppViewModel.submitReport()`/`blockUser()`/`adminHidePlan()` + `data/ModerationStore.kt` | `Features/Moderation/ModerationViews.swift` + `AppState+Moderation.swift` + `Core/Data/ModerationStore.swift` | Android/iOS のみ（Web は bug 修正のみの方針で対象外）。旅程・コメント・掲示板投稿・ユーザーを通報（`createUserRequest`「【通報】」）、ブロックは端末内保存、admin は旅程詳細で「非公開にする」 |
| 设置 | 无独立页 | `ui/SettingsScreens.kt`(SettingsScreen) | `SettingsViews.swift`(SettingsView) | Android/iOS 已实现 |
| 积分历史 | `/settings/points_history` | 无 | 无 | 三端均未实现（开发中） |
| Trip-GPT（AI） | `/trip-gpt` → `/bbs/ai` | `ui/AiChatScreen.kt` | `AiChatView.swift` | 三端已接入（`newAIBbs` 流程） |
| 通知 | 用户页「通知」标签 | `ui/NotificationsScreen.kt` | `NotificationsView.swift` | 三端已实现 |

**Android / iOS 独有页面**（Web 无独立页）：
- 旅程新建：`ui/TripCreateScreen.kt` / `TripCreateView.swift`
- 旅程编辑：`ui/TripEditScreen.kt` / `TripEditView.swift`

---

## 2. 功能明细对照

### 2.1 旅程（TripPlan）

> iOS 列为 `tripqot-ios/` 内实现（画面 `Features/Trips/`，逻辑 `Core/State/`）；iOS 系按 Android 版忠实移植，功能与操作保持一致。

| 功能 | Web | Android（APK） | iOS（App） | 状态 |
|---|---|---|---|---|
| 公开旅程列表（时间线） | `pages/index.tsx` | `HomeScreen.kt` | `HomeView.swift` | 三端已实现 |
| 无限下拉分页 | 页码分页 | `HomeScreen.kt` + `loadMorePlans()` | `HomeView.swift` + `AppState.loadMorePlans()` | 三端已实现 |
| 下拉刷新（各页先頭で下に引っ張る） | 各页重新加载 | `Components.kt` `Modifier.pullToRefresh()`（10 处） | 各画面 `.refreshable {}`（10 处） | 三端已实现 |
| 排序切换（新着/推荐/点赞/引用/我的） | 有 Tab | `HomeScreen.kt` FilterChip | `HomeView.swift` FilterChip | 三端已实现 |
| 旅程详情（正文/日程/地点） | `TripPlanBody` | `TripDetailScreen.kt` | `TripDetailView.swift` | 三端已实现 |
| 缩略图显示 | `trip-plan-thumbnail` | `Components.kt` `TripPlanThumbnail` | `AppComponents.swift` | 三端已实现 |
| 照片画廊 + 放大 | `TripPlanPhoto` / `enlarge-trip-plan-photo` | `PlanPhotoGallery` + `EnlargePhotoDialog` | `TripDetailView.swift`（放大） | 三端已实现 |
| 地点缩略图 + 放大 | `spot-thumbnail` | `SpotThumbnail` | `TripDetailView.swift` | 三端已实现 |
| 交通方式显示 | `transportationIcons` | `transportationLabels` | `AppComponents.swift` | 三端已实现 |
| 点赞 | `like-button.tsx` | `toggleLike()` | `AppState+Detail.toggleLike()` | 三端已实现 |
| 引用（quote） | `execute-quote-button.tsx` | `quotePlan()` | `AppState+Detail.quotePlan()` | 三端已实现 |
| 分享（SNS/复制/分享API） | `share-button.tsx` | `ShareDialog` + `planShareUrl()` | `TripDetailView.swift`（分享） | 三端部分实现（未接入 Twitter/Line/FB/Weibo 各 SDK） |
| 评论（浏览/发表，旅程级） | `comment/list.tsx` | `loadPlanComments()`/`postPlanComment()` | `AppState+Detail.loadPlanComments()`/`postPlanComment()` | 三端已实现 |
| 地点评论 + 计数（Spot 级） | `comment/icon.tsx` + `listCommentCounts` | `loadSpotCommentCounts()` | `AppState+Detail.loadSpotCommentCounts()` | 三端已实现 |
| 地点 AI 提问（AI Agent 互动） | `bbs/topic-body.tsx`（`postBbs(askAI)`） | `postSpotComment(askAI=true)`/`askSpotAI()` | `AppState+Detail.postSpotComment(askAI:)` | 三端已实现 |
| 引用元链接（引用自……） | `quote-trip-plan` | `TripDetailScreen`（`quoteOriginTripPlanKey`） | `TripDetailView.swift` | 三端已实现 |
| 分类按钮 | `category-button.tsx` | `HomeScreen.kt`(おすすめ) + `loadRecommendPlans()` | `HomeView.swift` | 部分实现（仅おすすめ） |
| 地图显示（地点→地図） | `spot-mapping.tsx` | `Components.kt` `openUrl()` + 地図ボタン | `TripDetailView.swift`（外部地图 App） | 三端已实现（外部 Google 地图 App） |
| 翻译 | `getTranslatedTripPlan` | `translatePlan()` + 语言菜单 | `AppState+Detail.translatePlan()` + 语言菜单 | 三端已实现（ja/en/zh-CN/zh-TW/ko/**es**） |
| 浏览数统计 | `addTripPlanViews` + `TripPlanOverview.views` | `addTripPlanViews()`；列表/详情显示 `閲覧 n` | `Repository.addTripPlanViews()`；`閲覧 n` | 三端已实现 |
| 限定公开访问码 | `share-link.tsx` | `TripDetail` 路由含 `accessCode` | `.tripDetail(...accessCode:)` | 三端部分实现 |
| 旅程新建 | `create-new-trip-plan.tsx` | `TripCreateScreen.kt` | `TripCreateView.swift` | 三端已实现 |
| 快速创建（照片自动生成） | `quick-create.tsx` | `TripCreateScreen`(写真から作成) + `PhotoAiRecognizer.kt` + `PlaceVerifier.kt` + `startQuickCreateFromPhotos()` | `TripCreateView` + `PhotoAiRecognizer.swift` + `PlaceVerifier.swift` + `AppState+QuickCreate` | 三端已实现（含「地点のメモを AI で自動生成する」勾选，默认勾选；iOS 亦支持） |
| 旅程编辑（属性/标签/日程/地点） | `trip-plan-body/`, `edit-spot/` | `TripEditScreen.kt` | `TripEditView.swift` | 三端已实现 |
| 照片上传 | `post-trip-plan-photo.tsx` | `TripEditScreen.kt`(PlanPhotosCard) | `TripEditView.swift` | 三端已实现 |
| 设置缩略图 | `trip-plan-photo` | `TripEditScreen.kt` | `TripEditView.swift` | 三端已实现 |
| 照片删除 | `trip-plan-photo` | `TripEditScreen.kt` | `TripEditView.swift` | 三端已实现 |
| 地点关联照片 | `spot-photos.tsx` | `TripEditScreen.kt`(SpotEditDialog) | `TripEditView.swift` | 三端已实现 |
| 地点关联视频（外链/上传） | `trip-plan/spot-video.tsx` | `SpotEditDialog` 视频区块 + `uploadSpotVideo()` | `SpotVideo.swift` + `TripEditView.swift` | 三端已实现（YouTube/TikTok 外链 或 端末上传） |
| 地点视频播放显示 | `trip-plan/spot-video.tsx` | `VideoPlayerDialog`（WebView iframe / `<video>`） | `TripDetailView.swift` | 三端已实现 |
| 照片备注（note） | `trip-plan-photo-note.tsx` | `setTripPlanPhotoNote()` | `AppState+Edit` | 三端已实现 |
| 地点旅行小记（spot note） | `spot.tsx` | `generateSpotNote()`（选照片自动生成） | `PhotoAiRecognizer` + `TripEditView` | 三端已实现 |
| 移动备注（transportationNote） | `input-transportation-note.tsx` | `SpotEditDialog`「移動のメモ」 | `TripEditView.swift` | 三端已实现（与「地点のメモ」分列保存） |
| 公开设置（非公开/限定/公开） | `public-settings.tsx` | `TripEditScreen.kt`(PublishCard) | `TripEditView.swift` | 三端已实现 |
| 旅程删除 | `delete-trip-plan.tsx` | `deletePlan()` | `AppState+Detail` | 三端已实现 |
| 属性/标签编辑弹窗 | `edit-attribute`/`edit-tags` | 并入 `TripEditScreen` | 并入 `TripEditView` | 三端已实现 |
| 酒店检索（联盟） | `components/affiliate/` | `data/HotelSearch.kt`（楽天トラベル） | `Core/Data/HotelSearch.swift` | 部分实现（仅照片快速创建时按 GPS 补全） |

### 2.2 认证 / 用户

> iOS 列为 `tripqot-ios/` 内实现（画面 `Features/Auth`・`Features/Account`・`Features/Profile`・`Features/Trips`・`Features/UserPage`，逻辑 `Core/State/AppState(+Profile/BbsSettings)`）。

| 功能 | Web | Android（APK） | iOS（App） | 状态 |
|---|---|---|---|---|
| 登录（用户名/密码） | `authentication/` | `AuthScreen.kt`(SignInScreen) | `AccountView.swift`(AccountSignInContent) + `AppState.signIn()` | 三端已实现 |
| 新规注册 | `authentication/` | `AuthScreen.kt` | `AccountView.swift`(新規登録) + `AppState.signUp()` | 三端已实现 |
| 邮箱确认码 | `authentication/` | `AuthScreen.kt`(needConfirm) | `AccountView.swift`(確認コード) + `AppState.confirmSignUp()` | 三端已实现 |
| 登出 | 个人菜单 | `AuthScreen.kt` | `AccountView.swift`/`SettingsViews.swift`(ログアウト) + `AppState.signOut()` | 三端已实现 |
| 密码重置 | `reset-password.tsx` | `AuthScreen.kt`(SignInScreen 内 2 段階フォーム) + `AppViewModel.requestPasswordReset()`/`confirmPasswordReset()` | `AccountView.swift`(パスワード再設定) + `AppState.requestPasswordReset()`/`confirmPasswordReset()` | 三端已实现（`resetPassword` → `confirmResetPassword` → 自動ログイン） |
| 个人资料（头像/显示名/自我介绍/SNS）显示 | `user-page/` | `AuthScreen.kt`(ProfileScreen) | `AccountView.swift`(AccountProfileContent：头像/显示名/自我介绍/SNS 链接) | 三端已实现 |
| 个人资料编辑（显示名/自我介绍/SNS/头像） | `edit-display-name` 等 | `ui/ProfileEditScreen.kt` + `AppViewModel.saveProfile()`/`uploadProfileImage()` | `ProfileEditView.swift` + `AppState.saveProfile()`/`uploadProfileImage()` | 三端已实现 |
| 统计信息 | `statistics.tsx`（6 项） | `StatisticsGrid`（4 项） | `AccountView.swift`(StatisticsGrid, 4 项) | 部分实现（iOS 与 Android 同为 4 项） |
| 我的旅程列表 | 用户页 | `ProfileScreen` + `AppViewModel.loadProfile()`(`listMyTripPlans`) | `AccountView.swift`(自分の旅程) + `AppState.loadProfile()`(`listMyTripPlans`) | 三端已实现（含非公开在内的全部旅程；标题「自分の旅程」） |
| 点赞的旅程列表 | `liked-trip-plans.tsx` | `ui/MyPlansScreens.kt`(LikedPlansScreen) + `AppViewModel.loadLikedPlans()` | `MyPlansViews.swift`(LikedPlansView) + `AppState.loadLikedPlans()` | 三端已实现 |
| 评论的旅程列表 | `commented-trip-plans.tsx` | `ui/MyPlansScreens.kt`(CommentedPlansScreen) + `AppViewModel.loadCommentedPlans()` | `MyPlansViews.swift`(CommentedPlansView) + `AppState.loadCommentedPlans()` | 三端已实现 |
| 他人的用户页 | `pages/[username]` | `ui/UserPageScreen.kt` + `AppViewModel.openUserPage()` | `UserPageView.swift` + `AppState.openUserPage()` | 三端已实现（头像/自我介绍/SNS/统计/公开旅程；从旅程详情的作者名进入） |
| 积分信息 / 积分历史 | `point-info.tsx` | `AuthScreen.kt`(ProfileScreen)/`SettingsScreens.kt`(SettingsScreen) にポイント表示 + `AppViewModel.loadProfile()`(`getUserPointResource`) | `AccountView.swift`/`SettingsViews.swift`(保有ポイント) + `AppState.loadProfile()`(`getUserPointResource`) | 部分实现（現在ポイント表示；履歴は三端とも未実装） |
| 杂志（magazine）编辑 | `edit-magazine.tsx` | `ui/SettingsScreens.kt`(SettingsScreen スイッチ) + `AppViewModel.setNoMagazine()` | `SettingsViews.swift`(SettingsView スイッチ) + `AppState.setNoMagazine()` | 三端已实现（「メールマガジンを配信しない」=`noMagazine`） |
| 邮件杂志设置 | `profile-menu.tsx` | `ui/SettingsScreens.kt`(SettingsScreen) に統合 | `SettingsViews.swift`(SettingsView) に統合 | 三端已实现（上記スイッチに統合） |
| 退会 | `/withdrawal` | `ui/SettingsScreens.kt`(WithdrawalScreen) + `AppViewModel.requestWithdrawal()` | `SettingsViews.swift`(WithdrawalView) + `AppState.requestWithdrawal()` | 三端已实现（`createWithdrawalRequest` 送信） |
| 语言切换 | `language-box.tsx` | `ui/SettingsScreens.kt`(SettingsScreen) + `AppViewModel.changeAppLanguage()` | `SettingsViews.swift`(SettingsView 言語チップ) + `AppState.changeAppLanguage()` | 三端已实现（ja/en/zh-CN/zh-TW/ko；影响お知らせ/国一覧の取得言語） |

### 2.3 揭板（BBS）

> iOS 列为 `tripqot-ios/` 内实现（画面 `Features/Bbs/BbsViews.swift`，逻辑 `Core/State/AppState+BbsSettings.swift`）。

| 功能 | Web | Android（APK） | iOS（App） | 状态 |
|---|---|---|---|---|
| 频道层级显示 | `pages/bbs/index.tsx` | `BbsHomeScreen` | `BbsViews.swift`(BbsHomeView) + `AppState.loadBbsHome()` | 三端已实现 |
| 频道多语言名称 | 有 | `BbsHomeScreen` | `BbsViews.swift`(BbsHomeView) | 三端已实现 |
| 话题列表 | `pages/bbs/[channel].tsx` | `BbsChannelScreen` | `BbsViews.swift`(BbsChannelView) + `AppState.loadChannelTopics()` | 三端已实现 |
| 话题新建 | `CreateNewTopic` | `BbsChannelScreen`(新建对话框) | `BbsCreateTopicSheet` + `AppState.createBbsTopic()` | 三端已实现 |
| 话题置顶 | 有 | `BbsScreen.kt`(TopicRow ピン表示 + `pinTop` 並び替え) | `BbsViews.swift`（ピン表示 + `pinTop` 並び替え） | 部分实现（显示/排序；无设置置顶的运营 UI） |
| 面包屑 | 有 | `BbsScreen.kt`(「掲示板 › チャンネル」) | `BbsViews.swift`(「掲示板 › …」) | 三端已实现 |
| 子频道列表 | 有 | `BbsScreen.kt`(BbsChannelScreen 子频道) + `AppViewModel.loadBbsChildChannels()` | `AppState.loadBbsChildChannels()` | 三端已实现 |
| 投稿列表（Markdown 渲染） | `MdEditor`/Markdown | `ui/MarkdownText.kt`（标题/粗体/斜体/代码/链接/列表/引用/删除线） | `MarkdownText.swift` | 三端已实现（轻量渲染，非完全 CommonMark。第 7 版：掲示板内の画像URL/外部リンクを実際に開けるようにした） |
| 返回/回复（回帖） | 有 | `BbsTopicScreen` | `BbsViews.swift`(BbsTopicView) | 三端已实现 |
| 对单个投稿回复（replyPostId） | 有 | `BbsTopicScreen`(返信メニュー) + `AppViewModel.replyBbsPost()` | `BbsPostCard`(返信メニュー) + `AppState.replyBbsPost()` | 三端已实现 |
| 投稿编辑/删除 | 有 | `BbsTopicScreen`(編集/削除メニュー) + `AppViewModel.updateBbsPost()`/`deleteBbsPost()` | `BbsPostCard`(編集/削除メニュー) + `AppState.updateBbsPost()`/`deleteBbsPost()` | 三端已实现（本人のみ編集削除） |
| 投稿举报 | `reportInappropriate` | `BbsTopicScreen`(通報/ブロックメニュー) + `AppViewModel.submitReport()` | `BbsPostCard`(通報/ブロックメニュー) + `AppState.submitReport()` | 三端已实现（Android/iOS は通報ダイアログ化：`createUserRequest` + 従来の `reportInappropriate` を両方記録） |
| 匿名投稿 | 有 | `CreateTopicDialog`/`BbsTopicScreen` の匿名スイッチ | `BbsCreateTopicSheet`/`BbsTopicView` の匿名スイッチ | 三端已实现 |
| AI 频道 / AI 回答 | `create-aitheme.tsx` + `aiPostBbs` | 新建话题含「AI 回答」开关 | `BbsCreateTopicSheet`「AI 回答」开关（`bbsAiName="TripGPT"`） | 部分实现 |
| 实时订阅更新 | 有 | `BbsScreen.kt`(BbsTopicScreen/BbsChannelScreen の `DisposableEffect`) + `AppViewModel.subscribeTopicPosts()`/`subscribeChannelTopics()` | `BbsViews.swift` + `AppState.subscribeTopicPosts()`/`subscribeChannelTopics()`（`GraphQLClient.subscribe` + `AmplifyAsyncThrowingSequence`） | 三端已实现（`onCreateBbsPost`/`onCreateBbsTopic` 購読→一覧自動追記、離脱時 `cancel()`） |

### 2.4 通知

> iOS 列为 `tripqot-ios/` 内实现（画面 `Features/Notifications/NotificationsView.swift`，逻辑 `Core/State/AppState+BbsSettings.swift`）。

| 功能 | Web | Android（APK） | iOS（App） | 状态 |
|---|---|---|---|---|
| 应用内通知列表 | `user-notification.tsx` | `NotificationsScreen.kt` | `NotificationsView.swift` + `AppState.loadNotifications()` | 三端已实现 |
| 按类型生成标题+正文（点赞/引用/评论/掲示板） | 有 | `NotificationsScreen.kt`（`notificationTitle`/`notificationBody`/`notificationDetail`） | `NotificationsView.swift`（`notificationTitle`/`notificationBody`/`notificationDetail`） | 三端已实现（正文由客户端按 `type` 拼接；`NotificationFromAppForList` 无 body 字段。第 7 版：通知内の旅程リンクを実際に開けるようにした） |
| 通知时间显示 | 有 | `formatNotifiedOn()` | `formatNotifiedOn()`（`yyyy/MM/dd HH:mm` ja_JP） | 三端已实现（`yyyy/MM/dd HH:mm`） |
| 未读徽标 | 有 | `MainActivity.kt`(Badge) + `AppViewModel.refreshNotificationBadge()` | `AppState.refreshNotificationBadge()` | 三端已实现（第 13 版：修正刷新时机——`selectTab()` 与 `ON_RESUME` 都重新判定未读，修复通知 icon 不显示未读小圆点的问题；判定同 Web `header.tsx`：`checkedLastNoticeOn < 最新 notifiedOn` 且 `isDisplayUnreadMark != false`） |
| 显示时自动已读 | 有 | `markNotificationsRead` | `AppState.markNotificationsRead()` | 三端已实现 |
| 未读标记设置 | `confirm-hidden-unread-mark.tsx` | `ui/SettingsScreens.kt`(SettingsScreen スイッチ) + `AppViewModel.setDisplayUnreadMark()` | `SettingsViews.swift`(SettingsView Toggle) + `AppState.setDisplayUnreadMark()` | 三端已实现 |
| 运营通知（/contact） | `notification-list.tsx` | `ui/SettingsScreens.kt`(NoticesScreen) + `AppViewModel.loadNotices()` | `SettingsViews.swift`(NoticesView) + `AppState.loadNotices()` | 三端已实现 |
| **推送通知（FCM）** | 网页版无（浏览器通知） | 无 | 无 | 三端均未实现 |

### 2.5 其他

> iOS 列为 `tripqot-ios/` 内实现（画面 `Features/Home/HomeView.swift`・`Features/Settings/SettingsViews.swift`・`Features/Bbs/BbsViews.swift`，逻辑 `Core/State/AppState(+BbsSettings)`）。

| 功能 | Web | Android（APK） | iOS（App） | 状态 |
|---|---|---|---|---|
| 搜索（自由词/标签） | `pages/search.tsx` + `SearchBox` | `HomeScreen.kt`（搜索框）+ `AppViewModel.searchPlans()` | `HomeView.swift`（搜索框）+ `AppState.searchPlans()` | 三端已实现（自由词/标签） |
| 搜索（都道府县/国家） | `SearchMap` | `HomeScreen.kt`(都道府県ダイアログ) + `AppViewModel.searchPlans()` | `HomeView.swift`(都道府県ダイアログ) + `AppState.searchPlans()` | 三端已实现（第 7 版：検索欄下の国プリセットタグ表示を削除） |
| 国家/类别筛选 | 有 | `HomeScreen.kt`（都道府県=`TAG`検索 / おすすめ=`listCategorizedTripPlans`） | `HomeView.swift`（`loadPublishedCountries()` / おすすめ） | 部分实现（第 7 版で国チップは非表示に） |
| 侧边菜单 | `side-menu.tsx` | `ui/SettingsScreens.kt`(SettingsScreen) | `SettingsViews.swift`(SettingsView) | 部分实现（设置入口） |
| 其他服务介绍（EtcService） | `etc-service.tsx` | 无 | 无 | 已移除（第 7 版：PR バナーは表示しない） |
| 功能建议/咨询表单 | `feature-request.tsx` | `ui/SettingsScreens.kt`(FeatureRequestScreen) + `AppViewModel.sendFeatureRequest()` | `SettingsViews.swift`(FeatureRequestView) + `AppState.sendFeatureRequest()` | 三端已实现 |
| 设置画面 | 无独立页 | `ui/SettingsScreens.kt`(SettingsScreen) | `SettingsViews.swift`(SettingsView) | Android/iOS 已实现 |
| 举报功能 | `reportInappropriate` | `ModerationUi.kt`(ReportDialog) + `AppViewModel.submitReport()` | `ModerationViews.swift`(ReportSheet) + `AppState.submitReport()` | Web=掲示板のみ／Android・iOS=旅程・コメント・掲示板投稿・ユーザー |

---

## 3. 本轮已修复/已验证的 3 个 Bug

| 需求 | 结论 | 证据 |
|---|---|---|
| A. 旅程详情图片不显示 | **已解决** | 详情页显示「写真 (41)」画廊；设备内 Coil 缓存存在多张 ~230–310KB 真实 S3 照片（`/data/data/com.tripqot.app/cache/image_cache`） |
| B. 无法 login | **已定位并修复** | 根因：App 连 **prod** Cognito 池（`ap-northeast-1_JjHarPDQ7`），而此前测试用的 `h_yaguchi@tripqot.com` 是 **dev** 池账号，prod 池中不存在；已用 prod 账号验证登录成功。另修复 `friendlyAuthError` 未覆盖 Cognito `"Failed since user is not authorized."` 文案导致回显英文的问题，现统一为日语提示 |
| C. 物理返回键直接退出 | **已解决** | 详情页按 BACK 后回到首页（`みんなの旅程`），`mCurrentFocus` 仍为 MainActivity，未退出 |

---

## 4. 待办 / 建议优先级

> 新原则：**Web 不再追平功能（仅修 bug）；新功能只在 Android 与 iOS 落地，且两端除系统差异外保持一致**。以下缺口以 Android/iOS 为准分阶段实施。

**P0（核心体验）— 全部完成**
1. ~~评论（浏览 + 发表）~~ ✅ 已实现
2. ~~引用（quote）~~ ✅ 已实现
3. ~~分享（SNS / 复制链接）~~ ✅ 已实现（复制 + 系统分享；SNS SDK 未接入）
4. ~~搜索 + 筛选~~ ✅ 自由词/标签/都道府县/国家已实现
5. ~~他人的用户页~~ ✅ 已实现
6. ~~旅程删除~~ ✅ 第 5 版已实现（详情页「削除」+ 确认对话框）

**P1（重要）**
7. ~~个人资料编辑（显示名 / 自我介绍 / SNS / 头像）~~ ✅ 第 5 版已实现（`ProfileEditScreen`）
8. ~~点赞的旅程 / 评论的旅程列表~~ ✅ 第 5 版已实现（`MyPlansScreens`）
9. ~~AI 画面接入~~ ✅ 已接入（首页「AIアドバイザーに相談する」入口；`/bbs/ai` 打通）
10. 推送通知（FCM） ← 未实现（需 Firebase 项目 + `google-services.json`，仅改代码无法完成）

**P2（增强）**
11. ~~地图显示~~ ✅ 第 7 版（外部 Google マップ App） / ~~翻译~~ ✅ / ~~照片备注~~ ✅ / ~~快速创建（`quick-create.tsx` 照片自动生成）~~ ✅ 第 7 版
12. ~~密码重置~~ ✅ 第 6 版 / ~~退会~~ ✅ / ~~邮件杂志设置~~ ✅ 第 6 版 / ~~语言切换~~ ✅ / ~~积分显示~~ ✅ 第 6 版
13. 揭板：~~Markdown~~ ✅ / ~~投稿编辑删除~~ ✅ / ~~举报~~ ✅ / ~~匿名投稿~~ ✅ / ~~置顶（显示/排序）~~ ✅ / ~~实时订阅~~ ✅ 第 6 版

---

## 5. 已知技术问题（非功能性 Bug）

- **冷启动慢**：模拟器冷启动约 9.5s，主线程 FocusEvent 处理曾达 3s，偶发 ANR。真机应明显更快。建议后续加入 baseline profile / 减少首屏同步工作。
- **AI 画面已接入**：`ui/AiChatScreen.kt` 现已由 `AppRoute.AiChat` 路由（首页「AIアドバイザーに相談する」按钮进入），`MainActivity.when(route)` 与 `subRouteTitle` 均已登记。

---

## 6. 第 2 版变更摘要（本轮新增）

数据层
- `data/GraphQLDocuments.kt`：新增 `SEARCH_PUBLISHED_TRIP_PLANS`、`ADD_TRIP_PLAN_KEY_TO_QUOTE_ORIGIN`；`LIST_TOPIC_POSTS` 扩展 `tripPlanID/routeID/spotId`。
- `data/model/Models.kt`：新增 `SearchPublishedTripPlansData`、`AddTripPlanKeyToQuoteOriginData`；`TripPlan` 新增 `quoteOriginTripPlanKey`。
- `data/AiChatRepository.kt`：新增 `searchPublishedTripPlans()`、`addTripPlanKeyToQuoteOrigin()`；`listTopicPosts()`/`postBbs()` 支持旅程评论参数。

路由 / 视图模型
- `ui/AppRoute.kt`：新增 `AiChat`、`UserPage(username)`。
- `MainActivity.kt`：登记上述两个路由与标题；首页已有 AI 入口。
- `ui/AppViewModel.kt`：新增 `userPage*`/`planComments*`/`search*` 状态，以及 `loadPlanComments()`、`postPlanComment()`、`quotePlan()`、`openUserPage()`、`searchPlans()`、`clearSearch()`。

画面
- 新增 `ui/UserPageScreen.kt`（他人用户页）。
- `ui/TripDetailScreen.kt`：评论区（浏览+发表）、分享对话框、引用对话框、作者名跳转用户页、引用元链接。
- `ui/HomeScreen.kt`：搜索框（自由词/标签）与搜索结果展示、`AIアドバイザーに相談する` 入口按钮。
- `ui/AuthScreen.kt`：登录/注册输入框补充键盘类型与密码掩码、登录中进度指示；「我的旅程」改为应用内 `TripDetail` 跳转（原为外部浏览器打开）；新增「新しい旅程を作成」入口；提示文案调整。
- `TripqotApplication.kt`：移除调试用的 OkHttp 网络日志/probe 代码。

构建 / 发布
- `.\gradlew.bat assembleDebug` / `assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-22）。
- 模拟器实测：搜索框、AI 表单、评论「コメント (0)」+输入+登录提示、共有对话框、引用对话框、他人用户页（统计 41/0/144/2）全部正常，无崩溃。
- release APK（约 17.6MB）已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`E187YS7HKSIUXA` / `E1CQ23WZIRA52S`）。

> 尚未实测项：搜索结果的实机展示（受 adb 无法输入日文限制）、引用创建到新旅程的完整提交、以及「旅程删除」等未实现项。

---

## 7. 第 3 版变更摘要（本轮新增）

背景 / 根因
- APK 的 AI 画面此前使用旧路径 `talkToChatbot`（GraphQL Query → 后端 `AI_ENGINE=multi` → `queryconf.queries[0].assist="bing"` → Bing 爬虫），再轮询 `getChatbotEvent(Unauth)` 取回答。
- prod Lambda `talkToChatbot-prod` 日志确认真实错误：`Failed creating new conversation after several tries.`（`BingAIQuery.createNewConversation`）。即 Bing 引擎已失效，影响所有 `talkToChatbot` 客户端；网页端早已弃用（`/trip-gpt` 重定向到 `/bbs/ai`，改用 `newAIBbs`=OpenAI/TripGPT）。

修复（与网页版对齐）
- `data/GraphQLDocuments.kt`：删除 `TALK_TO_CHATBOT`/`GET_CHATBOT_EVENT`/`GET_CHATBOT_EVENT_UNAUTH`/`GET_PRE_QUERY_ID`；新增 `NEW_AI_BBS`（`newAIBbs(newTheme, language, anonymous) { channelId ownername topicId postId }`）。
- `data/model/Models.kt`：删除 `ChatbotEvent`/`GetChatbotEventData`/`GetChatbotEventUnauthData`/`TalkToChatbotData`/`GetPreQueryIdData`；新增 `NewAIBbsData`。
- `data/AiChatRepository.kt`：删除 `ask`/`talkToChatbot`/`fetchEvent`/`getPreQueryId`；新增 `newAIBbs()`、`waitForNewThemeAnswer()`（轮询空のAI投稿の content 被 `aiPostBbs` 填充）、`askFollowUp()`（`postBbs(askAI=true)` 后轮询 `replyPostId` 对应的 AI 回答）。
- `ui/AppViewModel.kt`：AI 段改为 newAIBbs 流程（首问→建 AI topic→轮询回答；追问→`postBbs(askAI=true)`→轮询回答）；保存 `aiChannelId/aiTopicId/aiOwnername`；因 `newAIBbs` 为 `@auth(private/userPools)`，未登录时提示「AIアドバイザーを利用するにはログインしてください」。同时移除不再使用的 `apiName()`。

构建
- `.\gradlew.bat assembleDebug` / `assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-22）。
- 未实测：本轮无 Android 设备/模拟器连接，AI 提问到回答的实机链路尚未验证；未部署到 S3/CloudFront，也未提交 git。

未同步项
- AI 回答的 Markdown 渲染、`{{user}}` 占位替换、匿名提问等仍按纯文本展示。

---

## 8. 第 4 版变更摘要（本轮新增）

本轮对应 8 项用户需求：

1. **`.gitignore`**：新增 `_tmp/`（覆盖 `tripqot-android/_tmp`）；`git check-ignore` 确认生效，两处 `_tmp` 均未被跟踪。
2. **Home 顶部检索/AI 按钮随页滚动**：`ui/HomeScreen.kt` 由 `Column{固定头部 + LazyColumn}` 重构为单一 `LazyColumn`，标题/筛选/搜索框/「新しい旅程を作成」/「AIアドバイザーに相談する」全部作为 `item{}` 随页面滚动。
3. **新建旅程报错**：根因 `TripPlan.startAt: AWSDate!` 必填，原实现为可空自由文本。`ui/TripCreateScreen.kt` 默认今日；`ui/AppViewModel.createTripPlan()` 增加 `isValidDate()` 校验与 `identityID` 非空检查，`startAt` 传前 `.trim()`。
4. **地点评论 + AI 互动**：数据层新增 `GET_TRANSLATED_TRIP_PLAN` 同区块的 `LIST_COMMENT_COUNTS`、`AiChatRepository.listCommentCounts()/askSpotAI()`；`AppViewModel` 新增 `spotComment*` 状态与 `loadSpotCommentCounts()/openSpotComments()/loadSpotComments()/postSpotComment()`；UI 在 `TripDetailScreen.SpotRow` 增加评论图标+计数，`SpotCommentsDialog` 支持「AIに質問」「匿名」与提交。
5. **通知正文**：`ui/NotificationsScreen.kt` 整体重写，按 `type`（like/quote/comment/bbs）生成标题+正文+补足，并以 `formatNotifiedOn()` 格式化时间。
6. **翻译**：数据层 `GET_TRANSLATED_TRIP_PLAN`、`TripPlan.translatedDesc/translatedTags/translatedRoutes`、`TranslatedRoute/TranslatedSpot`、`getTranslatedTripPlan()`；UI 在 `TripDetailScreen` 增加「翻訳」按钮+语言菜单（ja/en/zh-CN/zh-TW/ko）与「原文表示」，翻译时覆盖说明/标签/地点名/备注/地址/最寄り駅/交通备注。
7. **日历控件**：`ui/Components.kt` 新增通用 `DatePickerField`/`TimePickerField`；接入 `TripCreateScreen`（出発日）、`TripEditScreen`（出発日、到着/出発、開店/閉店）。
8. **返回后滚动位置**：`AppViewModel` 保存 `homeScrollIndex/homeScrollOffset`（`saveHomeScroll()`）；`ui/HomeScreen.kt` 用 `rememberLazyListState(initial...)` 恢复并以 `snapshotFlow` 持续保存，解决「进入旅程详情再返回总是跳回顶部」的问题。

构建
- `.\gradlew.bat :app:assembleDebug` **BUILD SUCCESSFUL**（2026-11-22，JDK 17）。
- 未实测：本轮无 Android 设备/模拟器连接，地点评论/AI 互动、翻译、通知正文、日历控件的实机链路尚未验证。

未同步项
- 翻译依赖后端 Lambda `getTranslatedTripPlan-${env}`（Google Translate），需确认 prod 已部署该 Lambda。

---

## 9. 第 5 版变更摘要（本轮新增）

本轮按第 2 节「未实现/部分实现」清单继续落地，分四个分组：

**P0+P1 核心**
- `data/GraphQLDocuments.kt`：新增 `DELETE_TRIP_PLAN`、`LIST_LIKED_TRIP_PLANS`、`LIST_USER_COMMENTS`、`UPDATE_USER_PROFILE`、`REPORT_INAPPROPRIATE`、`LIST_PUBLISHED_COUNTRIES`、`LIST_CATEGORIZED_TRIP_PLANS`、`CREATE_USER_REQUEST`、`LIST_TRANSLATED_NTFS_FROM_MNG`、`CREATE_WITHDRAWAL_REQUEST`；`GET_USER` 追加 `likedTripPlanKeys`。
- `data/model/Models.kt`：新增 `DeleteTripPlanData`/`ListLikedTripPlansData`/`UserComment`/`ListUserCommentsData`/`UpdateUserProfileResult`/`ReportInappropriateData`/`ListPublishedCountriesData`/`ListCategorizedTripPlansData`/`UserRequestResult`/`WithdrawalRequestResult`/`TranslatedNtfFromMng` 等；`UserProfile` 追加 `likedTripPlanKeys`。
- `data/AiChatRepository.kt`：新增 `deleteTripPlan()`/`listLikedTripPlans()`/`listUserComments()`/`updateUserProfile()`/`reportInappropriate()`/`listPublishedCountries()`/`listCategorizedTripPlans()`/`createUserRequest()`/`createWithdrawalRequest()`/`listTranslatedNtfsFromMng()`。
- `ui/AppViewModel.kt`：新增旅程删除、プロフィール編集（`saveProfile`/`uploadProfileImage`/`setDisplayUnreadMark`）、点赞/评论列表、排序（`setPlansOrder`）/おすすめ分类（`loadRecommendPlans`）、国/都道府県（`loadPublishedCountries`）、语言（`appLanguage`/`changeAppLanguage`）、功能要望、退会、お知らせ、掲示板拡張（`updateBbsPost`/`deleteBbsPost`/`replyBbsPost`/`reportBbsPost`/`loadBbsChildChannels`）等状态与方法。
- 新增画面：`ui/ProfileEditScreen.kt`、`ui/MyPlansScreens.kt`（LikedPlans/CommentedPlans）、`ui/SettingsScreens.kt`（Settings/Notices/FeatureRequest/Withdrawal）。
- `ui/TripDetailScreen.kt`：旅程「削除」按钮 + 确认对话框（仅本人显示）。
- `ui/AuthScreen.kt`：账号页新增「プロフィール編集/いいねした旅程/コメントした旅程/設定」入口。

**掲示板（BBS）增强**
- 新增 `ui/MarkdownText.kt`（轻量 Markdown：标题/粗体/斜体/行内代码/链接/列表/引用/删除线）。
- `ui/BbsScreen.kt` 重写：面包屑、子频道列表、`pinTop` 置顶显示与排序、`MoreVert` 菜单（返信/編集/削除/通報）、匿名投稿开关、`replyPostId` 对单帖回复、编辑对话框、`reportInappropriate` 通報。

**旅程/首页增强**
- `ui/HomeScreen.kt` 重写：排序 FilterChip（新着/おすすめ/いいね順/引用順）、都道府県选择对话框（50 项，与网页版 `Constant.ts` 一致）、「国から探す」チップ（`listPublishedCountries`）。
- `ui/Components.kt`：抽取公共 `PlanOverviewCard`（首页/いいね一覧复用）。
- `ui/TripEditScreen.kt`：照片备注（note）编辑 + `AppViewModel.setTripPlanPhotoNote()`。

**其它设置类**
- 语言切换（ja/en/zh-CN/zh-TW/ko）、设置画面、未读标记开关、登出。
- 功能建议表单（`createUserRequest`）、退会申请（`createWithdrawalRequest`）、运营通知（`listTranslatedNtfsFromMng`）。

构建
- `.\gradlew.bat :app:assembleDebug` **BUILD SUCCESSFUL**（2026-11-22，JDK 17）。

未同步项（本轮明确不做）
- 推送通知（FCM）：需 Firebase 项目 + `google-services.json`。
- 快速创建（`quick-create.tsx` 照片自动生成旅程）：依赖 AI 图像理解，尚未实现。
- 密码重置、邮件杂志设置、地图显示、掲示板实时订阅：仍未实现。
- 「我的旅程」排序 Tab：由账号页旅程列表承担，未并入首页 Tab。

---

## 10. 第 6 版变更摘要（本轮新增）

本轮按第 2 节「未实现/部分实现」清单继续落地：账户类（密码重置 + 邮件杂志 + 积分显示 + EtcService 横幅）、首页「我的旅程」Tab、掲示板实时订阅。

**数据层**
- `data/GraphQLDocuments.kt`：新增 `GET_USER_POINT_RESOURCE`、`LIST_TRIP_PLANS`、`ON_CREATE_BBS_POST`、`ON_CREATE_BBS_TOPIC`；`GET_USER` 追加 `noMagazine`。
- `data/model/Models.kt`：新增 `UserPointResource`/`GetUserPointResourceData`/`ListTripPlansResult`/`ListTripPlansData`/`OnCreateBbsPostData`/`OnCreateBbsTopicData`；`UserProfile` 追加 `noMagazine`、`TripPlan` 追加 `quoteDestinationTripPlanKeys`。
- `data/ApiClient.kt`：新增 `subscribe(apiName, document, variables, responseType, onData, onError): GraphQLOperation<T>?`（`Amplify.API.subscribe` 封装，返回可 `cancel()` 的操作句柄）。
- `data/AiChatRepository.kt`：新增 `getUserPointResource()`（积分）、`listMyTripPlans()`（`listTripPlans`→`TripPlanOverview` 映射 + `updatedOn` 降序）、`updateUserNoMagazine()`（邮件杂志退订）。

**视图模型**
- `ui/AppViewModel.kt`：新增密码重置（`requestPasswordReset`/`confirmPasswordReset`/`resetBusy`/`resetMessage`/`resetCodeSent`/`clearPasswordReset`，确认后自动登录）、积分（`myPoints`，在 `loadProfile()` 内取得）、邮件杂志（`setNoMagazine`）、首页「マイ旅程」Tab（`myTabPlans`/`myTabBusy`/`myTabError`/`loadMyTabPlans`；`setPlansOrder` 支持 `"my"`）、掲示板实时订阅（`subscribeTopicPosts`/`stopTopicPostsSubscription`/`subscribeChannelTopics`/`stopChannelTopicsSubscription`，登出时自动解除）。

**画面**
- `ui/HomeScreen.kt`：排序行新增「マイ旅程」FilterChip（登录时显示，`loadMyTabPlans()`）；`visiblePlans`/`errorText`/加载行/无限滚动分支适配 `my`；新增 `EtcServiceBanner`（PR 2 件の外部リンク + `Icons.Filled.Close` で 7 日間非表示＝SharedPreferences `hideEtcService`）。
- `ui/AuthScreen.kt`：`SignInScreen` 新增「パスワードをお忘れですか」入口与 2 段階フォーム（用户名→确认码+新密码）；`ProfileScreen` 追加当前积分显示。
- `ui/SettingsScreens.kt`：`SettingsScreen` 追加「保有ポイント」显示与「メールマガジンを配信しない」Switch（= `noMagazine`）。
- `ui/BbsScreen.kt`：`BbsTopicScreen`/`BbsChannelScreen` 通过 `DisposableEffect` 挂载/卸载实时订阅。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-22，JDK 17）。
- release APK（约 16.9MB）已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`E187YS7HKSIUXA` / `E1CQ23WZIRA52S`）。

**未同步项（需外部资源，本轮未做）**
- 推送通知（FCM）：需 Firebase 项目 + `google-services.json`。
- 真地图 SDK（Google Maps API Key；网页版亦无真地图）。
- 酒店联盟检索（需楽天 applicationId/affiliateId、Booking aid）。
- 快速创建（`quick-create.tsx`）：依赖 AI 图像理解。
- 积分履历：网页版亦为开发中。

> 尚未实测项：本轮无 Android 设备/模拟器连接，密码重置邮件链路、掲示板实时订阅推送、マイ旅程 Tab の実機表示は未検証。

---

## 11. 第 8 版变更摘要（本轮新增）

目标：强化「一次性导入照片 → 生成旅程」，按手机 App 的操作习惯优化流程（不必与网页版一致），并强化 AI 对**地点/时间**的识别与生成支援。

**AI 地点识别（客户端直连，服务端不改）**
- 新增 `data/PhotoAiRecognizer.kt`：对每个地点簇的**代表照片**调用 OpenAI 视觉模型（`https://api.openai.com/v1/chat/completions`，多模态 `image_url` = base64 JPEG），要求返回 JSON：`placeName`/`address`/`country`/`category`/`latitude`/`longitude`/`description`/`confidence`。`category` 含「宿泊/ホテル」时映射为 `spotType="hotel"`。
- 并发上限 `MAX_AI_CONCURRENCY=3`（`Semaphore`），解析上限 `MAX_AI_PHOTOS=24`；逐张完成即以进度回调节流 UI。
- **无 GPS 的照片也能拿到地点名/介绍**，用于补全 `name`/`spotType`/`address`/`note`/国名；`name` 仍为空时兜底「思い出の場所」。
- AI 不可用（key 未配置/网络失败/超限）时**优雅降级**：仅用 EXIF 时间 + GPS + `searchGeoCodes`，不报错。

**时间识别**
- `QuickPhoto.effectiveDate`：EXIF 无拍摄时间时用文件 `lastModified` 代用；地点到着/出発时刻取簇内首/末张照片时间。

**Key 落地方式（构建时内嵌）**
- `keystore.properties`（Git 管理外）新增 `OPENAI_API_KEY` / `OPENAI_VISION_MODEL`；`app/build.gradle.kts` 以 `buildConfigField` 注入 `BuildConfig`（未配置为空串 → 应用内自动禁用识别）。
- 说明：key 会随 APK 分发，存在泄露风险；本次按用户要求采用「构建时内嵌」（未改后端）。

**流程重设计（保存前预览 + 可编辑）**
- `AppViewModel`：`prepareQuickCreateFromPhotos()`（上传→按日聚类→AI 识别→生成预览，**不保存**）、`updateQuickDraftTitle()`、`removeQuickDraftSpot()`（同步删除保存用 routes 中的对应 spot；自宅/ホテル固定不可删）、`saveQuickCreate()`（校验后 `createTripPlan` 并跳转详情）、`buildQuickDraft()`。
- 预览数据模型：`QuickDraftSpot`/`QuickDraftDay`/`QuickCreateDraft`（含 `aiUsed`）。
- `ui/TripCreateScreen.kt`：选图即开始解析（减少点击）；`QuickDraftPreview` 展示按天分组的日程（缩略图/名称/種別/到着→出発/住所/紹介/写真枚数）、可改标题、可删除地点，另有「この内容で旅程を作成」「やり直す」。
- 与网页版差异：网页版选图后直接保存；APK 版插入**可编辑预览**再保存。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-22，JDK 17）。
- release APK 已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`E187YS7HKSIUXA` / `E1CQ23WZIRA52S`）。

> 尚未实测项：本轮无 Android 设备/模拟器连接，AI 识别与预览编辑（删除地点同步、标题变更保存）の実機動作は未検証。

---

## 12. 第 9 版变更摘要（本轮新增）

本轮对应 3 项需求：①AI 判定的酒店也可删除；②AI 检索时**并行通过网络检索核对信息**再发布；③制作耗时 → **后台生成，完成后自动保存为非公开**。

**并行网络核对（新增）**
- 新增 `data/PlaceVerifier.kt`：`object PlaceVerifier.verify(RecognizedPlace): VerifiedPlace?`。
  - 优先：OpenAI 联网检索（请求体加 `web_search_options`，模型取 `BuildConfig.OPENAI_SEARCH_MODEL`，为空则回退 `OPENAI_VISION_MODEL`），要求仅返回 `{placeName, address, country}` JSON。
  - 兜底：OpenStreetMap Nominatim（`/search` 名称检索 → `/reverse` 经纬度反查），无需 Key；`User-Agent: tripqot-app/1.0 (+https://tripqot.com)`，用 `Semaphore(1)` + 300ms 直列化以满足 1req/s 限制。
  - 两者都失败返回 `null`，调用侧保留 AI 推定值（优雅降级）。
- `AppViewModel.verifyPlaces()`：AI 识别完成后，对每个地点按 `Semaphore(MAX_AI_CONCURRENCY=3)` 并行调用 `PlaceVerifier.verify()`，仅用非空字段覆盖 `name`/`address`/`country`。进度区间：上传 0→0.20、AI 识别 0.20→0.55、网络核对 0.55→0.80、路线生成 0.80→0.97、保存 0.98→1.0。
- 新增构建配置：`app/build.gradle.kts` 注入 `BuildConfig.OPENAI_SEARCH_MODEL`；`keystore.properties`（Git 管理外）新增 `OPENAI_SEARCH_MODEL=`（留空 → 用 `OPENAI_VISION_MODEL`）。

**后台生成 + 自动非公开保存（流程重设计，去预览）**
- `AppViewModel`：`prepareQuickCreateFromPhotos()`/`saveQuickCreate()`/预览模型（`QuickCreateDraft`/`QuickDraftSpot`/`QuickDraftDay`）/`buildQuickDraft()`/`updateQuickDraftTitle()`/`removeQuickDraftSpot()`/`isFixedSpot()` **全部删除**；改为 `startQuickCreateFromPhotos(inputs)`：一次跑完上传→AI 识别→网络核对→生成 routes→**直接 `createTripPlan`（`accessLevel="private"`）**，成功后置 `quickCreatedPlanId` 并刷新 `loadProfile()`/`loadPlans()`。
- 生成运行在 `viewModelScope`（**应用内后台**）：切换页面/Tab 也继续（App 进程被杀则中断；未引入 WorkManager）。
- `ui/TripCreateScreen.kt`：`QuickCreateFromPhotos` 重写为「选图即开始后台生成」；进行中显示进度（`LinearProgressIndicator` + 「処理はバックグラウンドで続きます…」）；完成后显示完成卡片（「旅程を非公開で作成しました」+「旅程を見る」/「別の写真で作成」）。原 `QuickDraftPreview`/`QuickDraftSpotRow` 已删除。

**AI 判定酒店可删除**
- 因改为自动保存，用户可在既有旅程编辑画面用 `AppViewModel.deleteSpot()`（`TripEditScreen.kt` 地点「削除」按钮）删除任意地点（含 AI 判定的酒店），无需固定点逻辑。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-22，JDK 17）。
- release APK（约 17.8MB）已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`E187YS7HKSIUXA` / `E1CQ23WZIRA52S`）。

> 尚未实测项：本轮无 Android 设备/模拟器连接。**OpenAI 联网检索（`web_search_options` + `gpt-6-luna`）是否被当前模型/Key 支持未经实测**；若不被支持会自动回退到 Nominatim 地理编码。后台生成/自动非公开保存/网络核对の実機動作は未検証。

---

## 13. 第 10 版变更摘要（本轮新增）

本轮对应 3 项需求（均已在模拟器实测）：①修复 AI 照片生成时耗时过久导致的 `OkHttp Client Request failed`；②新建旅程**默认从「手动で作成」改为「写真から作成」**；③照片地点识别总是落到「思い出の場所」的问题。

**① 修复 `OkHttp Client Request failed`（超时）**
- 根因：AI 生成旅程耗时较长时，App 侧 GraphQL 的默认 read timeout（10 秒）过短；后端 `listPublishedTripPlans` 等 Lambda 在冷启动/长处理时超过该上限，`AppSyncGraphQLOperation$OkHttpCallback.onFailure` 抛出 `ApiException("OkHttp client request failed.")`（cause=`SocketTimeoutException`）。
- `TripqotApplication.kt`：改用 `AWSApiPlugin.builder().configureClient(apiName, OkHttpConfigurator)` 为两个 API（`tripqotUserPools` / `tripqotIam`）统一设置 `connectTimeout=30s`、`readTimeout=120s`、`writeTimeout=120s`、`retryOnConnectionFailure=true`。
- `data/ApiClient.kt`：`query()` 增加重试（`MAX_ATTEMPTS=3`，退避 800/1600ms）；**mutation 不重试**（避免二重登录）；抽出 `execute()` 以复用。
- 说明：`AWSS3StoragePlugin`（S3）在 2.32.0 无 Builder，无法配置其超时，本次未改。

**② 新建旅程默认「写真から作成」**
- `ui/TripCreateScreen.kt`：模式初值由 `0`（手动）改为 `1`，按钮顺序调为「写真から作成 / 手動で作成」。进入「新しい旅程」即显示照片生成入口。（实测确认）

**③ 强化照片地点识别（不再总是「思い出の場所」）**
- `data/PhotoAiRecognizer.kt`：强化 `USER_PROMPT`——设施名识别不出时**退化为街道/地域/都道府県/国名**（例：「京都市」「北海道」「フランス」），仅当完全无地点线索（人像/料理特写）才留空；新增按 EXIF GPS 生成 `userPrompt(latitude, longitude)` 作为额外线索；`recognize(file, latitude, longitude)`；`MAX_ATTEMPTS=2` 重试；`requestCompletion` 超时 connect 30s / read 120s；失败打印日志。
- `ui/AppViewModel.kt`：`recognizePlaces()` 把 EXIF 的 `photo.lat/lng` 一并传给视觉模型。
- `data/PlaceVerifier.kt`：`verify()` 逻辑改为「OpenAI 无名称 → 再走地理编码」，优先返回带名称的结果；`verifyByReverse()` 可从坐标反查推导地名；新增 `nameFromAddress()`（按 tourism/attraction/city/town/… 顺序取最具体要素）。
- **修复 `web_search_options` 400**：`gpt-6-luna` 不支持该参数（返回 `400 unknown_parameter`），导致 OpenAI 核对恒失败。现在先带 `web_search_options` 调用，遇非 2xx 则**去掉该参数重试**，并用 `@Volatile webSearchSupported` 缓存结果避免重复失败请求。
- 实测结果（模拟器，东京塔照片，无 GPS EXIF）：地点名识别为 **「東京タワー」**，地址 **「東京都港区芝公園4丁目2-8」**；不再出现「思い出の場所」。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-23，JDK 17）。
- release APK（17,794,115 bytes ≈ 17.0MiB）已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`IBIO4B8MD9D9A5RZ9S5BWZ3DUZ` @ `E187YS7HKSIUXA`、`IC1IVCXT1B37TLX67E7GONJYF3` @ `E1CQ23WZIRA52S`）。

**实测记录（模拟器 emulator-5554）**
- 相册一次性选图 → 后台生成 → 完成卡片「旅程を非公開で作成しました」；两次运行均成功创建非公开旅程，`createTripPlan` 正常提交，日志无 `OkHttp Client Request failed`。
- 已修复项 `PlaceVerifier: OpenAI verify with web_search failed 400; retrying without it` 出现一次后即走无参数重试并成功。

**测试遗留（建议清理）**
- 为实测在 prod 临时创建了 Cognito 用户 `tripqot_emutest` 及对应 DynamoDB `User` 记录，并产生 2 件测试用非公开 TripPlan 与其 S3 图片，后续可清理。

---

## 14. 第 11 版变更摘要（本轮新增）

本轮对应 8 项需求。

**① 打开主页即显示最新旅程**
- `ui/AppViewModel.kt`：`selectTab(r)` 切换到主页（`AppRoute.Home`）时调用 `refreshHome()`；`refreshHome()` 按当前显示（搜索/おすすめ/マイ旅程/新着）只重新加载对应列表。此前必须切换标签再回来才刷新，现在进入主页即为最新。

**② 各页下拉刷新**
- `ui/Components.kt`：新增 `@Composable fun Modifier.pullToRefresh(refreshing: Boolean, onRefresh: () -> Unit): Modifier`。因 material3 1.2.x 无 `PullToRefreshBox`，用 `NestedScrollConnection`（`onPreScroll` 回缩 / `onPostScroll` 累计 `available.y*0.5f` / `onPreFling` 达阈值 72dp 触发）+ `drawWithContent` 在顶部绘制弧线指示器（刷新中 900ms `LinearEasing` 循环旋转）。仅在「用户下拉」时显示指示器（用 `pulled` 标志区分自动加载）。
- 接入点（10 处）：`HomeScreen`、`TripDetailScreen`、`MyPlansScreens`(Liked/Commented)、`NotificationsScreen`、`BbsScreen`(Home/Channel/Topic)、`UserPageScreen`、`AuthScreen`(ProfileScreen)。
- `AppViewModel`：新增 `refreshDetail()`（不清空内容重载旅程详情）；`openUserPage(username, clear=false)` 支持保留内容刷新。

**③ 修复翻译功能**
- `data/GraphQLDocuments.kt`：`GetTranslatedTripPlan` 的变量声明由 `$target: String!` 改为 `$target: String`（后端 schema 中 target 可空，声明为非空导致请求失败）。
- 后端（Web 仓库已提交）：`getTranslatedTripPlan` 由机器翻译改为 AI 翻译（OpenAI）。

**④ 编辑页追加保存按钮**
- `ui/TripEditScreen.kt`：基本情报/出発日输入提升为可提交状态，底部追加「保存してプレビュー」按钮。
- `ui/AppViewModel.kt`：新增 `replaceTop(r)`（替换栈顶，避免返回时回到编辑页）与 `saveEditAndPreview(attributes, startAt)`（保存属性/标签/说明/费用 + 出発日 → `finishEdit` 释放编辑锁 → 跳转旅程详情）。

**⑤ AI 按节点照片生成旅行小记**
- `data/PhotoAiRecognizer.kt`：识别结果新增 `note`（旅行小记）字段；`recognize(files, lat, lng)` 改为可一次送多张照片；提示词要求基于该地点照片内容生成一段小记。
- `ui/AppViewModel.kt`：`recognizePlaces(nodes)` 改为按地点节点（`proutes.flatten()`）传最多 `AI_PHOTOS_PER_NODE=3` 张照片；将 `ai.note` 写入 `spt["note"]`（地点备注），替代过去「未识别照片地点」之类的占位文字。地点名仍为空时兜底「思い出の場所」。

**⑥ 相册权限 + 用文件选择器读原图**
- `AndroidManifest.xml`：新增 `READ_MEDIA_IMAGES`（Android 13+）与 `READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）。
- `ui/ImageUtils.kt`：新增 `galleryReadPermissions()`（按 API 返回所需权限）。
- `ui/TripCreateScreen.kt` / `ui/TripEditScreen.kt`：选图前用 `RequestMultiplePermissions` 申请权限；选取由系统照片选择器改为 `ActivityResultContracts.OpenMultipleDocuments()`（系统文件选择器），`ImageUtils.readPhotoInputs()` 读取**原始文件**与 EXIF（时间/位置）。

**⑦ 自己的个人页显示全部旅程**
- `ui/AppViewModel.kt`：`loadProfile()` 由只取公开旅程改为 `repo.listMyTripPlans(user)`（含非公开）。
- `ui/AuthScreen.kt`(ProfileScreen)：区块标题改为「自分の旅程」，空态文案改为「旅程がまだありません。」。

**⑧ 显示浏览次数（APK + Web 同步）**
- 后端（Web 仓库）：`schema.graphql` 的 `TripPlanOverview` 追加 `views: Int`；`tripplan.js` 的 `makeTripPlansForList` 追加 `views: item.views || 0`。
- Web：`queries.ts`（`listPublishedTripPlans`/`searchPublishedTripPlans`/`listCategorizedTripPlans`/`listLikedTripPlans`）追加 `views`；`API.ts` 追加 `views?: number | null`；`utils.tsx`(`fetchMyPlans`) 透传 `views`；`trip-plan-list-item-top.tsx`（列表・目アイコン + 计数）与 `trip-plan-header/index.tsx`（详情）显示浏览数。
- APK：`GraphQLDocuments.kt` 列表/详情查询追加 `views`，新增 `ADD_TRIP_PLAN_VIEWS` mutation；`Models.kt` 的 `TripPlanOverview`/`TripPlan` 追加 `views`；`AiChatRepository.addTripPlanViews()`；`AppViewModel.openPlanDetail()` 在本人以外浏览时自增；`Components.kt`(PlanOverviewCard) 与 `TripDetailScreen.kt` 显示 `閲覧 n`。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-23，JDK 17）。
- release APK（17,808,847 bytes ≈ 17.0MiB）已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`I970NENUXD45IM9AZK0KF1MVS3` @ `E187YS7HKSIUXA`、`IDC9IHDA6RMI56H0MZP6JDHJD2` @ `E1CQ23WZIRA52S`）。
- 注：release 的 `lintVitalAnalyzeRelease` 会打印 Amplify/AWS SDK（Kotlin metadata 2.2.0 vs 期望 2.0.0）的 `e:` 行，属非致命输出，构建仍为 SUCCESSFUL。

> 尚未实测项：本轮无 Android 设备/模拟器连接，下拉刷新・保存按钮・相册权限/文件选择器・翻译・旅行小记・浏览数 の実機動作は未検証。

---

## 15. 第 12 版变更摘要（本轮新增）

本轮对应 3 项需求（模型替换检查、AI 小记自动生成、GPS 1km 分段、节点视频）。

**⓪ 模型替换检查**
- 全项目检索 `gpt-3.5-turbo`：**未发现任何使用**（Android / Web / 后端均无）。视觉/检索模型默认已为 `gpt-6-luna`（`keystore.properties` 的 `OPENAI_VISION_MODEL`，`.kt` 中缺省值亦为 `gpt-6-luna`），无需替换。

**① 节点视频（需求 11，APK + Web + 后端）**
- 后端（Web 仓库）：`schema.graphql` 的 `type Spot` 与 `input UserSpotInput` 各追加 `videos: String`（改行区切りの外部URL 或 上传视频的 S3 キー `planID/videoID`）；`updateUserTripPlan` Lambda 的 `SPOT_ATTRS_O` 白名单加入 `"videos"`。
- Web：`API.ts` / `queries.ts` / `mutations.ts` 同步 `videos` 字段；新增 `src/components/trip-plan/spot-video.tsx`（`SpotVideos` 编辑UI：URL追加/删除/端末上传 `Storage.put`；`SpotVideoSection`/`SpotVideoPlayer` 显示：YouTube/TikTok 用 `<iframe>`、上传视频用 `Storage.get` 签名 URL 的 `<video controls>`；工具函数 `parseSpotVideos`/`joinSpotVideos`/`parseSpotVideoRef`/`spotVideoLabel`）；`edit-spot/index.tsx` 挂载 `<SpotVideos />`；`trip-plan-body/spot.tsx` 显示 `<SpotVideoSection />`；`atoms.tsx`(`editingSpotState` 默认加 `videos: ""`)；`public/locales/i18n.yaml` 追加 `trip.edit.spots.video.*` 文案。
- APK：`Models.kt`(`SpotModel.videos`) / `GraphQLDocuments.kt`(spots 选择集加 `videos`) / `AppViewModel.kt`(`spotToMap` 加 `videos`、新增 `uploadSpotVideo()` 上传本地视频到 S3)；`ui/ImageUtils.kt` 新增 `SpotVideoRef` 与 `parseSpotVideos`/`joinSpotVideos`/`parseSpotVideoRef`/`spotVideoLabel`；`ui/TripEditScreen.kt`(SpotEditDialog 视频区块：YouTube/TikTok URL 追加、端末上传、删除)；`ui/TripDetailScreen.kt`(SpotRow 视频按钮 + `VideoPlayerDialog`，WebView 载入 iframe/`<video>`)。

**② 选中照片后自动生成旅行小记（需求 9）**
- `ui/AppViewModel.kt`：新增 `generateSpotNote(context, planId, identityID, photoIDs)`（下载该节点照片临时文件 → `PhotoAiRecognizer.recognize` → 返回 `note`）。
- `data/AiChatRepository.kt`：新增 `downloadImage(key, dest, identityId)`。
- `ui/TripEditScreen.kt`(SpotEditDialog)：`LaunchedEffect(selectedPhotos)` 在照片选择发生变化时自动生成并写入 `note`（生成中显示「AIが旅行小記を生成しています…」，用户仍可手动修改）。

**③ AI 照片生成旅程的 1km 分段（需求 10）**
- `ui/AppViewModel.kt`：`clusterPhotosByDay` 的 GPS 聚类阈值由 `0.5`(km) 改为 `1.0`(km)，相邻照片地理位置超过 1km 自动生成下一个旅行节点。

**构建 / 发布**
- `.\gradlew.bat :app:assembleDebug` / `:app:assembleRelease` 均 **BUILD SUCCESSFUL**（2026-11-23，JDK 17）。
- release APK（17,824,627 bytes ≈ 17.0MiB）签名验证通过（`CN=tripqot, OU=Mobile, O=tripqot Inc.`，SHA-256 `980bb23e…`）；已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；CloudFront 失效已提交（`IDX1EHX9J2V2L03LXVTHZB5JAI` @ `E187YS7HKSIUXA`、`I74GAT45FU5S10RL0B4480CI6B` @ `E1CQ23WZIRA52S`）。
- 提交：根仓库 `main`（`github/main`）＝ Android + 本文档；Web 仓库 `prod`→`origin/main`（CodeCommit，push 触发 Amplify 构建）。

> 尚未实测项：本轮无 Android 设备/模拟器连接，视频编辑/播放（含 YouTube/TikTok 嵌入与上传视频）、AI 小记自动生成、1km 分段 の実機動作は未検証。
> 部署说明：后端 schema/Lambda 变更随 `prod`→`origin/main` push 由 Amplify 构建生效；如仅需网页/后端生产部署，请按 `DEPLOY.md` 手动运行 `scripts\deploy-prod.ps1`（需输入 `DEPLOY PROD`）。

**生产部署（本轮已执行，2026-11-23）**
- Amplify Job **#147**（commit `00c86fb`，`git push origin prod:main`）三阶段 **BUILD / DEPLOY / VERIFY 均 SUCCEED**；后端 push 阶段 `✅ GraphQL schema compiled successfully.`，前端 `## Build completed successfully`。
- prod CloudFormation 根栈 `amplify-tripqotapp-prod-94353` 与 API 栈 `amplify-tripqotapp-prod-94353-apitripqotapp-FHTDIARVIR9E` 均 **UPDATE_COMPLETE**（无 ROLLBACK）。
- 线上 schema 已核验包含 `Spot.videos: String`（AppSync `deoqa5dvnngljd6rdwag24x4zu`）；`https://app.tripqot.com` 返回 **200**。
- 过程中处理的两个阻塞：
  - ① **IAM 遗留内联策略冲突**：`amplify-function-secrets-policy` 与角色 `tripqotappLambdaRolea4edef94-prod` 上历史遗留同名策略冲突，导致 CloudFormation 反复回滚（Job #144/#145，prod 后端自 11-22 起回滚）。已备份该策略到 `%TEMP%`，`aws iam delete-role-policy` 删除遗留策略后，由 CFN 成功重建，栈恢复 `UPDATE_COMPLETE`。
  - ② **前端既有 TS 类型错误**：`creation/create-button.tsx` 的 `parseFloat(exif.GPSLatitude.description)`（`description` 类型变为 `string | number`）导致 `Failed to compile`；改为 `parseFloat(String(...))` 后构建通过（提交 `00c86fb`）。

**④ 相册选图生成旅程：入口修正 + 上传重试（2026-11-23，模拟器实机验证）**
- 问题 A「无法顺利找到手机相册」：`ui/TripCreateScreen.kt` 的「写真を選択」原先用 `ActivityResultContracts.OpenMultipleDocuments()`。模拟器实测点击后前台包为 `com.google.android.documentsui`（SAF 文件选择器），且前面还多一次 `READ_MEDIA_IMAGES` 权限弹框。改为系统フォトピッカー：`PickMultipleVisualMedia()` + `PickVisualMediaRequest(PickVisualMedia.ImageOnly)`，并删除权限请求（フォトピッカー无需该权限）。实测前台包变为 `com.google.android.providers.media.module/…photopicker.PhotoPickerActivity`（「照片 / 相册」视图），无权限弹框。
- 问题 B「生成后报错」：模拟器实测红字为 `Something went wrong with your AWS S3 Storage upload file operation`。logcat 真因是上传照片时模拟器网络瞬断（`UnknownHostException: Unable to resolve host`、`Socket failed to connect: Network is unreachable`），Amplify 抛出**消息为空**的异常，而上传没有重试，直接中断整个生成流程。`data/AiChatRepository.kt` 的 `uploadImage` 改为最多 3 次重试（退避 2s/4s；同一 key 覆盖上传幂等），并把底层异常写入 logcat（TAG `tripqot.upload`）；3 次均失败时抛出「写真のアップロードに失敗しました。通信環境を確認してもう一度お試しください。」。
- 实测结果：正常网络下走完「相册选 3 张 → 自动生成」，显示「旅程を非公開で作成しました」；再切断模拟器网络后触发上传，上传在网络恢复后自动继续并最终成功创建旅程，不再出现红字。
- release APK（17,826,879 bytes ≈ 17.0MiB）签名验证通过（`CN=tripqot, OU=Mobile, O=tripqot Inc.`，SHA-256 `980bb23e…`）；已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`（`Content-Type: application/vnd.android.package-archive`）；CloudFront 失效已提交（`IC3NZ2K8C99WSJIY1XVU14WSC4` @ `E187YS7HKSIUXA`、`I8CJHVQ9D0VUVX767JS8YC67JO` @ `E1CQ23WZIRA52S`）。
- 本次未改动：`ui/TripEditScreen.kt` 的「写真を追加」仍使用 SAF(`OpenMultipleDocuments`) 选择器（同一根因）；`ui/ImageUtils.kt` 的 `galleryReadPermissions()` 因此仍在使用中。
- 同一 APK 内还包含之前未提交的 `ui/AppViewModel.kt` 改动（`withGuestRetry`/`clearStaleSession`/`isCredentialError`：凭证失效时自动清理会话并回退游客模式重试，修复首页无法加载旅程）。

**⑤ EXIF GPS 取得不能の修正：自前 MediaStore ギャラリー（2026-11-24）**
- 事象：写真から旅程を作成しても座標が一切取れず、地点クラスタリング・`searchGeoCodes`・視覚モデルへの座標参照が全て無効だった。
- 原因：① `ACCESS_MEDIA_LOCATION` 未宣言（Android 10+ では写真ストリームの GPS がマスクされ `latLong` は常に null）② `openInputStream(uri)` に `MediaStore.setRequireOriginal()` 未適用 ③ 旧 `android.media.ExifInterface`（`getLatLong` は非推奨）かつ例外の握り潰し。
- 追加の根本原因：④ 選択器がシステムフォトピッカー（`PickMultipleVisualMedia()`）だった。フォトピッカーの URI は常に GPS がマスクされ `setRequireOriginal()` も例外になるため、権限と `setRequireOriginal` だけでは不十分。
- 対応（方案 B：自前の MediaStore ギャラリー）：
  - `AndroidManifest.xml`：`ACCESS_MEDIA_LOCATION`、`READ_MEDIA_VISUAL_USER_SELECTED`（Android 14+ の部分アクセス）を追加。
  - `ui/ImageUtils.kt`：`galleryReadPermissions()` に両権限を追加（API 34+ は 3 件）。`androidx.exifinterface:exifinterface:1.3.7` を導入し `androidx.exifinterface.media.ExifInterface`（`latLong: DoubleArray?`）へ移行。`resolveOriginalUri()`（API 29+ ガード＋`setRequireOriginal`）を追加。`queryGalleryImages()` で `MediaStore.Images.Media` を `DATE_ADDED DESC` 取得。EXIF 失敗は `Log.w` で記録（握り潰し廃止）。
  - `ui/TripCreateScreen.kt`：フォトピッカーを廃止し、権限要求後にアプリ内 `GalleryPhotoPicker`（全画面 `Dialog` ＋ `LazyVerticalGrid` 3 列 ＋ Coil サムネイル ＋ 複数選択）を表示。
- 座標が無い写真は従来どおり日時/内容のみで処理（静かにフォールバック）。
- Google Play：`versionCode 2 → 3`、`versionName 1.0.1 → 1.0.2`。AAB（17,354,575 bytes）をビルドし `ACCESS_MEDIA_LOCATION`／`READ_MEDIA_VISUAL_USER_SELECTED`／`READ_MEDIA_IMAGES` を含むことを確認。上架時は Play Console「写真と動画の権限」で `READ_MEDIA_IMAGES` の用途申告が必要。
- release APK（17,833,999 bytes ≈ 17.0MiB）签名验证通过（`CN=tripqot, OU=Mobile, O=tripqot Inc.`，SHA-256 `980bb23e…`）；已上传：`s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`（`Content-Type: application/vnd.android.package-archive`）；CloudFront 失效已提交（`IBJHYYQ1JTC1OJ7JZDO37FDDSO` @ `E187YS7HKSIUXA`、`I77TEA8BQL4LZR6TM8L0O4PA3G` @ `E1CQ23WZIRA52S`）。
