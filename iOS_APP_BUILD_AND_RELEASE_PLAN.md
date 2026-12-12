# **tripqot iOS 工程架构决策、云端构建与 App Store 自动发布首选方案**

生产级移动端多端仓库演进方案：原生 Swift \+ SwiftUI \+ AWS Amplify 与云端免 Mac 自动化交付实施规范

# **1\. 总体架构决策**

为实现 `tripqot` 在多平台开发过程中的高效维护，iOS 端应选择原生 Swift \+ SwiftUI 技术栈，并通过现代化 CI/CD 与项目生成工具链实现标准化、云端化闭环交付。

## **技术选型对比与理由**

* **UI 与语言层（Swift \+ SwiftUI 原生）**：`tripqot` 具备高频的多媒体处理需求，包括照片 EXIF 元数据提取、GPS 精准逆地理编码、沉浸式全屏视频播放流以及本地 CoreGraphics 渲染。Flutter/React Native 在底层图元操作、相机硬件调度及锁屏后台任务上存在跨桥接损耗与插件生命周期黑盒问题；SwiftUI 搭配 Concurrency (async/await) 能保证与 iOS 系统 API 的平滑演进与极致性能。  
* **后端交互（AWS Amplify Swift SDK）**：直接对齐 `tripqot-android` 已有的 AWS Cognito 用户池鉴权、S3 多媒体对象直传分块加速以及 AppSync/API Gateway GraphQL 通信链路，消除协议转换成本。  
* **工程描述维护（XcodeGen）**：摒弃直接提交易发生 Git 冲突且庞大难读的 `.xcodeproj` 文件。通过纯声明式的 `project.yml` 驱动，在本地与云端动态按需生成项目文件，消除团队协作与 CI 构建中的冲突风险。  
* **自动化流水线（Xcode Cloud / GitHub Actions \+ Fastlane \+ App Store Connect API）**：  
  * **日常 PR / 提交验证**：利用 GitHub Actions Ubuntu Runner 检查代码规范与构建契约。  
  * **归档构建与上传**：利用 GitHub Actions macOS Runner 或 Xcode Cloud 每月 25 小时免费原生算力，结合 App Store Connect API Key（`.p8` 专用密钥）实现无双因素认证阻碍的静默上传。  
  * **流程编排**：由 Fastlane 实现自动化 Match 签名管理、元数据同步、dSYM 符号表归档及 TestFlight 灰度发布通道切换。

## **为什么坚决不建议本地 macOS 虚拟机（VirtualBox / VMware / KVM）**

* **合规与法律风险**：Apple 最终用户许可协议（EULA）明确规定 macOS 仅允许在苹果自有物理硬件设备上虚拟化运行，非 Apple 硬件部署存在企业风控与账号封禁合规隐患。  
* **GPU 硬件加速缺失**：虚拟机大多无法获取原生 Metal GPU 图元渲染与硬解码驱动支持，导致 SwiftUI 预览（Canvas）崩溃、模拟器帧率低于 5 FPS、打包压缩耗时较物理算力慢 4-8 倍。  
* **安全芯片与钥匙串机制断层**：虚拟化环境下的 Keychain 访问控制及 Apple 签名服务接口经常出现不可预测的断连（如 `codesign` 报 `errSecInternalComponent`），导致代码签名随机失败。  
* **维护成本高昂**：每次 Xcode 大版本更新与 macOS 内核升级均会导致引导加载器（OpenCore）失效，维护开销极大。采用"本地 VS Code / Cursor 编辑逻辑 \+ 云端免维护 macOS 容器打包"可彻底降低个人与团队门槛。

# **2\. 目录结构规划**

为保持 `tripqot_dev` 单一仓库（Monorepo）的整洁与协同，iOS 端目录命名遵循与 `tripqot-android` 对等的规范，全流程隔离敏感配置与临时构建产物。

