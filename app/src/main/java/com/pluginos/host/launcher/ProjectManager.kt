package com.pluginos.host.launcher

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 画板上的插件卡片放置。坐标单位 dp，相对画板左上角。 */
data class CardPlacement(val pluginId: String, val xDp: Float, val yDp: Float)

data class Project(
    val id: String,
    val name: String,
    val cards: List<CardPlacement> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("createdAt", createdAt)
        put("cards", JSONArray().apply {
            cards.forEach { c ->
                put(JSONObject().apply {
                    put("pluginId", c.pluginId)
                    put("x", c.xDp.toDouble()); put("y", c.yDp.toDouble())
                })
            }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): Project = Project(
            id = o.getString("id"),
            name = o.getString("name"),
            createdAt = o.optLong("createdAt"),
            cards = o.optJSONArray("cards")?.let { arr ->
                (0 until arr.length()).map {
                    val c = arr.getJSONObject(it)
                    CardPlacement(c.getString("pluginId"), c.getDouble("x").toFloat(), c.getDouble("y").toFloat())
                }
            } ?: emptyList()
        )
    }
}

/**
 * 启动器底座（《开发者文档》§9 ProjectManager.create/open）。
 * 项目独立保存；宿主重启后从 projects.json 恢复。
 */
class ProjectManager(context: Context) {

    private val file = File(context.filesDir, "launcher/projects.json").apply { parentFile?.mkdirs() }
    private val lock = Any()

    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects

    private val _currentId = MutableStateFlow<String?>(null)
    val currentId: StateFlow<String?> = _currentId

    init {
        if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                _projects.value = (0 until arr.length()).map { Project.fromJson(arr.getJSONObject(it)) }
                _currentId.value = _projects.value.firstOrNull()?.id
            }
        }
    }

    fun current(): Project? = _projects.value.firstOrNull { it.id == _currentId.value }

    /** 项目名 1–32 字符（《界面设计》§5.3-4）。 */
    fun create(name: String): Project {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 32) { "名称不能为空，请输入 1–32 个字符" }
        val project = Project(id = UUID.randomUUID().toString(), name = trimmed)
        synchronized(lock) {
            _projects.update { it + project }
            _currentId.value = project.id
            persist()
        }
        return project
    }

    fun open(projectId: String) {
        require(_projects.value.any { it.id == projectId }) { "项目不存在" }
        _currentId.value = projectId
    }

    fun delete(projectId: String) {
        synchronized(lock) {
            _projects.update { list -> list.filter { it.id != projectId } }
            if (_currentId.value == projectId) _currentId.value = _projects.value.firstOrNull()?.id
            persist()
        }
    }

    fun addCard(projectId: String, pluginId: String, xDp: Float = 16f, yDp: Float = 16f) {
        mutate(projectId) { p ->
            if (p.cards.any { it.pluginId == pluginId }) p
            else p.copy(cards = p.cards + CardPlacement(pluginId, xDp, yDp))
        }
    }

    fun removeCard(projectId: String, pluginId: String) {
        mutate(projectId) { p -> p.copy(cards = p.cards.filter { it.pluginId != pluginId }) }
    }

    fun moveCard(projectId: String, pluginId: String, xDp: Float, yDp: Float) {
        mutate(projectId) { p ->
            p.copy(cards = p.cards.map {
                if (it.pluginId == pluginId) it.copy(xDp = xDp, yDp = yDp) else it
            })
        }
    }

    /** 卸载插件时清理所有项目中的对应卡片。 */
    fun removePluginEverywhere(pluginId: String) {
        synchronized(lock) {
            _projects.update { list ->
                list.map { p -> p.copy(cards = p.cards.filter { it.pluginId != pluginId }) }
            }
            persist()
        }
    }

    private fun mutate(projectId: String, transform: (Project) -> Project) {
        synchronized(lock) {
            _projects.update { list -> list.map { if (it.id == projectId) transform(it) else it } }
            persist()
        }
    }

    private fun persist() {
        val arr = JSONArray()
        _projects.value.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
    }
}
