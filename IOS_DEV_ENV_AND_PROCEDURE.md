# tripqot iOS 开发环境与操作手順（Dev Environment & Procedures）

> 本文件是**操作手册**：说明如何在当前环境（Windows 本地 + 云端 macOS CI，无需本地 Mac）开发、构建、发布 tripqot iOS，并给出可复现的步骤。
> 架构选型的背景与理由见 [iOS_APP_BUILD_AND_RELEASE_PLAN.md](./iOS_APP_BUILD_AND_RELEASE_PLAN.md)。
> 关键术语：`tripqot-ios/` 为 iOS 工程根；CI 由 GitHub Actions 在 `xcode-27`（Xcode 27 / iOS 27 SDK）上执行。

---

## 1. 总体方式（TL;DR）

| 环节 | 在哪里做 | 工具 |
| :-- | :-- | :-- |
| 编写 / 修改 Swift 代码 | **本地 Windows** | VS Code / Cursor + Swift 插件 |
| 生成 `.xcodeproj` | **云端 macOS**（本地无 Xcode 不做） | XcodeGen（`project.yml`） |
| 编译验证 | **云端 macOS** | GitHub Actions `build` 任务 |
| 签名 + 上传 TestFlight | **云端 macOS** | GitHub Actions `deploy_testflight` 任务（Fastlane） |
| 正式提审 App Store | **App Store Connect API（`reviewSubmissions`）或网页** | 脚本 / 人工（在 TestFlight 构建通过后） |

**核心原则：不在本地做 iOS 构建/签名**（本地无 Mac，模拟器可用性差、不可发布）。所有编译与发布一律走云端 CI。

---

## 2. 目录结构（iOS 相关）

```
tripqot_dev/
├── tripqot-ios/                     # iOS 原生工程根
│   ├── project.yml                  # XcodeGen 声明式工程定义（.xcodeproj 不入库）
│   ├── App/                         # 应用入口：TripqotApp / AppDelegate / RootView
│   ├── Core/                        # 底层设施
│   │   ├── Network/                 # GraphQLClient / GraphQLDocuments
│   │   ├── Data/                    # Repository / 缓存 / SafeJson / 地点核对 等
│   │   ├── Media/                   # EXIF/GPS / 视频解析（SpotVideo）
│   │   ├── Models/                  # 数据模型
│   │   ├── Navigation/              # AppRoute
│   │   ├── State/                   # AppState（+ Detail / Edit / BbsSettings / Profile / QuickCreate）
│   │   └── UI/                      # 共用组件、Theme、PhotoPicker、TripExport、TripRouteOverviewMap、MarkdownText
│   ├── Features/                    # 业务画面（对齐 Android Screen）
│   │   ├── Home/ Trip-* / Bbs/ AiChat/ UserPage/ Notifications/ Profile/ Settings/ Account/ Auth/
│   │   └── Community/ Moments/      # 占位（后续：举报/拉黑/审核、照片地点记录）
│   ├── Resources/                   # Assets.xcassets / Info.plist / amplifyconfiguration.template.json
│   ├── configs/                     # Debug/Release/Secrets xcconfig
│   ├── ci_scripts/                  # Xcode Cloud 生命周期脚本（备用方案；GitHub Actions 默认不调用）
│   └── _credentials/                # 【本地、不入库】.p8 / .p12 等
├── app-store-assets/
│   └── fastlane/                    # Appfile / Fastfile（TestFlight 发布编排）
└── .github/workflows/ios-release.yml# iOS 云端流水线
```

> `project.yml` 的 `sources` 已包含 `App`/`Core`/`Features`/`Resources` 四个目录 → **新增 `.swift` 文件会被自动纳入构建**，无需改 `project.yml`。

---

## 3. 本地开发环境准备

### 3.1 必需
- **Git**（用于提交与触发 CI）。
- **编辑器**：VS Code 或 Cursor。
  - 建议插件：**Swift**（Swift Server Workgroup 维护，提供 SourceKit-LSP 语法/补全）、**XcodeGen** 语法提示。