```
tripqot_dev/
├── tripqot-android/                # 现有 Android 原生工程目录
├── tripqot-ios/                    # 新增 iOS 原生工程根目录
│   ├── project.yml                 # XcodeGen 声明式工程配置描述文件
│   ├── .gitignore                  # iOS 专用忽略规则（排除 xcodeproj、DerivedData 等）
│   ├── ci_scripts/                 # Xcode Cloud 专属自动化生命周期脚本
│   │   ├── ci_post_clone.sh        # 拉取仓库后执行：安装工具并执行 xcodegen
│   │   ├── ci_pre_xcodebuild.sh     # 编译前阶段：注入环境变量与私密配置
│   │   └── ci_post_xcodebuild.sh    # 编译后阶段：产物与日志归档
│   ├── App/                        # 应用程序入口与主周期
│   │   ├── TripqotApp.swift
│   │   └── AppDelegate.swift
│   ├── Core/                       # 核心业务组件与底层设施
│   │   ├── Network/                # AWS Amplify 封装与 OpenRouter API Client
│   │   ├── Media/                  # EXIF 解析器、AVPlayer 封装组件
│   │   └── Location/               # CoreLocation 与地图定位桥接
│   ├── Features/                   # 业务模块（对齐 Android ViewModel 与 Screen）
│   │   ├── Auth/                   # 登录、注册、注销账号合规模块
│   │   ├── Moments/                # 照片地点记录、AI地点核对列表
│   │   └── Community/              # 举报、拉黑、动态审核模块
│   └── Resources/                  # 资源资产目录
│       ├── Assets.xcassets         # 图标、色彩与媒体资产
│       └── amplifyconfiguration.json # 动态注入或模板化的 Amplify 配置文件
├── app-store-assets/               # App Store 上架材料与自动化编排目录
│   ├── fastlane/
│   │   ├── Appfile                 # 存储 App Identifier、Team ID 等基础信息
│   │   └── Fastfile                # 自动化测试、打包与发布任务流
│   ├── Gemfile                     # Ruby 依赖项锁定文件
│   └── metadata/                   # App Store Connect 国际化文案、说明及截图
├── .github/workflows/
│   ├── android-ci.yml              # 现有 Android 流水线
│   └── ios-release.yml             # 新增 iOS 云端自动化流水线
└── scripts/                        # 跨平台通用构建与分发辅助脚本
```

## **密钥与敏感资产不入库安全规则**

* **严防 `.p8` 与 `.p12` 上传**：App Store Connect 授权私钥文件（`AuthKey_*.p8`）、苹果开发/发布证书私钥（`*.p12`）与 Provisioning Profile 严禁提交至版本库，全局 `.gitignore` 显式屏蔽该类扩展名。  
* **CI/CD 注入机制**：  
  * 私钥内容经 Base64 编码后存储在 GitHub Repository Secrets（如 `APP_STORE_CONNECT_API_KEY_BASE64`、`PROVISIONING_PROFILE_BASE64`、`CERTIFICATE_P12_BASE64`）。  
  * 编译时通过 Runner 内存临时解码写入临时沙盒目录，构建结束由 `post` 流程执行物理销毁（`shred` / `rm -f`）。  
* **Amplify 客户端配置隔离**：`amplifyconfiguration.json` 包含池 ID 与终端节点，建议仅提交脱敏模板 `amplifyconfiguration.template.json`，真实连接字符串由 CI 环境变量于打包前替换注入。

# **3\. 技术栈与功能迁移对照表**

