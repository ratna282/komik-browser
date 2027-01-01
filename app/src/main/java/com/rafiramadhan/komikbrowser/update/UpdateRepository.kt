package com.rafiramadhan.komikbrowser.update

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

class UpdateException(message: String) : IOException(message)

class UpdateRepository(
    private val httpClient: OkHttpClient,
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val repo: String = DEFAULT_REPO,
) {
    fun fetchLatest(): UpdateRelease {
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        val body = executeText(request) { response ->
            when (response.code) {
                404 -> throw UpdateException("Rilis pembaruan belum tersedia.")
                403, 429 -> throw UpdateException("Batas pemeriksaan pembaruan tercapai. Coba lagi nanti.")
                !in 200..299 -> throw UpdateException("Gagal memeriksa pembaruan (HTTP ${response.code}).")
                else -> response.body?.string() ?: throw UpdateException("Respons pembaruan kosong.")
            }
        }
        return parseRelease(body)
    }

    fun fetchText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        return executeText(request) { response ->
            if (response.code !in 200..299) {
                throw UpdateException("Gagal mengunduh data pembaruan (HTTP ${response.code}).")
            }
            response.body?.string() ?: throw UpdateException("Respons pembaruan kosong.")
        }
    }

    private fun executeText(request: Request, read: (okhttp3.Response) -> String): String {
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw UpdateException("Tidak dapat memeriksa pembaruan. Periksa koneksi internet.")
        }
        return response.use { resp -> read(resp) }
    }

    private fun parseRelease(body: String): UpdateRelease {
        val json = try {
            JSONObject(body)
        } catch (e: JSONException) {
            throw UpdateException("Format rilis tidak dikenali.")
        }
        val tagName = json.optString("tag_name").trim()
        val versionName = UpdateVersions.normalize(tagName)
        if (versionName.isBlank()) throw UpdateException("Format rilis tidak dikenali.")
        val assets = json.optJSONArray("assets") ?: JSONArray()
        val candidates = (0 until assets.length()).mapNotNull { index ->
            val asset = assets.optJSONObject(index) ?: return@mapNotNull null
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (name.isBlank() || url.isBlank()) return@mapNotNull null
            ParsedAsset(name = name, url = url, size = asset.optLong("size", 0L))
        }
        val apk = candidates.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: throw UpdateException("Rilis terbaru tidak menyertakan APK.")
        val checksum = candidates.firstOrNull { it.name.equals("${apk.name}.sha256", ignoreCase = true) }
            ?: candidates.firstOrNull { it.name.endsWith(".sha256", ignoreCase = true) }
        return UpdateRelease(
            versionName = versionName,
            tagName = tagName,
            notes = json.optString("body").trim(),
            htmlUrl = json.optString("html_url"),
            apkName = apk.name,
            apkUrl = apk.url,
            apkSizeBytes = apk.size,
            sha256Url = checksum?.url,
        )
    }

    private data class ParsedAsset(val name: String, val url: String, val size: Long)

    companion object {
        const val DEFAULT_API_BASE_URL = "https://api.github.com"
        const val DEFAULT_REPO = "ratna282/komik-browser"
        const val USER_AGENT = "KomikBrowser"
    }
}
