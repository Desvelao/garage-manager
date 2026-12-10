package app.garage_manager.core.preview

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreviewMathTest {
    @Test
    fun scaleStaysWithinLimits() {
        assertEquals(1f, PreviewMath.clampScale(0.3f))
        assertEquals(5f, PreviewMath.clampScale(12f))
        assertEquals(2f, PreviewMath.clampScale(2f))
    }

    @Test
    fun doubleTapZoomsInThenOut() {
        assertEquals(PreviewMath.DOUBLE_TAP_SCALE, PreviewMath.doubleTapScale(1f))
        assertEquals(1f, PreviewMath.doubleTapScale(PreviewMath.DOUBLE_TAP_SCALE))
        assertEquals(1f, PreviewMath.doubleTapScale(4f))
    }

    @Test
    fun cannotPanWhenTheContentFits() {
        assertEquals(0f, PreviewMath.clampOffset(300f, 1f, 1000f))
    }

    @Test
    fun panIsLimitedToHalfTheExtraSize() {
        // 1000 px window at 3x: 2000 px of extra content, so 1000 px either way.
        assertEquals(1000f, PreviewMath.clampOffset(5000f, 3f, 1000f))
        assertEquals(-1000f, PreviewMath.clampOffset(-5000f, 3f, 1000f))
        assertEquals(250f, PreviewMath.clampOffset(250f, 3f, 1000f))
    }

    @Test
    fun pageFitsTheWidthKeepingItsRatio() {
        assertEquals(1000 to 1415, PreviewMath.pageBitmapSize(595, 842, 1000))
    }

    @Test
    fun hugePagesAreScaledDownToThePixelBudget() {
        val (w, h) = PreviewMath.pageBitmapSize(595, 842, 6000)
        assertTrue(w.toLong() * h <= PreviewMath.MAX_PAGE_PIXELS)
        assertTrue(w >= 1 && h >= 1)
        // The ratio survives the shrink (within rounding).
        assertTrue(kotlin.math.abs(h.toDouble() / w - 842.0 / 595) < 0.01)
    }

    @Test
    fun invalidPagesAndWidthsStayUsable() {
        assertEquals(500 to 500, PreviewMath.pageBitmapSize(0, 0, 500))
        assertEquals(1 to 1, PreviewMath.pageBitmapSize(100, 100, 0))
    }

    @Test
    fun imageDecodeSizeIsCapped() {
        assertEquals(2048, PreviewMath.imageDecodeSize(1440))
        assertEquals(1080, PreviewMath.imageDecodeSize(540))
        assertEquals(1, PreviewMath.imageDecodeSize(0))
    }
}