| 业务领域与核心功能 | tripqot-android 现有实现 | tripqot-ios 对应首选方案 | 迁移技术考量与系统适配细节 |
| :---- | :---- | :---- | :---- |
| **编程语言与响应式架构** | Kotlin \+ Coroutines Flow \+ Jetpack Compose | Swift 6 (Strict Concurrency) \+ Combine / AsyncAlgorithms \+ SwiftUI | 采用纯声明式 MVVM \+ `@Observable` 宏（iOS 17+）进行状态驱动；以 `Task` 契约平替 Android 协程作用域。 |
| **后端接入与认证基础设施** | Amplify Android SDK (Cognito Auth \+ Storage S3) | Amplify Swift SDK (SPM 导入：AWSCognitoAuthPlugin, AWSS3StoragePlugin) | 依赖 SPM 直接拉取官方原生架构包，使用 KeyChain 原生承载 Refresh Token 与 Session，安全性高于 Android SharedPrefs。 |
| **照片 EXIF 与精准 GPS 解析** | `androidx.exifinterface.media.ExifInterface` 获取 LAT/LONG | `PhotosUI` (PHPickerViewController) \+ `ImageIO` (CGImageSourceCopyPropertiesAtIndex) | iOS 14+ 必须使用 `PhotosPicker`；提取原始元数据需显式请求照片访问权限或调用安全临时作用域以读取完整的 `{GPS}` 字典。 |
| **沉浸式短视频媒体播放** | Google Media3 / ExoPlayer 封装 | 原生 `AVFoundation` \+ `AVPlayerViewController` / 自定义 `AVPlayerLayer` | 支持原生硬解码及 Metal 管线渲染，对齐低耗电配置，统一封装缓冲回调与全屏控制器。 |
| **AI 识别与多维度地点核对** | 协程调用外部 API / OpenRouter 多模态比对 | Swift 原生 `URLSession` 调用 OpenRouter API \+ Apple `MapKit` (MKLocalSearch) | 前端提取 EXIF GPS 经纬度，经由 OpenRouter 多模态验证视觉地标一致性后，由 `MKLocalSearch` 反查本地 POI 实体数据。 |
| **账号注销与合规（审核红线）** | 用户个人中心调用删除 API 逻辑 | In-App 账号物理注销逻辑 \+ Amplify `Amplify.Auth.deleteUser()` | 严格遵守 Apple App Store 审核准则 5.1.1(v)：支持登录必须直接支持端内完整删除账号，且不可使用仅提供外部跳转外链方案。 |
| **社区举报、拉黑与审核合规** | 举报弹窗 \+ Room 本地屏蔽列表 | SwiftUI Sheet 举报菜单 \+ SwiftData / CoreData 本地屏蔽拉黑列表 | 严格遵守 App Store 审核准则 1.2（UGC 内容）：必须具备内容举报、24 小时响应机制、发帖者即时拉黑及敏感词过滤端侧联动。 |
| **工程配置管理机制** | Gradle 8.x \+ Version Catalogs (toml) | XcodeGen (`project.yml`) 声明式配置 | 消除 `.xcodeproj` 文件合并冲突；本地只需安装 `xcodegen` 即可通过 CLI 生成工程。 |

# **4\. 准备清单 Checklist**

开始部署与自动化编排前，完成以下基础设施配置与环境变量收集：

- [ ] **Apple 开发者账号**  
  * 具备 Paid Apple Developer Program 组织或个人账号权限（拥有 Account Holder 或 Admin 角色）。  
  * 确认已签署最新版本的 Apple Developer Program 许可协议及税务与银行业务条款（Paid Applications Agreement）。  
- [ ] **Bundle Identifier 与 Capabilities**  
  * App ID 统一设定为：`com.tripqot.app`。  
  * 在 Apple Developer Portal 中为该 ID 激活所需能力：Associated Domains（通用链接）、Push Notifications（APNs）、Sign in with Apple（若引入三方登录）。  
- [ ] **App Store Connect API Key（`.p8` 无人值守发布凭证）**  
  * 进入 App Store Connect \-\> 用户与访问 \-\> 集成 \-\> 密钥（API 密钥）。  
  * 生成权限为 **App Manager** 或 **Admin** 的专用密钥。  
  * 记录 **Key ID**（如 `ABCD1234EF`）、**Issuer ID**（UUID 格式）并下载对应的私钥文件 `AuthKey_ABCD1234EF.p8`（仅允许下载一次）。  
