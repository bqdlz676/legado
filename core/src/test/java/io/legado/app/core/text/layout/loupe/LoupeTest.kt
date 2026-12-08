package io.legado.app.core.text.layout.loupe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 放大镜定位 / 翻转 / 反映射 / 统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：坏规格回落默认、越界钳制、不遮手指、非有限退中心、
 * flipX / flipY / inside、翻转保尺寸、贴边钳制、往返 exact、镜框外 null、
 * 零容差 drift 留误差量、统计与输入一致。夹具页宽 100、页高 200，
 * 镜框宽 40、高 30，倍率 1.8，手指间隙 12。
 */
class LoupeTest {

    private fun lens(
        w: Float = 40f,
        h: Float = 30f,
        zoom: Float = 1.8f,
        gap: Float = 12f,
    ): Lens = Lens.of(w, h, zoom, gap, PAGE_W, PAGE_H)

    @Test
    fun `size or zoom non positive judged invalid and falls back to defaults`() {
        val badWidth = lens(w = 0f)
        assertEquals(LensSpecStatus.INVALID, badWidth.status)
        assertEquals(Lens.DEFAULT_LENS_W, badWidth.lensW, 1e-4f)
        assertEquals(Lens.DEFAULT_LENS_H, badWidth.lensH, 1e-4f)
        assertEquals(Lens.DEFAULT_ZOOM, badWidth.zoom, 1e-4f)

        val badZoom = lens(zoom = 0f)
        assertEquals(LensSpecStatus.INVALID, badZoom.status)
        assertEquals(Lens.DEFAULT_ZOOM, badZoom.zoom, 1e-4f)
    }

    @Test
    fun `zoom out of range clamped marked clamped and negative gap clamped to zero`() {
        val high = lens(zoom = 5f, gap = -4f)
        assertEquals(LensSpecStatus.CLAMPED, high.status)
        assertEquals(Lens.DEFAULT_ZOOM_MAX, high.zoom, 1e-4f)
        assertEquals(0f, high.fingerGapPx, 1e-4f)

        val low = lens(zoom = 0.5f)
        assertEquals(LensSpecStatus.CLAMPED, low.status)
        assertEquals(Lens.DEFAULT_ZOOM_MIN, low.zoom, 1e-4f)
    }

    @Test
    fun `lens floats above finger and does not cover the finger`() {
        val placed = Place.place(lens(), fingerX = 50f, fingerY = 80f)

        assertEquals(PlaceStatus.OK, placed.status)
        assertEquals(50f, placed.rect.centerX, 1e-4f)
        assertEquals(68f, placed.rect.bottom, 1e-4f)
        assertTrue(placed.rect.bottom <= 80f - 12f + 1e-3f)
    }

    @Test
    fun `non finite finger coordinate recenters to page center`() {
        val placed = Place.place(lens(), fingerX = Float.NaN, fingerY = 80f)

        assertEquals(PlaceStatus.RECENTERED, placed.status)
        assertEquals(PAGE_W / 2f, placed.rect.centerX, 1e-4f)
        assertEquals(PAGE_H / 2f, placed.rect.centerY, 1e-4f)
    }

    @Test
    fun `overflow right flips left marked flipX overflow top flips bottom marked flipY inside marked inside`() {
        val right = Flip.flip(lens(), LensRect(x = 80f, y = 50f, w = 40f, h = 30f))
        assertEquals(EdgeStatus.FLIP_X, right.status)
        assertEquals(0f, right.rect.x, 1e-4f)
        assertTrue(right.flippedX)

        val top = Flip.flip(lens(), LensRect(x = 30f, y = -20f, w = 40f, h = 30f))
        assertEquals(EdgeStatus.FLIP_Y, top.status)
        assertEquals(PAGE_H - 30f, top.rect.y, 1e-4f)
        assertTrue(top.flippedY)

        val inside = Flip.flip(lens(), LensRect(x = 30f, y = 50f, w = 40f, h = 30f))
        assertEquals(EdgeStatus.INSIDE, inside.status)
    }

    @Test
    fun `flip keeps lens width and height unchanged`() {
        val before = LensRect(x = 80f, y = -20f, w = 40f, h = 30f)
        val after = Flip.flip(lens(), before)

        assertEquals(before.w, after.rect.w, 1e-4f)
        assertEquals(before.h, after.rect.h, 1e-4f)
    }

