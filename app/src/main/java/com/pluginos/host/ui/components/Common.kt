package com.pluginos.host.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pluginos.host.ui.theme.PluginOsTokens
/** 主按钮：每屏至多一个主操作；提交中禁用 + loading 防重复提交（门禁 12.2-3⑤）。 */
@Composable
fun PoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = PluginOsTokens.minTouchTarget),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(PluginOsTokens.Radius.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = PluginOsTokens.Colors.brand,
            contentColor = PluginOsTokens.Colors.brandTextOn,
            disabledContainerColor = PluginOsTokens.Colors.brand.copy(alpha = PluginOsTokens.disabledAlpha),
            disabledContentColor = PluginOsTokens.Colors.brandTextOn
        )
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp).semantics { contentDescription = "处理中" },
                color = PluginOsTokens.Colors.brandTextOn, strokeWidth = 2.dp
            )
            Spacer(Modifier.width(PluginOsTokens.Space.s2))
            Text("处理中", style = MaterialTheme.typography.labelMedium)
        } else {
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** 次按钮：surface 底 + border，文字 textPrimary。 */
@Composable
fun PoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = PluginOsTokens.minTouchTarget),
        enabled = enabled,
        shape = RoundedCornerShape(PluginOsTokens.Radius.sm),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = PluginOsTokens.Colors.textPrimary)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** 危险按钮：error 语义色，必须配二次确认（§10）。 */
@Composable
fun PoDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = PluginOsTokens.minTouchTarget),
        enabled = enabled,
        shape = RoundedCornerShape(PluginOsTokens.Radius.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = PluginOsTokens.Colors.error,
            contentColor = PluginOsTokens.Colors.textInverse
        )
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PoTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = PluginOsTokens.minTouchTarget)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = PluginOsTokens.Colors.brand)
    }
}

enum class BadgeKind { SUCCESS, WARNING, ERROR, INFO, NEUTRAL }

/** 状态徽章：底色 + 文字成对出现，语义不只靠颜色（门禁 12.2-2⑥）。 */
@Composable
fun StatusBadge(text: String, kind: BadgeKind, modifier: Modifier = Modifier) {
    val (fg, bg) = when (kind) {
        BadgeKind.SUCCESS -> PluginOsTokens.Colors.success to PluginOsTokens.Colors.successSoft
        BadgeKind.WARNING -> PluginOsTokens.Colors.warning to PluginOsTokens.Colors.warningSoft
        BadgeKind.ERROR -> PluginOsTokens.Colors.error to PluginOsTokens.Colors.errorSoft
        BadgeKind.INFO -> PluginOsTokens.Colors.info to PluginOsTokens.Colors.infoSoft
        BadgeKind.NEUTRAL -> PluginOsTokens.Colors.textSecondary to PluginOsTokens.Colors.bgSubtle
    }
    Row(
        modifier = modifier
            .background(bg, RoundedCornerShape(PluginOsTokens.Radius.xs))
            .padding(horizontal = PluginOsTokens.Space.s2, vertical = PluginOsTokens.Space.s1),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(fg, CircleShape))
        Spacer(Modifier.width(PluginOsTokens.Space.s1))
        Text(text, style = MaterialTheme.typography.bodySmall, color = fg, fontWeight = FontWeight.Medium)
    }
}

/** 高风险二次确认：标题说明对象，正文说明后果，确认按钮危险色 + 动词（§10-4）。 */
@Composable
fun ConfirmDangerDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PluginOsTokens.Radius.lg),
        containerColor = PluginOsTokens.Colors.bgSurface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = PluginOsTokens.Colors.textSecondary) },
        confirmButton = { PoDangerButton(confirmText, onConfirm) },
        dismissButton = { PoTextButton("取消", onDismiss) }
    )
}

/** 空状态：引导 + 主操作，不留白页（门禁 12.2-4①）。 */
@Composable
fun EmptyState(
    title: String,
    description: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(PluginOsTokens.Space.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = PluginOsTokens.Colors.textPrimary)
        Spacer(Modifier.height(PluginOsTokens.Space.s3))
        Text(description, style = MaterialTheme.typography.bodyMedium, color = PluginOsTokens.Colors.textSecondary)
        Spacer(Modifier.height(PluginOsTokens.Space.s5))
        PoPrimaryButton(actionText, onAction)
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(vertical = PluginOsTokens.Space.s2),
        style = MaterialTheme.typography.titleLarge,
        color = PluginOsTokens.Colors.textPrimary
    )
}

/** 表单输入：可见标签（非 Placeholder）+ 错误紧贴字段并说明修正（门禁 12.2-7）。 */
@Composable
fun LabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    required: Boolean = false,
    placeholder: String = ""
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = PluginOsTokens.minTouchTarget),
            label = { Text(if (required) "$label（必填）" else label) },
            placeholder = if (placeholder.isEmpty()) null else {
                { Text(placeholder, color = PluginOsTokens.Colors.textTertiary) }
            },
            isError = error != null,
            singleLine = true,
            shape = RoundedCornerShape(PluginOsTokens.Radius.sm),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PluginOsTokens.Colors.brand,
                unfocusedBorderColor = PluginOsTokens.Colors.border,
                errorBorderColor = PluginOsTokens.Colors.error,
                focusedLabelColor = PluginOsTokens.Colors.brand,
                cursorColor = PluginOsTokens.Colors.brand
            )
        )
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = PluginOsTokens.Colors.error,
                modifier = Modifier.padding(top = PluginOsTokens.Space.s1, start = PluginOsTokens.Space.s1)
            )
        }
    }
}
