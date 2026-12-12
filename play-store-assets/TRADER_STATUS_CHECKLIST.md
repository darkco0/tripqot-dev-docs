# Play Console：个人 → 企业（事業者）设定清单

你打开的页面是 **アプリのコンテンツ → 事業者ステータス（Trader status）**。  
这与「开发者账号类型（个人 / 组织）」是两层不同设定。

> **当前状态（勿混淆）**
> - 账号 `tripqot.com` **已是組織アカウント（组织账号）** → **无「封闭测试 12 人×14 天」门槛**（本文中「个人账号 → 组织账号」的 D 节仅为历史参考）。
> - **当前应用 = `com.tripqot.apk`**（app id `4972766542848139214`）；旧包 `com.tripqot.app` 已下架退役。
> - 上产品版的前置 = Console「価格と配信 → 国と地域」选择国家/地区，与人数/时间无关。

官方说明：[事業者ステータスの申告](https://support.google.com/googleplay/android-developer/answer/17594752?hl=ja)

---

## A. 先分清两件事

| 项目 | 含义 | 能否在现有账号上改 |
|------|------|--------------------|
| **事業者ステータス**（你给的链接） | 向 EEA/UK 等声明你是「事業者」还是「非事業者」 | 可以随时在 Console 改 |
| **デベロッパーアカウント種別** | 注册时选的「個人」或「組織」 | 一般**不能**原地改成组织账号；组织账号需 D-U-N-S，通常要另开组织账号再迁移应用 |

若目标只是「正式商业发布、在商店显示企业/事业者信息」→ 先完成 **A 账户 + B 应用** 的事業者申告即可。  
若必须是 **组织开发者账号**（金融/医疗/VPN/政府等强制，或公司要以法人名义）→ 另走组织账号 + 应用转移流程。

---

## B. 账户级：申告为「事業者」

1. Play Console → **アカウントを管理** → **アカウントの詳細** → **あなたの情報**
2. 将账户级 trader status 设为 **事業者（Trader）**
3. 准备并核对：
   - 法定名称 / 商号（公开显示名可另设）
   - 实际营业地址（个人账号申告为事業者时，**地址会公开**）
   - 联系用邮箱、电话（需可验证）
   - Play 上展示的开发者邮箱 / 电话
   - 若已有 **D-U-N-S**，组织信息会用于展示；个人账号没有 DUNS 也能先以事業者申告，但地址电话会公开

---

## C. 应用级：`com.tripqot.app`（你打开的 trader-status 页）

路径：应用 → **モニタリングと改善** → **ポリシーとプログラム** → **アプリのコンテンツ** → **事業者ステータス**

需要完成大致这些步骤（以 Console 实际表单为准）：

1. 确认本应用也按 **事業者** 处理（与账户一致）
2. **自我认证**：承诺仅提供符合适用法律的商品/服务
3. 填写 **利用規約（Terms of Service）公开 URL**（https，可外网打开）
4. 提交 / 保存，直到该条目状态变为已完成（不再是「要対応」）

### tripqot 建议准备的材料

| 项目 | 说明 |
|------|------|
| 利用規約 URL | `https://tripqot.com/terms` |
| 隐私政策 URL | `https://tripqot.com/privacy` |
| 联系邮箱 | `contact@tripqot.com` |
| 联系电话 | 个人账号 + 事業者时，Play 上会展示电话（需可验证） |
| 公司法定信息 | 官网现示：株式会社tripqot / 〒151-0053 東京都渋谷区代々木1-25-5 BIZ SMART代々木512（与 Console / 支付资料保持一致） |

---

## D. 若还要「个人开发者账号 → 组织开发者账号」

1. 公司向 Dun & Bradstreet 申请免费 **D-U-N-S**
2. 新建 **組織** 类型 Play 开发者账号，完成身份验证
3. 在新旧账号都有权的前提下，用 Play 的 **アプリの転送** 把 `com.tripqot.app` 转到组织账号
4. 服务账号（`tripqot-app@argon-computer-334102.iam.gserviceaccount.com`）要在**新账号**的「API アクセス」里重新邀请并授权
5. 本地 `keystore.properties` 的 `playServiceAccountJson` 可继续用同一 JSON，只要新账号已授权该 SA

---

## E. 与发版的关系

- **Closed testing / alpha**：事業者申告未完成时，往往仍可测；但政策表单项为「要対応」时，**正式版 / 生产轨道** 可能被拦住。
- 上 **production（製品版）** 前建议：
  1. 账户 + 本应用 trader status 均为事業者且已完成
  2. 利用規約 URL 可打开
  3. 商店 listing、隐私政策、内容分级等其它「アプリのコンテンツ」项无红字
  4. 再把 AAB 推到 `production`（或先 `alpha`/`beta` 再晋升）

---

## F. 本地上传已配置（本仓库）

- SA JSON：`tripqot-android/keystore/argon-computer-334102-386517030dcb.json`
- SA 邮箱：`tripqot-app@argon-computer-334102.iam.gserviceaccount.com`
- `keystore.properties`：`playServiceAccountJson` 已指向上述文件；`playTrack=alpha`
- 上传脚本示例：`play-store-assets/upload_alpha_111.py`（1.1.1 / VC21）
- AAB 已本地编好：`tripqot-android/app/build/outputs/bundle/release/app-release.aab`

### 必须先做：给 SA 授权（当前上传报 403）

本地用新 SA 调 Play API 时出现：`The caller does not have permission`。请在 **新 Play 开发者账号** 完成：

1. Play Console → **設定 → API アクセス**
2. 关联 Google Cloud 项目 **`argon-computer-334102`**（若未关联）
3. 启用 **Google Play Android Developer API**（在该 GCP 项目中）
4. 邀请用户 / 服务账号：  
   `tripqot-app@argon-computer-334102.iam.gserviceaccount.com`
5. 权限至少包含：查看应用信息、管理测试轨道上的版本、发布到测试轨道（Closed testing / alpha）；若要上生产再加生产发布权限
6. 接受邀请生效后，在本机重跑：

```powershell
cd "…\tripqot_dev"
python .\play-store-assets\upload_alpha_111.py
```
