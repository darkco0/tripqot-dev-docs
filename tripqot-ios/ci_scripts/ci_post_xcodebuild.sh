#!/bin/sh
# Xcode Cloud: ビルド後に実行される
# 注入した秘密情報を確実に破棄し、ログ・成果物の後始末を行う。
set -e

echo "=== Xcode Cloud: post-xcodebuild ==="

# 環境変数から注入した秘密情報を破棄
unset OPENAI_API_KEY 2>/dev/null || true
unset OPENAI_VISION_MODEL 2>/dev/null || true
rm -f "$CI_PRIMARY_REPOSITORY_PATH/tripqot-ios/configs/Secrets.xcconfig" 2>/dev/null || true

echo "=== Xcode Cloud: post-xcodebuild done ==="
