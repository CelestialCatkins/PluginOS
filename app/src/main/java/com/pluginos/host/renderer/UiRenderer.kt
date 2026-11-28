package com.pluginos.host.renderer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pluginos.host.R
import com.pluginos.host.ui.theme.PluginOsTokens
import org.json.JSONObject

/**
 * 原子组件渲染引擎（《开发者文档》§6 / §9 UiRenderer.apply）。
 * 插件不直接绘制：宿主按状态树把 {id,target,state} 映射到 Material 3 标准控件。
 * 交互事件回传 PluginSession.sendEvent → 沙箱，插件再经 STATE_SYNC 更新状态。
 */
@Composable
fun AtomicNodeView(
    node: JSONObject,
    onEvent: (componentId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = node.optJSONObject("state") ?: JSONObject()
    if (state.optBoolean("visible", true).not()) return
    val id = node.optString("id")
    when (node.optString("target")) {
        "Container", "Column" -> Column(
            modifier = modifier.padding(PluginOsTokens.Space.s1),
            verticalArrangement = Arrangement.spacedBy(PluginOsTokens.Space.s2)
        ) { Children(node, onEvent) }

        "Row" -> Row(
            modifier = modifier.padding(PluginOsTokens.Space.s1),
            horizontalArrangement = Arrangement.spacedBy(PluginOsTokens.Space.s2),
            verticalAlignment = Alignment.CenterVertically
        ) { Children(node, onEvent) }

        "Text" -> Text(
            text = state.optString("text", ""),
            style = MaterialTheme.typography.bodyMedium,
            color = PluginOsTokens.Colors.textPrimary,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )

        "Button" -> Button(
            onClick = { onEvent(id) },
            enabled = state.optBoolean("enabled", true),
            modifier = modifier.heightIn(min = PluginOsTokens.minTouchTarget),
            colors = ButtonDefaults.buttonColors(
                containerColor = PluginOsTokens.Colors.brand,
                contentColor = PluginOsTokens.Colors.brandTextOn
            )
        ) {
            Text(state.optString("text", "按钮"), style = MaterialTheme.typography.labelMedium)
        }

        "Input" -> OutlinedTextField(
            value = state.optString("value", ""),
            onValueChange = { onEvent(id) },
            label = { Text(state.optString("label", "输入")) },
            enabled = state.optBoolean("enabled", true),
            modifier = modifier.fillMaxWidth().heightIn(min = PluginOsTokens.minTouchTarget)
        )

        "Switch" -> Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
            Switch(
                checked = state.optBoolean("checked", false),
                onCheckedChange = { onEvent(id) },
                enabled = state.optBoolean("enabled", true),
                colors = SwitchDefaults.colors(checkedTrackColor = PluginOsTokens.Colors.brand)
            )
            Spacer(Modifier.width(PluginOsTokens.Space.s2))
            // 开关旁必须有文字标签（门禁 12.2-2⑥）
            Text(
                state.optString("text", "开关"),
                style = MaterialTheme.typography.bodyMedium,
                color = PluginOsTokens.Colors.textPrimary
            )
        }

        "Slider" -> Column(modifier = modifier) {
            Text(
                state.optString("text", "调节"),
                style = MaterialTheme.typography.bodySmall,
                color = PluginOsTokens.Colors.textSecondary
            )
            Slider(
                value = state.optDouble("value", 0.0).toFloat().coerceIn(0f, 1f),
                onValueChange = { onEvent(id) },
                enabled = state.optBoolean("enabled", true)
            )
        }

        "Progress" -> Column(modifier = modifier) {
            Text(
                state.optString("text", "进度"),
                style = MaterialTheme.typography.bodySmall,
                color = PluginOsTokens.Colors.textSecondary
            )
            LinearProgressIndicator(
                progress = { state.optDouble("value", 0.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = PluginOsTokens.Colors.brand,
                trackColor = PluginOsTokens.Colors.bgSubtle
            )
        }

        "List" -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(PluginOsTokens.Space.s1)
        ) {
            val items = state.optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    Text(
                        "· " + items.optString(i, ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PluginOsTokens.Colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        "Image" -> Icon(
            painter = painterResource(R.drawable.ic_logo),
            contentDescription = state.optString("alt", "插件图片"),
            tint = PluginOsTokens.Colors.textSecondary,
            modifier = modifier.size(40.dp)
        )

        else -> Text(
            "未知组件：${node.optString("target")}",
            style = MaterialTheme.typography.bodySmall,
            color = PluginOsTokens.Colors.warning,
            modifier = modifier
        )
    }
}

@Composable
private fun Children(node: JSONObject, onEvent: (String) -> Unit) {
    val children = node.optJSONArray("children") ?: return
    for (i in 0 until children.length()) {
        val child = children.optJSONObject(i) ?: continue
        AtomicNodeView(child, onEvent)
    }
}

/** 渲染整棵插件状态树；无状态时给出说明（不留白）。 */
@Composable
fun PluginUiTree(
    tree: JSONObject?,
    onEvent: (componentId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tree == null) {
        Text(
            "插件尚未推送界面状态",
            style = MaterialTheme.typography.bodySmall,
            color = PluginOsTokens.Colors.textSecondary,
            modifier = modifier.padding(PluginOsTokens.Space.s2)
        )
        return
    }
    AtomicNodeView(tree, onEvent, modifier)
}
