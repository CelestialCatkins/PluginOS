package com.pluginos.host.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.pluginos.host.core.HostCore
import com.pluginos.host.pluginmanager.ImportError
import com.pluginos.host.pluginmanager.PluginStatus
import com.pluginos.host.ui.components.ConfirmDangerDialog
import com.pluginos.host.ui.components.EmptyState
import com.pluginos.host.ui.components.PluginCard
import com.pluginos.host.ui.components.PoDangerButton
import com.pluginos.host.ui.components.PoPrimaryButton
import com.pluginos.host.ui.components.PoSecondaryButton
import com.pluginos.host.ui.components.SectionHeader
import com.pluginos.host.ui.components.StatusBadge
import com.pluginos.host.ui.components.badge
import com.pluginos.host.ui.theme.PluginOsTokens
import com.pluginos.shared.capability.Capability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
/**
 * 插件管理（《界面设计》§4.3）：
 * 导入入口固定可见；列表整行可点 ≥48dp；导入失败给出具体原因；
 * 高风险操作（吊销/卸载）在详情底部单独分组 + 二次确认。
 */
@Composable
fun PluginsScreen(core: HostCore, onDetail: (String) -> Unit) {
    val plugins by core.plugins.plugins.collectAsState()
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            try {
                val installed = withContext(Dispatchers.IO) {
                    core.context.contentResolver.openInputStream(uri)!!.use { core.plugins.importPackage(it) }
                }
                core.messages.tryEmit("导入成功：${installed.name} v${installed.version}")
            } catch (e: ImportError.Exception) {
                core.messages.tryEmit("导入失败：${e.error.message}")
            } catch (e: Exception) {
                core.messages.tryEmit("导入失败：${ImportError.PACKAGE_CORRUPT.message}")
            } finally {
                importing = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = PluginOsTokens.Space.s4)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = PluginOsTokens.Space.s3),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("插件管理", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            PoPrimaryButton(
                text = if (importing) "导入中…" else "导入本地插件",
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                loading = importing
            )
        }
        Text(
            "插件完全离线导入，加载前强制校验签名哈希；请不要导入来源不明的插件包。",
            style = MaterialTheme.typography.bodySmall,
            color = PluginOsTokens.Colors.textSecondary
        )
        Spacer(Modifier.height(PluginOsTokens.Space.s4))

        if (plugins.isEmpty()) {
            EmptyState(
                title = "还没有插件",
                description = "导入一个开始。支持 .zip 插件包，含 manifest 与签名。",
                actionText = "导入插件",
                onAction = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
            )
        } else {
            LazyColumn(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PluginOsTokens.Space.s3)) {
                items(plugins, key = { it.id }) { p ->
                    PluginCard(plugin = p, onClick = { onDetail(p.id) })
                }
                item { Spacer(Modifier.height(PluginOsTokens.Space.s5)) }
            }
        }
    }
}

