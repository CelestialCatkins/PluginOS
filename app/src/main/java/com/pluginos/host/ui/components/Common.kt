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

private val T = PluginOsTokens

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
        modifier = modifier.heightIn(min = T.minTouchTarget),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(T.Radius.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = T.Colors.brand,
            contentColor = T.Colors.brandTextOn,
            disabledContainerColor = T.Colors.brand.copy(alpha = T.disabledAlpha),
            disabledContentColor = T.Colors.brandTextOn
        )
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp).semantics { contentDescription = "处理中" },
                color = T.Colors.brandTextOn, strokeWidth = 2.dp
            )
            Spacer(Modifier.width(T.Space.s2))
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
        modifier = modifier.heightIn(min = T.minTouchTarget),
        enabled = enabled,
        shape = RoundedCornerShape(T.Radius.sm),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = T.Colors.textPrimary)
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
        modifier = modifier.heightIn(min = T.minTouchTarget),
        enabled = enabled,
        shape = RoundedCornerShape(T.Radius.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = T.Colors.error,
            contentColor = T.Colors.textInverse
        )
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PoTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = T.minTouchTarget)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = T.Colors.brand)
    }
}

enum class BadgeKind { SUCCESS, WARNING, ERROR, INFO, NEUTRAL }

/** 状态徽章：底色 + 文字成对出现，语义不只靠颜色（门禁 12.2-2⑥）。 */
@Composable
fun StatusBadge(text: String, kind: BadgeKind, modifier: Modifier = Modifier) {
    val (fg, bg) = when (kind) {
        BadgeKind.SUCCESS -> T.Colors.success to T.Colors.successSoft
        BadgeKind.WARNING -> T.Colors.warning to T.Colors.warningSoft
        BadgeKind.ERROR -> T.Colors.error to T.Colors.errorSoft
        BadgeKind.INFO -> T.Colors.info to T.Colors.infoSoft
        BadgeKind.NEUTRAL -> T.Colors.textSecondary to T.Colors.bgSubtle
    }
    Row(
        modifier = modifier
            .background(bg, RoundedCornerShape(T.Radius.xs))
            .padding(horizontal = T.Space.s2, vertical = T.Space.s1),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(fg, CircleShape))
        Spacer(Modifier.width(T.Space.s1))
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
        shape = RoundedCornerShape(T.Radius.lg),
        containerColor = T.Colors.bgSurface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = T.Colors.textSecondary) },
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
        modifier = modifier.fillMaxWidth().padding(T.Space.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = T.Colors.textPrimary)
        Spacer(Modifier.height(T.Space.s3))
        Text(description, style = MaterialTheme.typography.bodyMedium, color = T.Colors.textSecondary)
        Spacer(Modifier.height(T.Space.s5))
        PoPrimaryButton(actionText, onAction)
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(vertical = T.Space.s2),
        style = MaterialTheme.typography.titleLarge,
        color = T.Colors.textPrimary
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
            modifier = Modifier.fillMaxWidth().heightIn(min = T.minTouchTarget),
            label = { Text(if (required) "$label（必填）" else label) },
            placeholder = if (placeholder.isEmpty()) null else {
                { Text(placeholder, color = T.Colors.textTertiary) }
            },
            isError = error != null,
            singleLine = true,
            shape = RoundedCornerShape(T.Radius.sm),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = T.Colors.brand,
                unfocusedBorderColor = T.Colors.border,
                errorBorderColor = T.Colors.error,
                focusedLabelColor = T.Colors.brand,
                cursorColor = T.Colors.brand
            )
        )
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = T.Colors.error,
                modifier = Modifier.padding(top = T.Space.s1, start = T.Space.s1)
            )
        }
    }
}
