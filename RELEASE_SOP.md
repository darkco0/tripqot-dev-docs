# tripqot 产品版发布 SOP（正式发布标准作业流程）

> 本文件规定 **三大端（iOS / Android / Web）正式发布产品版** 的标准化操作流程。
> 目标是「今后任何人（含 Agent）照此文档即可直接发布产品版本」，无需再重新调研。
>
> 关联文档：
> - 跨端同步与版本对照表：[`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) §0 / §0.1
> - iOS 环境与详细操作：[`IOS_DEV_ENV_AND_PROCEDURE.md`](IOS_DEV_ENV_AND_PROCEDURE.md)
> - 改动历史：[`MODIFICATION_LOG.md`](MODIFICATION_LOG.md)
>
> **三条铁律（务必先读）**
> 1. **版本号先升后发**：任何一次上架/提审前，先改源码版本号，再构建（`versionCode` / `MARKETING_VERSION` 不可复用）。
> 2. **Android 必走封闭测试**：`AAB → alpha(closed test) 上传 → tester 验收 → production`，**禁止直接上产品版**（除非用户明确指示跳过）。
> 3. **发版后必更新**：`AGENT_PROJECT_RULES.md §0.1 版本对照表` + `MODIFICATION_LOG.md` 顶部条目，缺一不可。

---

## 0. 三端版本信息速查（发版前必查）

| 端 | 版本号权威来源 | 当前版本（截至 2026-12-13） | 发布终点 |
|---|---|---|---|
| **iOS** | `tripqot-ios/project.yml` → `settings.base.MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` | `MARKETING_VERSION 1.0.1` / build = CI `GITHUB_RUN_NUMBER`（已提审 **build 45**） | App Store（App 记录 `com.tripqot.app`） |
| **Android** | `tripqot-android/app/build.gradle.kts` → `versionCode` / `versionName` | `versionCode 26` / `versionName 1.1.6` | Google Play 产品版（包 `com.tripqot.apk`） |
| **Web（网站 APK 直链）** | `play-store-assets/version.json` | `{"versionCode":22,"versionName":"1.1.2"}`（**落后源码，需在发版时同步**） | `https://tripqot.com/apk/tripqot.apk`（S3 + CloudFront） |
| **Web（前端）** | 无版本字段（Next.js，仅修 bug，不做新功能） | — | Amplify（`app` 仓库 `prod` → `main`） |

**iOS 固定参数（非机密）**：Bundle ID `com.tripqot.app`，Apple ID `6846624477`，Team ID `B822656AZG`，描述文件 `tripqot AppStore Profile`。

---

## 1. iOS 正式发布（App Store）

> 本机为 Windows，**无 Xcode**，构建/签名/上传/元数据**一律走云端 GitHub Actions `xcode-27`**（Xcode 27 / iOS 27 SDK）。

### 1.1 流程总览

```
升 MARKETING_VERSION → push main（触发 build 编译验证）
  → Actions → Run workflow（task=all 或 testflight）
  → deploy_testflight：签名 → 归档 .ipa → 上传 TestFlight
  → TestFlight 内部/外部测试验收
  → 选择构建 → 填元数据 → 提交审核（网页，或用 App Store Connect API 脚本化，见 §1.2 ⑤）
  → 审核通过 → 自动/手动发布到 App Store
```

### 1.2 步骤

**① 升版本号**（若本次为语义版本升级）
- 编辑 [`tripqot-ios/project.yml`](tripqot-ios/project.yml) → `MARKETING_VERSION`（如 `1.0.1` → `1.0.2`）。
- `CURRENT_PROJECT_VERSION` **无需手改**：CI 用 `GITHUB_RUN_NUMBER` 自动覆盖（每次运行号唯一，避免重复 build 被拒）。

**② push 触发编译验证**（不改 `tripqot-ios/**` 可跳过）
```powershell
cd "…\tripqot_dev"
git add tripqot-ios
git commit -m "chore(ios): bump MARKETING_VERSION to X.Y.Z"
git push github main
```
- GitHub → **Actions → tripqot iOS Cloud Release → build (unsigned compile check)** 应变绿。

**③ 触发 TestFlight 上传**（**仅手动 `workflow_dispatch`**）
- 网页：**Actions → tripqot iOS Cloud Release → Run workflow → 选 `main` → task 选 `all`（TestFlight + 元数据）或 `testflight`**
- 或命令行（需本地 `gh`）：`gh workflow run ios-release.yml --ref main`
- `deploy_testflight` job 会自动：注入 `OPENAI_*` → 导入证书 → `sigh` → `increment_build_number` → `build_app` → 上传 TestFlight。
- 上传成功后到 **App Store Connect → TestFlight** 查看构建（`skip_waiting_for_build_processing: true`，需数分钟处理）。

**④ 测试验收**（内部测试员无需 Apple 审核，上限 100 人；构建 90 天过期）
- 详细加入步骤见 [`IOS_DEV_ENV_AND_PROCEDURE.md`](IOS_DEV_ENV_AND_PROCEDURE.md) 「手順 C」。

**⑤ 正式提审 App Store**（可用 App Store Connect API 脚本化；也可网页操作）
> 前提：TestFlight 构建已处理完成（`processingState=VALID`）。
- **方式 A：App Store Connect API（可脚本化 · 已实测可行）** —— 用 API Key（`tripqot-ios/_credentials/AuthKey_*.p8`，JWT ES256 鉴权）依次调用：
  1. `POST /v1/appStoreVersions`（`platform=IOS`、`versionString=<本次版本>`、`releaseType=AFTER_APPROVAL|MANUAL`，关联 app）→ 创建版本；**本地化会自动从上一版本继承**（含主语言截图，其他语言回退主语言）。
  2. `PATCH /v1/appStoreVersions/{id}/relationships/build` → 挂载待提审构建（其 `usesNonExemptEncryption` 须已置为 `false`）。
  3. `PATCH /v1/appStoreVersionLocalizations/{locId}` → 逐语言写入 `whatsNew`（「这次的新功能」）。
  4. `POST /v1/reviewSubmissions`（`platform=IOS`）→ `POST /v1/reviewSubmissionItems`（关联该 `appStoreVersion`）→ `PATCH /v1/reviewSubmissions/{id}`（`submitted=true`）→ 状态变为 `WAITING_FOR_REVIEW`。
  - ⚠️ 旧端点 `POST /v1/appStoreVersionSubmissions` **已废弃**：现仅允许 `DELETE`，创建会返回 `403 ... does not allow 'CREATE'`。请改用上面的 `reviewSubmissions`。
- **方式 B：网页** —— App Store Connect → 我的 App → `tripqot` → **分发 / Distribution** → 选择构建 → 核对元数据 → **提交审核**。
- 元数据（名称/描述等）可先由 CI 同步：`workflow_dispatch` 且 `task=metadata|all` 会执行 `deliver_metadata` lane（源 `app-store-assets/fastlane/metadata/<locale>/`）。

### 1.3 提审合规红线（先自查，避免被拒）
- 登录必须支持**端内完整注销账号**（`Amplify.Auth.deleteUser()`）。
- UGC 必须具备**举报 / 拉黑 / 敏感词过滤**。
- `Info.plist` 权限文案齐备（照片/定位/相机，日文）。
- 使用 **iOS 27 SDK / Xcode 27** 构建（`xcode-27`）。Apple 规定 **2027 年 4 月起**上传必须为 iOS 27 SDK+（此前 iOS 26 SDK 仍被接受），故 CI 已切换为 `xcode-27`。

### 1.4 一次性人工前置（仅首次/环境变更时）
- App Store Connect 上**必须已存在** `com.tripqot.app` 的 App 记录；**该记录无法由 API/CI 创建**（`POST /v1/apps` = 403）。若缺失，先人工网页创建（平台 iOS / 名 `tripqot` / 主语言日语 / Bundle ID `com.tripqot.app`）。
- GitHub Secrets 需齐备：`APPSTORE_KEY_ID`、`APPSTORE_ISSUER_ID`、`APPSTORE_P8_BASE64`、`APPSTORE_TEAM_ID`、`APPSTORE_P12_BASE64`、`APPSTORE_P12_PASSWORD`、`OPENAI_API_KEY`、`OPENAI_VISION_MODEL`（密钥不入库）。

---

## 2. Android 正式发布（Google Play 产品版）

> 开发者账号为**组织账号**（`tripqot.com`，ID `7762524091259429906`），**无「封闭测试 ≥12 人 ×14 天」门槛**。
> **当前上架包：`com.tripqot.apk`**（旧 `com.tripqot.app` 已退役，禁止再上传）。

### 2.1 流程总览（强制顺序）

```
升 versionCode(+1) / versionName
  → bundleRelease + assembleRelease
  → 上传 alpha（closed testing）+ tester 验收
  → SA 脚本提升到 production
  → 同步网站 APK（version.json + S3 + CloudFront）
```

### 2.2 步骤

**① 升版本号**：编辑 [`tripqot-android/app/build.gradle.kts`](tripqot-android/app/build.gradle.kts) → `versionCode` **+1**（不可复用）、`versionName`（如 `1.1.6` → `1.1.7`）。

**② 构建**
```powershell
cd "…\tripqot_dev\tripqot-android"
.\gradlew.bat --stop
.\gradlew.bat :app:bundleRelease :app:assembleRelease --no-daemon
```
- AAB：`tripqot-android\app\build\outputs\bundle\release\app-release.aab`
- APK：`tripqot-android\app\build\outputs\apk\release\app-release.apk`

**③ 上传 Play 封闭测试（alpha）**
- 用 SA 脚本（复制 `play-store-assets/upload_alpha_*.py` 改名，改 `VERSION_CODE` / `VERSION_NAME` / AAB 路径后运行）。
- SA JSON：`tripqot-android\keystore\argon-computer-334102-*.json`；SA 邮箱 `tripqot-app@argon-computer-334102.iam.gserviceaccount.com`。
- 包名固定 **`com.tripqot.apk`**，轨道 **alpha**。
- Tester opt-in 链接（一般固定）：`https://play.google.com/apps/testing/com.tripqot.apk`。

**④ tester 验收**：tester opt-in 安装、实测确认无问题。

**⑤ 提升到产品版（production）**——前置全部满足才可执行：
1. 同一 `versionCode` 已在 alpha `completed` 且 tester 验收通过；
2. Console「価格と配信 → 国と地域」已选国家/地区（否则报 `Release in track targeting no countries`）；
3. 商店 listing / 内容分级 / 数据安全等「アプリのコンテンツ」无红字。

```powershell
# 复制 play-store-assets/publish_production_112.py 改名，改 VERSION_CODE / VERSION_NAME 后运行
python play-store-assets/publish_production_1xx.py
```
```python
# body: {"track": "production",
#        "releases": [{"name": VERSION_NAME, "versionCodes": [VERSION_CODE],
#                      "status": "completed", "releaseNotes": [...]}]}
# service.edits().tracks().update(...) → service.edits().commit(...)
```
> 首版 release 必须 `completed`；`completed` release **不能**带 `countryTargeting`（国家在 Console 设），否则报 `Country targeting is only supported for staged releases`。

**⑥ 同步网站 APK 直链**（发布后，常用）
```powershell
# 1) 更新版本元数据
#    编辑 play-store-assets/version.json → {"versionCode":<新>,"versionName":"<新>"}
# 2) 上传 APK 到 S3
aws s3 cp app-release.apk s3://tripqot.com/apk/tripqot.apk --content-type "application/vnd.android.package-archive" --cache-control "no-cache"
aws s3 cp app-release.apk s3://www.tripqot.com/apk/tripqot.apk --content-type "application/vnd.android.package-archive" --cache-control "no-cache"
# 3) CloudFront 失效：tripqot.com=E187YS7HKSIUXA；www=E1CQ23WZIRA52S；paths=/apk/tripqot.apk
```

### 2.3 结束封闭测试（可选）
- 商店标题始终是纯 `tripqot`；用户在封闭测试期间看到「tripqot (ベータ版)」是 Google 自动追加后缀，属预期行为。
- **API 无法结束封闭测试**，仅能网页：**Testing → Closed testing → Manage track → Deactivate track**；或测试者自行 opt-in 退出。

---

## 3. Web / 后端

| 环境 | 做法 |
|---|---|
| 本地 | `scripts\gen-config.ps1 dev` → `app` 下 `yarn dev` |
| 生产前端 | `app` 仓库 `prod` → `origin/main`（触发 Amplify），或用 `scripts\deploy-prod.ps1` |
| 政策静态页 | `s3://tripqot.com/` + CloudFront 失效（与 Amplify 前端分离） |

- Web 原则：**仅修 bug，不做新功能**（`app/package.json` 无版本字段，不参与版本对照表）。
- `app` 是**独立仓库**（CodeCommit），提交/推送在 `app\` 目录内进行。

---

## 4. 发版后收尾（强制）

1. **更新版本对照表**：[`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) §0.1 对应行（版本号、构建号、日期），并确认另一端是否需要同步发版。
2. **追加改动日志**：[`MODIFICATION_LOG.md`](MODIFICATION_LOG.md) **顶部**新增一条（标注平台 / 现象 / 内容 / 验证）。
3. **推送**（用户要求时）：Android/文档在根仓库 → `git push github HEAD`；Web 在 `app\` → 推到对应远程。

---

## 5. 常见错误速查

| 现象 | 原因 / 处置 |
|---|---|
| iOS 上传被拒 `must be built with the iOS 27 SDK or later` | SDK 版本不足（2027-04 起强制）。CI 已固定 `xcode-27`（Xcode 27 / iOS 27 SDK），勿改成旧镜像（`macos-26` / `macos-15`）。 |
| iOS `Couldn't find app 'com.tripqot.app'` | App 记录未创建 / Bundle ID 不符 / API Key 权限不足（需 App Manager 或 Admin）。 |
| iOS build 号重复被拒 | `CURRENT_PROJECT_VERSION` 走 `GITHUB_RUN_NUMBER` 自增，勿手改复用。 |
| iOS 提审 API 报 `does not allow 'CREATE'`（403） | 用了**已废弃**的 `appStoreVersionSubmissions` 端点。改用 `reviewSubmissions`（见 §1.2 ⑤）。 |
| Android `Release in track targeting no countries` | Console 未选国家/地区。 |
| Android `Country targeting is only supported for staged releases` | `completed` release 不能带 `countryTargeting`。 |
| Android 上传报包名不符 | 误用旧包 `com.tripqot.app`（已退役），新包应为 **`com.tripqot.apk`**。 |
| 网站 APK 未更新 | 忘了同步 `version.json` + S3 + CloudFront 失效。 |

---

## 6. 发布检查清单（每次发版逐项勾选）

- [ ] 版本信息已核对（§0 表）
- [ ] 本次是否「功能修改/追加」？若是，Android 与 iOS **两端已同步**，并已确认 Web/后端是否需要一起更新
- [ ] **iOS**：`MARKETING_VERSION` 已升；`build` 任务绿；`deploy_testflight` 上传成功；TestFlight 验收通过；App Store Connect 提交审核
- [ ] **Android**：`versionCode` +1 / `versionName` 已升；`bundleRelease`+`assembleRelease` 成功；alpha 上传并 tester 验收；已提升 production
- [ ] **网站 APK**：`version.json` 已更新；S3 已上传；CloudFront 已失效
- [ ] `AGENT_PROJECT_RULES.md §0.1` 版本对照表已更新
- [ ] `MODIFICATION_LOG.md` 顶部条目已追加
- [ ] 需推送的仓库已按对应 remote 提交并 push（用户要求时）
