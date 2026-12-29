# tripqot 修改日志

每次功能 / 修 bug / 发版后，在本文件**顶部**追加一条（新→旧）。  
Agent 改完并准备 commit / 发版时必须更新本文件。

## 2026-12-29 — iOS 2.0.6：Firebase（GA4）初期化を `TripqotApp.init()` へ集約 → App Store 製品版へ提审

- 版本：**iOS `MARKETING_VERSION 2.0.6` / `build`（CI `GITHUB_RUN_NUMBER`）**。
- 范围：iOS のみ（Android・Web・バックエンドは変更なし）。
- 现象：GA4（资源 ID `406895302`）で iPhone（iOS 端）からのデータが確認できない、との診断報告。
- 内容：診断報告の指摘に従い、Firebase の初期化をアプリデリゲートから**アプリ起動時の `init()`** へ移して一箇所に集約。
  - [`TripqotApp.swift`](tripqot-ios/App/TripqotApp.swift)：`import FirebaseCore` を追加し、`init()` の先頭で `FirebaseApp.configure()` を実行（`configureAmplify()` の直前）。
  - [`AppDelegate.swift`](tripqot-ios/App/AppDelegate.swift)：重複初期化を避けるため `FirebaseApp.configure()` と `import FirebaseCore` を削除（APNs 登録のみ残す）。
- 備考：調査の結果、`FirebaseApp.configure()` は commit `6bbbbd2`（2026-12-13「feat(firebase): integrate Firebase Analytics on Android and iOS」）以降 `AppDelegate.swift` に実装済みで、製品版 **2.0.5（build 83）にも含まれていた**。本変更は「初期化箇所を `App.init()` へ集約する」もので、機能的には等価。もし GA4 に iOS データが出ない場合は、GA4 資源 `406895302` と Firebase プロジェクト `tripqotcom` の関連付け／iOS データストリームの有無／端末にインストールされたアプリ版（2.0.5 以上か）／データ反映の遅延（24–48h）も併せて確認する。
- 验证：GitHub Actions `ios-release`（`xcode-27`）の `build` でコンパイル検証（run #85 成功）。続けて `deploy_testflight` で **build 85** を App Store Connect へアップロード（`processingState=VALID`、`preReleaseVersion=2.0.6`）。
- 发布：App Store Connect API（`tripqot-ios/_credentials/AuthKey_USVDRDVW3F.p8`）で **`appStoreVersion 2.0.6`**（id `7cf41b2d-…`、`releaseType=AFTER_APPROVAL`）を作成 → build 85 を挂载 → 6 言語（ja/en-US/zh-Hans/zh-Hant/ko/es-ES）の whatsNew を書込み → `reviewSubmissions` で審査提出（reviewSubmission `9a75ac71-…`）。
- 结果：**`WAITING_FOR_REVIEW`**（提出 2026-12-29 JST）。直前製品版 **2.0.5（build 83）= `READY_FOR_SALE`**（2026-12-27 提审分が承認・公開済み）。審査通過後は**自動で App Store に公開**。

## 2026-12-27 — iOS/Android 2.0.5 を製品版として发布（Play production へ提升／App Store 審査へ提出）

- 版本：**Android `versionCode 37` / `versionName 2.0.5`**、**iOS `MARKETING_VERSION 2.0.5` / `build 83`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（App Store / Google Play の发布操作。ソース変更なし）。
- 内容：ユーザー指示「確認済み、最新版を iOS・Android の製品ストアページへ发布」に従い、2.0.5 を製品版へ发布。
  - **Android**：Play Developer API で [`publish_production_205_vc37.py`](play-store-assets/publish_production_205_vc37.py) を実行し、`versionCode 37` の AAB を **production 轨道へ提升**（`status=completed`、releaseNotes ja-JP / en-US）。
  - **iOS**：App Store Connect API（`tripqot-ios/_credentials/AuthKey_USVDRDVW3F.p8`）で `appStoreVersion 2.0.5`（id `2d05d8d4-…`、`releaseType=AFTER_APPROVAL`）を作成 → build 83 を挂载 → 6 言語（ja/en-US/zh-Hans/zh-Hant/ko/es-ES）の whatsNew を書込み → `reviewSubmissions` で審査提出。
- 结果：**Android production `status=completed`**（審査不要で順次配信）。**iOS `WAITING_FOR_REVIEW`**（提出 2026-12-27 13:58 JST / reviewSubmission `f6304273-…`）。審査通過後は**自動で App Store に公開**。
- 備考：Android は同一 `versionCode 37` を alpha（closed testing）で先に `completed` 済み。iOS の直前製品版は 2.0.4（`READY_FOR_SALE`）。

## 2026-12-27 — iOS/Android 2.0.5：未ログイン時はログイン画面を最初に表示／ログイン画面に言語選択（既定は英語）を追加 → testflight/closetest へ配信（その後、上記エントリで製品版へ发布済み）

- 版本：**Android `versionCode 37` / `versionName 2.0.5`**、**iOS `MARKETING_VERSION 2.0.5` / `build`（CI `GITHUB_RUN_NUMBER`）**。
- 范围：iOS + Android（Web・バックエンドのソース変更なし）。
- 目的：
  1. 未ログイン状態で起動した際、主画面（ホーム）ではなく**ログイン画面を最初に表示**する。
  2. ログイン画面に**言語選択**を追加（**既定は英語**）。ログイン画面自体も多言語対応。
  3. ログイン成功後、ログイン画面で選んだ言語を**ユーザー設定（端末保存の `app_language`）へ自動同期**する。
- 内容：
  1. **未ログイン時はログイン画面のみ表示**：iOS [`RootView.swift`](tripqot-ios/App/RootView.swift) / Android [`MainActivity.kt`](tripqot-android/app/src/main/java/com/tripqot/app/MainActivity.kt)。未認証時は上部バー・下部タブを出さずログイン画面のみを描画。認証状態の判定完了までは待機表示（`authChecked`）を出し、ログイン済みユーザーにログイン画面が一瞬見えるちらつきを防止（[`AppState.swift`](tripqot-ios/Core/State/AppState.swift) / [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt)）。
  2. **ログイン画面に言語選択（既定は英語）**：iOS [`AccountView.swift`](tripqot-ios/Features/Account/AccountView.swift) + [`SettingsViews.swift`](tripqot-ios/Features/Settings/SettingsViews.swift)（`LanguageChipsView` を設定画面と共用）、Android [`AuthScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AuthScreen.kt) + [`SettingsScreens.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/SettingsScreens.kt)（`LanguageChips` を共用）。端末未保存時の既定言語を `ja` → `en` に変更。
  3. **ログイン後に言語を同期**：iOS `AppState.syncAppLanguageOnLogin()` / Android `AppViewModel.syncAppLanguageOnLogin()` を追加。`signIn` と新規登録直後の自動ログインで、選択中の言語を端末設定（`app_language`）へ確定保存する。
  4. **パスワード保存プロンプトの維持（Android）**：ログイン画面からログインするとホームへ切り替わるため、`offerSavePassword` を [`MainActivity.kt`](tripqot-android/app/src/main/java/com/tripqot/app/MainActivity.kt) へ移し、画面遷移に依存せず実行するようにした。
- 验证：Android `:app:bundleRelease` + `:app:assembleRelease` **BUILD SUCCESSFUL**（`aapt dump badging` で versionCode 37 / versionName 2.0.5 を確認）。iOS は GitHub Actions `ios-release`（`xcode-27`）の `build` でコンパイル検証。
- 发布（ユーザー指示「testflight と closetest へ发布し、git を push」）：
  - **Android**：`versionCode 37` の AAB を Play Developer API で **alpha（closed testing）轨道へのみアップロード**（`status=completed`、`play-store-assets/upload_alpha_205_vc37.py`）。**production へは未发布**。
  - **iOS**：`workflow_dispatch`（`task=testflight`）で **TestFlight** へ配信。**App Store 審査へは未提出**。
  - **Git**：根仓库を `github`（`tripqot-dev-docs`）へ push。

## 2026-12-21 — Web(app.tripqot.com)：页脚の所在地を正しい住所（代々木1-25-5）に修正 → 製品環境へデプロイ済み

- 版本：変更なし（Web ソースのみ。`app/` は独立リポジトリ、CodeCommit `tripqot-app` → Amplify）
- 范围：Web（`app/`。Android・iOS・バックエンドは変更なし）
- 现象：app.tripqot.com の页脚に旧住所「〒152-0002 東京都渋谷区渋谷2-19-15 宮益坂ビルディング609」が残り、tripqot.com の「〒151-0053 東京都渋谷区代々木1-25-5 BIZ SMART代々木512」と不一致（郵便番号も旧）だった。
- 内容：[`footer.tsx`](app/src/components/footer.tsx) の住所 3 行を「〒151-0053／東京都渋谷区代々木1-25-5／BIZ SMART代々木512」に修正し、tripqot.com と統一。
- 验证：文言のみの変更。`app` 内に旧住所の残存が無いことを grep で確認。
- 部署：`app` リポジトリ `prod` → `origin/main`（CodeCommit `tripqot-app`、commit `0e5cbfd`）を push し Amplify の本番ビルドを触发。GitHub ミラー（`github/main`）にも同期済み。

## 2026-12-21 — iOS 2.0.4 を製品版として App Store 審査へ提出（build 80、審査通過後に自動リリース）

- 版本：iOS `MARKETING_VERSION 2.0.4` / `build 80`（CI `GITHUB_RUN_NUMBER`）
- 范围：iOS（App Store 提审；ソース変更なし）
- 内容：ユーザー指示「将 testflight 最新版本发布成产品版本」に従い、最新の TestFlight ビルド **2.0.4 (build 80)** を App Store 製品版として審査提出。
  - App Store Connect API（`tripqot-ios/_credentials/AuthKey_USVDRDVW3F.p8`）で程序化：`appStoreVersion 2.0.4` 作成（id `e60f9319-…`、`releaseType=AFTER_APPROVAL`）→ build 80 を挂载 → 6 言語（ja/en-US/zh-Hans/zh-Hant/ko/es-ES）の「今回の新機能（whatsNew）」を書込み → `reviewSubmissions` API で審査提出。
- 結果：バージョン状態 **WAITING_FOR_REVIEW**（提出 2026-12-21 20:11 JST / reviewSubmission `6864a26e-…`）。審査通過後は**自動で App Store に公開**。
- 備考：提出時点で審査中の旧バージョンは無し（直前の製品版は 2.0.2 = `READY_FOR_SALE`）のため、キャンセル操作は不要だった。

## 2026-12-20 — iOS/Android 2.0.4：旅程詳細から戻った際のスクロール位置復元を「いいねした旅程／コメントした旅程」にも拡張 → TestFlight・閉鎖テストのみ（製品版へは未发布）

- 版本：**Android `versionCode 36` / `versionName 2.0.4`**、**iOS `MARKETING_VERSION 2.0.4` / `build 80`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（Web・バックエンドのソース変更なし）。
- 目的：2.0.3 でホーム旅程一覧に導入した「旅程詳細から戻った時のスクロール位置復元」を、アカウント画面から開く **「いいねした旅程」「コメントした旅程」** の一覧にも同様に適用する。
- 内容：
  1. **iOS**：[`AppState.swift`](tripqot-ios/Core/State/AppState.swift) に `likedPlansScrollIndex` / `restoreLikedPlansScroll` / `restoreLikedPlansTargetIndex`（コメント側も同様）を追加。`navigate()` で「いいね/コメント一覧から他画面へ進む瞬間」に位置をスナップショットし、`selectTab()` でクリア。[`MyPlansViews.swift`](tripqot-ios/Features/Trips/MyPlansViews.swift) の `LikedPlansView` / `CommentedPlansView` を `ScrollViewReader` 化し、カード表示時に位置を保存、戻った時に一覧が載るまで最大 20×50ms 待ってから復元。
  2. **Android**：[`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) に同様の状態・`saveLikedPlansScroll` / `clearLikedPlansScrollRestore`（コメント側も同様）を追加し、`navigate()` / `selectTab()` で処理。[`MyPlansScreens.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/MyPlansScreens.kt) の `LikedPlansScreen` / `CommentedPlansScreen` に `rememberLazyListState` を導入し、`snapshotFlow` で先頭位置を保存、戻った時に復元（ホームと同じ実装）。
- 验证：Android `:app:bundleRelease` + `:app:assembleRelease` **BUILD SUCCESSFUL**（`aapt dump badging` で versionCode 36 / versionName 2.0.4 を確認）。iOS は GitHub Actions `ios-release` run `80`（`xcode-27`）で `build` → `deploy_testflight`。
- 发布（用户指示「依然只发布到测试，不发布到产品」）：
  - **Android**：`versionCode 36` の AAB を Play Developer API で **alpha（closed testing）轨道へのみアップロード**（`status=completed`、`play-store-assets/upload_alpha_204_vc36.py`）。**production へは未发布**。
  - **iOS**：`workflow_dispatch`（`task=testflight`）で **TestFlight build 80** を配信。**App Store 審査へは未提出**。

## 2026-12-20 — iOS/Android 2.0.3：お知らせ確認後に通知ベルの未読赤点が再表示される不具合を修正／旅程詳細から戻った際に一覧のスクロール位置を復元 → TestFlight・閉鎖テストのみ（製品版へは未发布）

- 版本：**Android `versionCode 35` / `versionName 2.0.3`**、**iOS `MARKETING_VERSION 2.0.3` / `build 78`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（Web・バックエンドのソース変更なし）。
- 现象：
  1. お知らせを確認（既読）した後も、しばらくすると通知ベルの赤い点（未読バッジ）が再び表示される。
  2. 旅程一覧から旅程詳細を開いて戻ると、直前の位置ではなく一覧の先頭へ戻ってしまい、毎回スクロールし直す必要がある。
- 原因：
  1. **未読判定と既読書込みの取得元が不一致**。判定は「最新1件（`limit=1`）の `notifiedOn`」を基準にする一方、既読書込みは「20件取得後に無効通知を除いた一覧の先頭」を使っていたため、両者の時刻が食い違い得た。加えて Android では `loadNotifications()` 完了前に `markNotificationsRead()` が走ると一覧が未取得のままサーバへ書込まずに終わり、古い `checkedLastNoticeOn` が残って赤点が復活していた。
  2. **スクロール位置復元の条件 `homeOrderEpoch == 0` が恒久的に成立しない**。並び替えタブを一度でも切り替えると `homeOrderEpoch` が +1 され 0 に戻らないため、復元処理が永久にスキップされていた。
- 内容：
  1. **既読書込みを判定と同源化**：iOS [`AppState+BbsSettings.swift`](tripqot-ios/Core/State/AppState+BbsSettings.swift) / Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) の `markNotificationsRead()` を、自身で `listNotificationsFromApp(limit = 1)` を取得し「現在値／最新1件／一覧先頭」の最大値を書込むよう変更（一覧状態に依存せず、古い値で後退しない）。iOS [`NotificationsView.swift`](tripqot-ios/Features/Notifications/NotificationsView.swift) は「先に既読化 → 一覧読込」の順に変更。
  2. **復元用の専用フラグを導入**：iOS [`AppState.swift`](tripqot-ios/Core/State/AppState.swift) / Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) に `restoreHomeScroll` とスナップショット値（`restoreHomeTargetIndex` / `restoreHomeTargetOffset`）を追加。ホームから他画面へ `navigate()` する瞬間に位置を控え、戻ったら [`HomeView.swift`](tripqot-ios/Features/Home/HomeView.swift) / [`HomeScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/HomeScreen.kt) で一覧が載るまで最大 20×50ms 待ってから復元。`selectTab()` / `setPlansOrder()` では復元しない。
- 验证：Android `:app:bundleRelease` + `:app:assembleRelease` **BUILD SUCCESSFUL**（`aapt dump badging` で versionCode 35 / versionName 2.0.3 を確認）。iOS は GitHub Actions `ios-release` run `78`（`xcode-27`）で `build` → `deploy_testflight`。
- 发布（用户指示「今回の版本升级后は製品版へ push しない。TestFlight と閉鎖テストのみ維持」）：
  - **Android**：`versionCode 35` の AAB を Play Developer API で **alpha（closed testing）轨道へのみアップロード**（`status=completed`、`play-store-assets/upload_alpha_203_vc35.py`）。**production へは未发布**。
  - **iOS**：`workflow_dispatch`（`task=testflight`）で **TestFlight build 78** を配信。**App Store 審査へは未提出**。

## 2026-12-20 — iOS/Android 2.0.2：ログイン画面のユーザー名に半角英数字・メール不可を明記／失敗時は具体的なエラーを表示 → 両端を製品版へ发布

- 版本：**Android `versionCode 34` / `versionName 2.0.2`**、**iOS `MARKETING_VERSION 2.0.2` / `build 76`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（Web・バックエンドのソース変更なし）。
- 现象：
  1. ログイン画面のユーザー名欄に何を入れるべきか分からず、日本語（「エミリ」）やメールアドレスを入力してしまう。パスワードのヒントはあるのにユーザー名の説明がなかった。
  2. 認証に失敗した際、原因が分からない一律の「処理に失敗しました。時間をおいて再度お試しください」（Android は「処理に失敗しました」）しか表示されず、切り分けができない。
- 内容：
  1. **ユーザー名欄のヒント追加**：`signin_username_hint`（6言語）を新設し、ユーザー名欄の直下に「半角英数字で入力（メールアドレス不可）」を明示。iOS [`AccountView.swift`](tripqot-ios/Features/Account/AccountView.swift) / [`I18n.swift`](tripqot-ios/Core/UI/I18n.swift)、Android [`AuthScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AuthScreen.kt) / [`I18n.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/I18n.kt)。
  2. **具体的なエラー表示**：iOS [`AppState.swift`](tripqot-ios/Core/State/AppState.swift) の `friendlyAuthError` に `authErrorDetail` を追加し、既知のキーワードに当てはまらない場合でも実際のエラー内容（Cognito メッセージ等）を表示。`authErrorBlob` に enum ケース名（`notAuthorized` 等）を含め照合精度を向上。Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) のフォールバックも例外チェーンから最も具体的なメッセージを取り出すよう変更。
- 验证：Android `:app:bundleRelease` + `:app:assembleRelease` **BUILD SUCCESSFUL**（`aapt dump badging` で versionCode 34 / versionName 2.0.2 を確認）。iOS は GitHub Actions `ios-release` run `50603609957`（`xcode-27`）で `build` 绿 → `deploy_testflight` 成功（build 76）。
- 发布（用户指示「直接发布产品」）：
  - **Android**：`versionCode 34` の AAB を Play Developer API で **production 轨道へ直接发布**（`status=completed`、`play-store-assets/publish_production_202_vc34.py`）。
  - **iOS**：在審中の 2.0.1 提审をキャンセル（→ `DEVELOPER_REJECTED`）し、同バージョンを **2.0.2** に改名 → TestFlight **build 76** を挂载 → `reviewSubmissions` API で App Store 审核を提出（`WAITING_FOR_REVIEW`、`releaseType=AFTER_APPROVAL`）。
  - **网站 APK**：`play-store-assets/version.json` を `vc34 / 2.0.2` に更新し、APK を S3（tripqot.com / www）へ上传、CloudFront を失效。

## 2026-12-20 — iOS/Android 2.0.1：掲示板の運営チャンネルで AI 切替を非表示／メイン投稿削除後にチャンネル一覧へ戻る → 両端を製品版へ发布

- 版本：**Android `versionCode 33` / `versionName 2.0.1`**、**iOS `MARKETING_VERSION 2.0.1` / `build 74`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（Web・バックエンドのソース変更なし。告知の全ユーザ配信修正は別途 `app` リポジトリで対応済み）。
- 目的：お知らせ（announce）・機能要望（request）などの運営チャンネルで AI アシスタントの切替が表示されていた。またメイン投稿を削除してもその場に留まり、サーバ側でトピックごと削除された後も残っていた。
- 内容：
  1. **運営チャンネルで AI 切替を非表示**：iOS [`AppState+BbsSettings.swift`](tripqot-ios/Core/State/AppState+BbsSettings.swift) / [`BbsViews.swift`](tripqot-ios/Features/Bbs/BbsViews.swift)、Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) / [`BbsScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/BbsScreen.kt)。Web の `isAdminChannel` と同条件で切替を隠し、`askAI=false` を強制。
  2. **メイン投稿削除後はチャンネル一覧へ戻る**：トピックと返信がサーバ側で削除されるため、削除後に一覧画面へ遷移するよう変更。
