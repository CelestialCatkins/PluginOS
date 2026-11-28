#!/usr/bin/env bash
# 拉取 WAMR 源码到 app/src/main/cpp/wamr/（构建原生沙箱前执行一次）
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
TARGET="$SCRIPT_DIR/../../app/src/main/cpp/wamr"
mkdir -p "$TARGET"
if [ -d "$TARGET/wasm-micro-runtime/.git" ]; then
  echo "WAMR 已存在，跳过克隆"
else
  git clone --depth 1 https://github.com/bytecodealliance/wasm-micro-runtime "$TARGET/wasm-micro-runtime"
fi
echo "完成。构建：./gradlew :app:assembleDebug -Ppluginos.wamr=true"
