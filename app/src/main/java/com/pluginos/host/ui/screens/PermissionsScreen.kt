package com.pluginos.host.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.pluginos.host.core.HostCore
import com.pluginos.host.ui.components.ConfirmDangerDialog
import com.pluginos.host.ui.components.EmptyState
import com.pluginos.host.ui.components.PoDangerButton
import com.pluginos.host.ui.components.PoPrimaryButton
import com.pluginos.host.ui.components.SectionHeader
import com.pluginos.host.ui.theme.PluginOsTokens
import com.pluginos.shared.capability.Capability
/**
 * 权限中心（《界面设计》§4.4）：
 * 按插件分组；开关旁必须有文字标签；吊销提示 + 重新授权；
 * 失败记录时间倒序；高风险操作单独分组置底（门禁 12.4-7）。
 */
@Composable
fun PermissionsScreen(core: HostCore) {
    val plugins by core.plugins.plugins.collectAsState()
    val auditEntries by core.audit.entries.collectAsState()
    var revokeTarget by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = PluginOsTokens.Space.s4).verticalScroll(rememberScrollState())
    ) {
        Text(
            "权限中心",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = PluginOsTokens.Space.s3)
        )
        Text(
            "显式申请 + 白名单授权 + 随时吊销。关闭开关后插件立即失去对应能力。",
            style = MaterialTheme.typography.bodySmall,
            color = PluginOsTokens.Colors.textSecondary
        )
        Spacer(Modifier.height(PluginOsTokens.Space.s4))

        if (plugins.isEmpty()) {
            Text(
                "暂无可管理的插件。先在「插件」页导入插件，这里会按插件列出能力开关。",
                style = MaterialTheme.typography.bodyMedium,
                color = PluginOsTokens.Colors.textSecondary,
                modifier = Modifier.padding(vertical = PluginOsTokens.Space.s5)
            )
        }

        plugins.forEach { plugin ->
            val revoked = core.tokens.isRevoked(plugin.id)
            SectionHeader(plugin.name)

            if (revoked) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(PluginOsTokens.Colors.errorSoft, RoundedCornerShape(PluginOsTokens.Radius.sm))
                        .padding(PluginOsTokens.Space.s3),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Token 已吊销",
                            style = MaterialTheme.typography.bodyLarge,
                            color = PluginOsTokens.Colors.error,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            core.tokens.revokeReason(plugin.id) ?: "用户手动吊销",
                            style = MaterialTheme.typography.bodySmall,
                            color = PluginOsTokens.Colors.error
                        )
                    }
                    PoPrimaryButton("重新授权", {
                        core.plugins.reauthorize(plugin.id)
                        core.gateway.resetFailures(plugin.id)
                        core.messages.tryEmit("已重新签发 ${plugin.name} 的 token")
                    })
                }
                Spacer(Modifier.height(PluginOsTokens.Space.s2))
            }

            if (plugin.capabilities.isEmpty()) {
                Text(
                    "未声明能力",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PluginOsTokens.Colors.textSecondary
                )
            }
            plugin.capabilities.forEach { capId ->
                val cap = Capability.fromId(capId) ?: return@forEach
                CapabilityRow(
                    label = cap.label,
                    description = cap.description,
                    checked = core.grants.isGranted(plugin.id, cap),
                    onToggle = { on ->
                        if (on) core.grants.grant(plugin.id, cap) else core.grants.deny(plugin.id, cap)
                        core.messages.tryEmit(
                            if (on) "已允许 ${plugin.name}「${cap.label}」"
                            else "已吊销 ${plugin.name}「${cap.label}」"
                        )
                    }
                )
            }

            // 高风险：单独分组置底
            Spacer(Modifier.height(PluginOsTokens.Space.s3))
            if (!revoked) {
                PoDangerButton("吊销 ${plugin.name} 的 Token", { revokeTarget = plugin.id })
            }
            Spacer(Modifier.height(PluginOsTokens.Space.s5))
        }

        // 鉴权失败记录：时间倒序，说明原因与下一步
        if (auditEntries.isNotEmpty()) {
            SectionHeader("鉴权失败记录")
            auditEntries.take(30).forEach { f ->
                val name = plugins.firstOrNull { it.id == f.pluginId }?.name ?: f.pluginId
                Column(Modifier.padding(vertical = PluginOsTokens.Space.s1)) {
                    Text(
                        "${formatTime(f.time)} · $name · ${f.reason}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "下一步：到对应插件检查能力声明与授权；连续 3 次失败会自动吊销 token",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginOsTokens.Colors.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(PluginOsTokens.Space.s6))
        }
    }

    revokeTarget?.let { id ->
        val name = plugins.firstOrNull { it.id == id }?.name ?: id
        ConfirmDangerDialog(
            title = "吊销「$name」的 Token？",
            body = "吊销后该插件所有请求立即被拒绝并停止运行；确认可信后可重新授权。",
            confirmText = "吊销 Token",
            onConfirm = {
                core.plugins.revokeToken(id, "用户手动吊销")
                revokeTarget = null
                core.messages.tryEmit("已吊销 $name 的 token")
            },
            onDismiss = { revokeTarget = null }
        )
    }
}