- 验证：Android `:app:bundleRelease` + `:app:assembleRelease` **BUILD SUCCESSFUL**（`aapt dump badging` で versionCode 33 / versionName 2.0.1 を確認）。iOS は GitHub Actions `ios-release` run `50585141175`（`xcode-27`）で `build` 绿 → `deploy_testflight` 成功。
- 发布（用户指示「直接发布产品」）：
  - **Android**：`versionCode 33` の AAB を Play Developer API で **production 轨道へ直接发布**（`status=completed`、`play-store-assets/publish_production_201_vc33.py`）。
  - **iOS**：TestFlight **build 74** を `2.0.1` バージョンに挂载し、`reviewSubmissions` API で App Store 审核を提出（`WAITING_FOR_REVIEW`、`releaseType=AFTER_APPROVAL`）。
  - **网站 APK**：`play-store-assets/version.json` を `vc33 / 2.0.1` に更新し、APK を S3（tripqot.com / www）へ上传、CloudFront を失效。

## 2026-12-19 — iOS CI ランサーを Xcode 27（iOS 27 SDK）へ更新（Apple の 2027-04 要件先取り）

- 范围：CI（`.github/workflows/ios-release.yml`）＋ 関連ドキュメント。アプリのソースは変更なし。
- 背景：Apple は **2027 年 4 月以降**、App Store Connect へのアップロードに **iOS 27 SDK / Xcode 27 以上**でのビルドを必須化（現行の iOS 26 SDK は 2027-04 まで有効）。これを先取りし、次回 TestFlight から新 SDK でビルドする。
- 内容：`ios-release.yml` の 3 ジョブ（`build` / `deploy_testflight` / `deliver_metadata`）の `runs-on` を **`macos-26` → `xcode-27`** に変更（GitHub Actions の Xcode 27 イメージは 2026-10-15 GA、macOS 27 ベース、**arm64 のみ**）。
- 更新ドキュメント：[`RELEASE_SOP.md`](RELEASE_SOP.md)（§1、§1.3、§5）、[`IOS_DEV_ENV_AND_PROCEDURE.md`](IOS_DEV_ENV_AND_PROCEDURE.md)（§3.3、§4、§8）、[`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md)（§6）。
- 注意：Xcode 27 SDK 初回ビルドは破壊的変更を含む（UIScene ライフサイクル必須化・Liquid Glass opt-out 廃止・起動スプラッシュキー）ため、次回の TestFlight ビルドで実機確認を行う。
- 验证：push で `build`（unsigned compile check）が `xcode-27` 上で走ることを確認する。

## 2026-12-19 — iOS/Android：旅程詳細画面の未翻訳ボタン/ラベルを6言語化 → 両端を製品版へ发布

- 版本：**Android `versionCode 32` / `versionName 2.0`**、**iOS `MARKETING_VERSION 2.0` / `build 71`**（CI `GITHUB_RUN_NUMBER`）。
- 范围：iOS + Android（Web・バックエンドは変更なし）。
- 现象：旅程詳細画面で「Googleマップで開く / 原文表示 / 写真(n) / いいね解除 / 共有 / 引用 / 出力 / 旅程 / n日目 / 地図で開く / 交通手段（電車 等）」などがハードコード日本語のまま未翻訳だった。
- 内容：
  1. **i18n キー追加（約70キー・6言語）**：`plan_*` / `transport_*` を iOS [`I18n.swift`](tripqot-ios/Core/UI/I18n.swift) と Android [`I18n.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/I18n.kt) に追加。
  2. **画面の文言を `t()` 化**：iOS [`TripDetailView.swift`](tripqot-ios/Features/Trips/TripDetailView.swift) / [`TripRouteOverviewMap.swift`](tripqot-ios/Core/UI/TripRouteOverviewMap.swift) / [`AppComponents.swift`](tripqot-ios/Core/UI/AppComponents.swift)（`transportationLabel` を `@MainActor` 化）、Android [`TripDetailScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/TripDetailScreen.kt) / [`TripRouteOverviewMap.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/TripRouteOverviewMap.kt) / [`TripEditScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/TripEditScreen.kt) / [`Components.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/Components.kt)（Composable 版 `transportationLabelLocalized` 追加）。
- 验证：Android `:app:compileReleaseKotlin` 通过；iOS 由 GitHub Actions `ios-release`（run 70/71）编译并上传 TestFlight。
- 发布（用户指示「跳过测试环节」）：
  - **Android**：`versionCode 31→32`，`bundleRelease`+`assembleRelease` 后经 Play Developer API **直接发布到 production 轨道**（`status=completed`，`play-store-assets/publish_production_200_vc32.py`）。
  - **iOS**：TestFlight **build 71**（含修复）挂载到 2.0 版本；取消原 build 69 的在审提交（reviewSubmission `afd9b5cf-…` 取消 → 版本 `DEVELOPER_REJECTED`），重新提交为 **WAITING_FOR_REVIEW**（reviewSubmission `0bd61d89-…`，`releaseType=AFTER_APPROVAL`）。

## 2026-12-19 — iOS 2.0 正式提审 App Store（build 69、审核通过后自动上线）

- 版本：iOS `MARKETING_VERSION 2.0` / `build 69`（CI `GITHUB_RUN_NUMBER`）
- 范围：iOS（App Store 提审；源码无改动）
- 内容：将最新 TestFlight 构建 **2.0 (build 69)** 创建为 App Store 产品版本并提交审核。
  - 通过 App Store Connect API（`tripqot-ios/_credentials/AuthKey_USVDRDVW3F.p8`）程序化完成：创建 `appStoreVersion 2.0`（id `254eb799-…`）→ 挂载 build 69 → 写入 6 语言（ja/en-US/zh-Hans/zh-Hant/ko/es-ES）「这次的新功能」→ 用 `reviewSubmissions` API 提交审核。
  - `releaseType = AFTER_APPROVAL`（审核通过后**自动上线**）。
- 结果：版本状态 **WAITING_FOR_REVIEW**（提交时间 2026-12-19 11:26 JST / reviewSubmission `afd9b5cf-…`）。
- 备注：既有文档记载「提审无法由 CI/API 完成」已过时——旧 `appStoreVersionSubmissions` 端点现仅允许 DELETE；改用新 `reviewSubmissions` API（create → add item → submitted=true）可程序化提交审核。

## 2026-12-19 — Web(app.tripqot.com)：モバイルブラウザ向けアプリダウンロード誘導モーダルを追加

- 版本：変更なし（Web ソースのみ。`app/` は独立リポジトリ、CodeCommit `tripqot-app` → Amplify）
- 范围：Web（`app/`。Android・iOS・バックエンドは変更なし）
- 目的：app.tripqot.com をスマホのブラウザで開いたユーザーを、ネイティブアプリへ誘導して利用率を高める。
- 内容：
  1. **誘導モーダル新規追加**：[`app-download-prompt.tsx`](app/src/components/app-download-prompt.tsx)。
     - `react-device-detect` の `isMobile` が真のときだけ表示（PC では出さない）。
     - iOS は App Store、Android は Google Play のボタンを表示。判別不能なモバイルは両方表示。
     - 「ブラウザで続ける」または閉じるで、`localStorage` に 7 日間記憶（一定期間内に一度だけ表示）。
     - 文言は `useFixT()` 経由で i18n 対応。
  2. **全ページ共通で読み込み**：[`_app.tsx`](app/src/pages/_app.tsx) の `<Footer />` 直後に `<AppDownloadPrompt />` をマウント。
  3. **文言追加**：[`i18n.yaml`](app/public/locales/i18n.yaml) にトップレベル `appdl`（title / description / appstore / googleplay / later、ja・en・zh・zh-CHT・ko）を追加。Amplify ビルドで `translations.json` に展開。
- 验证：`i18n.yaml` を `yaml.safe_load` で解析確認（トップレベル 53 キー、`appdl` 構造正常）。ビルドは Amplify クラウドで実施。
- 部署：`prod` → `git push origin prod:main`（commit 9433239、Amplify job 160）→ app.tripqot.com。GitHub バックアップ（`github/main`）にも同期。

## 2026-12-19 — Android / iOS 2.0：6 か国語ローカライズ・旅程 AI 翻訳・写真ピンチズーム・お知らせ/要望の掲示板同期

- 版本：**Android `versionCode 31` / `versionName 2.0`**、**iOS `MARKETING_VERSION 2.0`**（`CURRENT_PROJECT_VERSION` は CI 自增）。跨端大版本，目标为 closed testing / TestFlight。
- 范围：Android + iOS（Web・バックエンドは変更なし。既存の `getTranslatedTripPlan` Lambda を利用）。
- 内容：
  1. **写真拡大のピンチ(2 本指)ズーム**：拡大表示で双指外扩/捏合による拡大縮小と拡大中のドラッグ移動に対応（ダブルタップ拡大と併用）。Android `Components.kt` / iOS `AppComponents.swift`。
  2. **6 か国語ローカライズ**：`ja/en/zh-CN/zh-TW/ko/es`。設定の言語切替に追従して固定文言（メニュー・タブ・設定・共通ボタン）が切り替わる。文言は機械翻訳ではなく言語ごとの言い回しで用意。
     - Android：`ui/I18n.kt`（`LocalAppLanguage` + `t()`）、`MainActivity.kt` の `CompositionLocalProvider`。
     - iOS：`Core/UI/I18n.swift`（`I18n` + グローバル `t()`、`AppState.shared.appLanguage` を参照）。
     - 今回追加：共通ボタン（前へ/次へ/OK/キャンセル/閉じる 等）、個人ページ（`AuthScreen.kt` / `AccountView.swift`）、通知（`NotificationsScreen.kt` / `NotificationsView.swift`）、共通部品（`Components.kt` / `AppComponents.swift`：画像プレースホルダ・読み込み中・旅程カード・写真枚数・旅費/人 等）。
  3. **旅程の自動 AI 翻訳**：言語設定に合わせてバックグラウンドで旅程を AI 翻訳して表示。翻訳結果は言語ごとにローカルキャッシュし、次回以降はキャッシュを読込。原文が設定言語と一致する場合は翻訳をスキップ（`AppState+Detail.swift` / `TripLocalCache.swift` / `AppViewModel.kt`）。
  4. **運営からの知らせ / 機能要望の掲示板同期**：個人設定の「運営からの知らせ」は掲示板 `announce` 板（admin のみ投稿）を読み込み。「機能の要望」の投稿は匿名で掲示板 `request`（機能要望、改善）板へ投稿（`AppState+BbsSettings.swift` / `SettingsViews.swift` / `BbsScreen.kt`）。
- 验证：Android `.\gradlew.bat :app:compileDebugKotlin` **BUILD SUCCESSFUL**。iOS はローカルに swift 系ツールが無いため、GitHub Actions（`macos-26`）の `build` で検証。
- 备注：エラーメッセージ等の動的文言（`AppViewModel.kt`）および AI 相談画面等の一部サブ画面、交通手段ラベルは本回のローカライズ対象外。

## 2026-12-17 — iOS：アカウント画面の旅程リストが右にずれる（中央寄せされない）問題を修正

- 版本：変更なし（iOS `MARKETING_VERSION 1.0.5` のまま。ソースのみ。CI `build` 番号で判別）
- 范围：iOS
- 现象：「アカウント」画面で旅程リストなど縦コンテンツが右にずれ、左右の余白が非対称（中央寄せされない）。
- 原因：[`AccountView.swift`](tripqot-ios/Features/Account/AccountView.swift) の `AccountProfileContent` /
  `AccountSignInContent` で `GeometryReader` を外枠に使い、`VStack` に `.frame(width: geo.size.width)` を
  掛けていたため、内容幅が親と一致せず横位置がずれていた（`f3c7c64` で導入）。
- 内容：両コンテンツの外枠 `GeometryReader` を削除し、`VStack` を
  `.frame(maxWidth: .infinity, alignment: .leading)` に変更。挙動が正しい
  [`UserPageView.swift`](tripqot-ios/Features/UserPage/UserPageView.swift) と同じ構成（`ScrollView` +
  `maxWidth` 全幅・中央寄せ）に統一。
- 验证：iOS シミュレータにて「アカウント」画面の旅程リストが中央寄せ・左右余白均等になることを確認。

## 2026-12-17 — iOS：写真拡大表示の「×」ボタンのタップ領域が狭く閉じられない問題を修正

- 版本：変更なし（iOS `MARKETING_VERSION 1.0.5` のまま。ソースのみ。CI `build` 番号で判別。TestFlight 再配信）
- 范围：iOS
- 现象：旅程詳細で写真を開いた拡大表示（`EnlargePhotosView`）で、左上の「×」ボタンが
  アイコンサイズ（約 13pt）しかタップ領域がなく、押しにくく／押せず、拡大表示を閉じられない。
- 内容：[`AppComponents.swift`](tripqot-ios/Core/UI/AppComponents.swift) の閉じるボタンに
  44×44pt の `frame` と `contentShape(Rectangle())` を付与し、iOS HIG 推奨の最小タップ領域を確保。
  あわせてアイコンを `xmark`（20pt / semibold）に調整し、`buttonStyle(.plain)` を付与。
- 验证：CI `deploy_testflight` でアップロードした TestFlight ビルドにて、左上「×」で確実に閉じられることを確認。

## 2026-12-16 — iOS：App Store 審査提出用の操作録画（登録 / 退会 / 通報 / 屏蔽）を GitHub Actions で自動生成

- 版本：変更なし（iOS 1.0.5 のまま。ソースのみ）
- 范围：iOS（CI / UI テストのみ。アプリの挙動・バックエンド・Web は変更なし）
- 背景：App Store 審査で「ユーザー登録 / ユーザー退会 / 通報 / 屏蔽」の操作録画提出を要求されたため、
  macOS ランナー上でシミュレータを録画しながら自動操作する仕組みを追加。
- 内容：
  1. **UI テストターゲット追加**：`tripqot-ios/project.yml` に `tripqotUITests`（`type: bundle.ui-testing`）を追加し、
     `tripqot` スキームの `testTargets` に登録。
  2. **録画シナリオ実装**：新規 [`RecordUITests.swift`](tripqot-ios/UITests/RecordUITests.swift)。
     - `testRegister` … 新規登録（`ci<epoch>` のユニーク名、Cognito は自動確認）
     - `testWithdrawal` … 使い捨てアカウントでログイン → 設定 → アカウント削除（退会）→ 退会を申請
     - `testReport` … 使い捨てアカウント → ホームの旅程 → 通報 → 通報する
     - `testAdminHide` … admin でログイン → 旅程の「非公開」→ 非公開にする（屏蔽 = 管理者による非公開化）
     - 実バックエンド（Cognito / AppSync / S3）へ接続。admin 認証情報は環境変数
       `TRIPQOT_ADMIN_USERNAME` / `TRIPQOT_ADMIN_PASSWORD` で上書き可能（CI の `TEST_RUNNER_*` 経由）。
  3. **UI 識別子の付与**：[`AppComponents.swift`](tripqot-ios/Core/UI/AppComponents.swift) の `PlanOverviewCard` に
     `accessibilityIdentifier("planCard")`、[`RootView.swift`](tripqot-ios/App/RootView.swift) の戻るボタンに
     `accessibilityIdentifier("backButton")` を追加（UI テストの要素特定用）。
  4. **録画ワークフロー追加**：新規 [`.github/workflows/ios-record.yml`](.github/workflows/ios-record.yml)。
     `macos-26` で `xcodegen generate` → iPhone シミュレータ起動 → `xcrun simctl io <udid> recordVideo --codec h264` で録画
     → `xcodebuild test-without-building -only-testing:tripqotUITests/RecordUITests/testXxx` で操作 →
     各シナリオの `.mp4`（`testRegister.mp4` / `testWithdrawal.mp4` / `testReport.mp4` / `testAdminHide.mp4`）を
     Artifact `ios-review-recordings` としてアップロード。手動トリガー（workflow_dispatch）のみ。
- 备注：審査提出そのもの（App Store Connect への動画添付）は手動。録画は実データ・実アカウントで生成される。
- 追記（同日）：初回実行で 4 シナリオすべてがログイン / 新規登録で失敗（UI 操作は成功）。
  原因は `ios-record.yml` が `CODE_SIGNING_ALLOWED=NO` でビルドしていたため、シミュレータのバイナリに
  entitlements が入らず、Keychain 書き込みが `errSecMissingEntitlement(-34018)` で失敗していたこと。
  Amplify の Auth プラグインは資格情報を Keychain に保存するため認証が必ず失敗する。
  対策として `CODE_SIGN_IDENTITY="-"`（ad-hoc 署名）に変更し、entitlements を保持するようにした。
  あわせて失敗時の切り分け用に、テストの失敗メッセージへ画面上のテキストを出力するようにした。
  2 回目の実行では `testRegister` は成功したが、残り 3 つが UI 操作で失敗。
  - 退会 / 屏蔽：ログアウト後にアプリがホームタブへ戻るため、アカウントタブを開き直してから
    「ログイン」を確認するよう `ensureSignedOut()` を修正。
  - 通報 / 屏蔽：SwiftUI の旅程カードは `isHittable=false`（hit point {-1,-1}）と誤判定されることがあり、
    `tap()` が「Not hittable」で失敗する。スクロール判定を要素のフレーム座標ベースに変更し、
    hittable でない場合は座標タップ（`coordinate(...).tap()`）にフォールバックするよう修正。
  - 通報：新規登録が稀に完了しないため、登録処理を 1 回だけ再試行するようにした。
- 追記（同日・実行 3〜4 回目の調査と追加修正）：実行ごとに成否が変わるフレークの原因を特定し対策した。
  1. **シナリオ間でログイン状態が持ち越される**：Amplify は Cognito の資格情報を Keychain に保存し、
     次回起動時に復元する。シナリオは `xcodebuild` を分けて実行するが同じシミュレータを使うため、
     前のシナリオのログイン状態が残り、退会シナリオが意図しないログイン状態で始まっていた。
     `ios-record.yml` の各シナリオ実行前に `xcrun simctl terminate` と
     `xcrun simctl keychain <udid> reset` を行い、常に未ログインから開始するようにした。
     （`Amplify.Auth.signOut()` は Cognito へのトークン失効要求を伴い完了に数十秒かかるため、
     UI 経由のログアウトに依存しない方針へ変更。）
  2. **旅程カードをタップしても詳細へ遷移しない**：`PlanOverviewCard` は画面より縦に長く、
     要素の中心が画面外（下部タブバーの下）になるため `isHittable=false` となる。
     従来の「全体が画面に収まるまでスクロール」は永久に成立せず、中央座標タップも画面外を指していた。
     `bringIntoView()` を「要素の上端が画面内に入るまで」に変更し、`tapElement()` は
     要素の上端寄り（下部タブバーに重ならない位置）を座標タップするようにした。
     あわせて通報シナリオで「詳細を開けたこと（`backButton` の出現）」を確認してから通報リンクを探すようにした。