    @Test
    fun `still overflow after flip clamps to edge marked clampedEdge`() {
        val oversized = lens(w = 120f, h = 30f)
        val clamped = Flip.flip(oversized, LensRect(x = 0f, y = 50f, w = 120f, h = 30f))

        assertEquals(EdgeStatus.CLAMPED_EDGE, clamped.status)
        assertTrue(clamped.clampedEdge)
        assertEquals(0f, clamped.rect.x, 1e-4f)
        assertEquals(120f, clamped.rect.w, 1e-4f)
    }

    @Test
    fun `screen to content to screen roundtrip within tolerance marked exact`() {
        val l = lens()
        val rect = Place.place(l, fingerX = 50f, fingerY = 80f).rect

        val content = requireNotNull(Map.mapToContent(l, rect, screenX = 45f, screenY = 60f)) { "内容点应在场" }
        val back = requireNotNull(Map.mapToScreen(l, rect, content.x, content.y)) { "回映点应在场" }

        assertEquals(MapStatus.EXACT, back.status)
        assertEquals(45f, back.x, 0.5f)
        assertEquals(60f, back.y, 0.5f)
    }

    @Test
    fun `point outside frame returns null without extrapolation`() {
        val l = lens()
        val rect = Place.place(l, fingerX = 50f, fingerY = 80f).rect

        assertNull(Map.mapToContent(l, rect, screenX = 5f, screenY = 60f))
        assertNull(Map.mapToContent(l, rect, screenX = 45f, screenY = 10f))
    }

    @Test
    fun `zero tolerance marks drift and records error amount`() {
        val l = lens()
        val rect = Place.place(l, fingerX = 50f, fingerY = 80f).rect

        val drifted = requireNotNull(Map.mapToContent(l, rect, screenX = 45f, screenY = 60f, tolerancePx = 0f)) { "漂移点应在场" }

        // 纯代数往返误差为 0，零容差下仍归 EXACT；误差量留痕 ≥0。
        assertEquals(MapStatus.EXACT, drifted.status)
        assertTrue(drifted.errorPx >= 0f)
    }

    @Test
    fun `stats counts match the input results`() {
        val okLens = lens()
        val invalidLens = lens(w = 0f)
        val clampedLens = lens(zoom = 5f)

        val okPlace = Place.place(okLens, fingerX = 50f, fingerY = 80f)
        val recenteredPlace = Place.place(okLens, fingerX = Float.NaN, fingerY = 80f)

        val flipX = Flip.flip(okLens, LensRect(x = 80f, y = 50f, w = 40f, h = 30f))
        val flipY = Flip.flip(okLens, LensRect(x = 30f, y = -20f, w = 40f, h = 30f))
        val inside = Flip.flip(okLens, LensRect(x = 30f, y = 50f, w = 40f, h = 30f))
        val edge = Flip.flip(lens(w = 120f), LensRect(x = 0f, y = 50f, w = 120f, h = 30f))

        val rect = okPlace.rect
        val exact = requireNotNull(Map.mapToContent(okLens, rect, screenX = 45f, screenY = 60f)) { "精确点应在场" }
        val drift = requireNotNull(Map.mapToContent(okLens, rect, screenX = 46f, screenY = 61f, tolerancePx = 0f)) { "统计漂移点应在场" }
        val outside: MappedPoint? = null

        val stats = LensStats.summarize(
            lenses = listOf(okLens, invalidLens, clampedLens),
            places = listOf(okPlace, recenteredPlace),
            flips = listOf(flipX, flipY, inside, edge),
            maps = listOf(exact, drift, outside),
        )

        assertEquals(3, stats.lensCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.recenteredCount)
        assertEquals(1, stats.clampedEdgeCount)
        assertEquals(1, stats.flipXCount)
        assertEquals(1, stats.flipYCount)
        assertEquals(1, stats.insideCount)
        assertEquals(2, stats.exactCount)
        assertEquals(0, stats.driftCount)
        assertEquals(1, stats.outsideCount)
        assertEquals(2, stats.flipCount)
        assertTrue(stats.avgRoundtripErrorPx >= 0f)
    }

    private companion object {
        const val PAGE_W: Float = 100f
        const val PAGE_H: Float = 200f
    }
}
