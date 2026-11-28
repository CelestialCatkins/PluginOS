package com.pluginos.host.ui.screens

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pluginos.host.core.HostCore
import com.pluginos.host.launcher.CardPlacement
import com.pluginos.host.launcher.LayoutEngine
import com.pluginos.host.launcher.Project
import com.pluginos.host.pluginmanager.InstalledPlugin
import com.pluginos.host.pluginmanager.PluginStatus
import com.pluginos.host.renderer.PluginUiTree
import com.pluginos.host.ui.components.ConfirmDangerDialog
import com.pluginos.host.ui.components.EmptyState
import com.pluginos.host.ui.components.LabeledTextField
import com.pluginos.host.ui.components.PluginCard
import com.pluginos.host.ui.components.PoPrimaryButton
import com.pluginos.host.ui.components.PoSecondaryButton
import com.pluginos.host.ui.components.PoTextButton
import com.pluginos.host.ui.components.StatusBadge
import com.pluginos.host.ui.components.BadgeKind
import com.pluginos.host.ui.theme.PluginOsTokens
import kotlin.math.roundToInt
/**
 * 工作台 / 项目画板（《界面设计》§4.2）：
 * 顶部项目名 + 状态条（≤56dp）；中部自由拖拽卡片；右下主操作「添加插件」；
 * 空画板给引导 + 主操作，不留白页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkbenchScreen(
    core: HostCore,
    onImportPlugin: () -> Unit,
    onOpenRuntime: () -> Unit
) {
    val projects by core.projects.projects.collectAsState()
    val currentId by core.projects.currentId.collectAsState()
    val plugins by core.plugins.plugins.collectAsState()
    val trees by core.uiStore.trees.collectAsState()
    val project = projects.firstOrNull { it.id == currentId }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = PluginOsTokens.Space.s4)) {
            // 顶部：项目名 + 状态条，高度 ≤56dp
            Row(
                Modifier.fillMaxWidth().heightIn(max = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        Modifier.heightIn(min = PluginOsTokens.minTouchTarget).pointerInput(Unit) { }
                            .padding(vertical = PluginOsTokens.Space.s2),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            project?.name ?: "工作台",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (projects.isNotEmpty()) {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "切换项目")
                            }
                        }
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        projects.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                onClick = { core.projects.open(p.id); menuExpanded = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                PoTextButton("新建项目", { showCreateDialog = true })
            }

            // 状态条：保活 / 异常，点击进入运行状态
            val errorCount = plugins.count { it.status == PluginStatus.ERROR || it.status == PluginStatus.REVOKED }
            Row(
                Modifier.fillMaxWidth().heightIn(min = PluginOsTokens.minTouchTarget)
                    .padding(vertical = PluginOsTokens.Space.s1),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (errorCount == 0) {
                    StatusBadge("正在保活", BadgeKind.SUCCESS)
                } else {
                    StatusBadge("$errorCount 个插件异常", BadgeKind.ERROR)
                }
                Spacer(Modifier.weight(1f))
                PoTextButton("运行状态", onOpenRuntime)
            }

            Spacer(Modifier.height(PluginOsTokens.Space.s3))

            when {
                project == null -> EmptyState(
                    title = "开始拼装你的工作台",
                    description = "先创建一个项目，再把插件拖进画板。",
                    actionText = "新建项目",
                    onAction = { showCreateDialog = true },
                    modifier = Modifier.weight(1f)
                )
                project.cards.isEmpty() -> EmptyState(
                    title = "还没有插件",
                    description = if (plugins.isEmpty()) "导入一个开始，插件完全离线运行。"
                    else "从下方「添加插件」把插件放进画板。",
                    actionText = if (plugins.isEmpty()) "导入第一个插件" else "添加插件",
                    onAction = { if (plugins.isEmpty()) onImportPlugin() else showPicker = true },
                    modifier = Modifier.weight(1f)
                )
                else -> Canvas(core, project, plugins, trees, Modifier.weight(1f))
            }
        }

        if (project != null) {
            ExtendedFloatingActionButton(
                onClick = { showPicker = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(PluginOsTokens.Space.s4),
                containerColor = PluginOsTokens.Colors.brand,
                contentColor = PluginOsTokens.Colors.brandTextOn,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("添加插件", style = MaterialTheme.typography.labelMedium) }
            )
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onCreate = { name -> core.projects.create(name); showCreateDialog = false },
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showPicker && project != null) {
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            containerColor = PluginOsTokens.Colors.bgSurface
        ) {
            Column(Modifier.padding(PluginOsTokens.Space.s4).verticalScroll(rememberScrollState())) {
                Text("添加插件到画板", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(PluginOsTokens.Space.s3))
                val candidates = plugins.filter { p ->
                    p.enabled && project.cards.none { it.pluginId == p.id }
                }
                if (candidates.isEmpty()) {
                    Text(
                        if (plugins.isEmpty()) "还没有插件，先去导入一个。" else "可用插件都已在画板上。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PluginOsTokens.Colors.textSecondary
                    )
                    Spacer(Modifier.height(PluginOsTokens.Space.s3))
                    PoPrimaryButton("导入插件", { showPicker = false; onImportPlugin() })
                } else {
                    candidates.forEach { p ->
                        PluginCard(
                            plugin = p,
                            onClick = {
                                core.projects.addCard(project.id, p.id)
                                core.runPlugin(p.id)
                                showPicker = false
                                core.messages.tryEmit("已添加 ${p.name}")
                            },
                            modifier = Modifier.padding(bottom = PluginOsTokens.Space.s3)
                        )
                    }
                }
                Spacer(Modifier.height(PluginOsTokens.Space.s5))
            }
        }
    }
}

@Composable
private fun Canvas(
    core: HostCore,
    project: Project,
    plugins: List<InstalledPlugin>,
    trees: Map<String, org.json.JSONObject>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val canvasW = constraints.maxWidth.toFloat()
        val canvasH = constraints.maxHeight.toFloat()
        val density = LocalDensity.current.density
        project.cards.forEach { placement ->
            val plugin = plugins.firstOrNull { it.id == placement.pluginId } ?: return@forEach
            CanvasCard(
                core = core,
                project = project,
                placement = placement,
                plugin = plugin,
                tree = trees[plugin.id],
                canvasWDp = canvasW / density,
                canvasHDp = canvasH / density
            )
        }
    }
}

@Composable
private fun CanvasCard(
    core: HostCore,
    project: Project,
    placement: CardPlacement,
    plugin: InstalledPlugin,
    tree: org.json.JSONObject?,
    canvasWDp: Float,
    canvasHDp: Float
) {
    val density = LocalDensity.current.density
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var confirmRemove by remember { mutableStateOf(false) }

    Box(
        Modifier
            .offset {
                IntOffset(
                    (placement.xDp * density + dragOffset.x).roundToInt(),
                    (placement.yDp * density + dragOffset.y).roundToInt()
                )
            }
            .width(LayoutEngine.CARD_WIDTH_DP.dp)
            .pointerInput(project.id, plugin.id, placement.xDp, placement.yDp) {
                detectDragGesturesAfterLongPress(
                    onDragEnd = {
                        core.layout.dragDrop(
                            project.id, plugin.id,
                            placement.xDp + dragOffset.x / density,
                            placement.yDp + dragOffset.y / density,
                            canvasWDp, canvasHDp
                        )
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = { dragOffset = Offset.Zero }
                ) { change, amount ->
                    change.consume()
                    dragOffset += amount
                }
            }
    ) {
        PluginCard(
            plugin = plugin,
            onClick = { core.messages.tryEmit("长按卡片可拖拽；详情见「插件」页") },
            footer = {
                Column {
                    PluginUiTree(tree, onEvent = { core.sendEvent(plugin.id, it) })
                    Spacer(Modifier.height(PluginOsTokens.Space.s2))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!core.isRunning(plugin.id) && plugin.enabled) {
                            PoSecondaryButton("运行", { core.runPlugin(plugin.id) })
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { confirmRemove = true }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "从画板移除 ${plugin.name}",
                                tint = PluginOsTokens.Colors.textSecondary
                            )
                        }
                    }
                }
            }
        )
    }

    if (confirmRemove) {
        ConfirmDangerDialog(
            title = "移除「${plugin.name}」卡片？",
            body = "仅从当前画板移除，插件本体与数据保留，可随时重新添加。",
            confirmText = "移除卡片",
            onConfirm = {
                core.projects.removeCard(project.id, plugin.id)
                confirmRemove = false
                core.messages.tryEmit("已移除卡片")
            },
            onDismiss = { confirmRemove = false }
        )
    }
}

@Composable
private fun CreateProjectDialog(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PluginOsTokens.Colors.bgSurface,
        title = { Text("新建项目", style = MaterialTheme.typography.titleLarge) },
        text = {
            LabeledTextField(
                label = "项目名称",
                value = name,
                onValueChange = { name = it; error = null },
                error = error,
                required = true,
                placeholder = "例如：效率面板"
            )
        },
        confirmButton = {
            PoPrimaryButton("创建项目", {
                val trimmed = name.trim()
                if (trimmed.isEmpty() || trimmed.length > 32) {
                    error = "名称不能为空，请输入 1–32 个字符"
                } else {
                    onCreate(trimmed)
                }
            })
        },
        dismissButton = { PoTextButton("取消", onDismiss) }
    )
}