- 追記（同日・実行 7 回目）：登録 / 退会 / 通報の 3 シナリオが成功。屏蔽（`testAdminHide`）のみ失敗。
  旅程カードの縦位置によっては `tapElement()` がカード上端から 60pt 下を狙う計算が
  画面上端（上部バーの中）を指してしまい、タップがカードに当たらず詳細へ遷移していなかった。
  座標タップの基準を「要素の矩形」と「タップ可能領域（上部バー / 下部タブを除いた範囲）」の
  **重なりの中央**へ変更し、`bringIntoView()` も「タップ可能領域と重なるまで」を目標にした
  （スワイプしても位置が変わらない場合は打ち切る）。さらに屏蔽シナリオは、詳細を開けたかを
  `backButton` の出現で確認してから「非公開」を探すようにした。
- 備考（実行 5・6 回目）：`macos-26` ランナーの割り当てが得られず、job が約 15 分で
  `cancelled`（`steps=0`・runner 未割当）になった。コード側の問題ではなく再実行で解消。
- 追記（同日・実行 8〜9 回目）：実行 8 回目は `guard` の尾随クロージャ構文エラーでビルド失敗
  （`guard waitUntil(timeout:120) { … } else` → `guard waitUntil(timeout:120, { … }) else` に修正）。
  実行 9 回目は登録 / 退会 / 通報の 3 シナリオが成功。屏蔽のみ失敗したが、原因は
  `tapElement()` が上部バーの戻るボタン（`backButton`）を「タップ可能領域の外」と判定し、
  座標タップが要素の外（下端 0.99）を指していたこと。`isHittable` を先に判定し、
  スクロール（`bringIntoView`）は「要素が画面外に完全に出ている場合」だけに限定。
  さらに座標タップのフォールバックを、安全領域と重なりが無い場合は要素自身の中央（画面内）を
  狙うよう修正。あわせて屏蔽シナリオは他人の公開旅程を探すため最大 5 枚試すようにした。
- 追記（同日・実行 10 回目）：屏蔽のみを再実行したところ、今度は admin のログイン自体が
  成立しなかった（タップ後 120 秒待ってもログアウトが出ず、エラー表示も無いフレーク）。
  `signIn()` を最大 3 回試行するようにし、2 回目以降はアプリを再起動して
  Amplify の保存済みセッション復元も試すようにした。

## 2026-12-16 — 発版：通報を管理者(admin)のアプリ内通知に表示・Android 1.1.10 / iOS 1.0.5（本番デプロイ）

