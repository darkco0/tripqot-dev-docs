# tripqot 项目规则（Agent / 开发必遵）

修改代码、提交 Git、发布 Play / AWS / App Store 前，必须按本文执行。  
**禁止**在回复、commit、日志中输出密钥、密码、`.env` / JSON 私钥内容。

---

## 0. 跨平台功能同步与更新原则（强制）

`tripqot` 同时维护 **三端**：

| 端 | 目录 | 技术 |
|---|---|---|
| **Web（网页版）** | `app/` | Next.js / React / TypeScript（+ Amplify 后端） |
| **Android（APK）** | `tripqot-android/` | Kotlin / Jetpack Compose |
| **iOS（App）** | `tripqot-ios/` | Swift / SwiftUI / Amplify |

- **Web 原则上不再更新功能**：网页版**不做新功能开发**，**仅修复 bug**。新功能、体验改进基本只在 **Android 与 iOS** 落地。
- **Android 与 iOS 是主开发端**：凡「功能修改 / 功能追加」，除用户明确说明是「单个平台的单独 bug 修复」外，一律必须 **Android 与 iOS 两端同步实现、同步验证、同步提交**；两端**功能与操作（UI / 交互流程）除系统差异**（如系统分享、相册选取、权限弹窗、地图跳转等）**外必须保持一致**。
- **单独 bug 修复**（仅影响单一端、属缺陷纠正）可只改对应端；仍应评估其他端是否存在同类问题。
- **更新任一端前后，须主动确认「其他环境是否需要一起更新」**：
  - 改 **Android 或 iOS** → 除系统差异外，**另一端一并更新**；并确认 **Web / 后端**是否需要同步（后端 schema、GraphQL 文档、共用逻辑）。
  - 改 **Web / 后端** → 若影响移动端功能（接口字段、行为），须确认 **Android 与 iOS 是否一并更新**。
- 同步判定示例：
  - 「通知未读徽标逻辑」「每日地点上限 10→50」「翻译语言追加西班牙语」等 → **Android + iOS 同步**（必要时含 Web / 后端）。
  - 「Android 某机型崩溃修复」「iOS 某页面布局越界」等 → 可单独修复。
- 每次交付须在 [`MODIFICATION_LOG.md`](MODIFICATION_LOG.md) 标注本次改动涉及平台（Web / Android / iOS / 后端）。
- 三端功能对照表见 [`ANDROID_WEB_SYNC.md`](ANDROID_WEB_SYNC.md)（Web / Android / iOS 三端）。

### 0.1 Android ↔ iOS 版本对照表（强制维护）

> 每次发布（Android 上架 / iOS TestFlight·App Store）后，**必须**更新本表，并同时确认「其他环境是否需要一起更新」。
> 三端正式发布产品版的标准作业流程见 [`RELEASE_SOP.md`](RELEASE_SOP.md)（iOS App Store / Android Play / Web + 收尾清单）。

| 端 | 版本号来源 | 当前版本 | 构建 / 轨道 | 更新日期 |
|---|---|---|---|---|
| **Android（APK）** | `tripqot-android\app\build.gradle.kts` → `versionCode` / `versionName` | `versionCode 37` / `versionName 2.0.5`（未ログイン時は主画面ではなくログイン画面を最初に表示／ログイン画面に言語選択（既定は英語）を追加し、ログイン後に選択言語を端末設定へ同期） | Play：**production 轨道 status=completed**（vc37 / 2.0.5 已提升产品版） | 2026-12-27 |
| **iOS（App）** | `tripqot-ios\project.yml` → `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` | `MARKETING_VERSION 2.0.6` / `build 85`（CI `GITHUB_RUN_NUMBER`）（Firebase/GA4 初期化を `TripqotApp.init()` へ集約） | App Store：**製品版提审中（`WAITING_FOR_REVIEW`／`releaseType=AFTER_APPROVAL`）**／直前製品版 2.0.5（build 83）= READY_FOR_SALE | 2026-12-29 |

**规则：**
1. 任一端发版时，**先更新上表对应行**（版本号、构建号、日期），再确认另一端是否需要同步发版。
2. 若同一功能跨两端，**目标版本应尽量对齐**；确无法对齐时须在本表备注原因。
3. Android `versionCode` 每次上架 **+1 且不可复用**；iOS `CURRENT_PROJECT_VERSION` 由 CI `GITHUB_RUN_NUMBER` 自增，`MARKETING_VERSION` 手动升。
4. 发布历史另记于 [`MODIFICATION_LOG.md`](MODIFICATION_LOG.md)。

