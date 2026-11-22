# 网页版 ↔ Android APK 功能对照（同步文档）

更新日期: 2026-11-22（第 4 版：地点评论/AI 互动、翻译、通知正文、日历控件、滚动位置恢复）
对象:
- 网页版: `app/src/`（Next.js / React / TypeScript）
- APK: `tripqot-android/app/src/main/java/com/tripqot/app/`（Kotlin / Jetpack Compose）

> 说明：本表按「实际读到的代码」编写，未在代码中确认的项标注为「未验证」。

---

## 1. 页面 / 路由对照

| 网页版页面 | 网页版路由 | APK 画面（文件） | 状态 |
|---|---|---|---|
| 首页（公开旅程时间线） | `/` (`pages/index.tsx`) | `ui/HomeScreen.kt` | 部分实现 |
| 旅程详情 | `/[username]/trips/[tripPlanID]` | `ui/TripDetailScreen.kt` | 已实现（含评论/引用/分享/引用元） |
| 用户页（自己） | `/[username]` | `ui/AuthScreen.kt`(ProfileScreen, 仅自己) | 部分实现 |
| 用户页（他人） | `/[username]` | `ui/UserPageScreen.kt` | 已实现 |
| 揭板首页 | `/bbs` | `ui/BbsScreen.kt`(BbsHomeScreen) | 已实现 |
| 揭板频道 | `/bbs/[channel]` | `ui/BbsScreen.kt`(BbsChannelScreen) | 部分实现 |
| 揭板话题 | `/[username]/bbs/[topic]` | `ui/BbsScreen.kt`(BbsTopicScreen) | 部分实现 |
| 搜索 | `/search` | `ui/HomeScreen.kt`（搜索框：自由词/标签） | 部分实现 |
| 联系/运营通知 | `/contact` | 无 | 未实现 |
| 退会 | `/withdrawal` | 无 | 未实现 |
| 积分历史 | `/settings/points_history` | 无 | 未实现（网页版亦为开发中） |
| Trip-GPT（AI） | `/trip-gpt` → `/bbs/ai` | `ui/AiChatScreen.kt`（首页有入口按钮） | 已接入（第 3 版改为 `newAIBbs` 流程） |
| 通知 | 用户页「通知」标签 | `ui/NotificationsScreen.kt` | 已实现（含类型图标/正文/时间） |

APK 独有页面：
- `ui/TripCreateScreen.kt`（旅程新建）
- `ui/TripEditScreen.kt`（旅程编辑）

---

## 2. 功能明细对照

### 2.1 旅程（TripPlan）

| 功能 | 网页版实现 | APK 实现 | 状态 |
|---|---|---|---|
| 公开旅程列表（时间线） | `pages/index.tsx` | `HomeScreen.kt` | 部分（仅新着顺序） |
| 无限下拉分页 | 页码分页 | `HomeScreen.kt` + `AppViewModel.loadMorePlans()` | 已实现 |
| 排序切换（新着/推荐/点赞/引用/我的） | 有 Tab | 无 | 未实现 |
| 旅程详情（正文/日程/地点） | `TripPlanBody` | `TripDetailScreen.kt` | 已实现 |
| 缩略图显示 | `trip-plan-thumbnail` | `Components.kt` `TripPlanThumbnail` | 已实现 |
| 照片画廊 + 放大 | `TripPlanPhoto` / `enlarge-trip-plan-photo` | `PlanPhotoGallery` + `EnlargePhotoDialog` | 已实现 |
| 地点缩略图 + 放大 | `spot-thumbnail` | `SpotThumbnail` | 已实现 |
| 交通方式显示 | `transportationIcons` | `Components.kt` `transportationLabels` | 已实现 |
| 点赞 | `like-button.tsx` | `TripDetailScreen` + `toggleLike()` | 已实现 |
| 引用（quote） | `execute-quote-button.tsx` | `TripDetailScreen`(QuoteDialog) + `AppViewModel.quotePlan()` | 已实现（选择起止地点→复制区间→`createTripPlan` + `addTripPlanKeyToQuoteOrigin`） |
| 分享（SNS/复制/分享API） | `share-button.tsx` | `TripDetailScreen`(ShareDialog) + `planShareUrl()` | 部分实现（复制链接 + 系统分享 ACTION_SEND；未接入 Twitter/Line/FB/Weibo 各 SDK） |
| 评论（浏览/发表，旅程级） | `comment/list.tsx`（复用 BBS） | `TripDetailScreen`(评论区) + `loadPlanComments()`/`postPlanComment()` | 已实现（`listTopicPosts`/`postBbs` 带 `tripPlanID`） |
| 地点评论 + 计数（Spot 级） | `comment/icon.tsx` + `listCommentCounts` | `TripDetailScreen`(SpotRow 评论图标) + `AppViewModel.loadSpotCommentCounts()` | 已实现（`listCommentCounts` 显示 `[routeID/spotId]` 计数） |
| 地点 AI 提问（AI Agent 互动） | `bbs/topic-body.tsx`（`postBbs(askAI)`） | `SpotCommentsDialog` + `AppViewModel.postSpotComment(askAI=true)` / `AiChatRepository.askSpotAI()` | 已实现（`postBbs(askAI=true)` 带 `routeID/spotId` → 轮询 AI 回答） |
| 引用元链接（引用自……） | `quote-trip-plan` | `TripDetailScreen`（`quoteOriginTripPlanKey`） | 已实现 |
| 分类按钮 | `category-button.tsx` | 无 | 未实现 |
| 地图显示（SpotMapping） | `spot-mapping.tsx` | 无 | 未实现 |
| 翻译 | `getTranslatedTripPlan` | `TripDetailScreen`(翻訳按钮+语言菜单) + `AppViewModel.translatePlan()` | 已实现（ja/en/zh-CN/zh-TW/ko；覆盖说明/标签/地点名/备注/地址/最寄り駅/交通备注） |
| 浏览数统计 | `addTripPlanViews` | `AppViewModel` 内调用 | 已实现（未验证） |
| 限定公开访问码 | `share-link.tsx` | `TripDetail` 路由含 `accessCode` | 部分实现 |
| 旅程新建 | `create-new-trip-plan.tsx` | `TripCreateScreen.kt` | 已实现 |
| 快速创建（照片自动生成） | `quick-create.tsx` | 无 | 未实现 |
| 旅程编辑（属性/标签/日程/地点） | `trip-plan-body/`, `edit-spot/` | `TripEditScreen.kt` | 已实现 |
| 照片上传 | `post-trip-plan-photo.tsx` | `TripEditScreen.kt`(PlanPhotosCard) | 已实现 |
| 设置缩略图 | `trip-plan-photo` | `TripEditScreen.kt` | 已实现 |
| 照片删除 | `trip-plan-photo` | `TripEditScreen.kt` | 已实现 |
| 地点关联照片 | `spot-photos.tsx` | `TripEditScreen.kt`(SpotEditDialog) | 已实现 |
| 照片备注（note） | `trip-plan-photo-note.tsx` | 无（模型有字段，无 UI） | 未实现 |
| 公开设置（非公开/限定/公开） | `public-settings.tsx` | `TripEditScreen.kt`(PublishCard) | 已实现 |
| 旅程删除 | `delete-trip-plan.tsx` | 无 | 未实现 |
| 属性/标签编辑弹窗 | `edit-attribute`/`edit-tags` | 并入 `TripEditScreen` | 已实现 |
| 酒店检索（联盟） | `components/affiliate/` | 无 | 未实现 |

