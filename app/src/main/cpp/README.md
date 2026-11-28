# WAMR 原生沙箱构建说明

1. 执行 `tools/wasm-precompile/fetch_wamr.sh` 拉取 WAMR 源码到 `wamr/`。
2. 安装 NDK r26+ 与 CMake 3.22.1（Android Studio SDK Manager）。
3. 构建时打开开关：`./gradlew :app:assembleDebug -Ppluginos.wamr=true`。

未启用开关时，宿主使用 Kotlin 侧 StubWasmRuntime（仅渲染插件 ui.json，
不执行 wasm 逻辑），用于无 NDK 环境的 UI/网关联调。正式验收必须启用 WAMR。

安全要点：
- 不启用 WASI（WAMR_BUILD_LIBC_WASI=0），插件无任何直接系统调用面。
- 插件唯一出口是 env.host_emit_state / env.host_call_capability，
  二者经 JNI 回到 Kotlin，再走 UDS → 权限网关，无法绕过。
- 单次执行由 200ms 看门狗线程 wasm_runtime_terminate 强制中断。
- 实例堆上限 64MB（Limits.MEMORY_MAX_BYTES）。