---

## 1. 仓库与目录结构

| 路径 | 角色 | Git |
|------|------|-----|
| `tripqot_dev\` | 工作区根：脚本、说明、本地密钥、Android、iOS、Play 资产 | 根仓库 → `github` → `darkco0/tripqot-dev-docs`（默认 `main`） |
| `tripqot_dev\app\` | Web（Next.js）+ Amplify 源码 | **独立仓库** → CodeCommit；分支 `dev` / `prod`；`prod`→`main` 触发 Amplify |
| `tripqot_dev\tripqot-android\` | Android 应用源码 | 纳入**根仓库**（非独立 remote） |
| `tripqot_dev\tripqot-ios\` | iOS 应用源码（Swift + SwiftUI + Amplify + XcodeGen） | 纳入**根仓库**；`.xcodeproj` 不入库（由 `project.yml` 生成） |
| `tripqot_dev\app-store-assets\` | iOS 上架材料：Fastlane（`Gemfile` / `fastlane/`）与 `metadata/` | 根仓库；勿提交密钥 |
| `tripqot_dev\.github\workflows\` | CI/CD 流水线（`ios-release.yml` 等） | 根仓库 |
| `tripqot_dev\play-store-assets\` | Play 上传脚本、listing 图、政策页草稿 | 可选提交；勿提交密钥 |
| `tripqot_dev\scripts\` | 部署 / 配置生成（`deploy-*.ps1`、`gen-config.ps1` 等） | 根仓库 |
| `tripqot_dev\dist\` | 本地产物（AAB/APK 拷贝等） | **勿提交** |
| `tripqot_dev\db\` | DB 相关笔记/工具 | 业务数据在 AWS DynamoDB |

**易错：** Web 的 `git checkout` / `commit` / `push` 在 `app\`；跑 `scripts\*.ps1` 在 `tripqot_dev\`。

---

## 2. 设定 / 密钥位置（勿提交）

| 文件 | 用途 |
|------|------|
| `tripqot_dev\.env` | AWS access/secret、CloudFront、GitHub PAT 等（脚本用） |
| `tripqot_dev\tripqot-android\keystore.properties` | 签名、OpenAI、`playServiceAccountJson`、`playTrack` |
| `tripqot_dev\tripqot-android\keystore\.env` | Play Console 登录账号（`user` / `password`） |
| `tripqot_dev\tripqot-android\keystore\*.json` | Play Developer API 服务账号 JSON |
| `tripqot_dev\tripqot-android\keystore\*.jks` | Release 签名密钥库 |
| `tripqot_dev\tripqot-ios\configs\Secrets.xcconfig` | iOS 本地 `OPENAI_API_KEY` / `OPENAI_VISION_MODEL`（与 Android `keystore.properties` 同一 OpenAI 设置；`#include?` 可选，勿提交） |
| `tripqot_dev\tripqot-ios\Resources\amplifyconfiguration.json` | iOS 的 Amplify 连接串（仅提交 `*.template.json`，真文件不入库） |
| `app\.env.local` / `app\src\aws-exports.js` | `gen-config.ps1` 生成；**勿手改进 git** |

`keystore.properties` 常用键（只记键名）：`storeFile`、`storePassword`、`keyAlias`、`keyPassword`、`OPENAI_*`、`playServiceAccountJson`、`playTrack`。

**iOS 密钥一律走 GitHub Secrets（不入库）：** `APPSTORE_KEY_ID`、`APPSTORE_ISSUER_ID`、`APPSTORE_P8_BASE64`、`BUILD_CERTIFICATE_BASE64`、`P12_PASSWORD`、`PROVISIONING_PROFILE_BASE64`、`OPENAI_API_KEY`、`OPENAI_VISION_MODEL`。私钥文件扩展名 `*.p8` / `*.p12` / `*.cer` / `*.mobileprovision` 已在 `.gitignore` 全局屏蔽。

版本号在：`tripqot-android\app\build.gradle.kts` → `versionCode` / `versionName`。

---

## 3. 开发改完后：Android → Play + 网站 APK

