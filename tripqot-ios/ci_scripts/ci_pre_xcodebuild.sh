#!/bin/sh
# Xcode Cloud: ビルド前に実行される
# 秘密鍵・API キーはコミットせず、環境変数から Secrets.xcconfig へ注入する。
set -e

echo "=== Xcode Cloud: pre-xcodebuild ==="

CONFIG_DIR="$CI_PRIMARY_REPOSITORY_PATH/tripqot-ios/configs"
SECRETS_FILE="$CONFIG_DIR/Secrets.xcconfig"

# ローカル/CI で Secrets.xcconfig が未作成なら環境変数から生成（リポジトリには含めない）
if [ ! -f "$SECRETS_FILE" ] && { [ -n "$OPENAI_API_KEY" ] || [ -n "$OPENAI_VISION_MODEL" ]; }; then
  echo "Injecting Secrets.xcconfig from environment..."
  : > "$SECRETS_FILE"
  if [ -n "$OPENAI_API_KEY" ]; then
    printf 'OPENAI_API_KEY = %s\n' "$OPENAI_API_KEY" >> "$SECRETS_FILE"
  fi
  if [ -n "$OPENAI_VISION_MODEL" ]; then
    printf 'OPENAI_VISION_MODEL = %s\n' "$OPENAI_VISION_MODEL" >> "$SECRETS_FILE"
  fi
fi

echo "=== Xcode Cloud: pre-xcodebuild done ==="
