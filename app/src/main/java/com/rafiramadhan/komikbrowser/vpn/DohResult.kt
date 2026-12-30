package com.rafiramadhan.komikbrowser.vpn

import org.json.JSONObject

sealed interface DohResult {
    data class Ok(val rttMs: Long) : DohResult
    data class Error(val message: String) : DohResult
}

object DohResultParser {
    private const val INVALID = "Respons validasi DoH tidak valid."

    fun parse(raw: String): DohResult = runCatching {
        val json = JSONObject(raw)
        if (json.optBoolean("ok", false)) {
            if (!json.has("rttMs") || json.isNull("rttMs")) {
                DohResult.Error(INVALID)
            } else {
                DohResult.Ok(json.optLong("rttMs", 0L))
            }
        } else {
            val message = json.optString("error").takeIf { it.isNotBlank() }
            DohResult.Error(message ?: INVALID)
        }
    }.getOrElse { DohResult.Error(INVALID) }
}
