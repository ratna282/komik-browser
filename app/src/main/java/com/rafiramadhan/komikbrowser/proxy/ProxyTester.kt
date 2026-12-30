package com.rafiramadhan.komikbrowser.proxy

import com.rafiramadhan.komikbrowser.vpn.NativeCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ProxyTester(
    private val callNative: (String) -> String = { NativeCore.testProxy(it) },
) {
    suspend fun test(proxy: ProxyConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = callNative(proxy.toJson().toString())
            ProxyTestResultParser.parse(raw).getOrThrow()
        }
    }
}

object ProxyTestResultParser {
    fun parse(raw: String): Result<Unit> {
        val json = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Respons tes proxy tidak valid."))
        }
        return if (json.optBoolean("ok", false)) {
            Result.success(Unit)
        } else {
            val message = json.optString("error").takeIf { it.isNotBlank() } ?: "Tes proxy gagal."
            Result.failure(IllegalStateException(message))
        }
    }
}
