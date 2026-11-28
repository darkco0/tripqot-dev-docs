# 本地运行与部署手顺

> **Agent / 发版必遵：** 项目结构、密钥位置、Play 上架与 Git 推送流程见 [`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md)（Cursor 规则：`.cursor/rules/tripqot-project.mdc`）。

目录结构：
- `tripqot_dev\`：工具脚本、本地密钥（`.env`）、说明文档（本目录**不是**业务 git 仓库）
- `tripqot_dev\app\`：**git 仓库**（分支 `dev` / `prod`）。DB 不在本地，**直连 AWS 现有 DynamoDB（经 AppSync）**

## 前置
Node（已装 v24）、yarn 1.22、Python3（i18n 脚本用）、AWS CLI v2。

在仓库根目录放好 `tripqot_dev\.env`（见下方格式）。该文件**不要进 git**。

---

## `.env` 格式（`tripqot_dev\.env`）

路径必须是 **`tripqot_dev\.env`**（与 `app\` 同级），不是 `app\.env`。  
脚本用正则从整份文件里抽取字段，键名与引号格式需与下例一致。

```text
# AWS IAM（deploy / gen-config / CodeCommit credential-helper 用）
# 脚本解析："access_key": "..."  与  "secret_key": "..."
# region 写在这里便于人读；脚本里固定为 ap-northeast-1
AWS:
   "access_key": "AKIA................",
    "secret_key": "........................................",
    "region": "ap-northeast-1",
    "DistributionId": "E................"   # CloudFront，笔记用，脚本不读

	# Amplify 部署桶 ARN（笔记用，脚本不读）
	S3-product: arn:aws:s3:::amplify-tripqotapp-prod-xxxxx-deployment
	S3-dev: arn:aws:s3:::amplify-tripqotapp-dev-xxxxx-deployment

	# GitHub PAT（push-github.ps1 → GH_TOKEN）
	# 支持 github_pat_... 或 ghp_... / gho_... 等；写在同一行即可
	github:github_pat_................................
```

脚本实际读取：
| 用途 | 脚本 | 从 `.env` 取什么 |
|---|---|---|
| AWS CLI / CodeCommit | `aws-env.ps1`、`gen-config.ps1`、`deploy-*.ps1` | `"access_key"` / `"secret_key"` |
| 推 GitHub 备份 | `gh-env.ps1`、`push-github.ps1` | `github_pat_…` 或 `ghp_…` 等 token |

生成物（也不进 git）：
- `app\src\aws-exports.js` — `gen-config.ps1` 生成
- `app\.env.local` — `gen-config.ps1` 从 Amplify 环境变量拉取 `NEXT_PUBLIC_*`

---

## 本地跑前端

```powershell
cd "C:\Users\huang\Google ドライブ\tripqot_dev"
powershell -File scripts\gen-config.ps1 dev     # 生成 aws-exports.js + .env.local（指向 AWS dev）
cd app
yarn install --ignore-engines
$env:NODE_OPTIONS="--openssl-legacy-provider"    # Next 12 + Node≥17 需要
yarn dev                                          # http://localhost:3000
```

切到生产配置：`scripts\gen-config.ps1 prod`  
> ⚠⚠ **prod 配置 = 线上真实生产数据**（真实用户、帖子、通知）。在本地登录、发帖、点赞、评论都会写入生产 DB 并可能通知真实用户。只做只读确认，用完立刻 `gen-config.ps1 dev` 切回。

---

## 部署到手顺（AWS Amplify / CodeCommit）

认证：`app/.git` 用 CodeCommit credential-helper；凭证来自上层 `..\ .env`（经 `aws-env.ps1`）。  
push 会触发 Amplify 自动构建（前端 + `amplifyPush` 后端）。**未装 Amplify CLI 也可部署**，不要本地 `amplify push`。

### 目录约定（易错）
| 操作 | 目录 |
|---|---|
| `git checkout` / 改代码 / `git commit` | **`app\`** |
| 跑 `.\scripts\deploy-*.ps1` / `push-github.ps1` / `gen-config.ps1` | **`tripqot_dev\`**（上一层） |

外层 `tripqot_dev` 若也有 git，只有 `main`，**没有** `dev`/`prod`。分支在 `app` 里。

### A. 部署到 dev（验证站）
```powershell
cd "C:\Users\huang\Google ドライブ\tripqot_dev\app"
git checkout dev
# 改代码 → git add / commit（working tree 必须干净）
cd ..
.\scripts\deploy-dev.ps1
# → git push origin dev:dev（触发 Amplify dev）
```

### B. 部署到 prod（app.tripqot.com）
```powershell
cd "C:\Users\huang\Google ドライブ\tripqot_dev\app"
git checkout prod
# 方式 1：在 prod 上直接改并 commit
# 方式 2（推荐）：git merge dev 后，把 amplify/ 下 env 参数改回 prod（见 DEV_PROD_DIFF.md）
# working tree 必须干净
cd ..
.\scripts\deploy-prod.ps1
# 会列出待推 commits；提示时输入：DEPLOY PROD
# → git push origin prod:main（触发 Amplify 生产）
```

推荐顺序：先在 `dev` 开发并 `deploy-dev.ps1` 验证 → 合并到 `prod` 并做环境矫正 → `deploy-prod.ps1`。  
更细的说明见 `DEPLOY.md`、`DEV_PROD_DIFF.md`。

### C. 只备份到 GitHub（不触发 AWS 部署）
```powershell
cd "C:\Users\huang\Google ドライブ\tripqot_dev"
.\scripts\push-github.ps1    # 推 app 的 dev + prod 到 github remote
```

remote：`origin` = CodeCommit（部署），`github` = GitHub（版本管理）。token 经临时 credential helper 传入，不写进 `.git/config` 或 URL。

---

## 备注
- 建议把仓库移出 Google Drive 同步目录（`node_modules` 会拖慢同步），或在 Drive 里排除 `node_modules`。
- `db\`：各表 describe-table 定义（只读导出），未导出数据。GraphQL schema 在 `app\amplify\backend\api\*\schema.graphql`。


## 日常操作速查（2026-10-24 追加）

### 三边同步关系
- 本地 `tripqot_dev\app` 的 `origin` = AWS CodeCommit `tripqot-app`（本地 `dev` ↔ AWS `dev`，本地 `prod` ↔ AWS `main`）。
- 远程 `github` = https://github.com/darkco0/tripqot-app （私有，dev / prod 两个分支，默认 dev），只做版本管理，不触发部署。

### 切换 dev / prod 代码
```
cd "C:\Users\huang\Google ドライブ\tripqot_dev\app"
git checkout prod
..\scripts\gen-config.ps1 prod
```
- 切回开发版：`git checkout dev`，再运行 `..\scripts\gen-config.ps1 dev`。
- 切换前如有未提交改动，先 commit 或 `git stash`。
- prod 配置连的是线上真实数据库，本地登录、发帖、点赞都会写进生产环境。只看代码时可以不运行 gen-config，保持连 dev。

### 从 AWS 拉取最新代码
```
cd "C:\Users\huang\Google ドライブ\tripqot_dev\app"
git checkout dev
git pull origin dev

git checkout prod
git pull origin main
```
- 提示需要认证时，先在同一个 PowerShell 窗口运行 `..\scripts\aws-env.ps1`（从 `.env` 读取 AWS 凭证）。
- 拉取后同步到 GitHub：`..\scripts\push-github.ps1`。

### 推送部署到 AWS（在 tripqot_dev 目录运行）
- 开发环境：`.\scripts\deploy-dev.ps1`（推到 CodeCommit `dev`）
- 生产环境：`.\scripts\deploy-prod.ps1`（推到 CodeCommit `main`，需手动输入 `DEPLOY PROD`）
- Amplify 收到后自动构建，不只更新前端，Lambda、API、数据库表结构也会一起更新。
- 推到 GitHub 用 `.\scripts\push-github.ps1`，不会触发部署。

### 测试网址
- dev：https://dev.d1igcrvx7q630j.amplifyapp.com （Amplify 默认域名）
- prod：https://app.tripqot.com （自定义域名只绑定 main 分支）