- [ ] **分发证书与描述文件（Certificates & Provisioning Profiles）**  
  * 生成并导出 `Apple Distribution` 生产发布证书（包含私钥的 `.p12` 导出包与密码）。  
  * 创建类型为 `App Store` 的分发配置文件（Distribution Provisioning Profile），绑定 `com.tripqot.app`。  
- [ ] **GitHub Secrets 环境参数配置表**  
  * `APPSTORE_KEY_ID`: API Key 编号。  
  * `APPSTORE_ISSUER_ID`: 组织 Issuer 统一识别码。  
  * `APPSTORE_P8_BASE64`: 执行 `base64 -i AuthKey_xxx.p8` 后的字符流。  
  * `BUILD_CERTIFICATE_BASE64`: 执行 `base64 -i distribution.p12` 后的字符流。  
  * `P12_PASSWORD`: 导出 `.p12` 时设置的对称保护密码。  
  * `PROVISIONING_PROFILE_BASE64`: 执行 `base64 -i tripqot.mobileprovision` 后的字符流。  
  * `OPENROUTER_API_KEY`: OpenRouter 接口调用生产凭证。  
- [ ] **本地 VS Code / Cursor 轻量化开发配置**  
  * 安装插件：**Swift** (由 Swift Server Workgroup 维护，支持 SourceKit-LSP 智能补全与语法检查)。  
  * 安装插件：**XcodeGen**（支持 `project.yml` 语法提示与校验）。  
  * 辅助工具：安装 Homebrew 工具 `brew install xcodegen swiftformat swiftlint`。

# **5\. 分步实施步骤**

## **Step 1: 初始化工程骨架与配置 `project.yml`**

1. 在 `tripqot_dev` 根目录下创建 `tripqot-ios` 目录结构。  
2. 编写 `project.yml`，声明 Target、SDK 版本（最低支持 iOS 17.0）、Swift 语言版本与 SPM 外部依赖（AWS Amplify 等）。  
3. 本地或 CI 执行 `xcodegen generate`，系统即时生成无冲突的 `tripqot.xcodeproj`。

## **Step 2: 打通 Hello World 到 TestFlight 云端自动编译上传**

1. 编写最简的 `TripqotApp.swift`，呈现标准基础视图。  
2. 部署 Fastlane 配置至 `app-store-assets/fastlane/`，建立基于 App Store Connect API Key 驱动的鉴权通道。  
3. 触发 `.github/workflows/ios-release.yml` 流水线，在 GitHub macOS 云端 Runner 执行编译、签名、打包生成 `.ipa` 并静默推送至 TestFlight。  
4. 在 App Store Connect 网页端或 TestFlight App 中完成首个内部测试版本的安装验证。

## **Step 3: 配置 Xcode Cloud 每月 25 小时免费算力（首选备选策略）**

1. 若团队具备至少一台临时 Mac 物理机用于初始工程挂载：通过 Xcode 打开工程并点击"Product \-\> Xcode Cloud \-\> Create Workflow"。  
2. 将 `ci_scripts/ci_post_clone.sh` 置入 `tripqot-ios/ci_scripts/` 目录，确保 Xcode Cloud 虚拟机在检出代码后自动安装 `xcodegen` 并完成工程实体化。  
3. 配置自动触发条件为：当分支推送到 `main` 时，自动编译并归档至 TestFlight。充分利用苹果为开发者计划成员免费赠送的 25 小时/月构建配额。

## **Step 4: 分阶段迁移业务代码**

* **阶段 4.1：基础设施与认证**：接入 AWS Amplify Swift，验证 Cognito 登录、注册与 Token 静默刷新。  
* **阶段 4.2：媒体数据层**：移植 `ExifInterface` 逻辑至 iOS `ImageIO`，实现选择照片后无损读取 GPS 与拍摄时间戳。  
* **阶段 4.3：核心业务流**：编写 SwiftUI 照片瀑布流与基于 AVPlayer 的短视频播放流，接入基于 OpenRouter API 的多模态地点核对。  
* **阶段 4.4：合规功能补齐**：落实设置面板内的"注销账号并删除所有个人数据"原生交互与 UGC 内容举报拦截模块。