- 版本：Android `versionCode 30` / `versionName 1.1.10`、iOS `MARKETING_VERSION 1.0.5`（build 58、CI run #58）
- 范围：バックエンド（app）+ Web + Android + iOS
- 内容：
  1. **通報が admin に届かない（bug）の恒久対応（方案A：アプリ内通知）**：通報の受付は従来どおり `createUserRequest(username="admin", abstract="【通報】…")` だが、admin 側に通知が出ない問題を解消。DynamoDB ストリーム経由で admin へアプリ内通知（`NotificationFromApp`、新 type=`report`）を書き込む。
     - バックエンド [`notifyRequestToSlack/src/index.js`](app/amplify/backend/function/notifyRequestToSlack/src/index.js)：ストリームハンドラで `【通報】` 接頭辞の INSERT を検出し、`detail` から通報者名（`通報者: …`）と被通報旅程 URL（`…/{owner}/trips/{planId}`）を抽出。`username=admin` / `type=report` / `fromUsername` / `fromTripPlanID`(`owner:tripPlanID`) で `NotificationFromApp` に put。CloudFormation テンプレートへ `API_TRIPQOTAPP_NOTIFICATIONFROMAPPTABLE_NAME`(`_ARN`) と DynamoDB Put 権限を追加、[`function-parameters.json`](app/amplify/backend/function/notifyRequestToSlack/function-parameters.json) に storage `create` 権限。
     - 読み出し [`listNotificationsFromApp/src/index.js`](app/amplify/backend/function/listNotificationsFromApp/src/index.js)：`report` を無条件で返却し、被通報旅程名・通報者の表示名/アイコンを付与。
     - Web [`user-notification.tsx`](app/src/components/user-page/user-notification.tsx) / [`i18n.yaml`](app/public/locales/i18n.yaml)：`report` の表示（通報アイコン・被通報旅程リンク・通報者）と文言（ja「通報」「…さんが通報しました」）を追加。
     - Android [`NotificationsScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/NotificationsScreen.kt) / iOS [`NotificationsView.swift`](tripqot-ios/Features/Notifications/NotificationsView.swift)：`report` のタイトル/本文/アイコン/色/タップ遷移（旅程詳細）を追加。
  2. **版本号 bump**：Android `versionCode` 29→**30** / `versionName` 1.1.9→**1.1.10**；iOS `MARKETING_VERSION` 1.0.4→**1.0.5**。
  3. **网站 APK 直链の同期**：`play-store-assets/version.json` を `{"versionCode":30,"versionName":"1.1.10"}` へ更新。
- 検証：
  - バックエンド/Web：app リポジトリ commit `d02b539` を `prod → main`（CodeCommit `tripqot-app`）へ push → Amplify **本番ビルド**で反映。
  - Android：`tripqot-android` にて `gradlew :app:bundleRelease :app:assembleRelease -x lintVitalRelease -x lintVitalReportRelease --no-daemon` → **BUILD SUCCESSFUL**（AAB 8.08 MB / APK 5.36 MB）。
  - iOS：`ios-release.yml` の `build` job **CI run #57**（commit `9f80697`）→ **success**。
- 発版結果：
  - **Android 1.1.10** → Play Console `alpha`（closed testing）へアップロード、`status=completed`（versionCode 30、sha256 `c17a1a0e05d410c55c6d56e8e38d8bcce670e9b6d0ad7e4cf5c0ac0cef1468a4`）。スクリプト [`upload_alpha_1110_apk.py`](play-store-assets/upload_alpha_1110_apk.py)（新規）。tester opt-in：`https://play.google.com/apps/testing/com.tripqot.apk`。
  - **网站 APK**：`aws s3 cp …app-release.apk` を `s3://tripqot.com/apk/tripqot.apk` と `s3://www.tripqot.com/apk/tripqot.apk` へ（`no-cache`）、CloudFront 失効（`E187YS7HKSIUXA` / `E1CQ23WZIRA52S`、path `/apk/tripqot.apk`）。
  - **iOS 1.0.5** → `ios-release.yml` を `workflow_dispatch task=testflight`（**CI run #58**）で実行し TestFlight へアップロード。build 番号は CI `GITHUB_RUN_NUMBER`（=58）。
- 备注：Android の `production` への昇格は tester の alpha 検収後に実施（`AGENT_PROJECT_RULES.md` §3 の鉄律：先に alpha で `completed` → 検収 → production）。

## 2026-12-16 — 発版：Android 1.1.9 を Play alpha へ、iOS 1.0.4 を TestFlight へ（作者名の空表示・国タグ表示の修正）

- 版本：Android `versionCode 29` / `versionName 1.1.9`、iOS `MARKETING_VERSION 1.0.4`
- 范围：Android + iOS（バックエンド / Web 変更なし）
- 内容：
  1. **旅程リストの作者名が空になる（bug）**：ホーム等の旅程カードが `displayName ?: username ?: "unknown"` で、`displayName` が空文字 `""`（非 null）のとき `??` が働かず「by 」と空表示になっていた。空文字も無視するよう修正（`displayName?.takeIf{isNotBlank} ?: username?.takeIf{isNotBlank} ?: "unknown"`）。Android [`Components.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/Components.kt) / iOS [`AppComponents.swift`](tripqot-ios/Core/UI/AppComponents.swift)。
  2. **国のタグが `#Country_XX`（コード）で表示される（bug）**：Web 版は旅程タグに `Country_XX`（国コード）を保存し、表示時に `countryList.getDisplayForTag()`（`app/src/components/utils.tsx` + `country_list.json`）で国名（日本語）へ変換していたが、モバイルは未変換でコードをそのまま表示していた。同等の変換 `CountryNames.displayForTag()` を両端に追加し、旅程カード・旅程詳細・ユーザーページのタグ描画へ適用。Android [`CountryNames.kt`](tripqot-android/app/src/main/java/com/tripqot/app/data/CountryNames.kt)（新規）/ iOS [`CountryNames.swift`](tripqot-ios/Core/Data/CountryNames.swift)（新規）。
     - 備考：元データ `app/src/country_list.json` の `ZW` の日本語名は `"ジンバブエ }"` と誤記のため、モバイル側マップでは `ジンバブエ` に補正した（Web 側ファイルは今回は未修正）。
- 验证：Android は離 Drive 作業区 `C:\Users\huang\build-tripqot` に同期後 `gradlew :app:compileReleaseKotlin --no-daemon` → **BUILD SUCCESSFUL**（10m8s）。iOS は `ios-release.yml` の `build` job **CI run #55**（commit `599be4d`）→ **success**。
- 発版結果：
  - **Android 1.1.9** → Play Console `alpha`（closed testing 閉テスト）へアップロード、`status=completed`。`versionCode 29` / AAB SHA256 `0EB5B8BC33D11B371A44760B2A2232B0552A5ACF4333FB38E1EDAAC45414577E`。スクリプト [`upload_alpha_119_apk.py`](play-store-assets/upload_alpha_119_apk.py)（新規）。
  - **iOS 1.0.4** → `ios-release.yml` を `workflow_dispatch task=testflight`（**CI run #56**）で実行し TestFlight へアップロード。build 番号は CI `GITHUB_RUN_NUMBER`（=56）。

## 2026-12-16 — 修正：検索結果が表示されない・通報が admin に届かない・屏蔽（ブロック）機能の削除（Android / iOS）

- 版本：無変更（バグ修正のみ・次回発版で bump）
- 范围：Android + iOS（バックエンド / Web 変更なし）
- 内容：
  1. **検索結果が表示されない（bug）**：件数は「`searchResults.size` 件」と出るのに一覧が空だった。原因は一覧が `visiblePlans()`（ローカルの屏蔽リスト `blockedUsers`/`hiddenContent` で絞り込む）を経由していたため、通報/屏蔽済みの分が除外されていたこと。一覧を素の `searchResults` に変更。Android [`HomeScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/HomeScreen.kt) / iOS [`HomeView.swift`](tripqot-ios/Features/Home/HomeView.swift)。
  2. **通報が admin に届かない（bug）**：`createUserRequest` の `username` を通報者本人から **`admin`** に変更（＝運営への受付）。本文に被通報旅程の **URL**（`https://app.tripqot.com/{owner}/trips/{planId}`）を含める。Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt)（`submitReport`）/ iOS [`AppState+Moderation.swift`](tripqot-ios/Core/State/AppState+Moderation.swift)（`submitReport`）。
  3. **屏蔽（ブロック）機能を全削除**：通報画面の「ブロックユーザー」、本地の旅程/投稿の屏蔽（`hiddenContent`）、屏蔽ユーザー一覧・設定導線、遮断中コンテンツの非表示処理を両端から完全に削除。
     - 削除ファイル：Android [`ModerationStore.kt`](tripqot-android/app/src/main/java/com/tripqot/app/data/ModerationStore.kt) / iOS [`ModerationStore.swift`](tripqot-ios/Core/Data/ModerationStore.swift)。
     - 削除した状態・関数・UI：`blockedUsers` / `hiddenContent` / `isBlocked` / `visiblePlans` / `visiblePosts` / `isPlanHidden` / `blockUser` / `unblockUser` / `hideContent` / `BlockTarget` / `BlockedNotice(View)` / `BlockedUsersScreen` / `BlockedUsersView` / `AppRoute.BlockedUsers(.blockedUsers)` / 設定の「ブロック中のユーザー」行 / `ModerationLinks` の `onBlock`・`blockLabel`（`onSecondary`/`secondaryLabel` に整理）/ `submitReport` の `alsoBlock` 引数。
  4. **通報（管理者）の補助操作は維持**：旅程詳細の管理者向け「非公開」ボタン（`updateUserTripPlan(type=13)` = `adminHidePlan`）とそれに伴う作者への通知は変更なし。
- 验证：Android は離 Drive 作業区 `C:\Users\huang\build-tripqot` に同期後 `gradlew :app:compileReleaseKotlin --no-daemon` → **BUILD SUCCESSFUL**（10m38s）。iOS は `ios-release.yml` の `build` job（`macos-26`）で確認 → run **#53**（id `49672625191`）`Build (unsigned compile check)` **success**。commit `eefc373`。
- 备注：ユーザー向け操作は「通報」のみ。運営（admin）が通報内容を確認し、規約違反の旅程を非公開化する運用。

## 2026-12-15 — 発版：Android 1.1.8 を Play alpha へ、iOS 1.0.3 を TestFlight へ

- 版本：Android `versionCode 28` / `versionName 1.1.8`（`tripqot-android\app\build.gradle.kts`）／ iOS `MARKETING_VERSION 1.0.3`（build 52、`tripqot-ios\project.yml`）
- 范围：Android + iOS（发布作业。バックエンド / Web 変更なし）
- 内容：
  1. **版本号 bump**：Android `versionCode` 27→**28**、`versionName` 1.1.7→**1.1.8**；iOS `MARKETING_VERSION` 1.0.2→**1.0.3**（`CURRENT_PROJECT_VERSION` は CI `GITHUB_RUN_NUMBER` = **52**）。commit `601e83a`。
  2. **Android**：離 Drive 作業区 `C:\Users\huang\build-tripqot` に同期して `gradlew :app:bundleRelease :app:assembleRelease` を実行 → **BUILD SUCCESSFUL**（AAB 8.08 MB / APK 5.35 MB）。AAB（`versionCode 28`）を SA 脚本 `play-store-assets\upload_alpha_118_apk.py` で Play **alpha（closed testing）** へアップロード、`status=completed`（sha1 `ad363d9b…` / sha256 `9ac9df78…`）。Release notes（ja/en）：「新規登録後の画面遷移と退会申請の不具合を修正／通報・ブロック機能を改善（管理者による非公開化）／未使用の楽天ホテル検索を削除」。tester opt-in：`https://play.google.com/apps/testing/com.tripqot.apk`。
  3. **iOS**：GitHub Actions `ios-release.yml` を `workflow_dispatch`（`task=testflight`）で実行（run **#52**、id `49598059858`）。`Build (unsigned compile check)` と `Deploy to TestFlight` の**両 job success**、**TestFlight へアップロード完了**（`deliver_metadata` は skipped）。
- 验证：Android は上記ビルド成功（`BUILD SUCCESSFUL`）、iOS は CI 両 job 成功。Web / バックエンド変更なしのためデプロイ不要。
- 备注：Android はまず alpha 収録（tester 検收後、SA 脚本で同 `versionCode` を production へ昇格可能）。push 連動のビルド検証 run **#51**（同一 commit）は runner キュー滞留で一度 cancelled（再実行済み）——ビルド自体は同 commit の run #52 `build` job で成功を確認済み。

## 2026-12-15 — 楽天ホテル検索（内部補完）機能を削除（Android / iOS）

- 版本：無変更（機能削除のみ・次回発版で bump）
- 范围：Android + iOS（バックエンド / Web 変更なし）
- 内容：
  - 不要になった楽天トラベルの簡易ホテル検索（`RakutenHotels` / `HotelInfo` / `HotelsInfo`）を両端から削除。
    - iOS：[`HotelSearch.swift`](tripqot-ios/Core/Data/HotelSearch.swift) を削除。[`AppState+QuickCreate.swift`](tripqot-ios/Core/State/AppState+QuickCreate.swift)・[`AppState+Profile.swift`](tripqot-ios/Core/State/AppState+Profile.swift) の呼び出し（楽天からの最寄り駅/住所/名称の補完）を削除。
    - Android：[`HotelSearch.kt`](tripqot-android/app/src/main/java/com/tripqot/app/data/HotelSearch.kt) を削除。[`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt) の呼び出し（`laddr`/`lurl` の `var`→`val` 含む）と import を削除。
  - 同期ドキュメント [`ANDROID_WEB_SYNC.md`](ANDROID_WEB_SYNC.md) の該当行を更新。
- 影響：ホテル地点の作成時に楽天から「最寄り駅・住所・名称」を自動補完する処理がなくなる（AI / 位置情報由来の値のみ使用）。ユーザー向けのホテル検索 UI は元々存在しない（Android は 2026-12-05 に UI 削除済み）。
- 验证：Android は離 Drive 作業区で `compileReleaseKotlin`、iOS は `ios-release.yml` の `build` job で確認。バックエンド変更のため `app/` のデプロイは不要。

## 2026-12-15 — バグ修正：新規登録後の遷移・退会申請・管理者による非公開化（ブロック）（Android / iOS / バックエンド）

- 版本：Android `versionName 1.1.7` のまま（コード変更・次回発版で bump）／ iOS `MARKETING_VERSION 1.0.2`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：**Android + iOS + バックエンド（app/）**。Web は「bug 修正のみ」方針のため対象外。
- 内容：
  1. **新規登録後に会員画面へ遷移しない（bug）**：`signUp` の結果 `isSignUpComplete`（自動確認 / SKIP_CONFIRM）を判定し、真なら確認コード入力を挟まず `signInAfterRegistration` → 会員画面へ。未完了時のみ「確認コードを入力」へ。さらに `signIn` / `signInAfterRegistration` の先頭で `ensureCurrentUserProfile()` を呼び、Cognito にユーザーがいても DynamoDB の User レコードが無い場合に `getUserStatistics` 等が「ユーザが存在しません」で失敗しないよう作成を保証。iOS [`AppState.swift`](tripqot-ios/Core/State/AppState.swift) / Android [`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt)。
  2. **退会申請がエラーで失敗する（bug）**：`createWithdrawalRequest` の選択フィールドから存在しない `requestID` を削除（`{ username }` のみ）。iOS [`GraphQLDocuments.swift`](tripqot-ios/Core/Network/GraphQLDocuments.swift) / Android [`GraphQLDocuments.kt`](tripqot-android/app/src/main/java/com/tripqot/app/data/GraphQLDocuments.kt)。申請成功後は**自動ログアウト**（iOS `signOut()` / Android `signOut()`）。バックエンド [`withdrawUser`](app/amplify/backend/function/withdrawUser/src/index.js) は既存のまま「**ユーザーを削除せず** Cognito `adminDisableUser` で無効化し、公開旅程を非公開化」——要件どおり（変更なし）。
  3. **ブロックを管理者（admin）操作へ変更 + 作者へ通知**：
     - バックエンド [`updateUserTripPlan`](app/amplify/backend/function/updateUserTripPlan/src/index.js) に管理者専用 `TYPE.adminHide=13` を追加（`permCheck` を `ctgrAdd/ctgrDel` と同様に admin 限定、`updatedOn=false`、`accessLevel="private"`）。非公開化成功後に `NotificationFromApp` へ `type:"block"` 通知を書き込み。env（`API_TRIPQOTAPP_NOTIFICATIONFROMAPPTABLE_NAME/_ARN`）と IAM（NotificationFromAppTable への Put/Query 等）を cloudformation-template に追加。
     - [`listNotificationsFromApp`](app/amplify/backend/function/listNotificationsFromApp/src/index.js) に `type==="block"` の取得分岐（旅程名を付与）を追加。
     - 端末側は「**屏蔽/ブロック**」ボタンを**旅程詳細のみ**に集約し、`admin` かつ旅程が非公開でない場合のみ表示（ラベル「非公開」→ `updateUserTripPlan(type=13)`）。掲示板・コメント・ユーザーページは**通報のみ**（ブロックボタン廃止）。iOS [`TripDetailView.swift`](tripqot-ios/Features/Trips/TripDetailView.swift)・[`BbsViews.swift`](tripqot-ios/Features/Bbs/BbsViews.swift)・[`UserPageView.swift`](tripqot-ios/Features/UserPage/UserPageView.swift)・[`ModerationViews.swift`](tripqot-ios/Features/Moderation/ModerationViews.swift) / Android [`TripDetailScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/TripDetailScreen.kt)・[`BbsScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/BbsScreen.kt)・[`UserPageScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/UserPageScreen.kt)・[`ModerationUi.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/ModerationUi.kt)・[`AppViewModel.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/AppViewModel.kt)。
     - 通知ページに `block` 種別の表示（タイトル「運営からのお知らせ」/本文「運営により「◯◯」が非公開にされました。」/🔒アイコン/タップで該当旅程へ）を追加。iOS [`NotificationsView.swift`](tripqot-ios/Features/Notifications/NotificationsView.swift) / Android [`NotificationsScreen.kt`](tripqot-android/app/src/main/java/com/tripqot/app/ui/NotificationsScreen.kt)。
- 验证：Android は離 Drive 作業区 `C:\Users\huang\build-tripqot` に同期後 `gradlew :app:compileReleaseKotlin` → **BUILD SUCCESSFUL**。iOS は `ios-release.yml` の `build` job（`macos-26`）で確認。バックエンドは `app/` の `prod`→`main` プッシュで Amplify デプロイ。
- 备注：admin は `username == "admin"` のアカウント。

## 2026-12-15 — 発版：Android 1.1.7 を Play alpha へ、iOS 1.0.2 を TestFlight へ

- 版本：Android `versionCode 27` / `versionName 1.1.7`（`tripqot-android\app\build.gradle.kts`）／ iOS `MARKETING_VERSION 1.0.2`（build 48、`tripqot-ios\project.yml`）
- 范围：Android + iOS（发布作业。バックエンド / Web 変更なし）
- 内容：
  1. **版本号 bump**：Android `versionCode` 26→**27**、`versionName` 1.1.6→**1.1.7**；iOS `MARKETING_VERSION` 1.0.1→**1.0.2**（`CURRENT_PROJECT_VERSION` は CI `GITHUB_RUN_NUMBER` = 48）。commit `5dfc8a7`。
  2. **Android**：仓库位于 Google ドライブ下で Gradle が I/O 停滞するため、離 Drive 作業区 `C:\Users\huang\build-tripqot` に同期して `gradlew :app:bundleRelease :app:assembleRelease` を実行 → **BUILD SUCCESSFUL**（AAB 8.1 MB / APK 5.4 MB）。AAB（`versionCode 27`）を SA 脚本 `play-store-assets\upload_alpha_117_apk.py` で Play **alpha（closed testing）** へアップロード、`status=completed`（sha1 `6c8eacd3…` / sha256 `0b33b5db…`）。Release notes（ja/en）：「アカウント削除、通報、ブロック機能を追加しました（App Store 審査対応）」。
  3. **iOS**：GitHub Actions `ios-release.yml` を `workflow_dispatch`（`task=testflight`）で実行（run **#48**、id `49525490747`）。`Build (unsigned compile check)` と `Deploy to TestFlight` の**両 job success**、**TestFlight へアップロード完了**（`deliver_metadata` は skipped）。
- 验证：Android `:app:bundleRelease`/`:app:assembleRelease` 成功、Play track `alpha` に `versionCode 27` / `1.1.7` が `completed` で反映。iOS run #48 `conclusion=success`。
- 备注：Android の **`production` 昇格は tester 実機検収後**（SOP §2.2）。网站 APK 直链 `tripqot.com/apk/tripqot.apk` の同期は SOP §2.2-⑥ 任意（本回は未実施）。`play-store-assets\version.json` は未更新（22/1.1.2）。

## 2026-12-15 — App Store 審査対応：アカウント削除・通報・ブロック機能を追加（Android / iOS 双端同步）

- 版本：Android `versionName 1.1.6` のまま（コード変更・次回発版で `versionCode`/`versionName` を bump）／ iOS `MARKETING_VERSION 1.0.1`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：Android + iOS（**バックエンド変更なし**。`app/` リポジトリはこの端末に無いため既存 API のみで実装。Web は「bug 修正のみ」方針のため対象外）
- 背景：App Store ガイドライン 5.1.1(v)（アプリ内アカウント削除）と 1.2（UGC の通報・ブロック・利用規約同意）への対応。
- 内容：
  1. **アカウント削除（退会）**：設定の項目名を「退会」→「**アカウント削除（退会）**」に変更し、削除対象（アカウント・旅程・コメント・掲示板投稿）を明記。`createWithdrawalRequest` 送信成功後に**自動ログアウト**（iOS はホームへ戻るためスナックバーにも結果表示）。
  2. **通報**：旅程詳細（他人の旅程）／旅程コメント／地点コメント／掲示板投稿／ユーザーページに「通報」を追加。理由（スパム・宣伝／性的・暴力的な内容／誹謗中傷・嫌がらせ／個人情報・権利侵害／その他）＋詳細を入力し、**既存の `createUserRequest`（機能要望と同じ受付 = UserRequest テーブル）へ abstract「【通報】<種別>: <見出し>」で運営宛てに送信**。detail に種別・対象ユーザー・旅程ID/投稿ID/トピックID・URL・理由・抜粋・通報者・送信元 OS を記載。掲示板投稿は従来の `reportInappropriate`（InapproReport）にも記録。通報したコンテンツは通報者の端末で即時非表示。任意で同時ブロック可。
  3. **ブロック**：旅程詳細／コメント／掲示板投稿メニュー／ユーザーページから投稿者をブロック。ブロック中ユーザーの旅程（ホーム・おすすめ・検索・ユーザーページ・いいね一覧）・コメント・掲示板トピック/投稿を非表示。旅程詳細・ユーザーページは「ブロック中」案内＋解除ボタンを表示。設定に「**ブロック中のユーザー**」一覧（解除可）を追加。保存先は端末内（Android `SharedPreferences` `tripqot_moderation` / iOS `UserDefaults`）。
  4. **管理者の非公開化**：admin ログイン時、他人の旅程詳細に「**非公開にする（管理者）**」ボタン。`updateUserTripPlan(type=8 ATTR_UPD, attributes={accessLevel:"private"})`（おすすめ設定と同じ経路）で変更し、受け付けられない場合は `updateTripPlan(accessLevel=private, searchString="")` で再試行。成功時は端末の一覧キャッシュからも除去。
  5. **利用規約同意**：新規登録に「利用規約に同意し、不適切な投稿を行いません」チェック（必須）と `https://tripqot.com/terms` リンクを追加。
  6. 新規ファイル：Android `data/ModerationStore.kt`・`ui/ModerationUi.kt`、iOS `Core/Data/ModerationStore.swift`・`Core/State/AppState+Moderation.swift`・`Features/Moderation/ModerationViews.swift`。ルート `BlockedUsers` / `.blockedUsers` を追加。
- 验证：**未コンパイル**（この端末に Android SDK が無く、iOS は Windows のため）。Android は `gradlew :app:compileDebugKotlin`、iOS は `macos-26` CI の `build` job で要確認。
- 要確認（dev 環境で実機確認すること）：
  - admin の「非公開にする」：`UserTripPlanInput` が `accessLevel` を受け付けるか／`updateTripPlan` が admin に許可されるか（バックエンドのソースを確認できていない）。公開一覧のキャッシュ（`refreshPlanCache`）に残らないか。
  - 運営が UserRequest（機能要望と同じ受付）で「【通報】」を受信できること、対応期限の運用（App Review は迅速な対応を求める）。
  - `https://tripqot.com/terms` に「不適切な投稿を許容しない」旨の条項があること。

## 2026-12-13 — tripqot.com 主页：「ポイント獲得」の説明を AI 思い出整理・旅程自動生成に差し替え

- 版本：无代码变更（网站 LP）
- 范围：网站（S3 / CloudFront）
- 内容：
  1. **`#feature`「tripqotを使うメリット」第2项**：旧「引用されればポイント獲得。100人集めたら、宿泊費が実質無料に。」＋ポイント付与の説明＋「※宿泊予約機能の実装予定時期は未定です。」を削除し、**AI 思い出整理**の説明へ差し替え。新文案はリード「AIが思い出を整理し、行った場所の旅を自動生成。」／本文「写真をアップロードするだけで、AIがあなたの思い出を整理。訪れた場所の旅程を自動で作成します。青春の記憶を呼び覚ます、あの頃の旅をもう一度。」（現行に point 機能がないことに合わせる）。
  2. **部署**：`index.html` を `s3 cp` で `s3://tripqot.com/index.html` 与 `s3://www.tripqot.com/index.html` 覆盖（`--content-type text/html`，13854 bytes）；CloudFront 失效 `E187YS7HKSIUXA`（tripqot.com）/ `E1CQ23WZIRA52S`（www）的路径 `/`、`/index.html`（均 `Completed`）。
- 验证：线上抓取 `https://tripqot.com/` 与 `https://www.tripqot.com/` —— 新 AI 文案存在；旧「引用されればポイント獲得」不存在；「宿泊予約機能の実装予定時期」不存在。
- 备注：第2项的图标 `images/im04.png` 未改动；主页 LP 源码仍不在本仓库（同下条 2026-12-13 备注）。

## 2026-12-13 — tripqot.com 主页：下载区改为 Google Play + App Store 双链接，SNS 增加 YouTube 频道

- 版本：无代码变更（网站 LP）
- 范围：网站（S3 / CloudFront）
- 内容：
  1. **下载区双按钮**：Android 由单一的 Google Play 按钮改为 **Google Play ＋ App Store 并排按钮**（新增 `btn-dl appstore` 黑底按钮；`.dl` 内新增 `.dl-btns` flex 容器，手机端（≤767px）纵向堆叠）。**APK 直链维持移除状态**（本次已确认主页无任何 `.apk` 文件直链）。
  2. **App Store 链接**：`https://apps.apple.com/jp/app/id6846624477`（Apple ID `6846624477`，iOS `com.tripqot.app`）。
  3. **YouTube 频道**：`https://www.youtube.com/@tripqot` 追加到页面三处 SNS 列表（页眉、主视觉 `pc-only` 区块、页脚），新增图标 `images/ic04_b.png`（黑，浅底用）/ `images/ic04_w.png`（白，页脚用）。为与既有单色 SNS 图标（Twitter / Instagram / facebook）风格统一，用 Pillow 生成「圆角矩形 + 播放三角」单色 YouTube 图标（128×90，CSS 渲染 28px 宽）。
  4. **部署**：`index.html` 与两个新图标已 `s3 cp` 到 `s3://tripqot.com/…` 与 `s3://www.tripqot.com/…`；CloudFront 失效 `E187YS7HKSIUXA`（tripqot.com）/ `E1CQ23WZIRA52S`（www）的路径 `/`、`/index.html`、`/images/ic04_b.png`、`/images/ic04_w.png`（均已 `Completed`）。
- 验证：线上抓取 `https://tripqot.com/` 与 `https://www.tripqot.com/` —— Google Play 链接 1、App Store 链接 1、`youtube.com/@tripqot` 3 处；无 `.apk` 文件直链；`images/ic04_b.png` / `ic04_w.png` 均返回 `200 image/png`。
- 备注：主页 LP 源码**不在本仓库**（本地以 `upload.ps1` → `aws s3 sync . s3://tripqot.com` 部署）。若存在本地 LP 工作目录，需把本次 `index.html` 与 `images/ic04_b.png` / `ic04_w.png` 同步过去，避免下次全量 `sync` 覆盖 S3 上的本次改动。

## 2026-12-13 — 製品版リリース SOP を新規追加（`RELEASE_SOP.md`）＋三端バージョン情報の確定・ドキュメント同期

- 版本：iOS `MARKETING_VERSION 1.0.1` / build 45（CI run #45、App Store 審査提出済）；Android `versionCode 26` / `versionName 1.1.6`；Web はバージョン欄なし
- 范围：文档のみ（ルートリポジトリ。コード変更なし）
- 内容：
  1. **新規 [`RELEASE_SOP.md`](RELEASE_SOP.md)**：「今後そのまま製品版をリリースできる」標準作業手順。三端の版本速查表、iOS（App Store 審査提出）／Android（Play 製品版、封闭测试必須）／Web の手順、発版後の必須收尾（版本対照表＋本日志）、よくあるエラー、リリースチェックリストを収録。
  2. **[`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) §0.1**：版本対照表の iOS 行を `build 45`（App Store 審査提出済）へ更新、`RELEASE_SOP.md` へのリンクを追記。
  3. **[`IOS_DEV_ENV_AND_PROCEDURE.md`](IOS_DEV_ENV_AND_PROCEDURE.md)**：§5 の旧 `MARKETING_VERSION：1.0.0` を **`1.0.1`** に修正；§6 手順 C/D の TestFlight 構建番号を **1.0.1 / build 45** に更新、手順 D に `RELEASE_SOP.md` リンクを追記；§8 現状を「TestFlight 1.0.1 (build 45) アップロード成功 → **App Store 審査提出済**」に更新。
- 验证：三端のバージョン取得元（`project.yml` / `build.gradle.kts` / `version.json`）と GitHub Actions run #45（`workflow_dispatch` / success / head `67b4158`）を照合。文書のみの変更につきコードビルドは不要。
- 備考：`play-store-assets/version.json`（Web 直链 APK）は **22 / 1.1.2** のままで、Android ソース（26 / 1.1.6）より遅延。Web APK を更新する際は `RELEASE_SOP.md` §2.2⑥（S3 + CloudFront）に従うこと。

## 2026-12-13 — iOS の AI モデルを Info.plist（`OPENAI_VISION_MODEL`）から読むよう変更（Android 版と統一）

- 版本：iOS `MARKETING_VERSION 1.0.1`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：iOS（AI 設定の読み込みのみ。バックエンド変更なし）
- 内容：
  1. **モデルの外部化**：`Core/Data/PhotoAiRecognizer.swift` / `PlaceVerifier.swift` のモデルを固定値 `gpt-6-luna` から **`Info.plist` の `OpenAIVisionModel`（xcconfig `OPENAI_VISION_MODEL` 由来）** を読むよう変更。未設定・空なら Android 版と同じ既定値 `gpt-6-luna` にフォールバック。API キー（`OpenAIApiKey` / `OPENAI_API_KEY`）と合わせて、Android の `OPENAI_API_KEY` / `OPENAI_VISION_MODEL`（`keystore.properties` → `BuildConfig`）と同じ設定方式に統一。
  2. **Info.plist**：`OpenAIVisionModel` = `$(OPENAI_VISION_MODEL)` を追加。
  3. **xcconfig**：`configs/Debug.xcconfig` / `Release.xcconfig` に既定値（`OPENAI_API_KEY =`(空) / `OPENAI_VISION_MODEL = gpt-6-luna`）を定義し、**`#include? "Secrets.xcconfig"` を末尾へ移動**（従来は include の後ろに空の `OPENAI_API_KEY` 定義があり、注入したキーを上書きしてしまうバグがあった）。`Secrets.example.xcconfig` に `OPENAI_VISION_MODEL` を追記。
  4. **CI**：GitHub Actions `ios-release.yml` の注入ステップを `OPENAI_API_KEY` + `OPENAI_VISION_MODEL` の両方を `Secrets.xcconfig` に書き出すよう変更。Xcode Cloud 用 `ci_scripts/ci_pre_xcodebuild.sh` も両変数を注入、`ci_post_xcodebuild.sh` で両変数を破棄。
- 验证：iOS は `macos-26` CI の `build` job でコンパイル検証。
- 備考：**GitHub Secrets に `OPENAI_API_KEY` / `OPENAI_VISION_MODEL` を登録済み（ユーザー作業）**。Android 側は変更不要。

## 2026-12-13 — iOS 写真→旅程生成の AI 認識を OpenRouter から OpenAI へ移行（Android 版と統一）

- 版本：iOS `MARKETING_VERSION 1.0.1`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：iOS（AI 認識のみ。バックエンド変更なし）
- 现象：写真から旅程を生成する機能で、iOS 端は直接 **OpenRouter**（`https://openrouter.ai/api/v1/chat/completions`、モデル `google/gemini-2.5-flash`）を呼んでいた。Android 版は **OpenAI**（`https://api.openai.com/v1/chat/completions`、モデル `gpt-6-luna`）を使っており、両端でプロバイダ・モデル・キーが食い違っていた。
- 原因：iOS 側の `PhotoAiRecognizer` / `PlaceVerifier` が OpenRouter 用のエンドポイント・モデル・専用ヘッダー（`HTTP-Referer` / `X-Title`）と `OPENROUTER_API_KEY` を使用していたため。
- 内容：
  1. **`Core/Data/PhotoAiRecognizer.swift`（地点推定・旅行小記生成）**：endpoint を `https://api.openai.com/v1/chat/completions` に、モデルを `gpt-6-luna`（Android `OPENAI_VISION_MODEL` と同一）に変更。API キーを `Info.plist` の `OpenAIApiKey`（xcconfig `OPENAI_API_KEY` 由来）から読むよう変更し、OpenRouter 専用ヘッダー（`HTTP-Referer` / `X-Title`）を削除。
  2. **`Core/Data/PlaceVerifier.swift`（推定地点のネット検索照合）**：同上（endpoint / モデル `gpt-6-luna` / キー `OpenAIApiKey` / ヘッダー整理）。`VerifiedPlace.source` は `"openai"`。
  3. **`Core/Network/OpenRouterNetworkService.swift` を削除**：全リポジトリ検索で呼び出し元が無い（`verifyLocationConsistency` 等すべて未使用）ことを確認したため、死コードとして削除。
  4. **キー/設定の移行**：`Resources/Info.plist` を `OpenAIApiKey` = `$(OPENAI_API_KEY)` へ、`configs/Debug.xcconfig`・`Release.xcconfig`・`Secrets.example.xcconfig`・`.gitignore` を `OPENAI_API_KEY` へ改称。ローカル秘匿値は Git 管理外の `configs/Secrets.xcconfig`（Android `keystore.properties` と同一の OpenAI キー）に格納。
  5. **CI へのキー注入**：GitHub Actions `ios-release.yml` の `deploy_testflight` job に「Inject OpenAI key into Secrets.xcconfig」ステップを追加（GitHub Secrets `OPENAI_API_KEY`）。Xcode Cloud 用 `ci_scripts/ci_pre_xcodebuild.sh` / `ci_post_xcodebuild.sh` も `OPENAI_API_KEY` に統一。
  6. **ドキュメント同期**：`IOS_DEV_ENV_AND_PROCEDURE.md`・`AGENT_PROJECT_RULES.md` の `OPENROUTER_API_KEY` 表記を `OPENAI_API_KEY` へ更新。
- 验证：全 iOS ディレクトリで OpenRouter 参照が 0 件であることを確認。iOS は `macos-26` CI の `build` job でコンパイル検証。
- 備考：**Android 側は変更不要**（既に OpenAI + `gpt-6-luna` + 同一キー）。GitHub Secrets に `OPENAI_API_KEY` を登録しない場合、TestFlight ビルドでは認識機能が無効（`isConfigured=false`）となる。

## 2026-12-13 — iOS ダークモード時のコントラスト不具合（白文字×薄い背景で読めない）を修正

- 版本：iOS `MARKETING_VERSION 1.0.1`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：iOS（表示のみ・アプリ全体）
- 现象：端末をダークモードにすると、「みんなの旅程」ほか各画面でタイトル・副題・カード内テキスト（`by …`・タグ・`いいね/引用/閲覧` など）が**白系**になり、薄い背景（`Theme.backgroundLight=#FFF8F3` / `Theme.surfaceLight=#FFFFFF`）と同化して読めなくなっていた。検索欄（`TextField`）や `.bordered` ボタンもダーク用スタイルで描画され、ライト固定の背景と不整合だった。
- 原因：iOS 側の配色は各所で**ライト固定値をハードコード**（`Theme.backgroundLight` / `surfaceLight`）している一方、`Color.primary` / `.secondary` / `.bordered` / `TextField` などは環境のカラースキーム（ダークモード）に追従するため、**前景＝ダーク用（白系）／背景＝ライト固定**の不整合が発生していた。Android は `isSystemInDarkTheme()` で前景・背景を同時に切り替えるため本問題は発生しない。
- 内容：`App/RootView.swift` のルート `VStack` に **`.preferredColorScheme(.light)`** を付与し、アプリ全体をライト表示に固定（アプリの配色トークンが全画面ライト前提のため、前景・背景を一致させる最小修正）。
- 验证：iOS は `macos-26` CI の `build` job でコンパイル検証。
- 備考：`Theme` にはダーク用トークン（`backgroundDark` 等）も定義済みだが iOS 側では未使用。将来ダークモード本対応する場合は全画面のハードコード色を `colorScheme` 連動に置換する必要がある。

## 2026-12-13 — 掲示板トピック一覧の行を作者名 → 最終更新日に修正（Android / iOS 双端同步）

- 版本：Android `versionName 1.1.5`（コード変更・次回発版で確定）/ iOS `MARKETING_VERSION 1.0.1`（build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：Android + iOS（表示のみ。データ側は両端とも `lastPostedOn` を既に取得済みのためバックエンド変更なし）
- 现象：掲示板でチャンネル（二级菜单＝トピック一覧）に入ると、各トピック行が「by <作者名>  投稿 N」と**作者名**を表示していた。Web 版 `topic-row.tsx` は**最終更新日時（`lastPostedOn`）**を表示するため、アプリ側と不一致だった。
- 内容：
  1. **Android** `BbsScreen.kt` の `TopicRow`：`"by ${topic.ownername ?: ""}  投稿 N"` を、`formatDateMdhs(topic.lastPostedOn)`（空なら非表示）+ `"N 投稿"` の `Row` に変更。
  2. **iOS** `BbsViews.swift` の `BbsTopicRow`：`"by \(topic.ownername ?? "")  投稿 N"` を、`bbsFormatDateMdhs(topic.lastPostedOn)`（空なら非表示）+ `"N 投稿"` の `HStack` に変更。
- 验证：Android / iOS ともにコンパイル検証（iOS は `macos-26` CI の `build` job）。
- 備考：チャンネル一覧（`BbsChannelRow` / `ChannelRow`）は既に最終更新日を表示済み。本次はトピック一覧の行を同じ表示に揃えた。

## 2026-12-13 — iOS アカウント画面の横幅はみ出し修正・アプリアイコン/ストア説明文を Android と統一

- 版本：iOS `MARKETING_VERSION 1.0.1`（コード/アセット変更。build 番号は次回 CI の `GITHUB_RUN_NUMBER`）
- 范围：iOS（画面 + アセット）＋ 发布配置（fastlane / GitHub Actions）
- 内容：
  1. **「アカウント」画面の横幅はみ出し**：内容が画面幅より広く、左右が同時に切れていた問題を修正。`AccountProfileContent` / `AccountSignInContent` の `ScrollView` を `GeometryReader` でラップし、内容 `VStack` を **`.frame(width: geo.size.width, alignment: .leading)`** で視口幅にクランプ（SwiftUI の縦 `ScrollView` は横方向にはみ出すと中央寄せされ左右が切れるため）。SNS リンク行には `.lineLimit(1)` + `.truncationMode(.middle)` を追加。
  2. **アプリアイコンを Android と統一**：`AppIcon-1024.png` を Android の `play-store-assets/play_icon_512.png`（オレンジ地 + 白い鳥のブランドマーク）から **1024×1024 RGB（アルファ無し）** で再生成。従来は青い地図ピンでブランド不一致だった。`Contents.json` は変更不要。
  3. **ストア説明文を Android と統一**：iOS はこれまでストア説明文を App Store Connect 側のみで管理（リポジトリに metadata 無し）だったため、`app-store-assets/fastlane/metadata/<locale>/name.txt`・`description.txt` を新設（**ja / en-US / zh-Hans / zh-Hant / ko / es-ES** の 6 言語、Play Console 上の実テキストと一致）。`Fastfile` に `deliver_metadata` lane を追加、`.github/workflows/ios-release.yml` に workflow_dispatch 入力 `task`(testflight / metadata / all) と `deliver_metadata` job を追加。
- 验证：iOS は `macos-26` CI の `build` job でコンパイル検証。ストア説明文は `gh workflow run ios-release.yml -f task=metadata`（または `all`）で App Store Connect へ反映。
- 備考：`play-store-assets/upload_listings_i18n.py` 内の文案は Play Console の実データより古い（es-ES 未収録・文言差分あり）。今回の iOS metadata は Play Console から取得した実テキストに合わせた。

## 2026-12-13 — 掲示板改修・閲覧数・入力トリム・編集スクロール修正（Android / iOS 双端同步 + バックエンド）

- 版本：Android `versionCode 24→25` / `versionName 1.1.4→1.1.5`；iOS `MARKETING_VERSION 1.0.1`（build 次回 CI の `GITHUB_RUN_NUMBER`）；バックエンド `postBbs` Lambda 更新
- 范围：Android + iOS + 后端（`app/amplify/backend/function/postBbs`）
- 内容：
  1. **閲覧数（已阅次数）**：Android でキャッシュ済み旅程を再度開いた際にも閲覧数を加算するよう修正（`AppViewModel.openPlanDetail` のキャッシュ分岐を `refreshDetailInBackground(..., countView = true)` に変更）。iOS は既に実装済みのため変更なし。
  2. **入力トリム（login/注册）**：ユーザー名・パスワード・メールアドレスの前後空白を送信前に除去。Android は `signIn`/`signUp`/`confirmSignUp`/`confirmPasswordReset`、iOS は `AppState` の `signIn`/`signUp`/`confirmSignUp` で `trim()` / `trimmingCharacters(in: .whitespacesAndNewlines)`。
  3. **旅程編集ページのスクロール巻き戻り**：Android `TripEditScreen` の `remember` key を `plan.updatedOn` → `plan.tripPlanID` に変更し、リスト各 `item` に安定 key を付与（`rememberLazyListState` 併用）。iOS `TripEditView` は `LazyVStack`→`VStack`、`syncFields()` の key を `planID` に変更。これで「公開」・「開始地点」・「終了地点」タップ時の先頭への巻き戻りを解消。
  4. **掲示板（掲示板）**：
     - 4-1 通知ベルの赤ドットを拡大（Android `Badge` 12dp・`error` 色、iOS `Circle` 12pt + 枠線）。
     - 4-2 掲示板一覧に最終更新日を Web 版と同形式（`formatDateMdhs` / `bbsFormatDateMdhs`）で表示。
     - 4-3 1週間以内に更新があった板はハイライト + 赤ドット表示（`isUpdatedWithinAWeek` / `bbsUpdatedWithinAWeek`）。
     - 4-4 「お知らせ」板は **admin のみ投稿可**。Android/iOS で投稿 UI を admin 限定にし、**バックエンド `postBbs` でも強制**（`CNL_ANNOUNCE` かつ非 admin は `E09` で拒否）。admin 投稿時は **全ユーザーへ站内通知を配信**（`broadcastAnnouncement`：User テーブルを scan し、admin/AI/匿名を除く各ユーザーへ `addNotification` で通知行を作成）。
     - 4-5 站内通知からスマホ push への連携は **本次未実装**（後日別途対応。Android に FCM、iOS に APNs アップロード、バックエンド push 送信の新規実装が必要）。
- 検証：Android `:app:compileReleaseKotlin` 成功・`bundleRelease`（R8 minify）成功して AAB 生成を確認。iOS は `macos-26` CI でビルド検証。バックエンドは `node --check` 通過。
- 備考：Android は `alpha`（closed testing）へアップロード後、テスター確認を経て production 昇格。iOS は CI build 後 `deploy_testflight` を手動 dispatch。

## 2026-12-13 — 接入 Firebase Analytics（Google Analytics 利用状況トラッキング・Android / iOS 双端同步）

- 版本：无版本变更（构建/配置；下次发版带出）
- 范围：Android + iOS
- 背景：`tripqot-android/app/google-services.json` 与 `tripqot-ios/App/GoogleService-Info.plist` 位置符合 Firebase 约定，但两端均未集成 Firebase SDK / 插件，Analytics 不会上报。
- 内容：
  1. **Android**：根 `build.gradle.kts` 增加 `com.google.gms.google-services` プラグイン(4.4.4)；`app/build.gradle.kts` 应用该插件并新增 `firebase-bom:33.7.0` + `firebase-analytics` 依赖。初始化由 google-services 插件生成的资源 + Firebase `ContentProvider` 自动完成，无需改代码。
  2. **iOS**：`project.yml` 新增 Firebase SwiftPM 包(`firebase-ios-sdk`，固定 `exactVersion 12.19.3`) 及 `FirebaseAnalytics` / `FirebaseCore` 产品依赖；`App/AppDelegate.swift` 在 `didFinishLaunchingWithOptions` 调用 `FirebaseApp.configure()`；`App/GoogleService-Info.plist` 将 `IS_ANALYTICS_ENABLED` 由 `false` 改为 `true`。
- 版本选择：iOS 固定 12.x 系最终版（13.x 要求 Xcode 26.2+，12.x 可在更广 Xcode 解析，与 Amplify 固定 2.58.2 同理，因 `.xcodeproj` / `Package.resolved` 不入库）；Android 用 BoM 33.7.0（与 AGP 8.5.2 / compileSdk 36 兼容），Kotlin 使用本体模块而非 KTX。
- 验证：Android 本地 `gradlew :app:assembleDebug`（`processDebugGoogleServices` 通过 → google-services.json 被解析且包名 `com.tripqot.apk` 匹配；`checkDebugAarMetadata` 通过 → Firebase 依赖解析成功；`compileDebugKotlin` 通过）。iOS 由 `macos-26` CI（push `tripqot-ios/**` 触发 build job）用 XcodeGen 解析 SwiftPM 并编译验证。
- 备注：包名匹配以 Firebase 控制台注册为准（Android `com.tripqot.apk` / iOS `com.tripqot.app`）。

## 2026-12-13 — iOS 输出合规：Info.plist 增加 `ITSAppUsesNonExemptEncryption = false`

- 版本：无版本变更（仅配置）
- 范围：iOS
- 内容：`tripqot-ios/Resources/Info.plist` 新增 `ITSAppUsesNonExemptEncryption = false`，声明本 app 仅使用 Apple OS 标准加密（HTTPS/TLS）、不含需申报的加密算法。
- 效果：后续每次提交 App Store 时**自动跳过**「アプリの暗号化書類」问卷（对应 App Store Connect 提示），无需再逐次回答，也无需上传任何出口合规文档。
- 备注：符合 Apple 规则「仅使用 OS 内加密 → 无需文档」；若将来引入自研/非 OS 业界标准加密，须移除该键并重新评估。
- 验证：键已加入 `Resources/Info.plist`；由 `project.yml` 的 `INFOPLIST_FILE: Resources/Info.plist` 引用，`.xcodeproj` 为 CI 生成。

## 2026-12-13 — 修正 Android `google-services.json` 包名不一致

- 版本：无版本变更（仅配置）
- 范围：Android（Firebase 配置）
- 内容：`tripqot-android/app/google-services.json` 的 `android_client_info.package_name` 由 `app.tripqot.apk` 修正为 **`com.tripqot.apk`**，与实际 `applicationId`（`build.gradle.kts`）一致。
- 备注：当前 Android 未引入 Firebase SDK / 未应用 `com.google.gms.google-services` 插件，该文件暂未被构建引用；本次修正为前瞻性对齐。若后续启用 Firebase 推送/分析，须在 Firebase 控制台确认已注册包名 `com.tripqot.apk` 并重新下载该文件。
- 验证：与 `tripqot-android/app/build.gradle.kts` 的 `applicationId` 核对一致；iOS `GoogleService-Info.plist` 的 `BUNDLE_ID` 已与 `PRODUCT_BUNDLE_IDENTIFIER`(com.tripqot.app) 一致，无需修改。

## 2026-12-13 — 文档整理：三端功能对照表 + Android↔iOS 版本对照表（纳入项目规则）+ 更新原则

- 版本：无版本变更（仅文档）
- 范围：文档（`ANDROID_WEB_SYNC.md`・`AGENT_PROJECT_RULES.md`・`MODIFICATION_LOG.md`）
- 内容：
  1. **`ANDROID_WEB_SYNC.md` 由 Web↔Android 升级为 Web / Android / iOS 三端功能对照表**：标题、对象列表、§1 页面/路由、§2.1 旅程、§2.2 认证/用户、§2.3 掲板、§2.4 通知、§2.5 其他 全部改为五列（`功能 | Web | Android（APK） | iOS（App） | 状态`），逐行补上 iOS 实现来源（画面 `tripqot-ios/Features/*`，逻辑 `Core/State/AppState(+Profile/BbsSettings/Detail/Edit/QuickCreate)`）；确认三端路由（18 个）完全一致。
  2. **新增更新原则**：Web 原则上不再更新功能（仅修 bug）；新功能只在 Android 与 iOS 落地，两端功能/操作除系统差异外保持一致；更新任一端须确认其他环境是否需要一起更新。
  3. **`AGENT_PROJECT_RULES.md`**：§0 扩展为「跨平台功能同步与更新原则（强制）」并明确三端（Web / Android / iOS）；新增 **§0.1 Android ↔ iOS 版本对照表**（Android `versionCode 24` / `versionName 1.1.4` ↔ iOS `MARKETING_VERSION 1.0.0` / `build 31`）及规则「今后版本更新须同步维护本表 + 确认其他环境是否需要一起更新」；§6 修正 runner `macos-15` → **`macos-26`**（Xcode 26 / iOS 26 SDK）；§6.3 与 §7 检查清单补充版本对照表维护项。
- 验证：文档更新；三端路由与 iOS 实现来源经代码核对（`AppRoute.swift` ↔ `AppRoute.kt`）。
- 关联：承接上一条（iOS 发布链路打通，TestFlight build 1.0.0/31）。

## 2026-12-13 — 测试者添加方式确定：网页内部测试（细化「手順 C」）

- 版本：无版本变更（仅文档）
- 范围：`IOS_DEV_ENV_AND_PROCEDURE.md`（「手順 C」/ §8）
- 内容：
  1. 经用户确认，测试者 **`huang_hzcn@msn.com`** 采用**网页内部测试（Internal Testing）**方式加入——最快、构建**无需 Apple 审核**即可安装（本次未走 CI 自动加外部测试组：外部组需一次 Beta App Review，且 `upload_to_testflight` 的 `groups` 仅支持外部组）。
  2. 「手順 C」细化为 **C-1 内部 / C-2 外部**：明确**内部测试员必须先成为 App Store Connect 用户并设角色 ≥ Developer / App Manager / Marketing（只读角色不可用）且接受邀请**，再到 **TestFlight → 内部测试** 邀请；补充自动/手动分发构建、上限 100 人、构建 90 天过期等要点。
  3. §8「当前状态与待办」更新为对应的**内部测试**加入步骤。
- 验证：文档更新，可随时复核；实际加入由用户在 App Store Connect 网页执行。
- 关联：承接上一条（TestFlight 上传成功，build 1.0.0/31）。

## 2026-12-13 — 修复 TestFlight 上传校验：改用 iOS 26 SDK ランナー + 补齐 App 图标与 iPad 方向

- 版本：无版本变更（iOS 发布链路）
- 范围：**Apple/iOS CI**（`.github/workflows/ios-release.yml`）+ iOS 工程（`tripqot-ios/Resources/Info.plist`・`Resources/Assets.xcassets/AppIcon.appiconset/*`）
- 背景：用户按上一条提示在 App Store Connect Web UI 一次性手动作成 App 记录（名 `tripqot` / Bundle `com.tripqot.app` / SKU `tripqot-ios` / 主语言 日本語 / Apple ID `6846624477`）。随后 `workflow_dispatch` 复跑 run `49067897032`：`build` **通过**，`deploy_testflight` 的**前置校验通过**（日志 `Ready to upload new build to TestFlight (App: 6846624477)`，证明签名/归档/连接链路已全部打通），但 **Apple 上传校验失败（5 个 error，上传步骤 `upload_to_testflight`）**。本次逐项修复：
  1. **SDK 版本不足**：`SDK version issue. This app was built with the iOS 18.5 SDK. ... must be built with the iOS 26 SDK or later, included in Xcode 26 or later`。Apple 自 2026 年起强制以 iOS 26 SDK / Xcode 26+ 构建。→ 将 workflow 两个 job 的 `runs-on: macos-15`（Xcode 16.4 / iOS 18.5 SDK）改为 **`macos-26`**（Xcode 26.x / iOS 26 SDK）。
  2. **缺 App 图标**：`Missing required icon file ... iPhone ... '120x120'` 与 `... iPad ... '152x152'`。根因：`AppIcon.appiconset/Contents.json` 仅声明 1 条 `1024x1024`（universal/platform ios）却**无 `filename`、目录内无任何 PNG**。→ 生成真实 **1024×1024 不透明 PNG**（`AppIcon-1024.png`，蓝底白色地图钉，`Format24bppRgb` 无透明通道、无圆角），并在 `Contents.json` 补 `"filename": "AppIcon-1024.png"`。Xcode 14+ 单尺寸图标会据此自动生成 iPhone/iPad 所需全部尺寸。
  3. **缺 `CFBundleIconName`**：`Missing Info.plist value ... 'CFBundleIconName'`。→ 在 `Info.plist` 显式加入 `<key>CFBundleIconName</key><string>AppIcon</string>`（与 `ASSETCATALOG_COMPILER_APPICON_NAME: AppIcon` 一致）。
  4. **iPad 方向不全**：`Invalid bundle ... UISupportedInterfaceOrientations ... need ... PortraitUpsideDown ... for iPad multitasking`。原 `Info.plist` 仅 3 个方向。→ 补 `UIInterfaceOrientationPortraitUpsideDown`，使 `UISupportedInterfaceOrientations` 含 **Portrait / PortraitUpsideDown / LandscapeLeft / LandscapeRight 全 4 个方向**（同时满足 iPad 多任务要求）。
- 验证：✅ `workflow_dispatch` 复跑 run `49070432629`（commit `02e521c`）：`build`（macos-26 / Xcode 26）通过 → `deploy_testflight` 通过，日志 `Successfully uploaded the new binary to App Store Connect`，**TestFlight 出现构建 1.0.0 (build 31)**。5 个校验错误全部消除，发布链路全线打通。下一步：按「手順 C」加入测试者 `huang_hzcn@msn.com`。
- 关联：上一条（App 记录改为一次性人工创建 + 前置校验）。

## 2026-12-13 — 修正 deploy_testflight：App Store Connect 无法用 API Key 创建 App 记录（改为一次性人工创建 + 前置校验）

- 版本：无版本变更（iOS 发布链路）
- 范围：**Apple/iOS CI**（`app-store-assets/fastlane/Fastfile`）
- 内容：
  1. **现象（第二次失败）**：上一条新增的 `produce(api_key: ...)` 在 run `49064410780` 中 `build` 通过、`deploy_testflight` **失败**，报 `[!] Could not find option 'api_key' in the list of available options: username, app_identifier, ...`——**fastlane 2.242.0 的 `produce` 不接受 `api_key` 参数**。
  2. **根因（版本能力缺口）**：`api_key` 支持仅在较新版本（master）才加入 `produce`，2.242.0 尚无。
  3. **根因（平台硬限制，决定性）**：即便去掉 `api_key:`，`produce` 的 App 创建也走**旧 iTunes Connect API（Apple ID 会话 + 2FA）**，无法用 API Key 鉴权，在 CI 中会退化为交互式登录而失败。**Apple 官方 App Store Connect API 不提供“新建 App 记录”接口（`POST /v1/apps` 返回 403）**，任何角色 / 任何 Key 均不可创建。即：**App 记录的一次性创建只能人工完成**。
  4. **修复**：从 `Fastfile` 移除 `produce` 块（其上保留“为何不能自动创建”的说明注释），改为在 `upload_to_testflight` 前用 `Spaceship::ConnectAPI::App.find("com.tripqot.app")` 做**前置校验**——不存在则以清晰的 `UI.user_error!` 提示“请在 App Store Connect Web UI 一次性手动作成”。（参照/更新 App 的 GET、`sigh`、`upload_to_testflight` 均由 API Key 支持，不受此限制。）
- 验证：待（a）在 App Store Connect Web UI 一次性创建 `com.tripqot.app` 的 App 记录后，（b）`workflow_dispatch` 复跑确认 `upload_to_testflight` 通过（TestFlight 出现构建）。
- 关联：修正上一条（原方案 `produce(api_key:)` 不可行）。

## 2026-12-13 — 修复 deploy_testflight：App Store Connect 缺少 App 记录导致 upload_to_testflight 失败

- 版本：无版本变更（iOS 发布链路）
- 范围：**Apple/iOS CI**（`app-store-assets/fastlane/Fastfile`）
- 内容：
  1. **现象**：`build` 任务云端编译**首次通过**（run `49060434641`）；`workflow_dispatch` 全流程 run `49061281270` 中 `build` 通过，但 `deploy_testflight` **失败**，日志尾部为 `[!] Couldn't find app 'com.tripqot.app' on the account of '' on App Store Connect`（`fastlane finished with errors`，失败步骤 = 第 8 步 `upload_to_testflight`）。
  2. **已确认可用**：`create_keychain` → `import_certificate` → `sigh`（Found 1 matching profile / downloaded & installed）→ `increment_build_number`（25）→ `build_app`（ARCHIVE + 导出签名 IPA 均成功："Successfully exported and signed the ipa file"）全通过。签名（Apple Distribution + `tripqot AppStore Profile`）链路无问题。
  3. **根因**：`upload_to_testflight`（pilot）要求 App Store Connect 上**已存在** `com.tripqot.app` 的 App 记录；该记录从未创建（原计划为人工在 ASC 创建），故 pilot 找不到 App 而失败。
  4. **修复**：在 `Fastfile` 的 `upload_to_testflight` 之前新增 `produce(...)` 自动创建 ASC App 记录：`api_key: api_key` / `app_identifier: "com.tripqot.app"` / `app_name: "tripqot"`（与两端 `CFBundleDisplayName`・`app_name` 一致）/ `app_version: "1.0.0"`（与 `MARKETING_VERSION` 一致）/ `sku: "tripqot-ios"` / `company_name: "tripqot"`（Team 的首个 App，必需）/ `skip_devcenter: true`（Bundle ID 已在 Dev Portal 注册，仅创建 ASC 侧）。`produce` 幂等：初回创建，后续检测到既存 App 则跳过。
- 验证：待 `workflow_dispatch` 复跑确认 `produce` 创建成功且 `upload_to_testflight` 通过（TestFlight 出现构建）。
- 关联：上一条（修复 15+ 编译错误使 `build` 通过）。

## 2026-12-13 — 修复 iOS CI build 任务首次真实编译暴露的 15+ 编译错误

- 版本：无版本变更（iOS 编译修正）
- 范围：**Apple/iOS**（`tripqot-ios/Core/State/AppState.swift`・`AppState+BbsSettings.swift`・`AppState+Edit.swift`・`Core/Data/Repository.swift`・`Core/UI/PhotoPicker.swift`・`Core/UI/TripRouteOverviewMap.swift`）
- 背景：上一条修复使 `build`（编译验证）任务**首次真正编译**，遂暴露此前被 `-resolvePackageDependencies` 掩盖的一批编译错误（`** BUILD FAILED **`）。本次逐项修复：
  1. `AppState.refreshHome()`（非 async）直接调用 `loadPlans()/loadMyTabPlans()/loadRecommendPlans()`（async）→ 报「async call in non-concurrent context」。保持非 async 签名（`selectTab` 与 `HomeView` 的 `.refreshable` 均同步调用），内部改为 `Task { @MainActor in ... await ... }` 启动。
  2. `amplify-swift 2.58.2` 中 `Auth.getCurrentUser()` 返回**非可选**且为 `async throws`（不存在 `?` 链式）。4 处 `Amplify.Auth.getCurrentUser()?.username`（`refreshAuthInternal` / `signIn` / `signInAfterRegistration` / `ensureCurrentUserProfile`）改为 `(try? await Amplify.Auth.getCurrentUser().username)`。
  3. 类型 `AuthSignUpOptions` 在 2.58.2 **不存在** → 正确类型为 `AuthSignUpRequest.Options`（`signUp()`）。
  4. 类型 `AWSCognitoAuthSession` 在 2.58.2 **不存在** → 真实类型 `AWSAuthCognitoSession`（`AWSCognitoAuthPlugin` 模块），identity id 属性为 **`identityIdResult: Result<String, AuthError>`**（`fetchCognitoIdentityId()`）。
  5. `repo.postBbs(...)` 参数须按声明顺序（`channelId,topicId,topic,topicModifyType,content,replyPostId,postId,askAI,anonymous,ownername,tripPlanID,routeID,spotId`）。`AppState+BbsSettings.swift` 编辑投稿处实参顺序为 `postId:content:`（颠倒）→ 改为 `content:content, postId:postId`。
  6. `AppState+Edit.uploadTripPlanPhotosSuspend` 中 `getOrNull(gpsList,index)` 因 `gpsList: [(Double,Double)?]` 元素本身可选，返回双重可选 `(Double,Double)??`，`gps?.0` 取元组成员报错 → 改为 `getOrNull(gpsList, index) ?? nil` 展平为 `(Double,Double)?`。
  7. `PhotoPicker` 中 `selectedOrder: [String]` 误用 `.size`（Kotlin 习惯）2 处 → 改 `.count`（`:249`、`:376`）。
  8. `Repository.uploadImageOnce` 中 `Amplify.Storage.uploadFile(...).value` 返回值为 `String`（对象 key），非含 `.key` 的结构体 → `return result.key` 改 `return result`。
  9. `TripRouteOverviewMap.selectWaypoints` 形参 `max: Int` 遮蔽全局函数 `max()`，`max(idx, 0)` 报「cannot call value of non-function type 'Int'」→ 改 `Swift.max(idx, 0)`。
  10. `ensureCurrentUserProfile` 中 `username ?? (try? await Amplify.Auth.getCurrentUser().username)` 报「'async' call in a function that does not support concurrency」——`??` 右操作数是 `@autoclosure`，其内不允许 `await` → 改为先 `if let username { name = username } else { name = try? await ... }`。
  11. 同函数内 `if let existing = try? await repo.getUser(...), let existing` 与 `..., let again` 报「initializer for conditional binding must have Optional type, not 'UserProfile'」——`try?` 自 SE-0230 起**不再产生双重可选**（会展平），故第二次 `let` 绑定多余 → 删除第二个绑定。
- 验证：待云端复跑 `build` 任务确认全工程编译通过；随后 `deploy_testflight` 归档 → `upload_to_testflight`。
- 关联：上一条（pin amplify-swift 2.58.2 / 真实 amplify 配置 / compile-check 任务真正编译）。

## 2026-12-13 — 修复 iOS archive：固定 amplify-swift 版本 + 补齐 API 插件与实体 Amplify 配置 + 修正编译验证任务

- 版本：无版本变更（iOS 编译 / 运行时配置）
- 范围：**Apple/iOS**（`tripqot-ios/project.yml`・`App/TripqotApp.swift`・`Resources/amplifyconfiguration.json`・`.gitignore`）+ CI（`.github/workflows/ios-release.yml`）
- 内容：
  1. **现象（archive 失败）**：`build_app` 的归档在编译依赖 `amplify-swift` 时报
     `Amplify/Categories/API/Operation/NondeterminsticOperation.swift:87:58: error: call to method 'run' in closure requires explicit use of 'self' ...`（`** ARCHIVE FAILED **`）。
  2. **根因**：`project.yml` 用 `from: 2.30.0` 且 `.xcodeproj`（含 `Package.resolved`）为 Git 管理外，CI 每次都解析到**最新版** `amplify-swift 2.65.0`；该版本在 `macos-15` ランナー（Xcode 16.4 / Swift 6）下无法编译。此前“编译验证”任务未真正编译（见第 5 条），因此长期未暴露。
  3. **修复（一）**：`project.yml` 将 Amplify 依赖由 `from: 2.30.0` 改为 **`exactVersion: 2.58.2`**（已知可在该ランナー编译的版本），使解析结果确定性。
  4. **修复（二）**：iOS 端 `GraphQLClient` / BBS 等功能经 `Amplify.API` 使用 AppSync，但 target 只依赖 Auth/Storage 插件，运行时会报“API plugin not found”。新增依赖 `AWSAPIPlugin` 并在 `TripqotApp.configureAmplify()` 中 `Amplify.add(plugin: AWSAPIPlugin())`（与 Android 端一致）。
  5. **修复（三）**：`Resources/amplifyconfiguration.json` 原被 `.gitignore` 排除，CI 归档的 App 不含实体后端配置（`Amplify.configure()` 会抛错、认证/存储/API 全部不可用）。现将其**纳入版本管理**（内容与 Android `res/raw/amplifyconfiguration.json` 一致：Cognito PoolId / IdentityPool / AppSync endpoint / S3 バケット，均为客户端公开值，无秘密信息），并移除 `.gitignore` 中对应排除项。
  6. **修复（四）**：`build`（编译验证）任务原命令含 `-resolvePackageDependencies`，实测只解析依赖、**并未编译**，导致编译错误被漏检。移除该参数，使该任务真正执行 `build`。
- 验证：待云端复跑。预期 `build` 任务首次真实编译全工程；`deploy_testflight` 归档通过并进入 `upload_to_testflight`（另需 App Store Connect 存在 `com.tripqot.app` 的 App 记录）。
- 关联：见下一条（`.p12` 格式 / 签名身份 / SPM 签名）。

## 2026-12-13 — 修复 iOS TestFlight 部署：.p12 密码/格式导致签名身份缺失 + showBuildSettings 超时

- 版本：无版本变更（CI / 发布配置）
- 范围：**Apple/iOS**（GitHub Secrets 内容更新、`.github/workflows/ios-release.yml`）
- 内容：
  1. **现象**：`workflow_dispatch` 的 `deploy_testflight` 在 `sigh` 步骤失败，报 `Could not find a matching code signing identity for type 'AppStore'`。
  2. **根因（一）**：`import_certificate` 实际**静默失败**——CI 日志显示 `security: SecKeychainItemImport: MAC verification failed during PKCS12 import (wrong password?)`（退出码仍为 0），keychain 内无可用签名身份，`sigh` 随即报错。即原 `APPSTORE_P12_BASE64` / `APPSTORE_P12_PASSWORD` 两个 Secret 的内容与 `.p12` 不匹配。
  3. **根因（二）**：本地核对的 `.p12` 由 OpenSSL 3 默认参数导出（`PBES2/PBKDF2/AES-256-CBC + SHA-256 MAC`）。macOS 传统导入 API（`security import` / `SecKeychainItemImport`）对 PBES2 解析不良，会误报 "MAC verification failed"。
  4. **修复（一）**：改用**传统 PKCS#12 算法**重新导出：`-certpbe PBE-SHA1-3DES -keypbe PBE-SHA1-3DES -macalg sha1`（SHA-1 MAC + 3DES）。源用现有证书 `dist.cert.pem` + 私钥 `dist.key.pem`（指纹 `74:D6:4F:...:F3:8B:10:0C`，CN `Apple Distribution: tripqot Inc. (B822656AZG)`），口令 `tripqot`；base64 与口令分别写回 GitHub Secrets `APPSTORE_P12_BASE64` / `APPSTORE_P12_PASSWORD`。本地 `tripqot-ios/_credentials/dist.p12`(+`.b64`) 同步更新（`.gitignore` 排除，不入库）。
  5. **修复（二）**：`build_app` 在 SPM 依赖解析（约 5 分钟）后调用 `xcodebuild -showBuildSettings` 超时（fastlane 默认 base 3s）。在 workflow 的 fastlane 步骤新增 `FASTLANE_XCODEBUILD_SETTINGS_TIMEOUT=300`、`FASTLANE_XCODEBUILD_SETTINGS_RETRIES=10`。
  6. **修复（三）**：`build_app` 归档失败——`** ARCHIVE FAILED ** / Validate plug-in "SmithyCodeGeneratorPlugin" in package "smithy-swift"`。`aws-sdk-swift` 经 `smithy-swift` 使用 Swift Package 构建工具插件，CI 非交互环境无法确认插件可信。`Fastfile` 的 `build_app` 追加 `xcargs: "-skipPackagePluginValidation -skipMacroValidation"`。
  7. **修复（四）**：追加 `xcargs` 后归档仍失败，新错误为多个 SPM 包目标报 `Signing for "smithy-swift_SmithyCodegenCore" requires a development team`（`Amplify_AWSS3StoragePlugin` / `aws-sdk-swift_AWSClientRuntime` 等同）。根因：`build_app` 传入的 `codesigning_identity: "Apple Distribution"` 会被写成全局 `CODE_SIGN_IDENTITY` 覆盖**所有**目标（日志 `note: Using codesigning identity override: Apple Distribution`），SPM 包内的工具/框架目标因此要求 dev team。修复：**删除 `build_app` 的 `codesigning_identity`**，签名身份改由 `project.yml`（CODE_SIGN_IDENTITY/DEVELOPMENT_TEAM/PROFILE）与 `export_options` 指定，避免波及 SPM 目标。
- 验证：修复后云端 run `49049259263`——`import_certificate` / `sigh` **通过**；run `49050533845`——`sigh` 命中已存在描述文件（`Found 1 matching profile(s)`）、`increment_build_number` 通过；run `49052068439`——插件验证通过，但暴露第 7 条 SPM 签名问题，已修复待复跑。
- 发布：签名身份问题已解决；`upload_to_testflight` 仍须 App Store Connect 存在 `com.tripqot.app` 的 App 记录（见下方历史条目说明）。

## 2026-12-13 — 补齐 iOS 全部缺失画面：从 Android(Compose) 移植 14 个画面

- 版本：无版本变更（iOS 功能补齐）
- 范围：**Apple/iOS**（`tripqot-ios/Features/**` 新增 10 个文件）+ 共享支持层（前序会话已完成 5 个文件）
- 内容：
  1. **背景**：`App/RootView.swift` 的 `ContentHost` 分派了 18 个画面，此前 iOS 仅实现 4 个（HomeView / AccountView / LikedPlansView / CommentedPlansView），其余 14 个 struct 缺失，iOS 无法编译。
  2. **本次新增**（逐一对照 Android `ui/*.kt` 移植，UI 文案/交互保持一致）：
     - `Features/Trips/TripDetailView.swift`（← `TripDetailScreen.kt`）：旅程详情、翻译行、点赞/推荐/分享/引用/导出(CSV/PDF)、编辑/删除、路线卡、地点行(地图打开/视频)、评论与地点评论弹层、视频播放(YouTube/TikTok/Web 用 WKWebView，上传视频用 AVPlayer)。
     - `Features/Trips/TripCreateView.swift`（← `TripCreateScreen.kt`）：手动作成 + 照片快速作成两种模式。
     - `Features/Trips/TripEditView.swift`（← `TripEditScreen.kt`）：属性编辑、路线/地点增删改、照片上传与缩略图/备注、视频上传、发布(公开范围)。
     - `Features/Bbs/BbsViews.swift`（← `BbsScreen.kt`）：`BbsHomeView`/`BbsChannelView`/`BbsTopicView`，频道/话题/投稿、发帖与回复、订阅(实时)。
     - `Features/Notifications/NotificationsView.swift`（← `NotificationsScreen.kt`）。
     - `Features/AiChat/AiChatView.swift`（← `AiChatScreen.kt`）：AI 顾问对话（首次问答 + 追问，Markdown 渲染）。
     - `Features/UserPage/UserPageView.swift`（← `UserPageScreen.kt`）：他人/自己主页、统计、公开旅程。
     - `Features/Profile/ProfileEditView.swift`（← `ProfileEditScreen.kt`）：显示名/自我介绍/SNS/头像上传。
     - `Features/Settings/SettingsViews.swift`（← `SettingsScreens.kt`）：`SettingsView`/`NoticesView`/`FeatureRequestView`/`WithdrawalView`。
  3. **跨端映射约定**：`@Composable(vm)` → `struct(View){ let app: AppState }`；`LazyColumn`→`ScrollView`+`LazyVStack`；`pullToRefresh`→`.refreshable`；`LaunchedEffect`→`.task(id:)`；`vm.x`→`app.x`；`Card`→`VStack`+`Theme.surfaceLight`+圆角 12；`DropdownMenu`→`Menu`；`AlertDialog`→`.alert`/`.sheet`；WebView/VideoView→WKWebView/AVPlayer；标准相册选择→PhotoKit(`GalleryPhotoPicker`，保留 EXIF GPS)。
  4. **兼容性差异（有意）**：Android `Semaphore` 并发 → iOS 顺序 `await`；`SafeGson`→`SafeJson`。均为等价语义，非缺陷。
  5. **修复发布隐患**：`tripqot-ios/project.yml` 的 `DEVELOPMENT_TEAM` 由占位符 `"YOUR_TEAM_ID"` 改为真实 Team ID `B822656AZG`（无签名编译验证不校验该项，但 `deploy_testflight` 的手动签名必需，否则签名必然失败）。
  6. **文档**：新增 `IOS_DEV_ENV_AND_PROCEDURE.md`（iOS 开发环境与操作手順：本地编辑 + 云端构建、CI 流程、密钥 Secrets、日常开发/TestFlight 发布/加入测试者/提审手順、当前状态）。
- 验证：
  - **云端 `build` 编译验证通过**：GitHub Actions run `49045667607`（commit `e8a373c`），`xcodegen generate` + `xcodebuild Release -destination generic/platform=iOS CODE_SIGNING_ALLOWED=NO` 全绿。
  - **Android 功能对等审计**：路由 18/18 一致，功能约 98%+ 对齐；无实质缺失（仅 iOS 按平台特性不含「应用内更新提示」「系统密码管理器」）。
  - `Features/**` 无重复顶层符号、无遗留 `TODO(iOS)` 缺失 API 标记。
- 发布：`build` 已通过；TestFlight 上传仍**待人工在 App Store Connect 创建 App 记录**（Bundle ID `com.tripqot.app`，Apple 平台限制无法用 API 创建），创建后按文档「手順 B」`workflow_dispatch` 复跑，并按「手順 C」加入测试者 `huang_hzcn@msn.com`。

## 2026-12-12 — 修复 iOS TestFlight 三次失败：Distribution 证书已达上限（改为预置证书 .p12 固化进 CI）

- 版本：无版本变更（CI / 发布配置）
- 范围：**Apple/iOS**（`app-store-assets/fastlane/Fastfile`、`.github/workflows/ios-release.yml`、`tripqot-ios/.gitignore`）
- 内容：
  1. **现象**：`deploy_testflight` 的 fastlane `cert` 步骤失败，报 `Could not create another Distribution certificate, reached the maximum number of available Distribution certificates.`
  2. **根因**：每次 CI 运行都在**临时 keychain** 内用 `cert` 新生成一张 Apple Distribution 证书（私钥随 runner 销毁），账号的 Distribution 证书配额（实测为 2 张）被迅速占满；且 Apple 不会回传已发证书的私钥，无法复用旧证书。
  3. **修复思路**：改成**一次性预置证书**——从 Windows 侧经 App Store Connect API（.p8 签 ES256 JWT）**只生成一张** Distribution 证书（id `9K7547KDRK`，CN `Apple Distribution: tripqot Inc.`），本地用 Git 自带 openssl 生成 CSR → 上传 → 取回证书 → 打包为 `.p12`（含私钥）。先删除 2 张由旧 CI 生成的、私钥已丢失的无效证书腾出配额。
  4. **固化进 CI**：`.p12`（base64）与其口令写入 GitHub Secrets `APPSTORE_P12_BASE64` / `APPSTORE_P12_PASSWORD`；`Fastfile` 的 lane 改为 `create_keychain` → `import_certificate`（导入预置 .p12）→ `sigh`（仅生成/复用描述文件）→ `build_app` → `upload_to_testflight`，**不再调用 `cert`**（不再消耗证书配额）。`ios-release.yml` 补上这两个 Secrets 的 env 映射。
  5. **安全**：`tripqot-ios/.gitignore` 追加忽略 `_credentials/`（连同 `*.p8`/`*.p12`/`*.cer`/`*.mobileprovision`，私钥与证书绝不入库）。
- 验证：`GET /v1/certificates` 确认删除后仅剩 1 张有效 Distribution 证书；`POST /v1/certificates` 返回 201，证书/F12 落地于 `_credentials/dist.p12`；6 个 Secrets 经 GitHub API 写入成功（204/201）。
- 发布：**签名链路已整备**；TestFlight 上传仍**受阻于 App Store Connect 应用记录须人工创建**（见下条），创建后 `workflow_dispatch` 复跑。

## 2026-12-12 — 修复 iOS TestFlight 二次失败：App ID 未注册（用 App Store Connect API 注册）

- 版本：无版本变更（CI / 发布配置）
- 范围：**Apple/iOS**（Apple 开发者账号资源 + `app-store-assets/fastlane/Fastfile` 无改动）
- 内容：
  1. **现象**：`sigh` 步骤失败，报 `Could not find App ID with bundle identifier 'com.tripqot.app'` → `[!] Could not find App with App Identifier 'com.tripqot.app'`。
  2. **根因**：`com.tripqot.app` 尚未在 Apple 开发者门户（Certificates, Identifiers & Profiles）注册，故 `sigh` 无法创建描述文件、后续也无法上传 TestFlight。
  3. **试过但不可行**：fastlane `produce` 不支持 `api_key` 认证参数（需交互式 Apple ID + 2FA），且 Apple 公开 REST API（`POST /v1/apps`）**不支持创建 App Store Connect 应用记录**——该记录只能在 App Store Connect 网页端手动创建（Apple 平台限制）。
  4. **实际修复**：改用 App Store Connect API（`.p8` 签 ES256 JWT）调用 `POST /v1/bundleIds`，成功注册 Bundle ID `com.tripqot.app`（资源 id `XUVLRVUVAZ`，seedId `B822656AZG`）。
  5. **仍需人工**：在 App Store Connect →「我的 App」→「+」新建 App（选 Bundle ID `com.tripqot.app`），App 记录无法用 API 自动创建。
- 验证：`POST /v1/bundleIds` 返回 201 Created；`GET /v1/bundleIds?filter[identifier]=com.tripqot.app` 可查到。等待人工建 App 后复跑 CI。
- 发布：**受阻于 App Store Connect 应用记录须人工创建**，创建后重新 `workflow_dispatch` 触发 TestFlight 上传。

## 2026-12-12 — 修复 iOS TestFlight 首次云端发布失败：sigh 传入非法参数 keychain_path

- 版本：无版本变更（CI / 发布配置）
- 范围：**Apple/iOS**（`app-store-assets/fastlane/Fastfile`）
- 内容：
  1. **现象**：首次 `workflow_dispatch` 触发 `tripqot iOS Cloud Release`，`build` 任务在 `macos-15` **成功**（xcodegen + `xcodebuild CODE_SIGNING_ALLOWED=NO` 全通过），但 `deploy_testflight` 任务**失败**于 fastlane `sigh` 步骤。
  2. **根因**：`sigh` 不支持 `keychain_path` / `keychain_password` 参数（仅 `cert` 支持），传参报错 `Could not find option 'keychain_path' in the list of available options`。此前 `cert` 步骤已成功（自动生成并导入 Apple Distribution 证书 `P3SZJB4HG8`），证明 API Key / Issuer / Team ID 链路本身可用。
  3. **修复**：从 `sigh` 调用中移除这两个参数；默认 keychain 已由 `create_keychain(default_keychain: true)` 切换，无需再传。
- 验证：GitHub Actions run `48988621971` 暴露上述错误；本地静态校验 Fastfile 语法；修复后需重新 `workflow_dispatch` 复跑验证。
- 发布：**首次发布失败并已修复**，待重新触发 TestFlight 上传。

## 2026-12-12 — iOS TestFlight 发布链路：改用 Fastlane cert / sigh 在云端自动生成证书与描述文件

- 版本：无版本变更（CI / 发布配置）
- 范围：**Apple/iOS**（`app-store-assets/fastlane/Fastfile`、`.github/workflows/ios-release.yml`）
- 内容：
  1. **背景**：用户仅有 Windows 设备、无本地 Mac，无法从「钥匙串访问」导出 `.p12` 分发证书，原方案（预置 `.p12` / `.mobileprovision`）无法落地。
  2. **改造**：`Fastfile` 的 `deploy_testflight` lane 改为**全程在 CI 内完成签名准备**——用 App Store Connect API Key 依次调用 `create_keychain`（临时 keychain）→ `cert`（自动生成/取得 Apple Distribution 证书 + 私钥）→ `sigh`（自动生成/取得名为 `tripqot AppStore Profile` 的 App Store 描述文件），再 `build_app` + `upload_to_testflight`。
  3. **流水线精简**：`ios-release.yml` 删除「Install Apple Certificate and Provisioning Profile」步骤（不再需要 `BUILD_CERTIFICATE_BASE64` / `P12_PASSWORD` / `PROVISIONING_PROFILE_BASE64` 三个 Secrets）；fastlane 步骤补上缺失的 `APPSTORE_TEAM_ID`；keychain 清理路径改为 `~/Library/Keychains/tripqot_ci.keychain-db`。
  4. **Secrets 收敛为 4 个**：`APPSTORE_KEY_ID` / `APPSTORE_ISSUER_ID` / `APPSTORE_P8_BASE64` / `APPSTORE_TEAM_ID`（已用 Node + libsodium sealed-box 加密写入 `darkco0/tripqot-dev-docs`）。
- 验证：4 个 Secrets 经 GitHub API 确认写入成功（`total_count=4`）；本地静态校验 Fastfile / ios-release.yml 语法；**实际签名与上传须在云端 `macos-15` 执行**。
- 发布：**未执行**打包上传，待提交推送后手动 `workflow_dispatch` 触发。

## 2026-12-12 — 修复 iOS 云端构建：macOS Runner 标签 macos-14 → macos-15

- 版本：无版本变更（CI / 构建配置）
- 范围：**Apple/iOS**（`.github/workflows/ios-release.yml`）+ 文档 / 项目规则
- 内容：
  1. **根因**：GitHub 已于 **2026-11-02 退役 `macos-14` Runner 镜像**；`runs-on: macos-14` 的任务无法调度，被 GitHub 在「分配 Runner 之前」秒级取消（零 step 执行、日志为空、重跑复现）。
  2. **修复**：`ios-release.yml` 两个任务（`build` / `deploy_testflight`）的 `runs-on` 改为 **`macos-15`**；同步更正 `iOS_APP_BUILD_AND_RELEASE_PLAN.md` 模板、`AGENT_PROJECT_RULES.md`、`.cursor/rules/tripqot-project.mdc` 中的标签。
  3. **结果**：`build`（免开发者账号编译验证）在云端 **`macos-15` 构建成功**（Checkout → xcodegen generate → xcodebuild `CODE_SIGNING_ALLOWED=NO` 全部通过）；`deploy_testflight` 仍按设计 skipped（push 事件）。
- 验证：GitHub Actions run `48958528978`（sha `62a86d7`）**success**。
- 发布：仅修复并验证编译；**未执行 iOS 打包上传**，TestFlight 待账号就绪后再手动触发。

## 2026-12-12 — 新增 iOS（tripqot-ios）开发环境与云端构建发布流水线；项目规则加入「跨端功能同步」

- 版本：无 Android 版本变更（新增 **Apple/iOS** 工程骨架；Android 侧无改动）
- 范围：**Apple/iOS**（新增 `tripqot-ios/`、`app-store-assets/`、`.github/workflows/`）+ 文档 / 项目规则
- 内容：
  1. **按 [`iOS_APP_BUILD_AND_RELEASE_PLAN.md`](iOS_APP_BUILD_AND_RELEASE_PLAN.md) 搭建 iOS 开发环境**：Swift + SwiftUI + AWS Amplify Swift（SPM）+ XcodeGen。
     - `tripqot-ios/project.yml`：XcodeGen 声明式工程（iOS 17.0+，`com.tripqot.app`，`SWIFT_STRICT_CONCURRENCY=complete`；`.xcodeproj` 不入库）。
     - `App/`（TripqotApp / AppDelegate / RootView）、`Core/`（`Network/OpenRouterNetworkService` actor、`Media/PhotoMetadataReader` EXIF+GPS、`Location/ReverseGeocoder` MKLocalSearch）、`Features/`（Auth / Moments / Community）。
     - `Resources/`（`Info.plist` 日文权限文案、`Assets.xcassets`、`amplifyconfiguration.template.json`）；`configs/`（Debug/Release.xcconfig + `Secrets.example.xcconfig`，`#include?` 可选包含）。
     - `ci_scripts/`（Xcode Cloud：`ci_post_clone.sh` 装 xcodegen 生成工程 / `ci_pre_xcodebuild.sh` 注入密钥 / `ci_post_xcodebuild.sh` 清理）。
  2. **云端构建与发布流水线**：
     - `app-store-assets/`：`Gemfile` + `fastlane/Appfile` + `fastlane/Fastfile`（`deploy_testflight` lane，走 App Store Connect API Key）。
     - `.github/workflows/ios-release.yml`：`build` 任务（**免开发者账号编译验证**，`CODE_SIGNING_ALLOWED=NO`）push 时自动运行；`deploy_testflight` 任务**仅手动 `workflow_dispatch`** 触发（需账号/证书/API Key）。
  3. **项目规则新增「跨端功能同步」**：[`AGENT_PROJECT_RULES.md`](AGENT_PROJECT_RULES.md) 新增 §0 与 §6（iOS 构建/发布流程），[`.cursor/rules/tripqot-project.mdc`](.cursor/rules/tripqot-project.mdc) 同步更新。今后**功能修改/追加除「单个平台单独 bug」外，Android 与 Apple 两端必须同步**。
  4. 根 `.gitignore` 增补 iOS 产物与密钥（`*.p8` / `*.p12` / `*.cer` / `*.mobileprovision` / `Secrets.xcconfig` / `amplifyconfiguration.json` 等）。
- 验证：本机为 Windows（**无 swift / xcodegen / ruby / xcodebuild**），已完成本地静态校验（`project.yml` / `ios-release.yml` YAML、`Info.plist`、各 `Contents.json` / `amplifyconfiguration.template.json` JSON 全部通过）；**Swift 实际编译须在云端 `macos-15` 执行**。
- 发布：本次仅搭建环境与 CI，**未执行 iOS 打包上传**；TestFlight 实测待用户准备 Apple 开发者账号后再执行。

## 2026-12-12 — APK 2 项改进：照片导入可关闭 AI 注释自动生成 / 翻译追加西班牙语

- 版本：Android（`versionCode` 23 → 24，`versionName` 1.1.3 → 1.1.4）
- 范围：Android（`tripqot-android/app/src/main/java/com/tripqot/app/`）
- 内容：
  1. **照片导入画面可关闭 AI 注释自动生成**：`TripCreateScreen`「写真から作成」追加勾选项「地点のメモを AI で自動生成する」（**默认勾选**）。取消勾选后 `AppViewModel.startQuickCreateFromPhotos(generateNote=false)` → `makeQuickRoutesFromPhoto` → `quickCreateRoute`，**地点名・住所・最寄り駅・営業時間等仍自动填入**，但**不写 `spot.note`**（メモ由用户自行输入，保留个人风格）。
  2. **翻译语言追加西班牙语**：`TripDetailScreen.TRANSLATE_LANGUAGES` 新增 `"es" to "Español"`（原有 ja/en/zh-CN/zh-TW/ko）。后端 `getTranslatedTripPlan` 的 `TARGET_LANG_NAMES` 已含 `es: Spanish`，无需改后端。
- 验证：`.\gradlew.bat :app:compileDebugKotlin --no-daemon` **BUILD SUCCESSFUL**（仅有既有 deprecated WARNING）
- 发布：按 §3 流程 → alpha 封闭测试（1.1.4 / VC24）

## 2026-12-12 — APK 3 项改进：通知未读徽标刷新 / 每日地点上限 10→50 / 地点のメモ与移動のメモ分离

- 版本：Android（`versionCode` 22 → 23，`versionName` 1.1.2 → 1.1.3）
- 范围：Android（`tripqot-android/app/src/main/java/com/tripqot/app/`）
- 内容：
  1. **通知未读徽标（小圆点）刷新时机**：`AppViewModel.refreshNotificationBadge()` 原本只在 `loadProfile()` 末尾调用；若 `loadProfile()` 中途抛错就永远不会计算徽标，导致通知 icon 不显示未读点。现改为 **`selectTab()`（切换底部标签时）** 与 **`MainActivity` 的 `ON_RESUME`（从后台恢复时）** 都调用 `refreshNotificationBadge()`，与 Web 版 `header.tsx`（每次显示都判定未读）一致。判定逻辑不变：`checkedLastNoticeOn < 最新 notifiedOn` 且 `isDisplayUnreadMark != false` 时显示圆点。
  2. **每日地点上限 10 → 50**：`AppViewModel.MAX_SPOT_NUM` 由 `10` 改为 `50`，对齐 Web 版 `Constant.ts` 的 `MAX_SPOT_NUM=50`（电车换乘/上下车等需要 10 个以上地点的场景）。
  3. **地点のメモ与移動のメモ分离**：`TripEditScreen.SpotEditDialog` 原本没有「移動のメモ」输入框，且保存时写死旧的 `spot.transportationNote`，导致移动备注无法编辑。现新增 `transportationNote` 输入状态与「移動のメモ」字段；原「メモ」标签改为「地点のメモ」。保存时分别写入 `note`（地点のメモ）与 `transportationNote`（移動のメモ），与 Web 版 `edit-spot` 的两个独立输入一致。
- 验证：`.\gradlew.bat :app:compileDebugKotlin --no-daemon` **BUILD SUCCESSFUL**（仅有既有 deprecated WARNING）
- 发布：待按 §3 流程执行（构建 AAB → alpha 封闭测试 → 验收 → production）

## 2026-12-12 — tripqot.com 主页改为 Google Play 下载；澄清商店「(ベータ版)」显示

- 版本：无代码变更（网站 LP / Play 调研）
- 范围：网站（S3/CloudFront）、Play Console、文档
- 内容：
  1. **tripqot.com 主页**：把 Android 下载区由 APK 直链（`/apk/tripqot.apk`）改为 **Google Play 商店链接** `https://play.google.com/store/apps/details?id=com.tripqot.apk`，标题「Google Play で入手」，删除「提供元不明のアプリ」等 APK 提示；已 `s3 cp` 到 `s3://tripqot.com/index.html` 与 `s3://www.tripqot.com/index.html` 并做了 CloudFront 失效（E187YS7HKSIUXA / E1CQ23WZIRA52S）。
  2. **全站排查**：网站（index/privacy/terms/child-safety/css/js）**无「ベータ版」字样**（仅 CSS 类名 `.beta`，不影响显示）。
  3. **Play 名称澄清**：`listings` 各语言 title 均为纯 `tripqot`；用户看到的 **「tripqot (ベータ版)」是 Google 对封闭测试参与者自动追加的后缀**，非标题。已尝试用 API 结束封闭测试（清空 alpha releases → 500/空操作；halt → 500），**API 无法结束**，只能 Console「Deactivate track」或测试者自行退出计划。详见 `AGENT_PROJECT_RULES.md §3.6`。
  4. 过程中误建的 alpha `draft` release 已清除，alpha 恢复为单一 `completed 1.1.2(VC22)`；production 保持 `completed 1.1.2(VC22)`。
- 发布：LP 已部署并失效；Play 侧无实质变更（保持现状）

## 2026-12-12 — 发布流程规约：版本先走封闭测试(alpha)，验收通过后再上产品版

- 版本：无代码变更（流程 / 文档）
- 范围：Play Console / 文档
- 内容：
  1. `AGENT_PROJECT_RULES.md` §3 顶部新增**强制发布流程**：构建 AAB → 上传 **alpha（closed testing）** → tester 实测验收 → 才提升到 **production**；**禁止直接把新版本发布到产品版**（仅用户明确指示时才可跳过）。
  2. §3.3 增加顺序提醒；新增 **§3.5「提升到产品版（仅封闭测试通过后）」**（前置条件 + 脚本示例 + `countryTargeting` 限制说明）。
  3. API 现状核对：`com.tripqot.apk` 的 alpha（封闭测试）已有 **1.1.2 / VC22 completed**；production 亦有 **1.1.2 / VC22 completed**（1.1.2 为直上产品版的例外）。
- 发布：无发版动作；仅为流程规约与现状核对

## 2026-12-12 — 新包 com.tripqot.apk：商店文案补齐多语言（en / zh-CN / zh-TW / ko）

- 版本：无代码变更（Play 商店文案）
- 范围：Play Console / 脚本
- 内容：
  1. 以 **ja-JP 为母版**，补齐 4 种语言的商店文案（标题 / 简短说明 / 完整说明）：**en-US、zh-CN、zh-TW、ko-KR**
  2. 脚本：`play-store-assets/upload_listings_i18n.py`（可重复执行，含长度校验）
  3. API 校验：`listings` 现含 **ja-JP / en-US / zh-CN / zh-TW / ko-KR** 共 5 种语言
- 发布：文案变更已通过 API 提交；Console 若提示需另行「審査に送信」，需手动送审

## 2026-12-12 — 新包 com.tripqot.apk：1.1.2 发布到产品版(production)

- 版本：Android **1.1.2** (`versionCode` 22)
- 范围：Play Console / 脚本
- 内容：
  1. 前置：Console「価格と配信 → 国と地域」已选 **177 国**（production 轨道国家数 0 → 177，restOfWorld=true）
  2. 用 SA 脚本 `play-store-assets/publish_production_112.py` 将 1.1.2 / VC22 推送至 **production** 轨道，`status=completed`，含 ja-JP / en-US release notes
  3. API 校验：production 轨道 release `name=1.1.2`、`versionCodes=[22]`、`status=completed`
- 发布：产品版 **已提交审核**（審査中）；通过后自动向 177 国公开。商店可见需等审核通过

## 2026-12-12 — 澄清：组织账号无封闭测试门槛；「12人×14天」仅指旧包 com.tripqot.app

- 版本：无代码变更（文档 / 认知纠错）
- 范围：Play Console / 文档
- 内容：
  1. 开发者账号 `tripqot.com` 为 **組織アカウント（组织账号）**（ID `7762524091259429906`）→ **不适用**「封闭测试 ≥12 人 opt-in × 14 天」门槛（该门槛**仅限個人账号**）。
  2. 本日志中「产品版仍未开通：要求封闭测试 12 人×14 天、当前 opt-in 6 人、产品版『非アクティブ』」那条记录，调查对象是**旧包 `com.tripqot.app`**（app id `4974426917257153968`，**已下架退役**），**与新包无关**，请勿据此判断新包。
  3. **当前上架包 = `com.tripqot.apk`**（app id `4972766542848139214`）。
- 发布：新包**无**封闭测试人数/时间门槛；上产品版仅需在 Console「**価格と配信 → 国と地域**」选择国家/地区（产品版轨道国家数当前 = 0，alpha 为 177 国）。

## 2026-12-12 — 旧包 com.tripqot.app：下架加固（非公開 + Alpha 暂停 + 脚本拦截）

- 版本：无代码版本 bump
- 范围：Play Console / 脚本 / 文档
- 内容：
  1. 旧应用（app id `4974426917257153968`）维持 **非公開**；永久删除按钮仍禁用（「このアプリは削除できません」，有历史安装时包名通常不可复用）
  2. Alpha 轨道已 **一時停止**（此前 1.1.1 halted 后仍会回退到 1.0.16）；暂停变更已提交审查
  3. 所有仍写 `PACKAGE=com.tripqot.app` 的上传/promote 脚本加硬拦截 `REFUSED`；`AGENT_PROJECT_RULES.md` 包名改为 **`com.tripqot.apk`**
- 发布：旧包不再向新用户/测试轨道分发；后续只推 `com.tripqot.apk`

## 2026-12-12 — 新包 com.tripqot.apk：上架声明完成 + 封闭测试提交审查

- 版本：Android **1.1.2** (`versionCode` 22)
- 范围：Play Console
- 内容：
  1. 新应用 `com.tripqot.apk` 声明与商店项齐备：隐私政策、广告、行政/金融/健康、广告 ID、登录详情、IARC、受众 13+、Data Safety、分类「旅行＆地域」、联系邮箱、ja-JP/en-US 商店文案与图片、READ_MEDIA_IMAGES 权限说明
  2. 封闭测试 Alpha：178 国、TripqotTester 邮件列表、release notes（ja/en）；1.1.2 / VC22 保存至「公開の概要」
  3. 「16 件の変更を審査に送信」已确认；状态为 **審査中の変更**（先跑约 14 分钟 quick check，完成后自动送审）
- 发布：Play 封闭测试 **审查中**（非可下载）；API `completed` 仍不可用于 draft 应用；商店上架需等审查通过

## 2026-12-12 — 新包名 com.tripqot.apk：1.1.2 创建 + draft alpha + 网站 APK

- 版本：Android **1.1.2** (`versionCode` 22)
- 范围：Android / Play Console / S3
- 内容：
  1. `applicationId` 改为 **`com.tripqot.apk`**（Kotlin namespace 仍为 `com.tripqot.app`）
  2. 组织账号新建 Play 应用 `com.tripqot.apk`（app id `4972766542848139214`）；SA 提为账号管理员
  3. Play alpha **1.1.2 / VC22** 以 **draft** 上传成功（新 draft 应用不可 `completed`）
  4. 旧包 `com.tripqot.app`：alpha 已 halt；「詳細設定」已设为 **非公開**；Console 仍显示「このアプリは削除できません」（永久删除按钮禁用，需满足自助删除条件 / 或联系 Play 支持；有安装则包名不可复用）
- 发布：Play 新包 alpha **draft** `1.1.2`；release APK 已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json`=`{"versionCode":22,"versionName":"1.1.2"}`；CloudFront `I4972PEWOZBF4FJN83HQTW05BF`（E187YS7HKSIUXA）、`I6U2IBCA345QF0VFE1OTP5EOZI`（E1CQ23WZIRA52S）

## 2026-12-12 — Play 组织账号核对：1.1.1 alpha 已上传；应用级 ToS 已填

- 版本：Android **1.1.1** (`versionCode` 21)
- 范围：Play Console / 文档
- 内容：
  1. 用 `keystore/.env` 登录确认：`tripqot.com` 为 **組織アカウント**（ID `7762524091259429906`）；登录账号 `huang_hzcn@tripqot.com`
  2. SA `tripqot-app@argon-computer-334102…` 在「ユーザーと権限」为 **有効**；Play alpha **1.1.1 / VC21** `completed` 上传成功
  3. 应用级事業者：已选「適用」；利用規約已保存 `https://tripqot.com/terms`
  4. tripqot **产品版仍未开通**：仪表盘要求封闭测试 ≥12 人 opt-in × 14 天；当前 opt-in **6 人**；产品版状态「非アクティブ」
- 发布：Play alpha `1.1.1` (VC21) completed；产品版待满足 12 人×14 天后在仪表盘申请

## 2026-12-08 — APK 1.1.1：修复编辑行程「日程を追加」失败

- 版本：Android **1.1.1** (`versionCode` 21)
- 范围：Android
- 内容：
  - 原因：编辑页「日程を追加」传了 `routes.size`，后端 `routeAdd` 要求索引 `< routes.length`（在该日之后插入），越界抛「データ不正」
  - 修复：改为 `routes.lastIndex`（与 Web AddRouteButton 末尾追加一致）；`addRoute` 内再 clamp 到 `[-1, n-1]`
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,903,662 bytes）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":21,"versionName":"1.1.1"}`；CloudFront 失效 `I4OL20KKQK0DQMWHII2SM3Y26S`（E187YS7HKSIUXA）、`IDE80Z6I3TY4VXKF3N3TAC9GDU`（E1CQ23WZIRA52S）

## 2026-12-05 — APK 1.1.0：公開設定の自動保存化 + 宿検索（楽天トラベル）機能の削除

- 版本：Android **1.1.0** (`versionCode` 20)
- 范围：Android
- 内容：
  - 旅程の編集画面から「公開設定を保存」ボタンを削除し、公開範囲（非公開 / 限定公開 / 公開）・開始/終了地点・「時間を非表示」を変更した時点で即座に自動保存
  - 公開で開始/終了地点が未指定の場合は従来どおり保存を拒否しエラー表示（地点を選ぶと自動保存される）
  - 旅程編集の「宿を探す（楽天トラベル）」機能（検索ダイアログ・関連する ViewModel の状態/処理）を削除
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK 已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":20,"versionName":"1.1.0"}`

## 2026-12-05 — APK 1.0.18：路线 Google 地图保证含起点终点 + 最多 6 个经由地

- 版本：Android **1.0.18** (`versionCode` 19)
- 范围：Android
- 内容：
  - 打开 Google 地图路线时，起点（第一个地点）与终点（最后一个地点）必定包含
  - 中途地点去掉首尾后最多选取 6 个作为经由地；超过 6 个时按均等间隔抽样（不再只取开头，避免只看得到前几个点）
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,907,610 bytes，签名 `CN=tripqot, OU=Mobile, O=tripqot Inc.`）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":19,"versionName":"1.0.18"}`；CloudFront 失效 `IBPCQKW2UXN4TO4JMVUUW7H82O`（E187YS7HKSIUXA）、`I8VAGKPX33DUKF4S4ETB9OOZ4X`（E1CQ23WZIRA52S）

## 2026-12-05 — APK 1.0.17：路线图改用节点名称打开 Google 地图

- 版本：Android **1.0.17** (`versionCode` 18)
- 范围：Android
- 内容：
  - 旅程「ルート」全体地点：打开 Google 地图时不再使用照片识别得到的住所，改为直接使用地点（节点）名称作为 origin/waypoints/destination
  - 名称包含【自宅】【仮地点】【ホテル】【宿泊施設】等无法明确的地点从路线中排除（由完全匹配改为包含匹配）
- 发布：**未发布 Play**（账户移行中，仅走网站直链）；release APK（4,907,490 bytes，签名 `CN=tripqot, OU=Mobile, O=tripqot Inc.`）已上传 `s3://tripqot.com/apk/tripqot.apk`、`s3://www.tripqot.com/apk/tripqot.apk`；`version.json` 更新为 `{"versionCode":18,"versionName":"1.0.17"}`；CloudFront 失效 `I1WTQXFAQ41FHND69KPHGBKPBS`（E187YS7HKSIUXA）、`I5UKMCZAGC6N3QHV7BSPPR43E7`（E1CQ23WZIRA52S）

## 2026-12-05 — 修复 Web 地点编辑保存失败
- 版本：Web（Amplify job 156 已完成）
- 范围：Web
- 内容：
  - 地点编辑保存时剔除 GraphQL 响应元数据 `__typename`，避免将其作为 `UserSpotInput` 未定义字段提交而导致 mutation 被拒绝。
  - 修复全角日元符号未加引号导致的 TypeScript 编译错误。
- 发布：Web 已推送至 CodeCommit `main`（`a3afbca`、`904f47d`）；Amplify job 156 的 BUILD、DEPLOY、VERIFY 均于 2026-12-05 13:32 JST 成功

格式：

```
## YYYY-MM-DD — 简述
- 版本：Android x.y.z (versionCode N) / Web 无则省略
- 范围：Android | Web | 文档 | 脚本
- 内容：
  - …
- 发布：Play alpha / S3 APK / git commit `hash`（有则写）
```

---

## 2026-11-29 — APK 1.0.16：写真権限同意明示 + AI小記歴史/伝説 + ルート除外

- 版本：Android **1.0.16** (`versionCode` 17)
- 范围：Android
- 内容：
  1. 「写真から作成」開始画面に、写真読み取り許可への同意が必要である旨を明示（拒否時は自動生成不可）。権限再申請・設定誘導ダイアログ文面も同趣旨に更新
  2. AI 各地点小記：場所が特定できた場合、歴史背景・関連名所の史話・野史/伝説を、風趣ある案内口調で生成（特定できない場合のみ従来の日記調）
  3. ルート概要：「ホテル」「宿泊施設」名称のプレースホルダ地点を除外
- 发布：进行中（Play alpha / S3 / git）

## 2026-11-29 — APK 1.0.15：启动自动重试 + 压缩保留 EXIF

- 版本：Android **1.0.15** (`versionCode` 16)
- 范围：Android
- 内容：
  1. 启动：先等认证就绪，再拉旅程；失败自动重试多次，避免一打开就红字错误、需手动下拉
  2. 相册压缩：JPEG 压缩后写回 GPS 与拍摄时间 EXIF（压缩不再丢位置/时间）
- 发布：Play alpha `1.0.15` (VC16) completed；S3 `tripqot.apk` + `version.json`；git `8e7a72d`

## 2026-11-29 — APK 1.0.14：AI 地点/地址/车站回填 + 首页缓存与缺页修复

- 版本：Android **1.0.14** (`versionCode` 15)
- 范围：Android
- 内容：
  1. 地点 AI：相册上传前保留 GPS；识别时用 searchGeoCodes + 视觉模型写入地点名・住所・最寄り駅・小记（不再只写小记）
  2. 新着：禁止空列表 loadMore 误拉第 2 页；缓存按排序键保存；网络失败不冲掉缓存；不展示 NPE 原文
  3. 详情缓存优先后台刷新；ルート折叠；创建文案修正等前序修复一并纳入
- 发布：Play alpha `1.0.14` (VC15) completed；S3 `tripqot.apk` + `version.json`；git `43d3c96`

## 2026-11-29 — APK 1.0.12：启动缓存优先 + 闪退加固（模拟器验证后上架）

- 版本：Android **1.0.12** (`versionCode` 13)
- 范围：Android
- 内容：
  1. 首页按排序键分别缓存；冷启动/切「新着」等先读缓存，后台静默刷新，有缓存时不显示「読み込み中」
  2. 旅程详情：缓存先显示，后台更新；SafeGson 加固 Int 反序列化，降低缓存还原闪退
  3. 保留前序：创建文案修正、ルート折叠、节点「地図で開く」、翻译/accessCode
  4. 本地 emulator `tripqot` 冒烟：冷启动缓存列表、开详情、ルート、地図ボタン、新着/いいね顺快速切换无 FATAL
- 发布：Play alpha `1.0.12` (VC13) completed；S3 `s3://tripqot.com/apk/tripqot.apk` + `version.json`

## 2026-11-29 — 创建文案修正 + ルート折叠 + 前序 bug 修复

- 版本：Android（已并入 1.0.12）
- 范围：Android
- 内容：
  1. 照片创建旅程：去掉「离开页面后台继续」的错误说明，改为需留在本页等待完成
  2. 旅程「ルート」改为 Web 风格可折叠地点列表 +「Googleマップで開く」传递行程
  3. 顺带：新着切换闪退加固、节点常显地图按钮、翻译错误信息与 accessCode 修正
- 发布：见 1.0.12

## 2026-11-29 — Play listing 截图换成 phto 目录图片

- 范围：Play 商店素材
- 内容：删除旧 phoneScreenshots，上传 `play-store-assets/phto` 内 4 张图；icon / featureGraphic 保持原文件
- 发布：Play Console listing images committed

## 2026-11-29 — APK 1.0.11：缓存 / 路线概要 / 相册与浏览修复

- 版本：Android **1.0.11** (`versionCode` 12)
- 范围：Android
- 内容：
  1. 相册选择器改为各日「この日を選択/解除」
  2. 照片浏览约 60% 屏高 + 左右滑动 +「前へ/次へ」
  3. 路线概要：相册 GPS 生成；制作中/失败不显示；生成一次后磁盘缓存，滚动不重建
  4. 旅程详情优先读本地缓存，下拉刷新才重新拉网；缓存保留 2 周并自动清理
  5. 首页切到「新着」滚动 index 崩溃修复
- 发布：Play alpha **1.0.11** VC12 completed；S3 APK + version.json；根仓库 `6d6a95e`

## 2026-11-29 — APK 1.0.10：旅程说明 / R8 / 更新提示 / 全屏滑图 / 总览路线图

- 版本：Android **1.0.10** (`versionCode` 11)
- 范围：Android
- 内容：
  1. 照片生成旅程时自动写入简短说明（目的・日程・特点）与都道府县等标签
  2. Release 启用 R8 minify/shrink，改善 Play「難読化 0%」警告
  3. 启动检测新版本并提示跳转 Play 商店（Play API + S3 version.json）
  4. 旅程照片全屏铺满查看，左右滑动切换下一张
  5. 旅程详情最前方显示 Timeline 风格总览路线图（编号点 + 折线，可跳转 Google 地图）
- 发布：Play alpha **1.0.10** VC11 completed；S3 `https://tripqot.com/apk/tripqot.apk` + `version.json`；根仓库 `198ae48`

## 2026-11-29 — APK 1.0.9：相册按天 / 节点直加图 / AI 可选 / 保存密码 / Language

- 版本：Android **1.0.9** (`versionCode` 10)
- 范围：Android
- 内容：
  1. 相册选择改为 X 风格按拍摄日分组（今日/昨日/日期头 + 选择序号）
  2. 节点编辑可「アルバムから追加」直接从手机相册上传并挂到节点
  3. 节点编辑的 AI 识别改为显式按钮；点击后才写地点名・小记等
  4. 照片生成旅程上限 **40** 张；文案说明最大 14 泊，超出可在旅程编辑追加
  5. 旅程详情翻译按钮文案改为 **Language**
  6. 登录/注册成功后 Credential Manager + Autofill 提示系统保存密码，下次可自动填入
- 发布：Play alpha **1.0.9** VC10 completed；S3 `https://tripqot.com/apk/tripqot.apk`；根仓库 `f0b32b5`

## 2026-11-29 — 货币单位「円」与 Web ¥/JPY 对齐

- 版本：Web
- 范围：Web
- 内容：`findUnitCurrency` 识别 Android 保存的「円」及 ¥/JPY；编辑预算/行程费用不再因单位找不到而崩溃或空白
- 发布：CodeCommit `579c3a2` → Amplify main（job **154**）

## 2026-11-29 — 编辑输入 name/note/budget 空值再加固

- 版本：Web
- 范围：Web
- 内容：`InputSpotName` / `InputSpotNote` 用 `?? ""` 防 `.length` 空指针；`InputBudget` 去掉 `find(...)!`；`parseSpotVideos` 仅接受 string
- 发布：Amplify job **153 SUCCEED**（`1d069f7`）；线上已验证编辑弹窗可打开

## 2026-11-29 — Web 编辑节点崩溃修复 + APK 地点信息折叠显示

- 版本：Android **1.0.8** (`versionCode` 9) / Web
- 范围：Android + Web
- 内容：
  1. Web：编辑地点时 client exception — `spot-address` 解析 Google Maps `/place` URL 越界；编辑态 `spots`/`publicSettings`/翻译字段空指针；`videos` 非字符串防护；编辑 spot 缺省字段补齐
  2. APK：详情地点「住所・駅・営業時間」改为可折叠展开（有数据时显示入口）
- 发布：Web `4f99cb4` Amplify job **152 SUCCEED**；Play alpha **1.0.8** VC9 completed；S3 `https://tripqot.com/apk/tripqot.apk`；根仓库 `742c385`

## 2026-11-29 — 管理员能打开未公开旅程详情

- 版本：Web + Amplify schema/Lambda
- 范围：Web + Amplify
- 内容：
  - 根因：`TripPlanNotOwner` 仅 `@aws_iam`，管理员 Cognito 可读「新着」列表（`TripPlanOverview` 已有 userPools）但详情字段被拒
  - 为 `TripPlanNotOwner` / `TranslatedRoute` / `TranslatedSpot` 增加 `@aws_cognito_user_pools`
  - Lambda 补齐草稿旅程必填字段；前端 null 时抛错避免永久转圈
- 发布：CodeCommit `4f5c8db` / Amplify job **151 SUCCEED**

## 2026-11-29 — 修复 Amplify 构建失败并重新部署 Web

- 版本：Web（跟上一条 1.0.7 功能）
- 范围：Web
- 内容：
  - Amplify job 149 因 `ExportTripPlanButton` 的 `TripPlan | TripPlanNotOwner` 类型错误失败，生产未更新
  - 放宽导出按钮 props 类型后重新 `prod→main`
- 发布：CodeCommit `8321371` / Amplify job **150 SUCCEED**

## 2026-11-28 — 发版 Android 1.0.7 + Amplify（管理员/导出/注册/键盘等）

- 版本：Android **1.0.7** (`versionCode` 8) / Web + Amplify Lambda
- 范围：Android + Web + Amplify
- 内容：
  1. 注册错误可读提示 + 键盘遮挡（imePadding / 隐藏底栏 / 滚入可见区）
  2. 管理员全量旅程・节点；非公开不显示おすすめ；导出 Excel/PDF（路线 only）
  3. 节点视频可播放 / ≤30s / 每节点 1 条
  4. 详情・编辑 UX；照片 AI 补车站・住所・营业；相册权限再申请・最多24张・全选
- 发布：CodeCommit `prod→main` `c4fe7ae`（Amplify job 149 **FAILED**，见上条修复）/ Play alpha VC8 completed / S3 `https://tripqot.com/apk/tripqot.apk` / 根仓库 `f5953b6`

## 2026-11-28 — 新注册用户照片导入「用户信息取得失败」

- 版本：Android **1.0.6** (`versionCode` 7)
- 范围：Android
- 内容：
  - 根因：注册自动登录后未像 Web `confirm-sign-up` 那样调用 `createUser`，DynamoDB 无 User / `identityID` 为空
  - 注册登录后调用 `ensureCurrentUserProfile()`（Cognito Identity + `createUser`）
  - 新建旅程 / 照片快速创建前同样兜底；旧账号缺库记录也会在创建时自动补建
  - 追加项目规则：`AGENT_PROJECT_RULES.md`、`.cursor/rules/tripqot-project.mdc`
- 发布：Play Closed testing (alpha) completed；`https://tripqot.com/apk/tripqot.apk`；git `80080ef`

## 2026-11-28 — 登录 Autofill / 注册后进会员 / 密码策略与显示

- 版本：并入 **1.0.6**（此前本地曾编 1.0.5，以 1.0.6 为准上架）
- 范围：Android
- 内容：
  - 登录表单 Autofill（用户名 / 密码）
  - 注册或邮件确认完成后自动 `signIn` 进入会员 UI
  - 密码显示切换；至少 8 位且含大小写与数字

## 2026-11-28 — 首页缓存、编辑中途插入节点、仮地点N

- 版本：Android **1.0.4** (`versionCode` 5) 一带发版链路；后续版本叠加
- 范围：Android
- 内容：
  - 「新着」缓存优先 + 后台刷新
  - 旅程编辑：每个节点后 `+` 可中途插入
  - 追加节点默认名【仮地点N】自动编号
  - Play Closed testing / SA 上传脚本与文档完善
