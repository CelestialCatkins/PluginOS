package com.pluginos.host.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pluginos.host.core.HostCore
import com.pluginos.host.ui.screens.PermissionsScreen
import com.pluginos.host.ui.screens.PluginDetailSheet
import com.pluginos.host.ui.screens.PluginsScreen
import com.pluginos.host.ui.screens.RuntimeScreen
import com.pluginos.host.ui.screens.WorkbenchScreen
import com.pluginos.host.ui.theme.PluginOsTokens

/**
 * 信息架构（《界面设计》§4.1）：
 * 底部导航三个一级入口：工作台 / 插件 / 权限；
 * 运行状态从工作台状态条进入；选中态 brand + brandSoft。
 */
@Composable
fun AppRoot(core: HostCore) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showRuntime by rememberSaveable { mutableStateOf(false) }
    var detailPluginId by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    // 所有操作反馈统一走 Snackbar，失败不静默（门禁 12.2-3②④）
    LaunchedEffect(Unit) {
        core.messages.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = PluginOsTokens.Colors.bgCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!showRuntime) {
                NavigationBar(containerColor = PluginOsTokens.Colors.bgSurface) {
                    val items = listOf(
                        Triple("工作台", Icons.Default.Home, 0),
                        Triple("插件", Icons.Default.Build, 1),
                        Triple("权限", Icons.Default.Lock, 2)
                    )
                    items.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PluginOsTokens.Colors.brand,
                                selectedTextColor = PluginOsTokens.Colors.brand,
                                indicatorColor = PluginOsTokens.Colors.brandSoft,
                                unselectedIconColor = PluginOsTokens.Colors.textSecondary,
                                unselectedTextColor = PluginOsTokens.Colors.textSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            if (showRuntime) {
                RuntimeScreen(core, onBack = { showRuntime = false })
            } else {
                when (tab) {
                    0 -> WorkbenchScreen(
                        core,
                        onImportPlugin = { tab = 1 },
                        onOpenRuntime = { showRuntime = true }
                    )
                    1 -> PluginsScreen(core, onDetail = { detailPluginId = it })
                    2 -> PermissionsScreen(core)
                }
            }
        }
    }

    detailPluginId?.let { id ->
        PluginDetailSheet(core, id, onDismiss = { detailPluginId = null })
    }
}
