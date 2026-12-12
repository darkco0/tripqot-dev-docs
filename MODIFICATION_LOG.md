# tripqot 修改日志

每次功能 / 修 bug / 发版后，在本文件**顶部**追加一条（新→旧）。  
Agent 改完并准备 commit / 发版时必须更新本文件。

## 2026-12-12 — Play 新 SA 配置 + 事業者ステータス清单；1.1.1 上传待 SA 授权

- 版本：Android **1.1.1** (`versionCode` 21)（AAB 已本地编好）
- 范围：文档 / Play 上传脚本 / 本地 keystore.properties（未提交）
- 内容：
  1. `keystore.properties` 的 `playServiceAccountJson` 改为 `argon-computer-334102-386517030dcb.json`；新增 `upload_alpha_111.py`
  2. 用新 SA 上传 Play 报 **403 The caller does not have permission** → 需在 Console「API アクセス」邀请 `tripqot-app@argon-computer-334102.iam.gserviceaccount.com`
  3. 新增 `play-store-assets/TRADER_STATUS_CHECKLIST.md`：个人→事業者（及可选组织账号）产品版前设定；ToS=`https://tripqot.com/terms`，Privacy=`https://tripqot.com/privacy`
- 发布：Play alpha **待 SA 授权后重跑上传脚本**

## 2026-12-08 — APK 1.1.1：修复编辑行程「日程を追加」失败

- 版本：Android **1.1.1** (`versionCode` 21)
- 范围：Android
- 内容：
  - 原因：编辑页「日程を追加」传了 `routes.size`，后端 `routeAdd` 要求索引 `< routes.length`（在该日之后插入），越界抛「データ不正」
  - 修复：改为 `routes.lastIndex`（与 Web AddRouteButton 末尾追加一致）；`addRoute` 内再 clamp 到 `[-1, n-1]`
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,903,662 bytes）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":21,"versionName":"1.1.1"}`；CloudFront 失效 `I4OL20KKQK0DQMWHII2SM3Y26S`（E187YS7HKSIUXA）、`IDE80Z6I3TY4VXKF3N3TAC9GDU`（E1CQ23WZIRA52S）

## 2026-12-05 — APK 1.1.0：公開設定の自動保存化 + 宿検索（楽天トラベル）機能の削除

- 版本：Android **1.1.0** (`versionCode` 20)
- 范围：Android
- 内容：
  - 旅程の編集画面から「公開設定を保存」ボタンを削除し、公開範囲（非公開 / 限定公開 / 公開）・開始/終了地点・「時間を非表示」を変更した時点で即座に自動保存
  - 公開で開始/終了地点が未指定の場合は従来どおり保存を拒否しエラー表示（地点を選ぶと自動保存される）
  - 旅程編集の「宿を探す（楽天トラベル）」機能（検索ダイアログ・関連する ViewModel の状態/処理）を削除
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK 已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":20,"versionName":"1.1.0"}`

## 2026-12-05 — APK 1.0.18：路线 Google 地图保证含起点终点 + 最多 6 个经由地

- 版本：Android **1.0.18** (`versionCode` 19)
- 范围：Android
- 内容：
  - 打开 Google 地图路线时，起点（第一个地点）与终点（最后一个地点）必定包含
  - 中途地点去掉首尾后最多选取 6 个作为经由地；超过 6 个时按均等间隔抽样（不再只取开头，避免只看得到前几个点）
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,907,610 bytes，签名 `CN=tripqot, OU=Mobile, O=tripqot Inc.`）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":19,"versionName":"1.0.18"}`；CloudFront 失效 `IBPCQKW2UXN4TO4JMVUUW7H82O`（E187YS7HKSIUXA）、`I8VAGKPX33DUKF4S4ETB9OOZ4X`（E1CQ23WZIRA52S）

## 2026-12-05 — APK 1.0.17：路线图改用节点名称打开 Google 地图

- 版本：Android **1.0.17** (`versionCode` 18)
- 范围：Android
- 内容：
  - 旅程「ルート」全体地点：打开 Google 地图时不再使用照片识别得到的住所，改为直接使用地点（节点）名称作为 origin/waypoints/destination
  - 名称包含【自宅】【仮地点】【ホテル】【宿泊施設】等无法明确的地点从路线中排除（由完全匹配改为包含匹配）
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,907,490 bytes，签名 `CN=tripqot, OU=Mobile, O=tripqot Inc.`）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":18,"versionName":"1.0.17"}`；CloudFront 失效 `I1WTQXFAQ41FHND69KPHGBKPBS`（E187YS7HKSIUXA）、`I5UKMCZAGC6N3QHV7BSPPR43E7`（E1CQ23WZIRA52S）

