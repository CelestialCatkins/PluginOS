package com.pluginos.host.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.pluginos.host.core.HostCore
import com.pluginos.host.keepalive.KeepAliveService
import com.pluginos.host.pluginmanager.PluginStatus
import com.pluginos.host.ui.components.BadgeKind
import com.pluginos.host.ui.components.PoPrimaryButton
import com.pluginos.host.ui.components.PoSecondaryButton
import com.pluginos.host.ui.components.SectionHeader
import com.pluginos.host.ui.components.StatusBadge
import com.pluginos.host.ui.components.badge
import com.pluginos.host.ui.theme.PluginOsTokens
/**
 * 运行状态（《界面设计》§4.5）：
 * 保活状态条；异常用 warning/error + 文字 + 徽章三重表达；
 * 提供「重启宿主恢复」与「重新同步」。
 */
@Composable
fun RuntimeScreen(core: HostCore, onBack: () -> Unit) {
    val plugins by core.plugins.plugins.collectAsState()

    Column(
        Modifier.fillMaxSize().padding(horizontal = PluginOsTokens.Space.s4).verticalScroll(rememberScrollState())
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = PluginOsTokens.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回工作台")
            }
            Text(
                "运行状态",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(PluginOsTokens.Space.s3))

        // 保活状态
        if (KeepAliveService.isRunning) {
            StatusBadge("正在保活：前台服务运行中", BadgeKind.SUCCESS)
        } else {
            StatusBadge("保活未运行：插件可能被系统回收", BadgeKind.WARNING)
        }
        Spacer(Modifier.height(PluginOsTokens.Space.s2))
        Text(
            "常驻通知是保活机制的一部分，不建议关闭。沙箱运行时：${core.wasm.name}" +
                if (core.wasm.name == "stub") "（未启用 WAMR，仅渲染初始 UI）" else "",
            style = MaterialTheme.typography.bodySmall,
            color = PluginOsTokens.Colors.textSecondary
        )
        Spacer(Modifier.height(PluginOsTokens.Space.s3))
        PoPrimaryButton("重启宿主恢复", { core.restartRuntime() })
        Spacer(Modifier.height(PluginOsTokens.Space.s5))

        SectionHeader("插件会话")
        if (plugins.isEmpty()) {
            Text(
                "还没有插件。到「插件」页导入后，这里会显示运行状态与序号。",
                style = MaterialTheme.typography.bodyMedium,
                color = PluginOsTokens.Colors.textSecondary
            )
        }
        plugins.forEach { p ->
            Column(Modifier.fillMaxWidth().padding(vertical = PluginOsTokens.Space.s3)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    val (label, kind) = p.status.badge()
                    StatusBadge(label, kind)
                }
                Text(
                    "lastSeq = ${p.lastSeq}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = PluginOsTokens.Colors.textSecondary
                )
                if (p.status == PluginStatus.ERROR || p.status == PluginStatus.REVOKED) {
                    Text(
                        p.statusDetail.ifEmpty { "查看插件详情处理异常" },
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginOsTokens.Colors.error
                    )
                }
                Spacer(Modifier.height(PluginOsTokens.Space.s2))
                Row {
                    PoSecondaryButton("重新同步", {
                        core.resyncPlugin(p.id)
                        core.messages.tryEmit("已请求 ${p.name} 重新同步全量状态")
                    })
                    if (!core.isRunning(p.id) && p.enabled && !core.tokens.isRevoked(p.id)) {
                        Spacer(Modifier.width(PluginOsTokens.Space.s3))
                        PoSecondaryButton("运行", { core.runPlugin(p.id) })
                    }
                }
            }
        }
        Spacer(Modifier.height(PluginOsTokens.Space.s6))
    }
}