> **关键事实（勿混淆）**
> - 开发者账号 `tripqot.com` 为 **組織アカウント（组织账号）**，ID `7762524091259429906` → **不存在「封闭测试 ≥12 人 opt-in × 14 天」门槛**（该门槛仅适用于**個人**账号）。
> - **当前上架包：`com.tripqot.apk`**（app id `4972766542848139214`）。
> - 日志/笔记中「封闭测试 12 人×14 天、opt-in 6 人、产品版『非アクティブ』」的记录，调查对象是**旧包 `com.tripqot.app`**（app id `4974426917257153968`，已下架退役），**与新包 `com.tripqot.apk` 无关**。
> - 新包上 **产品版(production)** 的前置条件 = 在 Console「**価格と配信 → 国と地域**」选择国家/地区（产品版轨道当前国家数 = 0；alpha 为 177 国）。**无人数 / 时间门槛**。

> **⚠️ 发布流程（强制，勿跳过）**
> **禁止**把新版本**直接**发布到产品版（production）。
> 每次要上架的版本必须按此顺序：
> 1. **先上传到封闭测试轨道**（Closed testing / `alpha`）→ `status=completed`
> 2. **邀请 tester 实测并确认无问题**（tester 通过 opt-in 链接安装、验收）
> 3. 确认 OK 后，**再把同一 `versionCode` 提升到 `production`**
>
> 即：`构建 AAB → alpha(closed test) 上传 → tester 验收 → production`。
> 只有用户明确指示「直接上产品版」时才可跳过封闭测试。
> （历史 1.1.2 / VC22 已于 2026-12-12 直接进入 production，属例外；此后一律走封闭测试。）

### 3.1 版本

每次要上架的构建：**先升** `versionCode`（+1）和 `versionName`（如 `1.0.4` → `1.0.5`）。  
已上传过的 `versionCode` 不能复用。

### 3.2 构建

```powershell
cd "…\tripqot_dev\tripqot-android"
.\gradlew.bat --stop
# Google Drive 下若 build 锁文件失败：删掉 app\build 后再编
.\gradlew.bat :app:bundleRelease :app:assembleRelease --no-daemon
```

产物：

- AAB: `tripqot-android\app\build\outputs\bundle\release\app-release.aab`
- APK: `tripqot-android\app\build\outputs\apk\release\app-release.apk`

### 3.3 上传 Play（Closed testing / alpha）

> **顺序强制**：先上封闭测试轨道（alpha），tester 验收通过后**才**提升到产品版。**禁止直接上 production**（见 §3 顶部流程）。

优先用服务账号 API（示例脚本）：

- `play-store-assets\upload_alpha_104.py`（按版本复制改名，改 `VERSION_CODE` / `VERSION_NAME` / AAB 路径）
- SA JSON：`tripqot-android\keystore\argon-computer-334102-*.json`（账户移行后；旧 `pure-lantern-…` 已停用）
- SA 邮箱：`tripqot-app@argon-computer-334102.iam.gserviceaccount.com`（须在 Play Console → API アクセス 邀请并授权）
- 包名：**`com.tripqot.apk`**（旧包 `com.tripqot.app` 已非公開/退役，禁止再上传）
- 轨道默认 **alpha**（Closed testing）；示例脚本：`play-store-assets\upload_alpha_112.py`
- 指向 `com.tripqot.app` 的旧脚本已加 `REFUSED` 硬拦截
- 事業者ステータス（产品版前）：见 `play-store-assets\TRADER_STATUS_CHECKLIST.md`

也可用 Gradle Play Publisher（`keystore.properties` 的 `playServiceAccountJson` + `playTrack`）。

上传成功后：

1. Play Console → **公開の概要**：若有「審査中」，商店要等审核通过才给 tester 新版本。  
2. API 显示 `completed` ≠ 用户立刻能下到；首次/内容变更常卡在审核。  
3. Managed publishing 为 Off 时，通过后自动对 Closed testing 生效。  
4. Tester 加入链接一般**固定**；发版通常**不用换链接**。

### 3.4 同步网站 APK（可选但常用）

```powershell
aws s3 cp app-release.apk s3://tripqot.com/apk/tripqot.apk --content-type "application/vnd.android.package-archive" --cache-control "no-cache"
aws s3 cp app-release.apk s3://www.tripqot.com/apk/tripqot.apk --content-type "…" --cache-control "no-cache"
# CloudFront：tripqot.com = E187YS7HKSIUXA；www = E1CQ23WZIRA52S；paths=/apk/tripqot.apk
```