## 2026-12-05 — 修复 Web 地点编辑保存失败
- 版本：Web（Amplify job 156 已完成）
- 范围：Web
- 内容：
  - 地点编辑保存时剔除 GraphQL 响应元数据 `__typename`，避免将其作为 `UserSpotInput` 未定义字段提交而导致 mutation 被拒绝。
  - 修复全角日元符号未加引号导致的 TypeScript 编译错误。
- 发布：Web 已推送至 CodeCommit `main`（`a3afbca`、`904f47d`）；Amplify job 156 的 BUILD、DEPLOY、VERIFY 均于 2026-12-05 13:32 JST 成功

格式：

```
## YYYY-MM-DD — 简述
- 版本：Android x.y.z (versionCode N) / Web 无则省略
- 范围：Android | Web | 文档 | 脚本
- 内容：
  - …
- 发布：Play alpha / S3 APK / git commit `hash`（有则写）
```

---

## 2026-11-29 — APK 1.0.16：写真権限同意明示 + AI小記歴史/伝説 + ルート除外

- 版本：Android **1.0.16** (`versionCode` 17)
- 范围：Android
- 内容：
  1. 「写真から作成」開始画面に、写真読み取り許可への同意が必要である旨を明示（拒否時は自動生成不可）。権限再申請・設定誘導ダイアログ文面も同趣旨に更新
  2. AI 各地点小記：場所が特定できた場合、歴史背景・関連名所の史話・野史/伝説を、風趣ある案内口調で生成（特定できない場合のみ従来の日記調）
  3. ルート概要：「ホテル」「宿泊施設」名称のプレースホルダ地点を除外
- 发布：进行中（Play alpha / S3 / git）

## 2026-11-29 — APK 1.0.15：启动自动重试 + 压缩保留 EXIF

- 版本：Android **1.0.15** (`versionCode` 16)
- 范围：Android
- 内容：
  1. 启动：先等认证就绪，再拉旅程；失败自动重试多次，避免一打开就红字错误、需手动下拉
  2. 相册压缩：JPEG 压缩后写回 GPS 与拍摄时间 EXIF（压缩不再丢位置/时间）
- 发布：Play alpha `1.0.15` (VC16) completed；S3 `tripqot.apk` + `version.json`；git `8e7a72d`

## 2026-11-29 — APK 1.0.14：AI 地点/地址/车站回填 + 首页缓存与缺页修复

- 版本：Android **1.0.14** (`versionCode` 15)
- 范围：Android
- 内容：
  1. 地点 AI：相册上传前保留 GPS；识别时用 searchGeoCodes + 视觉模型写入地点名・住所・最寄り駅・小记（不再只写小记）
  2. 新着：禁止空列表 loadMore 误拉第 2 页；缓存按排序键保存；网络失败不冲掉缓存；不展示 NPE 原文
  3. 详情缓存优先后台刷新；ルート折叠；创建文案修正等前序修复一并纳入
- 发布：Play alpha `1.0.14` (VC15) completed；S3 `tripqot.apk` + `version.json`；git `43d3c96`

## 2026-11-29 — APK 1.0.12：启动缓存优先 + 闪退加固（模拟器验证后上架）

- 版本：Android **1.0.12** (`versionCode` 13)
- 范围：Android
- 内容：
  1. 首页按排序键分别缓存；冷启动/切「新着」等先读缓存，后台静默刷新，有缓存时不显示「読み込み中」
  2. 旅程详情：缓存先显示，后台更新；SafeGson 加固 Int 反序列化，降低缓存还原闪退
  3. 保留前序：创建文案修正、ルート折叠、节点「地図で開く」、翻译/accessCode
  4. 本地 emulator `tripqot` 冒烟：冷启动缓存列表、开详情、ルート、地図ボタン、新着/いいね顺快速切换无 FATAL
- 发布：Play alpha `1.0.12` (VC13) completed；S3 `s3://tripqot.com/apk/tripqot.apk` + `version.json`

## 2026-11-29 — 创建文案修正 + ルート折叠 + 前序 bug 修复

