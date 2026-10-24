# 本地运行
目录：`tripqot_dev\app`（git 仓库，分支 dev / prod）。DB 不在本地，**直连 AWS 现有 DynamoDB（经 AppSync）**。

## 前置
Node（已装 v24）、yarn 1.22、Python3（i18n 脚本用）、AWS CLI v2。

## 步骤
```powershell
cd "C:\Users\huang\Google ドライブ\tripqot_dev"
powershell -File scripts\gen-config.ps1 dev     # 生成 app\src\aws-exports.js 和 app\.env.local（指向 AWS dev）
cd app
yarn install --ignore-engines
$env:NODE_OPTIONS="--openssl-legacy-provider"    # Next 12 + Node≥17 需要
yarn dev                                          # http://localhost:3000
```
切到生产配置：`scripts\gen-config.ps1 prod`
> ⚠⚠ **prod 配置 = 线上真实生产数据**（真实用户、帖子、通知）。在本地登录、发帖、点赞、评论都会写入生产 DB 并可能通知真实用户。只做只读确认，用完立刻 `gen-config.ps1 dev` 切回。

`aws-exports.js`、`.env.local`、`..\.env` 都不会进 git。

## 备注
- 建议把仓库移出 Google Drive 同步目录（node_modules 数十万文件会让同步和安装极慢），或在 Drive 里排除 node_modules。
- `db\`：各表 describe-table 定义（只读导出），未导出数据。GraphQL schema 在 `app\amplify\backend\api\*\schema.graphql`。

## GitHub 版本管理（darkco0/tripqot-app，私有）
- remote：`origin`=CodeCommit（部署用，Amplify 监听），`github`=GitHub（版本管理/备份）
- 日常：`git commit` → `scripts\push-github.ps1`（推 dev/prod 到 GitHub，不触发部署）
- 部署：仍用 `scripts\deploy-dev.ps1` / `deploy-prod.ps1`（推 CodeCommit）
- token 从 ..\.env 读入环境变量，经临时 credential helper 传给 git，不写入 .git/config 或 URL
