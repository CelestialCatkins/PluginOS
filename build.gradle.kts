// PluginOS 根构建脚本
// 架构基线见《PluginOS 开发者文档 v1.0》，MVP 范围：
// 启动器底座 + WASM 沙箱 + 权限网关 + 离线插件管理 + 状态同步 + 保活三件套
plugins {
    id("com.android.application") version "8.2.2" apply false
    id("com.android.library") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