- 无需安装 Xcode / macOS。

### 3.2 本地私密配置（不入库）
- 仓库根 `.env`：存放本地使用的 AWS / GitHub token 等（已被 `.gitignore` 忽略）。
- `tripqot-ios/configs/Secrets.xcconfig`：本地 `OPENAI_API_KEY` / `OPENAI_VISION_MODEL` 等（不入库，与 Android `keystore.properties` 同一 OpenAI 设置）。CI 环境由 GitHub Actions 从 Secrets（`OPENAI_API_KEY` / `OPENAI_VISION_MODEL`）注入，或 Xcode Cloud 由 `ci_scripts/ci_pre_xcodebuild.sh` 从同名环境变量注入。未注入时使用 `configs/Debug.xcconfig` / `Release.xcconfig` 的默认值（キー空 → 認識無効 / モデル `gpt-6-luna`）。

### 3.3 工程定义工具（仅云端需要）
- `xcodegen generate` 在 CI 的 `xcode-27` 上执行；本地 Windows 无需（也无法）运行。
- **CI 运行器必须使用 `xcode-27`（Xcode 27 / iOS 27 SDK）**：Apple 规定 **2027 年 4 月起**上传至 App Store Connect 的构建必须由 **iOS 27 SDK / Xcode 27 及以上**编译，否则上传会被拒（`must be built with the iOS 27 SDK or later`）。旧的 `macos-26`（Xcode 26 / iOS 26 SDK）在 2027-04 前仍可用、`macos-15`（Xcode 16.4 / iOS 18.5 SDK）已过时。

---

## 4. 构建与发布流水线（GitHub Actions）

工作流：[.github/workflows/ios-release.yml](./.github/workflows/ios-release.yml)

触发条件：
- **push 到 `main`** 且改动涉及 `tripqot-ios/**`、`app-store-assets/**` 或该 workflow 文件 → 仅运行 `build`（编译验证）。
- **手动 `workflow_dispatch`** → 运行 `build` **和** `deploy_testflight`。

两个任务：

1. **`build`（compilation check，无需证书）**
   - `brew install xcodegen` → `xcodegen generate` →
     `xcodebuild -project tripqot.xcodeproj -scheme tripqot -configuration Release -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build`
   - 作用：不签名、纯编译，验证 Swift 代码能否通过。**日常改代码靠它兜底。**

2. **`deploy_testflight`（签名 + 上传，需证书/API Key）**
   - 依赖 `build` 成功，且仅 `workflow_dispatch` 时执行（`needs: build` + `if`）。
   - Fastlane lane `deploy_testflight`：
     1. 用 App Store Connect API Key（`.p8`）鉴权；
     2. 建立临时 keychain，**导入预置的 Apple Distribution `.p12`**（不再用 `cert` 新发证书，避免配额耗尽）；
     3. `sigh` 生成/复用描述文件 `tripqot AppStore Profile`；
     4. `increment_build_number`（用 `GITHUB_RUN_NUMBER`）→ `build_app`（手动签名，`export_method: app-store`）；
     5. 校验 App Store Connect 上**已存在** `com.tripqot.app` 的 App 记录（不存在则报错并提示人工创建，见「手順 B · 前置检查」）；
     6. `upload_to_testflight`——上传 `.ipa` 到 TestFlight（`skip_waiting_for_build_processing: true`）。

> **上传前的内容要求（App Store 审核级校验）**：Apple 接收上传时会校验构建包内容，须满足：
> - **App 图标**：`Assets.xcassets/AppIcon.appiconset` 必须含真实 `1024×1024` **不透明**（无 alpha、无圆角）PNG，并在 `Contents.json` 中用 `filename` 引用；Xcode 14+ 的「单尺寸」图标会据此自动派生 iPhone 120×120 / iPad 152×152 等全部尺寸（否则报 `Missing required icon file`）；
> - **`Info.plist` 含 `CFBundleIconName`** = `AppIcon`（否则报 `Missing Info.plist value 'CFBundleIconName'`）；
> - **iPad 方向**：若支持 iPad，`UISupportedInterfaceOrientations` 须含**全部 4 个**方向（Portrait / PortraitUpsideDown / LandscapeLeft / LandscapeRight），否则报 iPad multitasking 相关错误；
> - **编译 SDK**：iOS 27 SDK / Xcode 27 及以上（见 §3.3）。