直链：`https://tripqot.com/apk/tripqot.apk`

### 3.5 提升到产品版（仅封闭测试通过后）

前置（全部满足才可执行）：

1. 同一 `versionCode` 已在 **alpha（closed testing）** 上 `completed`，且 tester 已实测验收无问题
2. Console「価格と配信 → 国と地域」已选国家/地区（否则报 `Release in track targeting no countries`）
3. 商店 listing / 内容分级 / 数据安全等「アプリのコンテンツ」无红字

执行：用 SA 脚本把该 `versionCode` 推至 `production`（示例：`play-store-assets\publish_production_112.py`，改版本号后复用）：

```python
# body: {"track": "production",
#        "releases": [{"name": VERSION_NAME, "versionCodes": [VERSION_CODE],
#                      "status": "completed", "releaseNotes": [...]}]}
# service.edits().tracks().update(...) → service.edits().commit(...)
```

> 注意：首版 release 必须 `completed`；`completed` release **不能**带 `countryTargeting`（国家在 Console 设），否则报 `Country targeting is only supported for staged releases`。

### 3.6 商店显示名「(ベータ版)」与结束封闭测试

- **商店标题**始终是纯 `tripqot`（`listings` 各语言 `title` 均为 `tripqot`，已 API 核对）；网站上也无「ベータ版」字样。
- 用户在 Play 看到 **「tripqot (ベータ版)」**，是 Google 对**封闭测试参与者**自动追加的后缀，**不是**标题内容，普通用户看不到。
- **API 无法结束封闭测试**：`tracks().update(releases=[])` 会 500 或空操作；`halt` 对轨道上仅有的一个 `completed` release 不被支持（Google 限制）。只能用 Console：
  1. **Testing → Closed testing → 点进轨道名 → ⋮ / Manage track → Deactivate track（トラックを無効化）**。production 独立，不受影响。
  2. 或测试者本人在设备上打开 opt-in 链接 `https://play.google.com/apps/testing/com.tripqot.apk` → **「テスターをやめる / 退出计划」**，再卸载、从 Play 重装正式版。
- ⚠️ 只要封闭测试轨道**处于启用且已有 tester**，测试者就会持续看到 `(ベータ版)`——这是预期行为，并非标题错误。

---

## 4. Git 推送规则

### 4.1 Android / 文档（根仓库）

```powershell
cd "…\tripqot_dev"
git status
git add tripqot-android/...   # 仅源码与必要脚本；勿 add keystore / .env / dist APK
git commit -m "简述 why"
git push github HEAD          # remote: github → tripqot-dev-docs
```

**禁止提交：** `.env`、`keystore.properties`、`keystore/*`、密钥 JSON、JKS、含密钥的截图/日志。

### 4.2 Web（`app\` 仓库）

```powershell
cd "…\tripqot_dev\app"
# 确认分支：dev=验证站；prod=生产源（push origin prod:main → Amplify）
git add …
git commit -m "…"
# 生产：需干净工作区与确认流程时用 scripts\deploy-prod.ps1
# 或：git push origin prod:main（会触发 Amplify 构建）
```

本地配置：`scripts\gen-config.ps1 dev|prod`（在 `tripqot_dev\` 执行）。  
**prod 配置 = 真实生产数据**，本地勿随便写操作。

### 4.3 Agent 提交约定

- 仅在用户明确要求 commit / push / 发布时执行。  
- 不改 `git config`。  
- 不用 `--force` 推 `main`/`master`（除非用户明确要求）。  
- commit message 用仓库既有风格；说明「为什么」优先。

---

## 5. Web 小改部署摘要

| 环境 | 做法 |
|------|------|
| 本地 | `gen-config.ps1 dev` → `app` 下 `yarn dev` |
| 验证站 | `app` 推到 `dev` 对应远程（见 `README_LOCAL.md`） |
| 生产 | `deploy-prod.ps1` 或 `prod`→`origin/main`；等 Amplify |

政策静态页（如 `child-safety`）可在 `s3://tripqot.com/` + CloudFront 失效；与 Amplify 前端分离。

---

## 6. iOS（tripqot-ios）构建与发布流程

