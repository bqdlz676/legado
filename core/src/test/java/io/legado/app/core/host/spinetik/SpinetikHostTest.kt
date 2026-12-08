package io.legado.app.core.host.spinetik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spinetik 书脊刻字进度纯 JVM 单测。
 *
 * 判据回源 W783：进度 0–1000 推出已刻字数、当前字描边宽度、金字亮起比例；
 * 字册为空或进度越界落失败态，零进度落空态，刻满落就绪态。
 */
class SpinetikHostTest {

    private fun assess(progress: Int, glyphs: Int): SpinetikHost {
        val host = SpinetikHost()
        host.accept(SpinetikEvent.Assess(progress, glyphs, 1_700_000_000_000L))
        return host
    }

    // 正例 · 刻满：已刻字数等于字册，描边取最宽，亮起比例满值。
    @Test
    fun `full progress lands ready`() {
        val host = assess(1000, 8)
        val outcome = host.state().outcome
        assertEquals(SpinetikStage.Ready, host.stage())
        assertEquals(8, outcome.carvedCount)
        assertEquals(6, outcome.strokeWidth)
        assertEquals(1000, outcome.goldRatio)
        assertEquals(7, outcome.currentIndex)
        assertEquals("", outcome.suggestion)
        assertEquals(1, host.stats().ready)
    }

    // 空态 · 进度为零：未起刻，三项产出全零，无在刻字。
    @Test
    fun `zero progress lands empty`() {
        val host = assess(0, 8)
        val outcome = host.state().outcome
        assertEquals(SpinetikStage.Empty, host.stage())
        assertEquals(0, outcome.carvedCount)
        assertEquals(0, outcome.strokeWidth)
        assertEquals(0, outcome.goldRatio)
        assertEquals(-1, outcome.currentIndex)
        assertEquals(1, host.stats().empty)
    }

    // 降级 · 半程：已刻字数向下取整，亮起比例按已刻占比回算。
    @Test
    fun `half progress lands degraded with ratio`() {
        val host = assess(500, 4)
        val outcome = host.state().outcome
        assertEquals(SpinetikStage.Degraded, host.stage())
        assertEquals(2, outcome.carvedCount)
        assertEquals(500, outcome.goldRatio)
        assertTrue(outcome.suggestion.contains("进行中"))
        assertEquals(1, host.stats().degraded)
    }

    // 取整 · 进度 333、字册 10：已刻 3 字，余数丢弃。
    @Test
    fun `carved count floors division`() {
        val host = assess(333, 10)
        assertEquals(3, host.state().outcome.carvedCount)
    }

    // 整除 · 进度 250、字册 4：已刻 1 字。
    @Test
    fun `exact division carved count`() {
        val host = assess(250, 4)
        assertEquals(1, host.state().outcome.carvedCount)
    }

    // 边界 · 进度 1 即进入刻制中降级态。
    @Test
    fun `one percent progress degrades`() {
        val host = assess(1, 8)
        assertEquals(SpinetikStage.Degraded, host.stage())
    }

    // 失败 · 进度为负：落失败态，文案键 progress。
    @Test
    fun `negative progress lands failed`() {
        val host = assess(-1, 8)
        assertEquals(SpinetikStage.Failed, host.stage())
        assertEquals("spine.tik.progress", host.state().outcome.copyKey)
        assertEquals(1, host.stats().failed)
    }

    // 失败 · 进度超过一千同样落失败态。
    @Test
    fun `progress over thousand lands failed`() {
        val host = assess(1001, 8)
        assertEquals(SpinetikStage.Failed, host.stage())
        assertEquals("spine.tik.progress", host.state().outcome.copyKey)
    }

    // 失败 · 字册为零：落失败态，文案键 glyphs。
    @Test
    fun `zero glyphs lands failed`() {
        val host = assess(500, 0)
        assertEquals(SpinetikStage.Failed, host.stage())
        assertEquals("spine.tik.glyphs", host.state().outcome.copyKey)
    }

    // 失败 · 字册为负同样落失败态。
    @Test
    fun `negative glyphs lands failed`() {
        val host = assess(500, -3)
        assertEquals(SpinetikStage.Failed, host.stage())
        assertEquals("spine.tik.glyphs", host.state().outcome.copyKey)
    }

    // 区间 · 亮起比例恒在 0–1000 之间。
    @Test
    fun `gold ratio stays in range`() {
        val low = assess(1, 10).state().outcome.goldRatio
        val mid = assess(500, 10).state().outcome.goldRatio
        val high = assess(999, 10).state().outcome.goldRatio
        assertTrue(low in 0..1000)
        assertTrue(mid in 0..1000)
        assertTrue(high in 0..1000)
    }

    // 区间 · 描边宽度恒在最小与最大像素之间。
    @Test
    fun `stroke width stays in band`() {
        val thin = assess(1, 10).state().outcome.strokeWidth
        val thick = assess(999, 10).state().outcome.strokeWidth
        assertTrue(thin in 2..6)
        assertTrue(thick in 2..6)
    }

    // 单调性 · 描边随局部进度渐粗：低进度不宽于高进度。
    @Test
    fun `stroke grows with progress`() {
        val thin = assess(100, 10).state().outcome.strokeWidth
        val thick = assess(900, 10).state().outcome.strokeWidth
        assertTrue(thin <= thick)
    }

    // 在刻字 · 已刻大于零时，当前字下标为已刻数减一。
    @Test
    fun `current index follows carved count`() {
        val host = assess(500, 4)
        assertEquals(1, host.state().outcome.currentIndex)
    }

    // 优先级 · 字册为空优先于进度越界：字册键先命中。
    @Test
    fun `empty glyphs outrank invalid progress`() {
        val host = assess(-1, 0)
        assertEquals(SpinetikStage.Failed, host.stage())
        assertEquals("spine.tik.glyphs", host.state().outcome.copyKey)
    }

    // 正例 · Reset 清空刻字结果；累计事件统计不清零。
    @Test
    fun `reset clears verdict while stats retained`() {
        val host = assess(500, 4)
        host.accept(SpinetikEvent.Reset)
        assertEquals(SpinetikStage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 兜底 · 刻满建议为空串；其余三态建议均非空。
    @Test
    fun `suggestions never null across stages`() {
        val ready = assess(1000, 4).state().outcome.suggestion
        val idle = assess(0, 4).state().outcome.suggestion
        val carving = assess(500, 4).state().outcome.suggestion
        val failed = assess(-1, 4).state().outcome.suggestion
        assertEquals("", ready)
        assertTrue(idle.isNotEmpty())
        assertTrue(carving.isNotEmpty())
        assertTrue(failed.isNotEmpty())
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = assess(1000, 4)
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("degraded"))
        assertTrue(stats.snapshot().containsKey("empty"))
        assertTrue(SpinetikStats.Empty !== stats)
        assertEquals(0, SpinetikStats.Empty.snapshot()["failed"])
    }
}
