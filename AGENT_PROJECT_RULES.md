# tripqot 项目规则（Agent / 开发必遵）

修改代码、提交 Git、发布 Play / AWS 前，必须按本文执行。  
**禁止**在回复、commit、日志中输出密钥、密码、`.env` / JSON 私钥内容。

---

## 1. 仓库与目录结构

| 路径 | 角色 | Git |
|------|------|-----|
| `tripqot_dev\` | 工作区根：脚本、说明、本地密钥、Android、Play 资产 | 根仓库 → `github` → `darkco0/tripqot-dev-docs`（默认 `main`） |
| `tripqot_dev\app\` | Web（Next.js）+ Amplify 源码 | **独立仓库** → CodeCommit；分支 `dev` / `prod`；`prod`→`main` 触发 Amplify |
| `tripqot_dev\tripqot-android\` | Android 应用源码 | 纳入**根仓库**（非独立 remote） |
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
| `app\.env.local` / `app\src\aws-exports.js` | `gen-config.ps1` 生成；**勿手改进 git** |

`keystore.properties` 常用键（只记键名）：`storeFile`、`storePassword`、`keyAlias`、`keyPassword`、`OPENAI_*`、`playServiceAccountJson`、`playTrack`。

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

## 6. Agent 检查清单（改完准备发布时）

1. [ ] 改动符合现有代码风格；未泄露密钥  
2. [ ] 已在仓库根目录 [`MODIFICATION_LOG.md`](MODIFICATION_LOG.md) **顶部**追加本次修改条目  
3. [ ] Android：已 bump `versionCode` / `versionName`  
4. [ ] 已 `bundleRelease` + `assembleRelease` 成功  
5. [ ] 已上传 Play（目标 track）并确认 Console 审核状态  
6. [ ] 需要时已更新 `tripqot.com/apk/tripqot.apk`  
7. [ ] 根仓库 / `app` 仓库按对应 remote 提交并 push（用户要求时）  
8. [ ] 向用户回报：版本号、Play 状态（審査中/已可下）、APK 链接、git commit  
