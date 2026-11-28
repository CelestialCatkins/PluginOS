package com.pluginos.host.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pluginos.host.R
import com.pluginos.host.pluginmanager.InstalledPlugin
import com.pluginos.host.pluginmanager.PluginStatus
import com.pluginos.host.ui.theme.PluginOsTokens
import com.pluginos.shared.capability.Capability
fun PluginStatus.badge(): Pair<String, BadgeKind> = when (this) {
    PluginStatus.RUNNING -> "运行中" to BadgeKind.SUCCESS
    PluginStatus.DISABLED -> "已禁用" to BadgeKind.NEUTRAL
    PluginStatus.ERROR -> "异常" to BadgeKind.ERROR
    PluginStatus.REVOKED -> "已吊销" to BadgeKind.ERROR
    PluginStatus.IDLE -> "待运行" to BadgeKind.WARNING
}

/**
 * 插件卡片（《界面设计》§5.5）：
 * radius-md / 内边距 16dp / elevation-1；图标 40dp + 名称 Body-L 600
 * + 状态徽章（带文字）+ 能力摘要 Caption 最多 2 行。整卡可点，触控区 ≥48dp。
 */
@Composable
fun PluginCard(
    plugin: InstalledPlugin,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = PluginOsTokens.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "插件 ${plugin.name}，点击查看详情" },
        shape = RoundedCornerShape(PluginOsTokens.Radius.md),
        colors = CardDefaults.cardColors(containerColor = PluginOsTokens.Colors.bgSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = PluginOsTokens.Elevation.e1)
    ) {
        Column(Modifier.padding(PluginOsTokens.Space.s4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).background(PluginOsTokens.Colors.brandSoft, RoundedCornerShape(PluginOsTokens.Radius.sm)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null, // 装饰图标，名称已由文本承担
                        tint = PluginOsTokens.Colors.brand,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(PluginOsTokens.Space.s3))
                Column(Modifier.weight(1f)) {
                    Text(
                        plugin.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "v${plugin.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PluginOsTokens.Colors.textSecondary
                    )
                }
                Spacer(Modifier.width(PluginOsTokens.Space.s2))
                val (label, kind) = plugin.status.badge()
                StatusBadge(label, kind)
            }
            Spacer(Modifier.height(PluginOsTokens.Space.s2))
            Text(
                plugin.capabilities.map { Capability.fromId(it)?.label ?: it }
                    .joinToString(" · ").ifEmpty { "未声明能力" },
                style = MaterialTheme.typography.bodySmall,
                color = PluginOsTokens.Colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (plugin.statusDetail.isNotEmpty()) {
                Spacer(Modifier.height(PluginOsTokens.Space.s2))
                Text(
                    plugin.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = PluginOsTokens.Colors.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (footer != null) {
                Spacer(Modifier.height(PluginOsTokens.Space.s3))
                footer()
            }
        }
    }
}
