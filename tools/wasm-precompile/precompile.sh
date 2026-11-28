#!/usr/bin/env bash
# AOT 预编译工具（开发者文档 §2 tools/wasm-precompile）
# 依赖 wamrc（WAMR 官方 AOT 编译器，需在开发机自行构建）：
#   https://github.com/bytecodealliance/wasm-micro-runtime/blob/main/doc/build_wamr.md
#
# 用法：./precompile.sh plugin.wasm [目标架构，默认 aarch64]
# 产物 plugin.aot 放入插件包后，宿主首次加载会导入预编译缓存，
# 后续启动直接命中缓存（验收标准 §10-8）。
set -euo pipefail
WASM="${1:?用法: precompile.sh plugin.wasm [target]}"
TARGET="${2:-aarch64}"
command -v wamrc >/dev/null || { echo "未找到 wamrc，请先构建 WAMR AOT 编译器"; exit 1; }
wamrc --target="$TARGET" -o "${WASM%.wasm}.aot" "$WASM"
echo "已生成 ${WASM%.wasm}.aot（target=$TARGET）"
