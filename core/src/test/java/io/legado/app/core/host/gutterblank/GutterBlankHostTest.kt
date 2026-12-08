package io.legado.app.core.host.gutterblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版空态判定单测：正例（正常态、边界尺寸）/ 边界（行高等于字号、
 * 建议值取整、空态优先级）/ 非法（宽高非正、字号行高为负）三类齐，
 * 断言均为具体文案键与建议值。
 */
class GutterBlankHostTest {

    private fun host() = GutterBlankHost()

    private fun model(
        width: Long,
        height: Long,
        fontSize: Int,
        lineHeight: Int
    ) = GutterBlankModel(width, height, fontSize, lineHeight, 1700000000000L)

    @Test
    fun `ready reports none key with zero suggestion`() {
        val state = host().resolve(model(1000L, 1600L, 20, 28))
        assertTrue(state is GutterBlankState.Ready)
        val stats = (state as GutterBlankState.Ready).stats
        assertEquals("gutter.blank.none", stats.copyKey)
        assertEquals(0L, stats.suggestedValue)
    }

    @Test
    fun `zero font size suggests default font`() {
        val state = host().resolve(model(1000L, 1600L, 0, 28))
        assertTrue(state is GutterBlankState.Empty)
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.font.zero", stats.copyKey)
        assertEquals(18L, stats.suggestedValue)
    }

    @Test
    fun `line shorter than font suggests 140 percent line height`() {
        val state = host().resolve(model(1000L, 1600L, 20, 18))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(28L, stats.suggestedValue)
    }

    @Test
    fun `narrow canvas reports small canvas key`() {
        val state = host().resolve(model(30L, 1600L, 20, 28))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.canvas.small", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `short canvas reports small canvas key`() {
        val state = host().resolve(model(1000L, 15L, 20, 28))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.canvas.small", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `zero canvas width is failed`() {
        val state = host().resolve(model(0L, 1600L, 20, 28))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `negative canvas height is failed`() {
        val state = host().resolve(model(1000L, -5L, 20, 28))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `negative font size is failed`() {
        val state = host().resolve(model(1000L, 1600L, -2, 28))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `negative line height is failed`() {
        val state = host().resolve(model(1000L, 1600L, 20, -1))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `zero font takes priority over small canvas`() {
        val state = host().resolve(model(1L, 1L, 0, 0))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.font.zero", stats.copyKey)
        assertEquals(18L, stats.suggestedValue)
    }

    @Test
    fun `boundary width and height stay ready`() {
        val state = host().resolve(model(40L, 20L, 20, 28))
        val stats = (state as GutterBlankState.Ready).stats
        assertEquals("gutter.blank.none", stats.copyKey)
    }

    @Test
    fun `line height equal to font is not short`() {
        val state = host().resolve(model(1000L, 1600L, 20, 20))
        assertTrue(state is GutterBlankState.Ready)
    }

    @Test
    fun `suggested line height truncates to integer`() {
        val state = host().resolve(model(1000L, 1600L, 21, 20))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(29L, stats.suggestedValue)
    }

    @Test
    fun `zero line height falls into short line state`() {
        val state = host().resolve(model(1000L, 1600L, 20, 0))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(28L, stats.suggestedValue)
    }

    @Test
    fun `comfortable line height stays ready`() {
        val state = host().resolve(model(32L, 16L, 16, 22))
        val stats = (state as GutterBlankState.Ready).stats
        assertEquals("gutter.blank.none", stats.copyKey)
        assertEquals(0L, stats.suggestedValue)
    }

    @Test
    fun `narrow canvas suggests twice font width`() {
        val state = host().resolve(model(31L, 16L, 16, 22))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.canvas.small", stats.copyKey)
        assertEquals(32L, stats.suggestedValue)
    }

    @Test
    fun `negative font size resolves to failed branch`() {
        val state = host().resolve(model(1000L, 1600L, -1, -1))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `zero font empty reason records the hit state`() {
        val state = host().resolve(model(1000L, 1600L, 0, 28))
        val empty = state as GutterBlankState.Empty
        assertTrue(empty.reason.contains("字号为零"))
        assertEquals("gutter.blank.font.zero", empty.stats.copyKey)
    }

    @Test
    fun `line just below font suggests scaled line height`() {
        val state = host().resolve(model(1000L, 1600L, 18, 17))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(25L, stats.suggestedValue)
    }

    @Test
    fun `short canvas height reports small canvas key`() {
        val state = host().resolve(model(40L, 19L, 20, 28))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.canvas.small", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `negative line height resolves to failed branch`() {
        val state = host().resolve(model(1000L, 1600L, 20, -2))
        assertTrue(state is GutterBlankState.Failed)
    }

    @Test
    fun `zero font suggests default even on tiny canvas`() {
        val state = host().resolve(model(2L, 2L, 0, 0))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.font.zero", stats.copyKey)
        assertEquals(18L, stats.suggestedValue)
    }

    // 优先级 · 行高短先于画布小：窄画布仍回行高短档。
    @Test
    fun `short line wins over narrow canvas`() {
        val state = host().resolve(model(30L, 1600L, 20, 18))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(28L, stats.suggestedValue)
    }

    // 边界 · 1.4 倍行高整除取整：字号 17 建议 23。
    @Test
    fun `line height suggestion truncates for odd font`() {
        val state = host().resolve(model(1000L, 1600L, 17, 16))
        val stats = (state as GutterBlankState.Empty).stats
        assertEquals("gutter.blank.line.short", stats.copyKey)
        assertEquals(23L, stats.suggestedValue)
    }
}
