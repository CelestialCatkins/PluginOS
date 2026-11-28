# PluginOS

极客向、高自由度、离线优先、沙箱隔离的 Android 插件宿主（MVP v1.0）。
实现依据：《PluginOS 开发者文档 v1.0》《PluginOS 界面设计规范 v1.0》。

- 适配：Android 8+（minSdk 26），主力 Android 13/14+（targetSdk 34）
- 技术栈：Kotlin 1.9 + Jetpack Compose / Material 3 + WAMR（AOT）+ UDS
- MVP 范围：启动器底座 + WASM 沙箱 + 权限网关 + 离线插件管理 + 状态同步 + 保活三件套
- 不做：云市场、自动更新、在线分发（二期池）

## 工程结构

```text
PluginOS/
├── app/                          # 宿主 Android 应用（com.pluginos.host）
│   └── src/main/
│       ├── java/com/pluginos/host/
│       │   ├── launcher/         # 启动器底座：ProjectManager / LayoutEngine
│       │   ├── pluginmanager/    # 离线导入、签名校验、启停卸载
│       │   ├── gateway/          # TokenService / PermissionGateway / 限流 / 审计
│       │   ├── ipc/              # UdsServer / StateSyncHandler / PluginChannel
│       │   ├── renderer/         # UiStateStore / 原子组件渲染引擎
│       │   ├── wasm/             # WamrBridge(JNI) / PrecompileCache / Stub 回退
│       │   ├── keepalive/        # 前台服务 + WakeLock 续期 + JobScheduler 兜底
│       │   ├── capability/       # 宿主能力实现（存储/网络/通知/剪贴板）
│       │   ├── core/             # HostCore 装配 / PluginSession 会话
│       │   └── ui/               # Token / 组件 / 工作台·插件·权限·运行状态
│       └── cpp/                  # WAMR JNI 原生沙箱（CMake）
├── shared/                       # IPC 协议、限流常量、能力枚举（:shared 模块）
├── plugin-sdk/                   # wasm-sdk(C) / ui-schema / manifest-schema
├── tools/
│   ├── plugin-pack/              # 插件打包与哈希签名（Python）
│   └── wasm-precompile/          # WAMR 拉取脚本 + wamrc AOT 预编译
└── sample-plugin/                # 示例插件（WAT + manifest + 初始 UI）
```

## 构建

需要 Android SDK 34、JDK 17。仓库已附带 Gradle Wrapper（Gradle 8.5），
可直接用 Android Studio 打开，或命令行构建。

```bash
# 默认构建（Stub 运行时：渲染插件 ui.json，不执行 wasm 逻辑）
./gradlew :app:assembleDebug

# 启用 WAMR 原生沙箱（需 NDK r26+ / CMake 3.22.1）
bash tools/wasm-precompile/fetch_wamr.sh
./gradlew :app:assembleDebug -Ppluginos.wamr=true
```

## 云端构建（GitHub Actions）

仓库内置 `.github/workflows/build-apk.yml`：推送代码到 `main`/`master` 或手动触发
（Actions → Build APK → Run workflow）即可在 GitHub 云端编译，无需本地安装 Android SDK。

1. 打开 Actions 页，等待 **Assemble debug APK** 任务变绿；
2. 进入该次运行，页面底部 **Artifacts** 下载 `PluginOS-debug-apk`（zip）；
3. 解压得到 `app-debug.apk`，传到手机安装即可（Android 8+）。

产物为 debug 签名，仅用于测试与体验；正式分发请配置自己的 release keystore。

已构建版本可直接从 [Releases](https://github.com/CelestialCatkins/PluginOS/releases/tag/v1.0.0) 下载。

## 示例插件

```bash
cd sample-plugin
wat2wasm plugin.wat -o plugin.wasm          # 需要 wabt
python3 ../tools/plugin-pack/pack_plugin.py . -o demo-plugin.zip
# 在 App「插件」页导入 demo-plugin.zip
```

## 验收标准对照（开发者文档 §10）

| # | 验收项 | 实现位置 |
|---|---|---|
| 1 | 离线导入 + 拖拽运行 | PluginInstaller / WorkbenchScreen.CanvasCard（长按拖拽） |
| 2 | 越权拒绝；连续 3 次失败吊销 token | PermissionGateway.check* / finish |
| 3 | 20 次/秒、diff ≤32KB | RateLimiter / Limits / checkStateSync |
| 4 | ACK 超时重传与熔断 | PluginChannel.sendState（500ms × 3 次） |
| 5 | 重启后 lastSeq + 全量恢复 | registry.json 持久化 lastSeq；PluginSession 续接序号并重发 full |
| 6 | 保活三件套 | KeepAliveService / WakeLockRenewer / WatchdogJobService / BootReceiver |
| 7 | 签名校验失败拒绝加载 | SignatureVerifier.verify（导入前置，失败即拒绝） |
| 8 | AOT 缓存命中提速 | PrecompileCache（sha256(wasm) 为 key）+ tools/wasm-precompile |

## 界面规范落地要点

- 全部颜色/间距/圆角/动效集中在 `ui/theme/Tokens.kt`，业务代码无魔法值；
- 默认浅色（暖白 #F6F6F3 + 深青绿 #0E7C66）；未声明暗色，forceDark 显式关闭，
  系统暗色下仍用浅色 Token，不出现不可读内容（门禁 12.4-6）；
- 状态徽章一律「底色 + 文字」；开关旁必有文字标签（门禁 12.2-2⑥）；
- 卸载/吊销单独分组置底 + 危险色 + 二次确认（§10 / 门禁 12.4-7）；
- 空/加载/错误/权限不足状态全覆盖，失败给出原因与下一步（§7）；
- 触控目标 ≥48dp；仅图标按钮均有 contentDescription；系统字体栈（12.2-8 免检）。

## 已知边界（诚实声明）

1. 本仓库已通过 GitHub Actions 云端编译验证；debug APK 见 [Releases](https://github.com/CelestialCatkins/PluginOS/releases)。WAMR 原生模式仍需本地 NDK 环境。
2. 默认 Stub 运行时不执行 wasm 逻辑；验收 §10-1/8 的完整链路需启用 WAMR 构建。
3. WAMR AOT 产物由开发机 wamrc 离线生成（设备端不做 AOT 编译），
   未命中缓存时回退快速解释器，仍受 64MB / 200ms 约束。
4. 剪贴板读取受 Android 焦点限制（仅前台焦点应用可读），由系统决定。
5. 保活为系统允许范围内的基础保活，不保证绝对不被回收（用户手册 §十一-9）。
