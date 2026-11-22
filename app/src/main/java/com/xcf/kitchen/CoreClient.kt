package com.xcf.kitchen

import android.content.Context
import com.xcf.kitchen.core.XcfClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Rust 核心（UniFFI 绑定）的 Kotlin 包装：
 * - pdid（X-XCF-PDID 设备号）本地持久化，与小程序行为一致
 * - sk（登录态）预留给登录功能，当前未登录传空串
 * - 所有核心调用统一切到 Dispatchers.IO（UniFFI 同步接口）
 */
object CoreClient {

    @Volatile
    private var cached: XcfClient? = null

    fun obtain(context: Context): XcfClient {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val prefs = prefs(context)
            val pdid = prefs.getString(KEY_PDID, null)
                ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_PDID, it).apply() }
            val sk = prefs.getString(KEY_SK, "") ?: ""
            val newClient = XcfClient(pdid, sk)
            cached = newClient
            return newClient
        }
    }

    /** 登录成功后写入 sk（下厨房登录接口返回 content.account.sk）。 */
    fun saveSession(context: Context, sk: String) {
        prefs(context).edit().putString(KEY_SK, sk).apply()
        obtain(context).setSession(sk)
    }

    suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    fun errorText(e: Throwable): String = e.message ?: e.toString()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("xcf_kitchen", Context.MODE_PRIVATE)

    private const val KEY_PDID = "pdid"
    private const val KEY_SK = "sk"
}
