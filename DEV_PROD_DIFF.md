# dev vs prod 差异（CodeCommit tripqot-app）
- 本地分支：`dev` ← origin/dev，`prod` ← origin/main（Amplify 生产分支 main）
- dev 最新：d2665f2 2026-07-12 21:14 JST「レックスメンター」へのリンクを追加する
- main 最新：55ad4ab 2026-07-12 22:13 JST「マージ後のprod環境補正」
- main 比 dev 多 1 个提交，dev 没有 main 以外的提交 → **业务代码（src/ 等）完全一致**。
- `git diff --shortstat prod dev`：25 files, +52 / -28，全部在 `amplify/`：
  - `amplify/backend/function/*/function-parameters.json`（约 20 个）：layer 引用的 `env` 为 dev/prod。
  - `tripqotapplayerCommons/parameters.json` 与 CFN 模板：Layer 版本描述/时间戳不同。
  - `backend-config.json`：dev 多了 auth 社交登录参数声明（amazonAppId / facebookAppId / googleClientId），prod 没有。
  - `team-provider-info.json`：部署产物 s3Key 不同。
- 规律：合并 dev→main 后要做一次「prod環境補正」提交把这些 env 值改回 prod。合并时注意别把 dev 的值带进 prod。

## AWS 侧差异（非代码）
| 项目 | dev | prod |
|---|---|---|
| Amplify 分支 | dev（stage NONE，自动构建） | main（PRODUCTION，自动构建，app.tripqot.com） |
| 分支环境变量 | AMPLIFY_* + NEXT_PUBLIC_BASE_URL + USER_BRANCH + AMPLIFY_BACKEND_APP_ID | 仅 AMPLIFY_*（其余用 App 级变量） |
| Cognito | tripqot-app-userpool-dev | tripqot-app-userpool-prod |
| AppSync | tripqotapp-dev | tripqotapp-prod |
| DynamoDB | *-vsoysmfwz5fslmbbkvdjypsruq-dev | *-deoqa5dvnngljd6rdwag24x4zu-prod |
| 数据量 | TripPlan 214 / User 26 | TripPlan 5939 / User 6445 / NotificationFromApp 7332 |
| Lambda | *-dev | *-prod（另有 tripgpt、aiComment 等 AI 函数两边都有） |