- 版本：Android（已并入 1.0.12）
- 范围：Android
- 内容：
  1. 照片创建旅程：去掉「离开页面后台继续」的错误说明，改为需留在本页等待完成
  2. 旅程「ルート」改为 Web 风格可折叠地点列表 +「Googleマップで開く」传递行程
  3. 顺带：新着切换闪退加固、节点常显地图按钮、翻译错误信息与 accessCode 修正
- 发布：见 1.0.12

## 2026-11-29 — Play listing 截图换成 phto 目录图片

- 范围：Play 商店素材
- 内容：删除旧 phoneScreenshots，上传 `play-store-assets/phto` 内 4 张图；icon / featureGraphic 保持原文件
- 发布：Play Console listing images committed

## 2026-11-29 — APK 1.0.11：缓存 / 路线概要 / 相册与浏览修复

- 版本：Android **1.0.11** (`versionCode` 12)
- 范围：Android
- 内容：
  1. 相册选择器改为各日「この日を選択/解除」
  2. 照片浏览约 60% 屏高 + 左右滑动 +「前へ/次へ」
  3. 路线概要：相册 GPS 生成；制作中/失败不显示；生成一次后磁盘缓存，滚动不重建
  4. 旅程详情优先读本地缓存，下拉刷新才重新拉网；缓存保留 2 周并自动清理
  5. 首页切到「新着」滚动 index 崩溃修复
- 发布：Play alpha **1.0.11** VC12 completed；S3 APK + version.json；根仓库 `6d6a95e`

## 2026-11-29 — APK 1.0.10：旅程说明 / R8 / 更新提示 / 全屏滑图 / 总览路线图

- 版本：Android **1.0.10** (`versionCode` 11)
- 范围：Android
- 内容：
  1. 照片生成旅程时自动写入简短说明（目的・日程・特点）与都道府县等标签
  2. Release 启用 R8 minify/shrink，改善 Play「難読化 0%」警告
  3. 启动检测新版本并提示跳转 Play 商店（Play API + S3 version.json）
  4. 旅程照片全屏铺满查看，左右滑动切换下一张
  5. 旅程详情最前方显示 Timeline 风格总览路线图（编号点 + 折线，可跳转 Google 地图）
- 发布：Play alpha **1.0.10** VC11 completed；S3 `https://tripqot.com/apk/tripqot.apk` + `version.json`；根仓库 `198ae48`

## 2026-11-29 — APK 1.0.9：相册按天 / 节点直加图 / AI 可选 / 保存密码 / Language

- 版本：Android **1.0.9** (`versionCode` 10)
- 范围：Android
- 内容：
  1. 相册选择改为 X 风格按拍摄日分组（今日/昨日/日期头 + 选择序号）
  2. 节点编辑可「アルバムから追加」直接从手机相册上传并挂到节点
  3. 节点编辑的 AI 识别改为显式按钮；点击后才写地点名・小记等
  4. 照片生成旅程上限 **40** 张；文案说明最大 14 泊，超出可在旅程编辑追加
  5. 旅程详情翻译按钮文案改为 **Language**
  6. 登录/注册成功后 Credential Manager + Autofill 提示系统保存密码，下次可自动填入
- 发布：Play alpha **1.0.9** VC10 completed；S3 `https://tripqot.com/apk/tripqot.apk`；根仓库 `f0b32b5`

## 2026-11-29 — 货币单位「円」与 Web ¥/JPY 对齐

- 版本：Web
- 范围：Web
- 内容：`findUnitCurrency` 识别 Android 保存的「円」及 ¥/JPY；编辑预算/行程费用不再因单位找不到而崩溃或空白
- 发布：CodeCommit `579c3a2` → Amplify main（job **154**）

## 2026-11-29 — 编辑输入 name/note/budget 空值再加固

- 版本：Web
- 范围：Web
- 内容：`InputSpotName` / `InputSpotNote` 用 `?? ""` 防 `.length` 空指针；`InputBudget` 去掉 `find(...)!`；`parseSpotVideos` 仅接受 string
- 发布：Amplify job **153 SUCCEED**（`1d069f7`）；线上已验证编辑弹窗可打开

## 2026-11-29 — Web 编辑节点崩溃修复 + APK 地点信息折叠显示

