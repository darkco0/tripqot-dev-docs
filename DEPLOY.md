# 部署到 AWS（已配置，未执行）
源码在 **AWS CodeCommit `tripqot-app`**。Amplify App `tripqotApp`（d1igcrvx7q630j）连着这个仓库，**push 后自动构建**：
- `dev` 分支 → Amplify dev 分支 + 后端环境 dev
- `main` 分支 → 生产 app.tripqot.com + 后端环境 prod

构建（amplify.yml）：backend `amplifyPush --simple`（会用 CloudFormation 更新 AppSync/Lambda/DynamoDB/Cognito），frontend 用 i18n 脚本生成语言文件后 `yarn build`。
所以 **push 不只是部署前端，也可能改动后端资源（含 DB 表结构）**。

## 认证
仓库 `app/.git/config` 已设 `credential.helper = !aws codecommit credential-helper $@`，
用 `..\.env` 里的 IAM 凭证。脚本 `scripts\aws-env.ps1` 会把凭证载入当前会话，不打印。

## 脚本
- `scripts\deploy-dev.ps1`：检查当前分支为 dev、工作区干净 → `git push origin dev:dev`
- `scripts\deploy-prod.ps1`：**必须手动输入 `DEPLOY PROD` 才执行**；检查 prod 分支、显示待推送提交 → `git push origin prod:main`

## 推荐流程
1. 在 `dev` 开发并 `deploy-dev.ps1`，在 dev 站验证。
2. `git checkout prod; git merge dev`，**把 amplify/ 下 env 参数改回 prod**（见 DEV_PROD_DIFF.md）。
3. `deploy-prod.ps1`。

⚠ prod 是线上真实用户数据（User 约 6400 人）。不要在本地用 prod 配置做写操作测试。
⚠ 未安装 Amplify CLI；不需要 `amplify push`，用 git push 触发 Amplify 构建即可。

## GitHub 版本管理（darkco0/tripqot-app，私有）
- remote：`origin`=CodeCommit（部署用，Amplify 监听），`github`=GitHub（版本管理/备份）
- 日常：`git commit` → `scripts\push-github.ps1`（推 dev/prod 到 GitHub，不触发部署）
- 部署：仍用 `scripts\deploy-dev.ps1` / `deploy-prod.ps1`（推 CodeCommit）
- token 从 ..\.env 读入环境变量，经临时 credential helper 传给 git，不写入 .git/config 或 URL
