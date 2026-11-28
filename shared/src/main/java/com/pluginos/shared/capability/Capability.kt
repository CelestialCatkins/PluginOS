package com.pluginos.shared.capability

/**
 * 能力枚举与权限定义（《开发者文档》§4.1）。
 * 插件必须在 manifest 中显式声明，宿主按白名单授权，支持随时吊销。
 */
enum class Capability(
    val id: String,
    val label: String,
    val description: String,
    val risky: Boolean = false
) {
    STORAGE_LOCAL_READ("storage.local.read", "本地存储读取", "读取插件自己的本地数据"),
    STORAGE_LOCAL_WRITE("storage.local.write", "本地存储写入", "保存插件数据"),
    NETWORK_HTTP("network.http", "网络访问", "插件发起网络请求"),
    NOTIFICATION_POST("notification.post", "发送通知", "插件发送通知"),
    CLIPBOARD_READ("clipboard.read", "剪贴板读取", "读取剪贴板内容（谨慎授予）", risky = true),
    CLIPBOARD_WRITE("clipboard.write", "剪贴板写入", "写入剪贴板");

    companion object {
        fun fromId(id: String): Capability? = entries.firstOrNull { it.id == id }
        fun isValid(id: String): Boolean = fromId(id) != null
    }
}