/**
 * 插件详情底部抽屉（《界面设计》§5.4-2）：
 * 能力开关带文字说明；token 吊销提示 + 重新授权；危险操作单独分组置底。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginDetailSheet(core: HostCore, pluginId: String, onDismiss: () -> Unit) {
    val plugins by core.plugins.plugins.collectAsState()
    val plugin = plugins.firstOrNull { it.id == pluginId }
    if (plugin == null) {
        onDismiss()
        return
    }
    var confirmRevoke by remember { mutableStateOf(false) }
    var confirmUninstall by remember { mutableStateOf(false) }
    val revoked = core.tokens.isRevoked(pluginId)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PluginOsTokens.Colors.bgSurface) {
        Column(
            Modifier.padding(horizontal = PluginOsTokens.Space.s4).verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(plugin.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${plugin.id} · v${plugin.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginOsTokens.Colors.textSecondary
                    )
                }
                val (label, kind) = plugin.status.badge()
                StatusBadge(label, kind)
            }
            if (plugin.statusDetail.isNotEmpty()) {
                Spacer(Modifier.height(PluginOsTokens.Space.s2))
                Text(plugin.statusDetail, style = MaterialTheme.typography.bodyMedium, color = PluginOsTokens.Colors.error)
            }
            Spacer(Modifier.height(PluginOsTokens.Space.s4))

            // 常规操作
            Row {
                if (plugin.enabled) {
                    PoSecondaryButton("禁用插件", {
                        core.plugins.disable(pluginId)
                        core.messages.tryEmit("已禁用 ${plugin.name}")
                    })
                } else {
                    PoSecondaryButton("启用插件", {
                        core.plugins.enable(pluginId)
                        core.messages.tryEmit("已启用 ${plugin.name}")
                    })
                }
                Spacer(Modifier.width(PluginOsTokens.Space.s3))
                if (!revoked && plugin.enabled && !core.isRunning(pluginId)) {
                    PoPrimaryButton("运行插件", {
                        core.runPlugin(pluginId)
                        core.messages.tryEmit("正在启动 ${plugin.name}")
                    })
                }
            }

            Spacer(Modifier.height(PluginOsTokens.Space.s5))
            SectionHeader("能力授权")
            if (plugin.capabilities.isEmpty()) {
                Text(
                    "该插件未声明任何能力。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PluginOsTokens.Colors.textSecondary
                )
            }
            plugin.capabilities.forEach { capId ->
                val cap = Capability.fromId(capId) ?: return@forEach
                CapabilityRow(
                    label = cap.label,
                    description = cap.description + if (cap.risky) "（谨慎授予）" else "",
                    checked = core.grants.isGranted(pluginId, cap),
                    onToggle = { on ->
                        if (on) core.grants.grant(pluginId, cap) else core.grants.deny(pluginId, cap)
                        core.messages.tryEmit(
                            if (on) "已允许「${cap.label}」" else "已关闭「${cap.label}」，插件立即失去该能力"
                        )
                    }
                )
            }

            // 鉴权失败记录（时间倒序）
            val failures = core.audit.of(pluginId)
            if (failures.isNotEmpty()) {
                Spacer(Modifier.height(PluginOsTokens.Space.s5))
                SectionHeader("鉴权失败记录")
                failures.take(10).forEach { f ->
                    Text(
                        "${formatTime(f.time)} · ${f.reason} · 下一步：检查能力声明与授权，或重新授权",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginOsTokens.Colors.textSecondary,
                        modifier = Modifier.padding(vertical = PluginOsTokens.Space.s1)
                    )
                }
            }

            // ---- 高风险操作：单独分组置底，error 语义色（门禁 12.4-7）----
            Spacer(Modifier.height(PluginOsTokens.Space.s5))
            Text(
                "危险操作",
                style = MaterialTheme.typography.titleLarge,
                color = PluginOsTokens.Colors.error
            )
            Spacer(Modifier.height(PluginOsTokens.Space.s2))
            if (revoked) {
                Text(
                    "token 已吊销：${core.tokens.revokeReason(pluginId) ?: "用户手动吊销"}。确认可信后可重新授权。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PluginOsTokens.Colors.error
                )
                Spacer(Modifier.height(PluginOsTokens.Space.s2))
                PoPrimaryButton("重新授权", {
                    core.plugins.reauthorize(pluginId)
                    core.gateway.resetFailures(pluginId)
                    core.messages.tryEmit("已重新签发 token，请重新选择允许的能力")
                })
                Spacer(Modifier.height(PluginOsTokens.Space.s3))
            } else {
                PoDangerButton("吊销 Token", { confirmRevoke = true }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(PluginOsTokens.Space.s3))
            }
            PoDangerButton("卸载并清除数据", { confirmUninstall = true }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(PluginOsTokens.Space.s6))
        }
    }

    if (confirmRevoke) {
        ConfirmDangerDialog(
            title = "吊销「${plugin.name}」的 Token？",
            body = "吊销后该插件所有请求立即被拒绝并停止运行；可在详情中重新授权。",
            confirmText = "吊销 Token",
            onConfirm = {
                core.plugins.revokeToken(pluginId, "用户手动吊销")
                confirmRevoke = false
                core.messages.tryEmit("已吊销 ${plugin.name} 的 token")
            },
            onDismiss = { confirmRevoke = false }
        )
    }
    if (confirmUninstall) {
        ConfirmDangerDialog(
            title = "卸载「${plugin.name}」？",
            body = "将删除插件包、预编译缓存与 token，并从所有画板移除卡片。此操作不可恢复。",
            confirmText = "卸载并清除数据",
            onConfirm = {
                core.plugins.uninstall(pluginId)
                confirmUninstall = false
                onDismiss()
                core.messages.tryEmit("已卸载 ${plugin.name}")
            },
            onDismiss = { confirmUninstall = false }
        )
    }
}

@Composable
fun CapabilityRow(label: String, description: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = PluginOsTokens.Space.s2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = PluginOsTokens.Colors.textSecondary)
        }
        Spacer(Modifier.width(PluginOsTokens.Space.s3))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = PluginOsTokens.Colors.brand)
        )
    }
}

internal fun formatTime(millis: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.getDefault())
        .format(java.util.Date(millis))
