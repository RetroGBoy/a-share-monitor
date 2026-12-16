package com.workbuddy.ashare.monitor.core.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/**
 * 静态领域数据仓库：从 assets/static_data.json 读取网页版原样导出的 33 个数据结构。
 * 用 Gson 树模型承载，零丢失、惰性加载（单例），供各模块 ViewModel 消费。
 */
object StaticRepo {
    private var root: JsonObject? = null
    private val gson = Gson()

    fun init(context: Context) {
        if (root != null) return
        root = try {
            context.assets.open("static_data.json").bufferedReader().use { it.readText() }
                .let { gson.fromJson(it, JsonObject::class.java) }
        } catch (e: Exception) {
            JsonObject()
        }
    }

    private fun r(): JsonObject = root ?: JsonObject()

    fun arr(name: String): JsonArray = r().getAsJsonArray(name) ?: JsonArray()
    fun obj(name: String): JsonObject = r().getAsJsonObject(name) ?: JsonObject()

    /** 按顶层名 + 索引取对象。 */
    fun item(name: String, i: Int): JsonObject? {
        val a = arr(name)
        if (i < 0 || i >= a.size()) return null
        return a[i].asJsonObject
    }
}

/* ===== JsonElement 安全访问扩展 ===== */

fun JsonObject?.str(key: String, def: String = ""): String =
    this?.get(key)?.takeUnless { it.isJsonNull }?.asString ?: def

fun JsonObject?.num(key: String, def: Double = 0.0): Double =
    this?.get(key)?.takeUnless { it.isJsonNull }?.let {
        try { it.asDouble } catch (_: Exception) { def }
    } ?: def

fun JsonObject?.intOf(key: String, def: Int = 0): Int = num(key, def.toDouble()).toInt()

fun JsonObject?.bool(key: String, def: Boolean = false): Boolean =
    this?.get(key)?.takeUnless { it.isJsonNull }?.let {
        try { it.asBoolean } catch (_: Exception) { def }
    } ?: def

fun JsonObject?.arrOf(key: String): JsonArray =
    this?.getAsJsonArray(key) ?: JsonArray()

fun JsonObject?.objOf(key: String): JsonObject? =
    this?.get(key)?.takeIf { it.isJsonObject }?.asJsonObject

/** 字符串数组（windows.flow / nodes / bankChains.chain 等）。 */
fun JsonObject?.strList(key: String): List<String> =
    arrOf(key).mapNotNull { runCatching { it.asString }.getOrNull() }

/** 对象数组里的某字符串字段（focus/avoid 的 t、why）。 */
fun JsonArray.strField(key: String): List<String> =
    mapNotNull { runCatching { it.asJsonObject.str(key) }.getOrNull()?.takeIf { it.isNotEmpty() } }

/** 二元数组（windows.pills: [text,color]）。 */
fun JsonObject?.pairs(key: String): List<Pair<String, String>> =
    arrOf(key).mapNotNull { el ->
        runCatching {
            val a = el.asJsonArray
            a[0].asString to (if (a.size() > 1) a[1].asString else "")
        }.getOrNull()
    }
