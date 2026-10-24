# tripqot AWS 架构（账号 567096258360 / ap-northeast-1，2026-10-24 只读调查）
图：`aws_architecture.png` / `aws_architecture.svg`（源 `arch.dot`）

## 技术栈
Next.js 12 + React 17 + TypeScript，Chakra-UI、Recoil、SWR、i18next（en/ja/ko/zh/zh-CHT），aws-amplify v4。
后端是 Amplify Gen1（CLI 管理，CloudFormation）：Cognito + AppSync GraphQL + DynamoDB + Lambda（Node14 为主）+ S3 Storage。**没有 RDS**。

## 组件
- **Amplify Hosting** tripqotApp（WEB_DYNAMIC/SSR）：main→生产（app.tripqot.com），dev→开发；仓库 CodeCommit tripqot-app。
- **CodeCommit**：tripqot-app（本项目）、tripqot-docs、tripqot-lp、tripqot-operator。
- **Cognito**：userpool-prod / userpool-dev（PreSignUp Lambda 触发器），各自有 Identity Pool。
- **AppSync**：tripqotapp-prod / tripqotapp-dev（认证 Cognito User Pools）。
- **DynamoDB**（每环境 24 张表）：TripPlan、User、TripComment、BbsChannel/Topic/Post、ChatbotEvent、UnauthChatbotCount、NotificationFromApp/FromManagement、I18nData、InapproReport、UserRequest、WithdrawalRequest、UserPoint*、BingToken 等。定义见 `db/`。
- **Lambda**：约 45 个业务函数 ×2 环境（listPublishedTripPlans、getPublishedTripPlanForOgp、tripgpt、aiComment、translate、talkToChatbot、listSitemapProps、refreshPlanCache…）+ 层 tripqotapplayerCommons；另有一次性迁移函数（copyDb、addSearchStringToTripPlan…）。
- **S3**：用户文件 `…8104909-dev` / `…894353-prod`；Amplify 部署 bucket；LP 静态站 tripqot.com / www.tripqot.com / trippro.tripqot.com（CloudFront）；logs.tripqot.com；tqmaterial。
- **CloudFront / Route53**：tripqot.com zone；LP 静态站各自 CloudFront；Amplify 自定义改写规则转发到两个 CloudFront。
- **CloudWatch**：Lambda 日志、Synthetics（cw-syn-results）。CloudTrail 开启。
- 同账号还有**与 tripqot 无关**的资源：rss-trading-signals（aifx.online，Serverless Framework）、fx-h / fx-hiranaka、hiranaka-hd.com。

```mermaid
flowchart LR
  U[利用者] --> R53[Route53 tripqot.com]
  R53 --> AMP_P[Amplify main → app.tripqot.com]
  R53 --> LP[CloudFront+S3 LP: tripqot.com/www/trippro]
  DEV[本地 YOGA260 git dev/prod] -- git push --> CC[CodeCommit tripqot-app]
  CC -- main --> AMP_P
  CC -- dev --> AMP_D[Amplify dev]
  subgraph PROD
    AMP_P --> COG_P[Cognito prod] & API_P[AppSync prod] & S3_P[S3 prod]
    API_P --> L_P[Lambda *-prod] --> DDB_P[(DynamoDB *-prod)]
    API_P --> DDB_P
  end
  subgraph DEVENV[DEV]
    AMP_D --> COG_D[Cognito dev] & API_D[AppSync dev] & S3_D[S3 dev]
    API_D --> L_D[Lambda *-dev] --> DDB_D[(DynamoDB *-dev)]
    API_D --> DDB_D
  end
  DEV -. yarn dev .-> API_D
```
