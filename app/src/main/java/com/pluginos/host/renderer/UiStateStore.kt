package com.pluginos.host.renderer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * 宿主全量状态驱动渲染（《开发者文档》§6）。
 * 每个插件维护一棵 UI 树；diff ops 按 {id, action, target, state} 合并。
 * 节点结构：{ id, target, state:{...}, children:[...] }，根节点 id 固定 "root"。
 */
class UiStateStore {

    companion object {
        val TARGETS = setOf(
            "Container", "Row", "Column", "Text", "Button", "Input",
            "Image", "List", "Switch", "Slider", "Progress"
        )
        val ACTIONS = setOf("create", "update", "remove")
        const val ROOT_ID = "root"
    }

    private val _trees = MutableStateFlow<Map<String, JSONObject>>(emptyMap())
    val trees: StateFlow<Map<String, JSONObject>> = _trees
    private val lock = Any()

    fun treeOf(pluginId: String): JSONObject? = _trees.value[pluginId]

    /** 全量快照。校验失败返回 false，宿主将要求插件重发 full。 */
    fun applyFull(pluginId: String, tree: JSONObject): Boolean {
        if (!validateNode(tree)) return false
        synchronized(lock) {
            _trees.update { it + (pluginId to tree) }
        }
        return true
    }

    /** 增量合并。任一 op 非法则整体拒绝（原子性），返回 false。 */
    fun applyDiff(pluginId: String, ops: JSONArray): Boolean {
        synchronized(lock) {
            val current = _trees.value[pluginId]?.let { JSONObject(it.toString()) }
                ?: defaultRoot()
            for (i in 0 until ops.length()) {
                val op = ops.optJSONObject(i) ?: return false
                if (!applyOp(current, op)) return false
            }
            _trees.update { it + (pluginId to current) }
            return true
        }
    }

    fun clear(pluginId: String) {
        synchronized(lock) { _trees.update { it - pluginId } }
    }

    private fun defaultRoot() = JSONObject().apply {
        put("id", ROOT_ID)
        put("target", "Column")
        put("state", JSONObject())
        put("children", JSONArray())
    }

    private fun applyOp(root: JSONObject, op: JSONObject): Boolean {
        val id = op.optString("id").takeIf { it.isNotEmpty() } ?: return false
        val action = op.optString("action")
        if (action !in ACTIONS) return false
        val state = op.optJSONObject("state") ?: JSONObject()
        when (action) {
            "create" -> {
                val target = op.optString("target")
                if (target !in TARGETS) return false
                if (findById(root, id) != null) return false
                val parentId = state.optString("parentId", ROOT_ID)
                val parent = findById(root, parentId) ?: return false
                val node = JSONObject().apply {
                    put("id", id)
                    put("target", target)
                    put("state", JSONObject(state.toString()).apply { remove("parentId") })
                    put("children", state.optJSONArray("children") ?: JSONArray())
                }
                parent.optJSONArray("children")?.put(node) ?: return false
                return true
            }
            "update" -> {
                val node = findById(root, id) ?: return false
                val merged = node.optJSONObject("state") ?: JSONObject()
                state.keys().forEach { k -> merged.put(k, state.get(k)) }
                node.put("state", merged)
                if (op.has("target") && op.optString("target") !in TARGETS) return false
                return true
            }
            "remove" -> {
                if (id == ROOT_ID) return false
                return removeById(root, id)
            }
        }
        return false
    }

    private fun validateNode(node: JSONObject): Boolean {
        val id = node.optString("id")
        val target = node.optString("target")
        if (id.isEmpty() || target !in TARGETS) return false
        val children = node.optJSONArray("children") ?: JSONArray()
        for (i in 0 until children.length()) {
            val child = children.optJSONObject(i) ?: return false
            if (!validateNode(child)) return false
        }
        return true
    }

    private fun findById(node: JSONObject, id: String): JSONObject? {
        if (node.optString("id") == id) return node
        val children = node.optJSONArray("children") ?: return null
        for (i in 0 until children.length()) {
            val found = children.optJSONObject(i)?.let { findById(it, id) }
            if (found != null) return found
        }
        return null
    }

    private fun removeById(node: JSONObject, id: String): Boolean {
        val children = node.optJSONArray("children") ?: return false
        for (i in 0 until children.length()) {
            val child = children.optJSONObject(i) ?: continue
            if (child.optString("id") == id) {
                children.remove(i)
                return true
            }
            if (removeById(child, id)) return true
        }
        return false
    }
}
