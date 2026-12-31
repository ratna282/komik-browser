package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageSlicerTest {
    @Test fun normalImageIsNotTallAndSingleSlice() {
        assertFalse(ImageSlicer.isTall(800, 1200))
        assertFalse(ImageSlicer.isTall(800, 1600))
        assertTrue(ImageSlicer.isTall(800, 1601))
        assertTrue(ImageSlicer.isTall(400, 900))
        assertFalse(ImageSlicer.isTall(0, 100))
        assertFalse(ImageSlicer.isTall(1000, 2000))
        assertTrue(ImageSlicer.isTall(1000, 2001))

        val slices = ImageSlicer.plan(800, 1200)
        assertEquals(listOf(ImageSlice(0, 1200, 800)), slices)
        assertEquals(emptyList<ImageSlice>(), ImageSlicer.plan(0, 1200))
        assertEquals(emptyList<ImageSlice>(), ImageSlicer.plan(10, 0))
    }

    @Test fun tallImageSplitsVerticallyWithOverlapAndCoversFullHeight() {
        val slices = ImageSlicer.plan(500, 3000)
        assertTrue(slices.size >= 2)
        assertEquals(0, slices.first().top)
        assertEquals(3000, slices.last().bottom)
        slices.zipWithNext().forEach { (a, b) ->
            assertEquals(140, a.bottom - b.top)
            assertTrue(b.top > a.top)
            assertTrue(a.height <= 1600)
        }
        assertTrue(slices.all { it.width == 500 })
    }

    @Test fun narrowTallImageUsesMinimumSliceHeight() {
        val slices = ImageSlicer.plan(100, 2100)
        assertTrue(slices.size >= 2)
        assertTrue(slices.all { it.height in 1..1600 })
        assertEquals(0, slices.first().top)
        assertEquals(2100, slices.last().bottom)
        slices.zipWithNext().forEach { (a, b) -> assertEquals(140, a.bottom - b.top) }
    }

    @Test fun cropProducesSliceSizedBitmap() {
        val bitmap = Bitmap.createBitmap(400, 1000, Bitmap.Config.ARGB_8888)
        val slice = ImageSlice(300, 900, 400)
        val cropped = ImageSlicer.crop(bitmap, slice)
        assertEquals(400, cropped.width)
        assertEquals(600, cropped.height)
    }

    @Test fun mergeMapsSliceCoordinatesToFullImageScale() {
        val slice = ImageSlice(1000, 2000, 500)
        val sliceBlock = TranslationBlock(BlockRect(100f, 200f, 300f, 400f), "Halo", "Hello")
        val merged = ImageSlicer.mergeBlocks(
            listOf(slice to listOf(sliceBlock)),
            fullWidth = 500,
            fullHeight = 4000,
        )
        assertEquals(1, merged.size)
        val rect = merged.single().rect
        assertEquals(200f, rect.left, 0.01f)
        assertEquals(600f, rect.right, 0.01f)
        // top = (1000 + 200) / 4000 * 1000 = 300 ; bottom = (1000 + 400) / 4000 * 1000 = 350
        assertEquals(300f, rect.top, 0.01f)
        assertEquals(350f, rect.bottom, 0.01f)
        assertEquals("Hello", merged.single().translated)
    }

    @Test fun mergeDedupesOverlappingBlocksFromAdjacentSlices() {
        val first = ImageSlice(0, 1600, 500)
        val second = ImageSlice(1460, 3000, 500)
        val blockA = TranslationBlock(BlockRect(50f, 1400f, 450f, 1580f), "Halo", "Hello")
        // Same region in the overlapping area of slice two (global y 1460..1600).
        val blockB = TranslationBlock(BlockRect(52f, 10f, 448f, 130f), "Halo", "Hello")
        val other = TranslationBlock(BlockRect(50f, 100f, 450f, 300f), "Lain", "Other")
        val merged = ImageSlicer.mergeBlocks(
            listOf(first to listOf(blockA), second to listOf(blockB, other)),
            fullWidth = 500,
            fullHeight = 3000,
        )
        assertEquals(2, merged.size)
        assertEquals("Hello", merged[0].translated)
        assertEquals("Other", merged[1].translated)
    }

    @Test fun decodeRegionDownscalesWideImagesAndBlankDetectionWorks() {
        val wide = Bitmap.createBitmap(3000, 900, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(wide)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
        for (x in 0 until 3000 step 60) canvas.drawRect(x.toFloat(), 0f, (x + 30).toFloat(), 900f, paint)
        val out = java.io.ByteArrayOutputStream()
        wide.compress(Bitmap.CompressFormat.PNG, 100, out)
        val bytes = out.toByteArray()

        val decoded = ImageSlicer.decodeRegion(bytes, ImageSlice(0, 900, 3000))
        assertTrue(decoded != null)
        assertTrue(decoded!!.width <= ImageSlicer.MAX_WIDTH)
        assertFalse(ImageSlicer.isBlank(wide))

        val solid = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        solid.eraseColor(android.graphics.Color.WHITE)
        assertTrue(ImageSlicer.isBlank(solid))
    }

    @Test fun blocksOutsideFullImageRangeAreClamped() {
        val slice = ImageSlice(0, 100, 100)
        val block = TranslationBlock(BlockRect(-10f, -10f, 500f, 500f), "A", "B")
        val merged = ImageSlicer.mergeBlocks(listOf(slice to listOf(block)), 100, 100)
        val rect = merged.single().rect
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(1000f, rect.right, 0.01f)
        assertEquals(1000f, rect.bottom, 0.01f)
    }
}
