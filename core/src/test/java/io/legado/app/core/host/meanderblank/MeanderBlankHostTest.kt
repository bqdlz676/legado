package io.legado.app.core.host.meanderblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态归集单测：正例（三项齐备为正）/ 边界（边宽为零、单元为零、线宽非法）/
 * 非法（三项负值）三类齐，文案键与建议均断言具体值。
 */
class MeanderBlankHostTest {

    private fun host() = MeanderBlankHost()

    private fun model(borderWidth: Long, unitSide: Int, lineWidth: Int) =
        MeanderBlankModel(borderWidth, unitSide, lineWidth, 1700000000000L)

    @Test
    fun `ready returns ready text key`() {
        val state = host().resolve(model(160L, 40, 4))
        assertTrue(state is MeanderBlankState.Ready)
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("meander.line.ready", stats.textKey)
        assertEquals("", stats.suggestion)
        assertTrue(stats.valid)
    }

    @Test
    fun `zero width empty carries zeroWidth key`() {
        val state = host().resolve(model(0L, 40, 4))
        assertTrue(state is MeanderBlankState.Empty)
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.zeroWidth", stats.textKey)
        assertEquals("将边宽加大至正整数后再排布回纹", stats.suggestion)
        assertFalse(stats.valid)
    }

    @Test
    fun `zero unit empty carries zeroUnit key`() {
        val state = host().resolve(model(160L, 0, 4))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.zeroUnit", stats.textKey)
        assertEquals("将单元边长设定为正整数后再拆分单元", stats.suggestion)
        assertFalse(stats.valid)
    }

    @Test
    fun `zero line width empty carries illegalLine key`() {
        val state = host().resolve(model(160L, 40, 0))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.illegalLine", stats.textKey)
        assertEquals("将线宽调整为正整数，当前线宽非法", stats.suggestion)
        assertFalse(stats.valid)
    }

    @Test
    fun `negative border width is failed`() {
        val state = host().resolve(model(-1L, 40, 4))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `negative unit side is failed`() {
        val state = host().resolve(model(160L, -4, 4))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `negative line width is failed`() {
        val state = host().resolve(model(160L, 40, -3))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `empty stats textKey is never null`() {
        val state = host().resolve(model(0L, 40, 4))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.zeroWidth", stats.textKey)
    }

    @Test
    fun `ready valid flag stays true`() {
        val state = host().resolve(model(160L, 40, 4))
        val stats = (state as MeanderBlankState.Ready).stats
        assertTrue(stats.valid)
    }

    @Test
    fun `empty valid flag stays false`() {
        val state = host().resolve(model(160L, 0, 4))
        val stats = (state as MeanderBlankState.Empty).stats
        assertFalse(stats.valid)
    }

    @Test
    fun `illegal line suggestion matches fixed text`() {
        val state = host().resolve(model(160L, 40, 0))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("将线宽调整为正整数，当前线宽非法", stats.suggestion)
    }

    @Test
    fun `zero width suggestion matches fixed text`() {
        val state = host().resolve(model(0L, 40, 4))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("将边宽加大至正整数后再排布回纹", stats.suggestion)
    }

    @Test
    fun `zero unit suggestion matches fixed text`() {
        val state = host().resolve(model(160L, 0, 4))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("将单元边长设定为正整数后再拆分单元", stats.suggestion)
    }

    @Test
    fun `ready suggestion is empty string`() {
        val state = host().resolve(model(160L, 40, 4))
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("", stats.suggestion)
    }

    @Test
    fun `failed state carries no stats`() {
        val state = host().resolve(model(-1L, 40, 4))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `minimal positive values are ready`() {
        val state = host().resolve(model(1L, 1, 1))
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("meander.line.ready", stats.textKey)
        assertTrue(stats.valid)
    }

    @Test
    fun `ready medium values keeps ready key`() {
        val state = host().resolve(model(200L, 50, 5))
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("meander.line.ready", stats.textKey)
        assertTrue(stats.valid)
    }

    @Test
    fun `zero width keeps fixed suggestion`() {
        val state = host().resolve(model(0L, 50, 5))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.zeroWidth", stats.textKey)
        assertEquals("将边宽加大至正整数后再排布回纹", stats.suggestion)
    }

    @Test
    fun `zero unit keeps fixed suggestion`() {
        val state = host().resolve(model(200L, 0, 5))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.zeroUnit", stats.textKey)
        assertEquals("将单元边长设定为正整数后再拆分单元", stats.suggestion)
    }

    @Test
    fun `zero line keeps fixed suggestion`() {
        val state = host().resolve(model(200L, 50, 0))
        val stats = (state as MeanderBlankState.Empty).stats
        assertEquals("meander.blank.illegalLine", stats.textKey)
        assertEquals("将线宽调整为正整数，当前线宽非法", stats.suggestion)
    }

    @Test
    fun `failed twice negative width`() {
        val state = host().resolve(model(-10L, 50, 5))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `failed twice negative unit`() {
        val state = host().resolve(model(200L, -5, 5))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `failed twice negative line`() {
        val state = host().resolve(model(200L, 50, -8))
        assertTrue(state is MeanderBlankState.Failed)
    }

    @Test
    fun `empty zero unit valid false`() {
        val state = host().resolve(model(200L, 0, 5))
        val stats = (state as MeanderBlankState.Empty).stats
        assertFalse(stats.valid)
    }

    @Test
    fun `ready suggestion stays blank`() {
        val state = host().resolve(model(200L, 50, 5))
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("", stats.suggestion)
    }

    @Test
    fun `minimal width two ready`() {
        val state = host().resolve(model(2L, 3, 2))
        val stats = (state as MeanderBlankState.Ready).stats
        assertEquals("meander.line.ready", stats.textKey)
        assertTrue(stats.valid)
    }
}