## **Step 5: App Store 正式提审与版本号规则**

* **版本语义规范**：遵循 Semantic Versioning 规范。  
  * **Marketing Version (`CFBundleShortVersionString`)**：代表对外业务版本号，如 `1.0.0`。  
  * **Build Version (`CFBundleVersion`)**：采用递增整数或结合 CI 的构建流水号，如 `$GITHUB_RUN_NUMBER`（例：`102`）。  
* **提审提交检查**：  
  * 在 `app-store-assets/metadata` 内完备应用隐私政策 URL（Privacy Policy）、技术支持 URL（Support URL）与各尺寸截图。  
  * 确保 Info.plist 中包含合法的权限描述文案：`NSPhotoLibraryUsageDescription`、`NSLocationWhenInUseUsageDescription`、`NSCameraUsageDescription`，文案须清晰指明使用目的以防元数据拒绝。

# **6\. 可直接复用的配置模板附录**

## **模板 1：`tripqot-ios/project.yml`**

```
name: tripqot
options:
  bundleIdPrefix: com.tripqot
  deploymentTarget:
    iOS: "17.0"
  xcodeVersion: "15.4"
  generateEmptyDirectories: true

packages:
  Amplify:
    url: https://github.com/aws-amplify/amplify-swift
    from: 2.30.0

targets:
  tripqot:
    type: application
    platform: iOS
    sources:
      - path: App
      - path: Core
      - path: Features
      - path: Resources
    dependencies:
      - package: Amplify
        product: Amplify
      - package: Amplify
        product: AWSCognitoAuthPlugin
      - package: Amplify
        product: AWSS3StoragePlugin
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: com.tripqot.app
        INFOPLIST_FILE: Resources/Info.plist
        MARKETING_VERSION: "1.0.0"
        CURRENT_PROJECT_VERSION: 1
        ENABLE_BITCODE: NO
        SWIFT_VERSION: "5.10"
        SWIFT_STRICT_CONCURRENCY: complete
        CODE_SIGN_STYLE: Manual
        DEVELOPMENT_TEAM: "YOUR_TEAM_ID"
        CODE_SIGN_IDENTITY: "Apple Distribution"
        PROVISIONING_PROFILE_SPECIFIER: "tripqot AppStore Profile"
        ASSETCATALOG_COMPILER_APPICON_NAME: AppIcon
        GENERATE_INFOPLIST_FILE: NO
```

## **模板 2：`.github/workflows/ios-release.yml`**

