package app.garage_manager.core.preview

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The pure arithmetic behind the document preview: zoom limits, panning bounds and PDF page bitmap sizes. */
object PreviewMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 5f
    const val DOUBLE_TAP_SCALE = 2.5f

    /** Pixel budget of one rendered PDF page (about 16 MB as ARGB_8888), so a huge page cannot exhaust memory. */
    const val MAX_PAGE_PIXELS = 4_000_000

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    /** A double tap zooms in from the fitted size and back out from any zoomed size. */
    fun doubleTapScale(current: Float): Float = if (current > MIN_SCALE + 0.01f) MIN_SCALE else DOUBLE_TAP_SCALE

    /**
     * Keeps a pan [offset] along one axis inside the zoomed content: a [viewport]-sized window over content scaled by
     * [scale] can move half of the extra size either way, and not at all when the content fits.
     */
    fun clampOffset(offset: Float, scale: Float, viewport: Float): Float {
        val limit = max(0f, viewport * (scale - 1f) / 2f)
        return offset.coerceIn(-limit, limit)
    }

    /**
     * The bitmap size for a PDF page of [pageWidth] x [pageHeight] points shown [targetWidth] pixels wide: fitted to
     * the width, then scaled down when it would pass [MAX_PAGE_PIXELS]. Never smaller than 1 x 1; a page without a
     * valid size is treated as square.
     */
    fun pageBitmapSize(pageWidth: Int, pageHeight: Int, targetWidth: Int): Pair<Int, Int> {
        val w = if (pageWidth > 0) pageWidth else 1
        val h = if (pageHeight > 0) pageHeight else w
        val width = max(1, targetWidth)
        val height = max(1L, width.toLong() * h / w)
        val pixels = width.toLong() * height
        if (pixels <= MAX_PAGE_PIXELS) return width to height.toInt()
        val shrink = sqrt(MAX_PAGE_PIXELS.toDouble() / pixels)
        return max(1, (width * shrink).toInt()) to max(1, (height * shrink).toInt())
    }

    /** The shorter-side size to decode an image at: the screen's shorter side, doubled for zooming, capped at [cap]. */
    fun imageDecodeSize(screenShorterSide: Int, cap: Int = 2048): Int = min(cap, max(1, screenShorterSide * 2))
}
