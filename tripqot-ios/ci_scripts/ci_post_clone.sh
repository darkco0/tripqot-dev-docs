#!/bin/sh
# Xcode Cloud: リポジトリClone直後に実行される
# XcodeGen を導入し、project.yml から tripqot.xcodeproj を生成する。
set -e

echo "=== Xcode Cloud: Starting post-clone hook ==="

# 1. 自動化ツールの対話的挙動を抑止
export HOMEBREW_NO_AUTO_UPDATE=1
export HOMEBREW_NO_INSTALL_CLEANUP=1

# 2. 工程定義ツール XcodeGen を導入
if ! command -v xcodegen >/dev/null 2>&1; then
  echo "XcodeGen not detected. Installing via Homebrew..."
  brew install xcodegen
fi

# 3. iOS プロジェクトへ移動し、工程を動的生成
cd "$CI_PRIMARY_REPOSITORY_PATH/tripqot-ios"
echo "Generating project with XcodeGen..."
xcodegen generate

echo "=== Xcode Cloud: Project successfully created at $CI_PRIMARY_REPOSITORY_PATH/tripqot-ios/tripqot.xcodeproj ==="