---

## 5. 密钥与 GitHub Secrets

CI 运行所需的 6 个 Secrets（均为不透明注入，明文不入库）：

| Secret | 含义 |
| :-- | :-- |
| `APPSTORE_KEY_ID` | App Store Connect API Key 的 Key ID |
| `APPSTORE_ISSUER_ID` | API Key 的 Issuer ID（UUID） |
| `APPSTORE_P8_BASE64` | `AuthKey_*.p8` 内容的 Base64 |
| `APPSTORE_TEAM_ID` | Apple Developer Team ID（`B822656AZG`） |
| `APPSTORE_P12_BASE64` | 预置 Apple Distribution 证书 `.p12` 的 Base64 |
| `APPSTORE_P12_PASSWORD` | 上述 `.p12` 的导出密码 |

**安全规则**：`.p8` / `.p12` / `*.cer` / `*.mobileprovision` 一律不入库（`.gitignore` 全局屏蔽）；本地证书文件仅存于 `tripqot-ios/_credentials/`。

相关固定参数（已写入工程配置，非机密）：
- Bundle ID：`com.tripqot.app`
- Team ID：`B822656AZG`（见 `tripqot-ios/project.yml` 的 `DEVELOPMENT_TEAM`）
- 描述文件名：`tripqot AppStore Profile`
- `MARKETING_VERSION`：`1.0.1`；`CURRENT_PROJECT_VERSION`：CI 运行号（`GITHUB_RUN_NUMBER`）

---

## 6. 操作手順

### 手順 A：日常开发（改代码 → 验证编译）
1. 在本地编辑 `tripqot-ios/**` 下的 Swift 文件。
2. 提交并推送到 `main`：
   ```powershell
   git add tripqot-ios
   git commit -m "feat(ios): ..."
   git push github main
   ```
3. 到 GitHub → **Actions → tripqot iOS Cloud Release** 查看最新一次运行的 `build` 任务是否绿色（成功即代表可编译）。
   - 也可用 API 查询（见 §7）。
4. 如失败：点开 `Build (unsigned compile check)` 日志定位报错文件/行，修复后重复 1–3。

### 手順 B：发布新版本到 TestFlight
> 前置：§5 的 6 个 Secrets 已配置；App Store Connect 中已存在 App 记录（见下方“前置检查”）。

1. 确认 `main` 上代码已就绪（最好先有一次 `push` 使 `build` 绿）。
2. 触发手动发布：
   - 网页：**Actions → tripqot iOS Cloud Release → Run workflow → 选择 `main` → Run**；
   - 或命令行：
     ```bash
     gh workflow run ios-release.yml --ref main
     ```
3. 等待 `build` 通过后，`deploy_testflight` 会自动执行：签名 → 打包 `.ipa` → 上传 TestFlight。
4. 上传成功后（`skip_waiting_for_build_processing: true`，不会等待处理完成），到 **App Store Connect → TestFlight** 查看构建（一般数分钟内可处理完成）。

