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
        const val KEY_AUTO_REFRESH_MS = "auto_refresh_ms"
        const val AUTO_REFRESH_DEFAULT_MS = 3000L
        /** 内容重要性分级推送：是否启用、反常识信号、每次最多推送条数、已推送去重集合。 */
        const val KEY_CONTENT_PUSH_ENABLED = "content_push_enabled"
        const val KEY_CONTRARIAN_ENABLED = "contrarian_enabled"
        const val KEY_CONTENT_PUSH_MAX = "content_push_max"
        const val KEY_PUSHED_KEYS = "pushed_keys"
        const val CONTENT_PUSH_DEFAULT_MAX = 3
        /** 交易所行情快照约 2–3 秒更新一次；低于 1 秒拿不到新数据且易被限流，故设软下限。 */
        const val AUTO_REFRESH_MIN_MS = 1000L

        /** 自动刷新间隔软下限纯函数（便于 JVM 单测）：任何小于 1000ms 的值提升到 1000ms。 */
        fun clampRefresh(ms: Long): Long = ms.coerceAtLeast(AUTO_REFRESH_MIN_MS)
    }

    /**
     * 自动刷新间隔（毫秒）。读取时同样施加软下限，防止历史脏值过小。
     * 返回 clamp 之后的值，UI 可据此提示用户实际生效间隔。
     */
    fun autoRefreshMs(): Long {
        val raw = getString(KEY_AUTO_REFRESH_MS, AUTO_REFRESH_DEFAULT_MS.toString())
            .toLongOrNull() ?: AUTO_REFRESH_DEFAULT_MS
        return clampRefresh(raw)
    }

    /** 保存自动刷新间隔，施加软下限并返回实际生效值。 */
    fun saveAutoRefreshMs(ms: Long): Long {
        val clamped = clampRefresh(ms)
        putString(KEY_AUTO_REFRESH_MS, clamped.toString())
        return clamped
    }

    // ===== 内容重要性分级推送配置 =====
    fun contentPushEnabled(): Boolean = get(KEY_CONTENT_PUSH_ENABLED, Boolean::class.java, true) ?: true
    fun saveContentPushEnabled(enabled: Boolean) = put(KEY_CONTENT_PUSH_ENABLED, enabled)

    fun contrarianEnabled(): Boolean = get(KEY_CONTRARIAN_ENABLED, Boolean::class.java, true) ?: true
    fun saveContrarianEnabled(enabled: Boolean) = put(KEY_CONTRARIAN_ENABLED, enabled)

    fun contentPushMax(): Int {
        val raw = getString(KEY_CONTENT_PUSH_MAX, CONTENT_PUSH_DEFAULT_MAX.toString())
        return raw.toIntOrNull()?.coerceIn(1, 10) ?: CONTENT_PUSH_DEFAULT_MAX
    }
    fun saveContentPushMax(max: Int) = putString(KEY_CONTENT_PUSH_MAX, max.coerceIn(1, 10).toString())

    /** 已推送内容 key 集合（去重用，上限 300 条防无限增长）。 */
    fun pushedKeys(): Set<String> = getObj<Set<String>>(KEY_PUSHED_KEYS) ?: emptySet()
    fun markPushed(keys: Set<String>) {
        val merged = (pushedKeys() + keys).toList().takeLast(300).toSet()
        put(KEY_PUSHED_KEYS, merged)
    }
}
