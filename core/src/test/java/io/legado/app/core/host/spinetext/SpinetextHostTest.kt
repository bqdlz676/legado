package io.legado.app.core.host.spinetext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spinetext 书脊竖排刻字排版纯 JVM 单测。
 *
 * 判据回源 W783：书名与书脊高度推出逐字位置、可容纳字数；超出时省略号占末位字位；
 * 空书名落空态，高度或字距非法落失败态，统计与复位口径留存。
 */
class SpinetextHostTest {

    private fun assess(title: String, height: Int, pitch: Int): SpinetextHost {
        val host = SpinetextHost()
        host.accept(SpinetextEvent.Assess(title, height, pitch, 1_700_000_000_000L))
        return host
    }

    // 正例 · 字数不超容量：就绪态，容量为高度整除字距，建议为空串。
    @Test
    fun `valid title lands ready with capacity`() {
        val host = assess("红楼梦", 100, 20)
        val outcome = host.state().outcome
        assertEquals(SpinetextStage.Ready, host.stage())
        assertEquals(5, outcome.capacity)
        assertEquals(3, outcome.glyphCount)
        assertEquals("spine.text.ready", outcome.copyKey)
        assertEquals("", outcome.suggestion)
        assertEquals(1, host.stats().ready)
    }

    // 正例 · 逐字位置：首字偏移零，次字偏移一个字距。
    @Test
    fun `glyph positions follow vertical pitch`() {
        val host = assess("山海", 100, 20)
        val positions = host.state().outcome.positions
        assertEquals(2, positions.size)
        assertEquals(0, positions[0])
        assertEquals(20, positions[1])
    }

    // 边界 · 字数恰等于容量：仍为就绪态，不触发省略号。
    @Test
    fun `exact fit stays ready`() {
        val host = assess("ABCDE", 100, 20)
        assertEquals(SpinetextStage.Ready, host.stage())
        assertEquals(-1, host.state().outcome.ellipsisSlot)
    }

    // 降级 · 字数超容量：落降级态，省略号占末位字位，位置表长度等于容量。
    @Test
    fun `overflow reserves ellipsis last slot`() {
        val host = assess("ABCDEFG", 100, 20)
        val outcome = host.state().outcome
        assertEquals(SpinetextStage.Degraded, host.stage())
        assertEquals(5, outcome.capacity)
        assertEquals(7, outcome.glyphCount)
        assertEquals(4, outcome.ellipsisSlot)
        assertEquals(5, outcome.positions.size)
        assertEquals("spine.text.overflow", outcome.copyKey)
        assertEquals(1, host.stats().degraded)
    }

    // 边界 · 容量整除向下取整：100 高、30 距，容纳 3 字。
    @Test
    fun `capacity floors division`() {
        val host = assess("甲乙丙丁", 100, 30)
        assertEquals(3, host.state().outcome.capacity)
    }

    // 边界 · 容量比字数多一仍就绪；再多超一即降级。
    @Test
    fun `boundary one over capacity degrades`() {
        val fit = assess("甲乙丙", 80, 20)
        assertEquals(SpinetextStage.Ready, fit.stage())
        val over = assess("甲乙丙丁戊", 80, 20)
        assertEquals(SpinetextStage.Degraded, over.stage())
    }

    // 空态 · 书名为空串：落空态，文案键 empty，建议指向补录书名。
    @Test
    fun `empty title lands empty with copy key`() {
        val host = assess("", 100, 20)
        val outcome = host.state().outcome
        assertEquals(SpinetextStage.Empty, host.stage())
        assertEquals("spine.text.empty", outcome.copyKey)
        assertTrue(outcome.suggestion.contains("补录"))
        assertEquals(1, host.stats().empty)
    }

    // 空态 · 书名全空白同样落空态。
    @Test
    fun `blank title lands empty`() {
        val host = assess("   ", 100, 20)
        assertEquals(SpinetextStage.Empty, host.stage())
        assertEquals("spine.text.empty", host.state().outcome.copyKey)
    }

    // 失败 · 书脊高度为零：落失败态，文案键 height。
    @Test
    fun `zero height lands failed`() {
        val host = assess("红楼梦", 0, 20)
        assertEquals(SpinetextStage.Failed, host.stage())
        assertEquals("spine.text.height", host.state().outcome.copyKey)
        assertEquals(1, host.stats().failed)
    }

    // 失败 · 书脊高度为负同样落失败态。
    @Test
    fun `negative height lands failed`() {
        val host = assess("红楼梦", -5, 20)
        assertEquals(SpinetextStage.Failed, host.stage())
        assertEquals("spine.text.height", host.state().outcome.copyKey)
    }

    // 失败 · 字距为零：落失败态，文案键 pitch。
    @Test
    fun `zero pitch lands failed`() {
        val host = assess("红楼梦", 100, 0)
        assertEquals(SpinetextStage.Failed, host.stage())
        assertEquals("spine.text.pitch", host.state().outcome.copyKey)
    }

    // 失败 · 字距为负同样落失败态。
    @Test
    fun `negative pitch lands failed`() {
        val host = assess("红楼梦", 100, -2)
        assertEquals(SpinetextStage.Failed, host.stage())
        assertEquals("spine.text.pitch", host.state().outcome.copyKey)
    }

    // 优先级 · 空书名优先于高度非法：空态先于失败态。
    @Test
    fun `empty outranks invalid height`() {
        val host = assess("", 0, 20)
        assertEquals(SpinetextStage.Empty, host.stage())
        assertEquals("spine.text.empty", host.state().outcome.copyKey)
    }

    // 优先级 · 高度非法优先于字距非法：高度键先命中。
    @Test
    fun `invalid height outranks invalid pitch`() {
        val host = assess("红楼梦", 0, 0)
        assertEquals(SpinetextStage.Failed, host.stage())
        assertEquals("spine.text.height", host.state().outcome.copyKey)
    }

    // 正例 · Reset 清空裁决回就绪空壳；累计事件统计不清零。
    @Test
    fun `reset clears verdict while stats retained`() {
        val host = assess("红楼梦", 0, 0)
        host.accept(SpinetextEvent.Reset)
        assertEquals(SpinetextStage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 兜底 · 就绪建议为空串而非 null；三异常态建议均非空。
    @Test
    fun `suggestions never null across stages`() {
        val ready = assess("红", 100, 20).state().outcome.suggestion
        val empty = assess("", 100, 20).state().outcome.suggestion
        val height = assess("红", 0, 20).state().outcome.suggestion
        val pitch = assess("红", 100, 0).state().outcome.suggestion
        assertEquals("", ready)
        assertTrue(empty.isNotEmpty())
        assertTrue(height.isNotEmpty())
        assertTrue(pitch.isNotEmpty())
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = assess("红楼梦", 100, 20)
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("degraded"))
        assertTrue(stats.snapshot().containsKey("failed"))
        assertTrue(SpinetextStats.Empty !== stats)
        assertEquals(0, SpinetextStats.Empty.snapshot()["ready"])
    }
}