**前置检查（关键 · 一次性人工步骤）**：App Store Connect 上**必须**已存在 `com.tripqot.app` 的 App 记录。**该记录无法由 API Key / CI 自动创建**——Apple 官方 App Store Connect API 不提供“新建 App”接口（`POST /v1/apps` 返回 403），fastlane `produce` 的创建走 Apple ID + 2FA 会话（仅供人工、无法在 CI 运行）。因此首次发布前请**人工**在网页创建：
1. 登录 [App Store Connect](https://appstoreconnect.apple.com) → **我的 App / My Apps → ➕ → 新建 App / New App**；
2. 平台选 **iOS**；名称填 **`tripqot`**；主要语言（Primary Language）选 **日语**（与 `Info.plist` 的 `CFBundleDevelopmentRegion: ja` 一致）；**SKU** 自定义（如 `tripqot-ios`）；**Bundle ID** 选择 **`com.tripqot.app`**（已在 Dev Portal 注册，须与 `project.yml` 一致）→ 创建。
> 创建完成后 `deploy_testflight` 即可用 API Key 正常签名并上传。若上传前仍报 `Couldn't find app 'com.tripqot.app'`，多为 Bundle ID 选择不符或 API Key 权限不足（需 **App Manager 或 Admin** 角色）。

### 手順 C：把测试者加入 TestFlight（本次目标账号 `huang_hzcn@msn.com`）
> 前置：App 记录已创建，且至少有一个构建上传成功（当前最新为 **1.0.1 / build 45**）。
> 本次采用 **C-1 内部测试**（最快、无需 Apple 审核）。

**C-1 内部测试员（Internal Testing）**
1. **先成为团队用户**（关键前置）：App Store Connect → **用户和访问 / Users and Access → ➕** 邀请 `huang_hzcn@msn.com`，角色选 **App Manager / Developer / Marketing**（**只读 / Read Only 角色无法加入 TestFlight**）→ 发送邀请 → 该 Apple ID 收信后**接受邀请**。
   - 内部测试员必须是「拥有该 App 访问权限的 App Store Connect 用户」。若在下一步的「邀请测试员」对话框里看不到该用户，通常是**角色不足**或**尚未接受邀请**，回到本步修正。
2. **加入内部组**：**我的 App → tripqot → TestFlight → 内部测试 / Internal Testing** → 选择默认组（如「App Store Connect Users」）或新建组 → 右侧 **邀请测试员 / Invite Testers（或测试员旁的 +）** → 勾选 `huang_hzcn@msn.com` → 保存。
3. **分发构建**：确认该组为**自动分发**；若为手动，则在组页面把构建 **1.0.1 / build 45** 手动加入组（`skip_waiting_for_build_processing: true`，构建上传后需数分钟才在 TestFlight 可见）。
4. 测试者在其设备安装 **TestFlight** App，用邀请邮件/兑换码接受后即可安装并测试。
   - 内部测试员上限 **100 人**，构建**无需 Apple 审核**；注意构建 90 天后过期。

**C-2 外部测试员（External Testing，备选，需一次 Beta App Review）**
- TestFlight → **外部测试 / External Testing** → 新建组 → 添加 `huang_hzcn@msn.com`（或导入 CSV / 用公开链接）→ 为该组勾选构建 → **提交 Beta 审核** → 通过后被邀测试者方可安装。
- 外部测试员**无需**成为 App Store Connect 用户，上限 **10,000 人**，但**每个新构建版本都需**通过 Beta 审核。

> 自动化说明：可用 Fastlane `pilot`/`upload_to_testflight` 的 `groups`（**仅外部组**）+ `distribute_external` 在 CI 中自动分发；本次按需求选择**网页内部测试**，故 Fastfile 仅做上传、测试员在网页添加。

### 手順 D：正式提审 App Store
> 完整的三端产品版发布流程见 [`RELEASE_SOP.md`](RELEASE_SOP.md) §1.2 ⑤。
1. 确认 TestFlight 版本功能验证通过（构建 `processingState=VALID`）。
2. **提交审核**（两种方式，方式 A 可脚本化）：
   - **方式 A：App Store Connect API**（用 `.p8` API Key 签 JWT ES256，已实测可行）——
     `POST /v1/appStoreVersions`（创建版本；本地化自动从上一版本继承）→ `PATCH /v1/appStoreVersions/{id}/relationships/build`（挂载构建）→ `PATCH /v1/appStoreVersionLocalizations/{id}`（写各语言 `whatsNew`）→ `POST /v1/reviewSubmissions` → `POST /v1/reviewSubmissionItems` → `PATCH /v1/reviewSubmissions/{id}`（`submitted=true`）。
     - ⚠️ 旧端点 `POST /v1/appStoreVersionSubmissions` **已废弃**（现仅支持 `DELETE`），不要再用。
   - **方式 B：网页**——App Store Connect →「我的 App」→ tripqot → **分发 / Distribution** → 选择构建 → 核对元数据（隐私政策 URL、支持 URL、各尺寸截图、年龄分级等）→ 提交审核。
3. 元数据与截图素材放于 `app-store-assets/`（名称/描述文本可 `workflow_dispatch` `task=metadata|all` 由 Fastlane `deliver_metadata` 同步）。

---

## 7. 常用命令与查询

- 触发发布（需本地 `gh`）：`gh workflow run ios-release.yml --ref main`
- 查询最近运行（GitHub API）：
  ```powershell
  $h=@{Authorization="Bearer <GH_TOKEN>";"User-Agent"="tripqot";Accept="application/vnd.github+json"}
  Invoke-RestMethod -Headers $h -Uri "https://api.github.com/repos/darkco0/tripqot-dev-docs/actions/runs?per_page=3" |
    Select-Object -ExpandProperty workflow_runs | Select-Object id,event,status,conclusion,head_sha
  ```
- 查询某次运行的 job：`.../actions/runs/<RUN_ID>/jobs`
- 本地 Git remote 名：`github`（`https://github.com/darkco0/tripqot-dev-docs.git`），分支：`main`。

---

## 8. 当前状态与待办（截至 2026-12-19）

- ✅ iOS 全部画面已从 Android 移植完毕（18 个路由 / 全部功能对齐）。
- ✅ 云端 `build`（编译验证）**通过**（xcode-27 / Xcode 27）。
- ✅ 签名 / 归档链路验证通过（`create_keychain → import_certificate → sigh → increment_build_number → build_app` 归档并导出签名 IPA 均成功）。
- ✅ App Store Connect App 记录已人工创建（名 `tripqot` / `com.tripqot.app` / SKU `tripqot-ios` / 主语言 日本語 / **Apple ID `6846624477`**）。
- ✅ **TestFlight 上传成功**：最新为 **2.0 (build 71)**（含旅程详情页 i18n 修复，`processingState=VALID`）；更早为 **2.0 (build 69)** 及 run `49113139969`（CI run #45）的 **1.0.1 (build 45)**。
- ✅ **已提交 App Store 审核**：**2.0 (build 71)** 已于 2026-12-19 提交（状态 `WAITING_FOR_REVIEW`，`releaseType=AFTER_APPROVAL` ＝审核通过后自动上线）；此前 **2.0 (build 69)** 的在审提交已取消。三端正式发布流程见 [`RELEASE_SOP.md`](RELEASE_SOP.md)。
- ⏳ 待办：等待 App Store 审核结果；通过后按 `AFTER_APPROVAL` 自动发布到 App Store。
- ⚠️ 已知限制：App Store Connect 的 App 记录**无法由 CI 自动创建**（人工一次性创建，见「手順 B · 前置检查」）。

---

## 9. 注意事项（易踩坑）

- **不要提交 `.xcodeproj`**：由 `xcodegen` 现场生成；`.gitignore` 已忽略。
- **新增 Swift 文件**：放在 `App`/`Core`/`Features`/`Resources` 下即可自动纳入构建。
- **严格并发**：`SWIFT_STRICT_CONCURRENCY=complete`；`AppState` 为 `@MainActor @Observable`，跨 actor 调用用 `await`。
- **证书配额**：CI 不再调用 `cert` 新发证书，改用预置 `.p12`（`APPSTORE_P12_BASE64`）；若重新生成证书需同步更新该 Secret。
- **构建号**：`CFBundleVersion` 用 `GITHUB_RUN_NUMBER` 递增，避免重复构建号导致上传被拒。
- **跨端一致性**：iOS 与 Android 功能修改须**两端同步**（单独 bug 除外）。
