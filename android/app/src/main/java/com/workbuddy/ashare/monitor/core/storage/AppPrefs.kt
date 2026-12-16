package com.workbuddy.ashare.monitor.core.storage

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

/**
 * 统一持久化层：命名空间隔离 + JSON 容错 + 降级。
 * 替代原网页散落的 localStorage 读写。
 */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("ashare_v3", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun <T> get(key: String, type: Class<T>, default: T? = null): T? = try {
        val raw = prefs.getString(key, null) ?: return default
        gson.fromJson(raw, type) ?: default
    } catch (e: Exception) { default }

    /** 供 reified 函数调用的公开解析入口（inline 不能访问私有属性）。 */
    fun <T> parse(raw: String, type: Type): T? = try {
        gson.fromJson<T>(raw, type)
    } catch (e: Exception) { null }

    inline fun <reified T> getObj(key: String, default: T? = null): T? {
        val raw = getString(key)
        if (raw.isEmpty()) return default
        return parse<T>(raw, object : TypeToken<T>() {}.type) ?: default
    }

    fun <T> put(key: String, value: T) {
        try { prefs.edit().putString(key, gson.toJson(value)).apply() } catch (_: Exception) {}
    }

    fun getString(key: String, default: String = ""): String = prefs.getString(key, default) ?: default
    fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun remove(key: String) { prefs.edit().remove(key).apply() }

    companion object {
        const val KEY_SNAPSHOT = "snapshot"
        const val KEY_STRATEGY = "strategy"
        const val KEY_PROFILE = "adapt_profile"
        const val KEY_SERVER_URL = "ota_server_url"
        const val KEY_PUSH_ENABLED = "ota_push_enabled"
        const val KEY_LAST_SEQUENCE = "ota_last_sequence"
    }
}