> iOS 工程采用 **Swift + SwiftUI + AWS Amplify Swift + XcodeGen**；`.xcodeproj` **不入库**，由 `project.yml` 生成。
> 本机为 Windows（**无 swift / xcodegen / ruby / xcodebuild**），**构建与发布一律走云端 GitHub Actions `xcode-27`**（Xcode 27 / iOS 27 SDK）。

### 6.1 目录

| 路径 | 角色 |
|------|------|
| `tripqot-ios/` | iOS 工程根：`project.yml`（XcodeGen 声明式）、`App/` `Core/` `Features/` `Resources/`、`configs/`（xcconfig）、`ci_scripts/`（Xcode Cloud 生命周期脚本） |
| `app-store-assets/` | Apple 交付目录：`Gemfile`、`fastlane/Appfile`、`fastlane/Fastfile`（`deploy_testflight` lane）、`metadata/` |
| `.github/workflows/ios-release.yml` | iOS 云端流水线 |

### 6.2 构建与发布（云端）

```powershell
cd "…\tripqot_dev"
git push github HEAD    # 触发 .github/workflows/ios-release.yml
```

- **① 编译验证（无需开发者账号）**：push 到 `main` 或手动触发时自动运行 `build` 任务 —— `xcodegen generate` 后 `xcodebuild … CODE_SIGNING_ALLOWED=NO`，仅确认 Swift 代码可编译，**不签名、不上传**。
- **② TestFlight 上传（需开发者账号 / 证书 / App Store Connect API Key）**：**仅手动 `workflow_dispatch` 触发** `deploy_testflight` 任务 —— 导入证书/描述文件 → `bundle exec fastlane deploy_testflight` → 静默上传。
  - **测试阶段暂缓**：等用户准备好 Apple 开发者账号并配好 GitHub Secrets 后再手动触发。
- **本地生成工程**（需 Mac + `xcodegen`）：`cd tripqot-ios && xcodegen generate`。

### 6.3 版本号

- `CFBundleShortVersionString`（`MARKETING_VERSION`，语义版本，如 `1.0.0`）与 `CFBundleVersion`（`CURRENT_PROJECT_VERSION`，CI 用 `GITHUB_RUN_NUMBER`）。
- 改 `tripqot-ios/project.yml` → `targets.tripqot.settings.base`。
- 发版后**须同步更新 §0.1 版本对照表**，并确认 Android / Web / 后端是否需要一起更新。

### 6.4 App Store 提审合规要点

- `Info.plist` 权限文案齐备：`NSPhotoLibraryUsageDescription` / `NSLocationWhenInUseUsageDescription` / `NSCameraUsageDescription`（已配置，日文）。
- 审核红线：登录必须支持**端内完整注销账号**（`Amplify.Auth.deleteUser()`）；UGC 必须具备**举报 / 拉黑 / 敏感词过滤**。
- `Resources/amplifyconfiguration.json` 真文件由 CI 注入，仓库仅留 `*.template.json`。

---

## 7. Agent 检查清单（改完准备发布时）

1. [ ] 改动符合现有代码风格；未泄露密钥  
2. [ ] **跨端同步与更新范围**：本次是否为「功能修改 / 追加」？若是，Android 与 iOS 两端已同步（单独 bug 除外），且已确认 **Web / 后端**及其他端是否需要一起更新（Web 原则：仅修 bug，不做新功能）  
3. [ ] 已在仓库根目录 [`MODIFICATION_LOG.md`](MODIFICATION_LOG.md) **顶部**追加本次修改条目（标注涉及平台）  
4. [ ] Android：已 bump `versionCode` / `versionName`  
5. [ ] Android：已 `bundleRelease` + `assembleRelease` 成功  
6. [ ] Android：已上传 Play（目标 track）并确认 Console 审核状态  
7. [ ] iOS：`project.yml` 版本号已核对；云端 `build`（编译验证）任务通过  
8. [ ] iOS：如需 TestFlight，已确认开发者账号 / Secrets 就绪后手动 trigger `deploy_testflight`  
9. [ ] 需要时已更新 `tripqot.com/apk/tripqot.apk`  
10. [ ] 根仓库 / `app` 仓库按对应 remote 提交并 push（用户要求时）  
11. [ ] 发版时已更新 [`§0.1 Android ↔ iOS 版本对照表`](#01-android--ios-版本对照表强制维护)（版本号 / 构建号 / 日期）  
12. [ ] 向用户回报：版本号、Play 状态（審査中/已可下）、APK 链接、iOS 构建状态、git commit  