```
name: tripqot iOS Cloud Release

on:
  push:
    branches: [ "main" ]
  workflow_dispatch:

jobs:
  build-and-upload:
    runs-on: macos-15
    defaults:
      run:
        working-directory: tripqot-ios

    steps:
      - name: Check out repository
        uses: actions/checkout@v4

      - name: Set up Ruby & Fastlane
        uses: ruby/setup-ruby@v1
        with:
          ruby-version: '3.2'
          bundler-cache: true
          working-directory: app-store-assets

      - name: Install XcodeGen
        run: brew install xcodegen

      - name: Generate Xcode Project
        run: xcodegen generate

      - name: Install Apple Certificate and Provisioning Profile
        env:
          BUILD_CERTIFICATE_BASE64: ${{ secrets.BUILD_CERTIFICATE_BASE64 }}
          P12_PASSWORD: ${{ secrets.P12_PASSWORD }}
          PROVISIONING_PROFILE_BASE64: ${{ secrets.PROVISIONING_PROFILE_BASE64 }}
          KEYCHAIN_PASSWORD: ${{ secrets.KEYCHAIN_PASSWORD || 'temp_ci_pass123' }}
        run: |
          CERTIFICATE_PATH=$RUNNER_TEMP/build_certificate.p12
          PP_PATH=$RUNNER_TEMP/build_profile.mobileprovision
          KEYCHAIN_PATH=$RUNNER_TEMP/app-signing.keychain-db

          echo -n "$BUILD_CERTIFICATE_BASE64" | base64 --decode -o $CERTIFICATE_PATH
          echo -n "$PROVISIONING_PROFILE_BASE64" | base64 --decode -o $PP_PATH

          security create-keychain -p "$KEYCHAIN_PASSWORD" $KEYCHAIN_PATH
          security set-keychain-settings -lut 21600 $KEYCHAIN_PATH
          security unlock-keychain -p "$KEYCHAIN_PASSWORD" $KEYCHAIN_PATH

          security import $CERTIFICATE_PATH -P "$P12_PASSWORD" -A -t cert -f pkcs12 -k $KEYCHAIN_PATH
          security set-key-partition-list -S apple-tool:,apple: -s -k "$KEYCHAIN_PASSWORD" $KEYCHAIN_PATH
          security list-keychain -d user -s $KEYCHAIN_PATH

          mkdir -p ~/Library/MobileDevice/Provisioning\ Profiles
          cp $PP_PATH ~/Library/MobileDevice/Provisioning\ Profiles/

      - name: Run Fastlane TestFlight Deployment
        working-directory: app-store-assets
        env:
          APPSTORE_KEY_ID: ${{ secrets.APPSTORE_KEY_ID }}
          APPSTORE_ISSUER_ID: ${{ secrets.APPSTORE_ISSUER_ID }}
          APPSTORE_P8_BASE64: ${{ secrets.APPSTORE_P8_BASE64 }}
          GITHUB_RUN_NUMBER: ${{ github.run_number }}
        run: |
          bundle exec fastlane deploy_testflight

      - name: Clean up Keychain
        if: always()
        run: |
          security delete-keychain $RUNNER_TEMP/app-signing.keychain-db || true
```

## **模板 3：`app-store-assets/fastlane/Fastfile`**

```
default_platform(:ios)

platform :ios do
  desc "Push a new build to TestFlight using App Store Connect API Key"
  lane :deploy_testflight do
    key_content = ENV["APPSTORE_P8_BASE64"].unpack1("m*")
    
    api_key = app_store_connect_api_key(
      key_id: ENV["APPSTORE_KEY_ID"],
      issuer_id: ENV["APPSTORE_ISSUER_ID"],
      key_content: key_content,
      is_key_content_base64: false,
      in_house: false
    )

    build_number = ENV["GITHUB_RUN_NUMBER"] || "1"
    increment_build_number(
      build_number: build_number,
      xcodeproj: "../tripqot-ios/tripqot.xcodeproj"
    )

    build_app(
      project: "../tripqot-ios/tripqot.xcodeproj",
      scheme: "tripqot",
      export_method: "app-store",
      clean: true,
      output_directory: "./build",
      output_name: "tripqot.ipa",
      codesigning_identity: "Apple Distribution",
      export_options: {
        signingStyle: "manual",
        provisioningProfiles: {
          "com.tripqot.app" => "tripqot AppStore Profile"
        }
      }
    )

    upload_to_testflight(
      api_key: api_key,
      skip_waiting_for_build_processing: true,
      skip_submission: true
    )
  end
end
```

## **模板 4：`tripqot-ios/ci_scripts/ci_post_clone.sh`**

h  
\#\!/bin/sh  
set \-e

echo "=== Xcode Cloud: Starting post-clone hook \==="

# **1\. 屏蔽系统环境对自动化工具交互的阻碍**

export HOMEBREW\_NO\_AUTO\_UPDATE=1  
export HOMEBREW\_NO\_INSTALL\_CLEANUP=1

# **2\. 安装工程定义工具 XcodeGen**

if \! command \-v xcodegen &\> /dev/null; then  
echo "XcodeGen not detected. Installing via Homebrew..."  
brew install xcodegen  
fi

