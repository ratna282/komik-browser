package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Color
import android.graphics.Rect

data class ImageSlice(val top: Int, val bottom: Int, val width: Int) {
    val height: Int get() = bottom - top
}

object ImageSlicer {
    const val OVERLAP = 140
    const val TALL_HEIGHT = 2000
    const val MIN_SLICE_HEIGHT = 800
    const val MAX_SLICE_HEIGHT = 1600
    const val MAX_WIDTH = 1280
    const val BLANK_VARIANCE = 25.0

    /** Decode satu slice langsung dari bytes (BitmapRegionDecoder) dengan inSampleSize agar lebar <= maxWidth. */
    fun decodeRegion(bytes: ByteArray, slice: ImageSlice, maxWidth: Int = MAX_WIDTH): Bitmap? {
        val width = slice.width.coerceAtLeast(1)
        val height = slice.height.coerceAtLeast(1)
        var sample = 1
        while (width / sample > maxWidth && sample < 16) sample *= 2
        return try {
            val decoder = BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            val raw = try {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                decoder.decodeRegion(Rect(0, slice.top, width, slice.bottom), options)
            } finally {
                decoder.recycle()
            }
            if (raw != null && raw.width > maxWidth) {
                val ratio = maxWidth.toFloat() / raw.width.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    maxWidth,
                    (raw.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Deteksi slice polos/blank secara lokal (sampling grid) agar tidak memanggil Vision. */
    fun isBlank(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val cols = 16
        val rows = 16
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (row in 0 until rows) {
            val y = ((row + 0.5) * h / rows).toInt().coerceIn(0, h - 1)
            for (col in 0 until cols) {
                val x = ((col + 0.5) * w / cols).toInt().coerceIn(0, w - 1)
                val pixel = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                sum += lum
                sumSq += lum * lum
                n++
            }
        }
        if (n == 0) return true
        val mean = sum / n
        val variance = (sumSq / n) - mean * mean
        return variance < BLANK_VARIANCE
    }

    /** Rata-rata luminance rendah -> area gelap; overlay memakai balon gelap (kontras adaptif). */
    fun isDark(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false
        var sum = 0.0
        var n = 0
        for (row in 0 until 8) {
            val y = ((row + 0.5) * h / 8).toInt().coerceIn(0, h - 1)
            for (col in 0 until 8) {
                val x = ((col + 0.5) * w / 8).toInt().coerceIn(0, w - 1)
                val pixel = bitmap.getPixel(x, y)
                sum += 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                n++
            }
        }
        return n > 0 && (sum / n) < 96.0
    }

    fun isTall(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        return height > 2 * width || height > TALL_HEIGHT
    }

    fun plan(width: Int, height: Int): List<ImageSlice> {
        if (width <= 0 || height <= 0) return emptyList()
        if (!isTall(width, height)) return listOf(ImageSlice(0, height, width))
        val sliceHeight = minOf(height, maxOf(MIN_SLICE_HEIGHT, minOf(width * 2, MAX_SLICE_HEIGHT)))
        if (sliceHeight >= height) return listOf(ImageSlice(0, height, width))
        val slices = mutableListOf<ImageSlice>()
        var top = 0
        while (true) {
            val bottom = minOf(top + sliceHeight, height)
            slices += ImageSlice(top, bottom, width)
            if (bottom >= height) break
            var nextTop = bottom - OVERLAP
            if (nextTop <= top) nextTop = top + 1
            top = nextTop
        }
        return slices
    }

    fun crop(bitmap: Bitmap, slice: ImageSlice): Bitmap {
        val top = slice.top.coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val height = (slice.bottom - top).coerceIn(1, bitmap.height - top)
        val width = bitmap.width.coerceAtMost(slice.width).coerceAtLeast(1)
        return Bitmap.createBitmap(bitmap, 0, top, width, height)
    }

    fun mergeInto(
        target: MutableList<TranslationBlock>,
        blocks: List<TranslationBlock>,
        slice: ImageSlice,
        fullWidth: Int,
        fullHeight: Int,
    ) {
        if (fullWidth <= 0 || fullHeight <= 0) return
        val sliceWidth = slice.width.toFloat().coerceAtLeast(1f)
        val sliceHeight = slice.height.toFloat().coerceAtLeast(1f)
        blocks.forEach { block ->
            val left = (block.rect.left / sliceWidth).coerceIn(0f, 1f) * 1000f
            val right = (block.rect.right / sliceWidth).coerceIn(0f, 1f) * 1000f
            val topPx = slice.top + block.rect.top.coerceIn(0f, sliceHeight)
            val bottomPx = slice.top + block.rect.bottom.coerceIn(0f, sliceHeight)
            val top = (topPx / fullHeight.toFloat()).coerceIn(0f, 1f) * 1000f
            val bottom = (bottomPx / fullHeight.toFloat()).coerceIn(0f, 1f) * 1000f
            if (right <= left || bottom <= top) return@forEach
            val candidate = TranslationBlock(
                rect = BlockRect(left, top, right, bottom),
                original = block.original,
                translated = block.translated,
                darkBubble = block.darkBubble,
            )
            if (target.any { overlapRatio(it.rect, candidate.rect) >= 0.5f }) return@forEach
            target += candidate
        }
    }

    fun mergeBlocks(
        parts: List<Pair<ImageSlice, List<TranslationBlock>>>,
        fullWidth: Int,
        fullHeight: Int,
    ): List<TranslationBlock> {
        val merged = mutableListOf<TranslationBlock>()
        parts.forEach { (slice, blocks) -> mergeInto(merged, blocks, slice, fullWidth, fullHeight) }
        return merged
    }

    fun overlapRatio(a: BlockRect, b: BlockRect): Float {
        val ix1 = maxOf(a.left, b.left)
        val iy1 = maxOf(a.top, b.top)
        val ix2 = minOf(a.right, b.right)
        val iy2 = minOf(a.bottom, b.bottom)
        val iw = ix2 - ix1
        val ih = iy2 - iy1
        if (iw <= 0f || ih <= 0f) return 0f
        val intersection = iw * ih
        val areaA = (a.right - a.left) * (a.bottom - a.top)
        val areaB = (b.right - b.left) * (b.bottom - b.top)
        val minArea = minOf(areaA, areaB)
        return if (minArea <= 0f) 0f else intersection / minArea
    }
}