- 版本：Android **1.0.8** (`versionCode` 9) / Web
- 范围：Android + Web
- 内容：
  1. Web：编辑地点时 client exception — `spot-address` 解析 Google Maps `/place` URL 越界；编辑态 `spots`/`publicSettings`/翻译字段空指针；`videos` 非字符串防护；编辑 spot 缺省字段补齐
  2. APK：详情地点「住所・駅・営業時間」改为可折叠展开（有数据时显示入口）
- 发布：Web `4f99cb4` Amplify job **152 SUCCEED**；Play alpha **1.0.8** VC9 completed；S3 `https://tripqot.com/apk/tripqot.apk`；根仓库 `742c385`

## 2026-11-29 — 管理员能打开未公开旅程详情

- 版本：Web + Amplify schema/Lambda
- 范围：Web + Amplify
- 内容：
  - 根因：`TripPlanNotOwner` 仅 `@aws_iam`，管理员 Cognito 可读「新着」列表（`TripPlanOverview` 已有 userPools）但详情字段被拒
  - 为 `TripPlanNotOwner` / `TranslatedRoute` / `TranslatedSpot` 增加 `@aws_cognito_user_pools`
  - Lambda 补齐草稿旅程必填字段；前端 null 时抛错避免永久转圈
- 发布：CodeCommit `4f5c8db` / Amplify job **151 SUCCEED**

## 2026-11-29 — 修复 Amplify 构建失败并重新部署 Web

- 版本：Web（跟上一条 1.0.7 功能）
- 范围：Web
- 内容：
  - Amplify job 149 因 `ExportTripPlanButton` 的 `TripPlan | TripPlanNotOwner` 类型错误失败，生产未更新
  - 放宽导出按钮 props 类型后重新 `prod→main`
- 发布：CodeCommit `8321371` / Amplify job **150 SUCCEED**

## 2026-11-28 — 发版 Android 1.0.7 + Amplify（管理员/导出/注册/键盘等）

- 版本：Android **1.0.7** (`versionCode` 8) / Web + Amplify Lambda
- 范围：Android + Web + Amplify
- 内容：
  1. 注册错误可读提示 + 键盘遮挡（imePadding / 隐藏底栏 / 滚入可见区）
  2. 管理员全量旅程・节点；非公开不显示おすすめ；导出 Excel/PDF（路线 only）
  3. 节点视频可播放 / ≤30s / 每节点 1 条
  4. 详情・编辑 UX；照片 AI 补车站・住所・营业；相册权限再申请・最多24张・全选
- 发布：CodeCommit `prod→main` `c4fe7ae`（Amplify job 149 **FAILED**，见上条修复）/ Play alpha VC8 completed / S3 `https://tripqot.com/apk/tripqot.apk` / 根仓库 `f5953b6`

## 2026-11-28 — 新注册用户照片导入「用户信息取得失败」

- 版本：Android **1.0.6** (`versionCode` 7)
- 范围：Android
- 内容：
  - 根因：注册自动登录后未像 Web `confirm-sign-up` 那样调用 `createUser`，DynamoDB 无 User / `identityID` 为空
  - 注册登录后调用 `ensureCurrentUserProfile()`（Cognito Identity + `createUser`）
  - 新建旅程 / 照片快速创建前同样兜底；旧账号缺库记录也会在创建时自动补建
  - 追加项目规则：`AGENT_PROJECT_RULES.md`、`.cursor/rules/tripqot-project.mdc`
- 发布：Play Closed testing (alpha) completed；`https://tripqot.com/apk/tripqot.apk`；git `80080ef`

## 2026-11-28 — 登录 Autofill / 注册后进会员 / 密码策略与显示

- 版本：并入 **1.0.6**（此前本地曾编 1.0.5，以 1.0.6 为准上架）
- 范围：Android
- 内容：
  - 登录表单 Autofill（用户名 / 密码）
  - 注册或邮件确认完成后自动 `signIn` 进入会员 UI
  - 密码显示切换；至少 8 位且含大小写与数字

## 2026-11-28 — 首页缓存、编辑中途插入节点、仮地点N

- 版本：Android **1.0.4** (`versionCode` 5) 一带发版链路；后续版本叠加
- 范围：Android
- 内容：
  - 「新着」缓存优先 + 后台刷新
  - 旅程编辑：每个节点后 `+` 可中途插入
  - 追加节点默认名【仮地点N】自动编号
  - Play Closed testing / SA 上传脚本与文档完善
