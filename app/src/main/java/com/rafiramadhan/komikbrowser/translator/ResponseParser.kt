package com.rafiramadhan.komikbrowser.translator

import org.json.JSONObject

object ResponseParser {
    private const val INVALID_IMAGE_RESPONSE = "Respons model bukan JSON yang valid."

    fun parseText(content: String): String = content.trim()

    fun parsePageTranslations(content: String, count: Int): List<String?> {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException(INVALID_IMAGE_RESPONSE)
        return try {
            val root = JSONObject(content.substring(start, end + 1))
            val array = root.optJSONArray("translations") ?: throw AiException(INVALID_IMAGE_RESPONSE)
            val result = MutableList<String?>(count) { null }
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optInt("id", -1)
                if (id !in 0 until count) continue
                if (result[id] != null) continue
                val text = obj.optString("text").trim()
                if (text.isEmpty()) continue
                result[id] = text
            }
            result
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(INVALID_IMAGE_RESPONSE)
        }
    }

    fun parseImage(content: String, imageWidth: Int, imageHeight: Int): List<TranslationBlock> {
        val root = extractRoot(content)
        val blocks = root.optJSONArray("blocks") ?: throw AiException(INVALID_IMAGE_RESPONSE)
        return parseBlockArray(blocks, imageWidth, imageHeight)
    }

    fun parseImageText(content: String, imageWidth: Int, imageHeight: Int): ImageTextResult {
        val root = extractRoot(content)
        val array = root.optJSONArray("blocks")
        val hasTextFlag = if (root.has("hasText")) root.optBoolean("hasText", true) else true
        if (array == null) {
            return if (!hasTextFlag) ImageTextResult(false, emptyList()) else throw AiException(INVALID_IMAGE_RESPONSE)
        }
        if (!hasTextFlag && array.length() == 0) return ImageTextResult(false, emptyList())
        val blocks = parseBlockArray(array, imageWidth, imageHeight, allowMissingTranslated = true)
        return ImageTextResult(hasText = blocks.isNotEmpty(), blocks = blocks)
    }

    private fun extractRoot(content: String): JSONObject {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException(INVALID_IMAGE_RESPONSE)
        return try {
            JSONObject(content.substring(start, end + 1))
        } catch (e: Exception) {
            throw AiException(INVALID_IMAGE_RESPONSE)
        }
    }

    private fun parseBlockArray(
        blocks: org.json.JSONArray,
        imageWidth: Int,
        imageHeight: Int,
        allowMissingTranslated: Boolean = false,
    ): List<TranslationBlock> {
        return try {
            val result = mutableListOf<TranslationBlock>()
            for (i in 0 until blocks.length()) {
                val obj = blocks.optJSONObject(i) ?: continue
                val original = obj.optString("original").trim()
                var translated = obj.optString("translated").trim()
                if (allowMissingTranslated && translated.isEmpty() && original.isNotEmpty()) translated = original
                if (translated.isEmpty()) continue
                val x1 = obj.optDouble("x1", Double.NaN)
                val y1 = obj.optDouble("y1", Double.NaN)
                val x2 = obj.optDouble("x2", Double.NaN)
                val y2 = obj.optDouble("y2", Double.NaN)
                if (x1.isNaN() || y1.isNaN() || x2.isNaN() || y2.isNaN()) continue
                val cx1 = x1.coerceIn(0.0, 1000.0)
                val cy1 = y1.coerceIn(0.0, 1000.0)
                val cx2 = x2.coerceIn(0.0, 1000.0)
                val cy2 = y2.coerceIn(0.0, 1000.0)
                if (cx2 <= cx1 || cy2 <= cy1) continue
                val rect = BlockRect(
                    left = (cx1 / 1000.0 * imageWidth).toFloat(),
                    top = (cy1 / 1000.0 * imageHeight).toFloat(),
                    right = (cx2 / 1000.0 * imageWidth).toFloat(),
                    bottom = (cy2 / 1000.0 * imageHeight).toFloat(),
                )
                if (rect.right <= rect.left || rect.bottom <= rect.top) continue
                result += TranslationBlock(
                    rect = rect,
                    original = original.ifEmpty { translated },
                    translated = translated,
                )
            }
            result
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(INVALID_IMAGE_RESPONSE)
        }
    }
}
