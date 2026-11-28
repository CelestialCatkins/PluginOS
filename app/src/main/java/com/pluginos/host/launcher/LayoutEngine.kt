package com.pluginos.host.launcher

/**
 * 拖拽布局（《开发者文档》§9 LayoutEngine.dragDrop）。
 * 坐标钳制在画板范围内，落点即持久化，重启后可恢复。
 */
class LayoutEngine(private val projects: ProjectManager) {

    fun dragDrop(projectId: String, pluginId: String, xDp: Float, yDp: Float, canvasWDp: Float, canvasHDp: Float) {
        val x = xDp.coerceIn(0f, (canvasWDp - CARD_MIN_DP).coerceAtLeast(0f))
        val y = yDp.coerceIn(0f, (canvasHDp - CARD_MIN_DP).coerceAtLeast(0f))
        projects.moveCard(projectId, pluginId, x, y)
    }

    companion object {
        /** 最小卡片触控区 ≥48×48dp（《界面设计》§4.2-3） */
        const val CARD_MIN_DP = 48f
        const val CARD_WIDTH_DP = 240f
    }
}