### 2.2 认证 / 用户

| 功能 | 网页版 | APK | 状态 |
|---|---|---|---|
| 登录（用户名/密码） | `authentication/` | `AuthScreen.kt`(SignInScreen) | 已实现 |
| 新规注册 | `authentication/` | `AuthScreen.kt` | 已实现 |
| 邮箱确认码 | `authentication/` | `AuthScreen.kt`(needConfirm) | 已实现 |
| 登出 | 个人菜单 | `AuthScreen.kt` | 已实现 |
| 密码重置 | `reset-password.tsx` | 无 | 未实现 |
| 个人资料（头像/显示名/自我介绍/SNS）显示 | `user-page/` | `AuthScreen.kt`(ProfileScreen) | 部分实现 |
| 个人资料编辑（显示名/自我介绍/SNS/头像） | `edit-display-name` 等 | 无 | 未实现 |
| 统计信息 | `statistics.tsx`（6 项） | `StatisticsGrid`（4 项） | 部分实现 |
| 我的旅程列表 | 用户页 | `ProfileScreen` | 已实现 |
| 点赞的旅程列表 | `liked-trip-plans.tsx` | 无 | 未实现 |
| 评论的旅程列表 | `commented-trip-plans.tsx` | 无 | 未实现 |
| 他人的用户页 | `pages/[username]` | `ui/UserPageScreen.kt` + `AppViewModel.openUserPage()` | 已实现（头像/自我介绍/SNS/统计/公开旅程；从旅程详情的作者名进入） |
| 积分信息 / 积分历史 | `point-info.tsx` | 无 | 未实现 |
| 杂志（magazine）编辑 | `edit-magazine.tsx` | 无 | 未实现 |
| 邮件杂志设置 | `profile-menu.tsx` | 无 | 未实现 |
| 退会 | `/withdrawal` | 无 | 未实现 |
| 语言切换 | `language-box.tsx` | 无（固定日语） | 未实现 |

### 2.3 揭板（BBS）