# **3\. 切换到 iOS 项目目录并动态生成工程**

cd "\$CI\_PRIMARY\_REPOSITORY\_PATH/tripqot-ios"  
echo "Generating project with XcodeGen..."  
xcodegen generate

echo "=== Xcode Cloud: Project successfully created at \$CI\_PRIMARY\_REPOSITORY\_PATH/tripqot-ios/tripqot.xcodeproj \==="

````

## 7. Xcode 26 接入 OpenRouter API 编程配置指南

在工程的端侧模型与地点核对逻辑中，统一配置 OpenRouter 接口。需特别注意终端路径规范与鉴权规则。

### 核心路径规范

OpenRouter 官方服务端点规则要求基础路径直接接具体服务名，严禁混用标准 OpenAI 的 `/v1` 子路径：

* **正确请求终端**：`https://openrouter.ai/api/v1/chat/completions`
* **根 Base URL**：`https://openrouter.ai/api` （若网络库自动追加 `/v1/...`）
* **错误反面模式**：`https://openrouter.ai/api/v1` 后再拼 `/v1/...` 会触发 `404 Route Not Found` 异常。

### 生产级 Swift 封装实现

```swift
import Foundation

public actor OpenRouterNetworkService {
    public static let shared = OpenRouterNetworkService()
    
    // 关键配置：Base URL 规范，不携带多余的 /v1
    private let baseURL = URL(string: "https://openrouter.ai/api")!
    
    private init() {}
    
    public func verifyLocationConsistency(
        imageData: Data,
        exifCoordinates: (latitude: Double, longitude: Double),
        candidatePlaceName: String,
        apiKey: String
    ) async throws -> String {
        let endpoint = baseURL.appendingPathComponent("v1/chat/completions")
        
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("https://tripqot.com", forHTTPHeaderField: "HTTP-Referer")
        request.setValue("tripqot-ios", forHTTPHeaderField: "X-Title")
        
        let base64Image = imageData.base64EncodedString()
        let promptText = """
        照片拍摄 GPS 经纬度为: (\(exifCoordinates.latitude), \(exifCoordinates.longitude))。
        用户声称的拍摄地为: \(candidatePlaceName)。
        请核对该图片中的视觉地标、建筑特征是否与该地点吻合，并返回核对分析结论。
        """
        
        let requestPayload: [String: Any] = [
            "model": "google/gemini-2.5-flash",
            "messages": [
                [
                    "role": "user",
                    "content": [
                        ["type": "text", "text": promptText],
                        [
                            "type": "image_url",
                            "image_url": [
                                "url": "data:image/jpeg;base64,\(base64Image)"
                            ]
                        ]
                    ]
                ]
            ]
        ]
        
        request.httpBody = try JSONSerialization.data(withJSONObject: requestPayload)
        
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse, (200...299).contains(httpResponse.statusCode) else {
            let errorBody = String(data: data, encoding: .utf8) ?? "Unknown Error"
            throw URLError(.badServerResponse, userInfo: [NSLocalizedDescriptionKey: errorBody])
        }
        
        return String(data: data, encoding: .utf8) ?? ""
    }
}
````

## **本地开发与联调协作建议**

* **本地私有配置挂载**：在 `tripqot-ios/Resources/` 下创建仅本地存在的 `Secrets.xcconfig`，定义 `OPENROUTER_API_KEY = your_key_here`，并在 `project.yml` 引用该 xcconfig。该文件加入 `.gitignore` 避免意外提交。  
* **Mock 注入设计**：为防止本地频繁编码联调消耗 OpenRouter API 额度，网络层抽象 `LocationVerificationServiceProtocol`，开发测试环境下直接提供注入本地预设 JSON 的 `MockLocationService`。  
* **HTTP 标头合规**：OpenRouter 要求包含 `HTTP-Referer` 和 `X-Title` 请求头，有助于系统在 OpenRouter 开发者控制面板中准确统计 `tripqot` 的调用指标。