| 功能 | 网页版 | APK | 状态 |
|---|---|---|---|
| 频道层级显示 | `pages/bbs/index.tsx` | `BbsHomeScreen` | 已实现 |
| 频道多语言名称 | 有 | `BbsHomeScreen` | 已实现 |
| 话题列表 | `pages/bbs/[channel].tsx` | `BbsChannelScreen` | 已实现 |
| 话题新建 | `CreateNewTopic` | `BbsChannelScreen`(新建对话框) | 已实现 |
| 话题置顶 | 有 | 无 | 未实现 |
| 面包屑 | 有 | 无 | 未实现 |
| 子频道列表 | 有 | 无（仅显示层级） | 部分实现 |
| 投稿列表（Markdown 渲染） | `MdEditor`/Markdown | 纯文本 | 部分实现 |
| 返回/回复（回帖） | 有 | `BbsTopicScreen` | 已实现 |
| 对单个投稿回复（replyPostId） | 有 | 无 | 未实现 |
| 投稿编辑/删除 | 有 | 无 | 未实现 |
| 投稿举报 | `reportInappropriate` | 无 | 未实现 |
| 匿名投稿 | 有 | 无 | 未实现 |
| AI 频道 / AI 回答 | `create-aitheme.tsx` + `aiPostBbs` | 新建话题含「AI 回答」开关 | 部分实现 |
| 实时订阅更新 | 有 | 无 | 未实现 |

### 2.4 通知

| 功能 | 网页版 | APK | 状态 |
|---|---|---|---|
| 应用内通知列表 | `user-notification.tsx` | `NotificationsScreen.kt` | 已实现 |
| 按类型生成标题+正文（点赞/引用/评论/掲示板） | 有 | `NotificationsScreen.kt`（`notificationTitle`/`notificationBody`/`notificationDetail`） | 已实现（正文由客户端按 `type` 拼接；`NotificationFromAppForList` 无 body 字段） |
| 通知时间显示 | 有 | `formatNotifiedOn()` | 已实现（`yyyy/MM/dd HH:mm`） |
| 未读徽标 | 有 | `MainActivity.kt`(Badge) | 已实现 |
| 显示时自动已读 | 有 | `markNotificationsRead` | 已实现 |
| 未读标记设置 | `confirm-hidden-unread-mark.tsx` | 无 | 未实现 |
| 运营通知（/contact） | `notification-list.tsx` | 无 | 未实现 |
| **推送通知（FCM）** | 网页版无（浏览器通知） | 无 | 未实现 |

### 2.5 其他

| 功能 | 网页版 | APK | 状态 |
|---|---|---|---|
| 搜索（自由词/标签） | `pages/search.tsx` + `SearchBox` | `HomeScreen.kt`（搜索框）+ `AppViewModel.searchPlans()` | 已实现（自由词/标签） |
| 搜索（都道府县/国家） | `SearchMap` | 无 | 未实现 |
| 国家/类别筛选 | 有 | 无 | 未实现 |
| 侧边菜单 | `side-menu.tsx` | 无 | 未实现 |
| 其他服务介绍（EtcService） | `etc-service.tsx` | 无 | 未实现 |
| 功能建议/咨询表单 | `feature-request.tsx` | 无 | 未实现 |
| 设置画面 | 无独立页 | 无 | 未实现 |
| 举报功能 | `reportInappropriate` | 无 | 未实现 |

---

## 3. 本轮已修复/已验证的 3 个 Bug

| 需求 | 结论 | 证据 |
|---|---|---|
| A. 旅程详情图片不显示 | **已解决** | 详情页显示「写真 (41)」画廊；设备内 Coil 缓存存在多张 ~230–310KB 真实 S3 照片（`/data/data/com.tripqot.app/cache/image_cache`） |
| B. 无法 login | **已定位并修复** | 根因：App 连 **prod** Cognito 池（`ap-northeast-1_JjHarPDQ7`），而此前测试用的 `h_yaguchi@tripqot.com` 是 **dev** 池账号，prod 池中不存在；已用 prod 账号验证登录成功。另修复 `friendlyAuthError` 未覆盖 Cognito `"Failed since user is not authorized."` 文案导致回显英文的问题，现统一为日语提示 |
| C. 物理返回键直接退出 | **已解决** | 详情页按 BACK 后回到首页（`みんなの旅程`），`mCurrentFocus` 仍为 MainActivity，未退出 |

---

## 4. 待办 / 建议优先级

> 「把网页版功能完全复制到 APK」尚有大量缺口（见第 2 节）。建议按下列优先级分阶段实施。

**P0（核心体验）— 本轮已完成 1/2/3/4/5，仅剩 6**
1. ~~评论（浏览 + 发表）~~ ✅ 已实现
2. ~~引用（quote）~~ ✅ 已实现
3. ~~分享（SNS / 复制链接）~~ ✅ 已实现（复制 + 系统分享；SNS SDK 未接入）
4. ~~搜索 + 筛选~~ ✅ 自由词/标签已实现（都道府县/国家筛选未实现）
5. ~~他人的用户页~~ ✅ 已实现
6. 旅程删除 ← 未实现

**P1（重要）**
7. 个人资料编辑（显示名 / 自我介绍 / SNS / 头像）
8. 点赞的旅程 / 评论的旅程列表
9. ~~AI 画面接入~~ ✅ 已接入（首页「AIアドバイザーに相談する」入口；`/bbs/ai` 打通）
10. 推送通知（FCM）

**P2（增强）**
11. 地图显示 / ~~翻译~~ ✅ 第 4 版已实现 / 照片备注 / 快速创建
12. 密码重置 / 退会 / 邮件杂志设置 / 语言切换
13. 揭板：Markdown、投稿编辑删除、举报、匿名投稿、置顶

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
