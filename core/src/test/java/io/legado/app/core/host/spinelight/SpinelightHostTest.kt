package io.legado.app.core.host.spinelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spinelight 书脊光照纯 JVM 单测。
 *
 * 判据回源 W783：光照角度与书脊宽推出高光带起止、亮度 0–1000，侧光窄带需第二次高光；
 * 宽度或角度非法落失败态，亮度为零落空态。
 */
class SpinelightHostTest {

    private fun assess(angle: Int, width: Int): SpinelightHost {
        val host = SpinelightHost()
        host.accept(SpinelightEvent.Assess(angle, width, 1_700_000_000_000L))
        return host
    }

    // 正例 · 正背光位：亮度满值，单高光覆盖，建议为空串。
    @Test
    fun `center light lands ready`() {
        val host = assess(180, 360)
        val outcome = host.state().outcome
        assertEquals(SpinelightStage.Ready, host.stage())
        assertEquals(1000, outcome.brightness)
        assertFalse(outcome.needSecond)
        assertEquals("", outcome.suggestion)
        assertEquals(1, host.stats().ready)
    }

    // 区间 · 高光带起止恒落在书脊宽度之内。
    @Test
    fun `band stays within spine width`() {
        val outcome = assess(90, 200).state().outcome
        assertTrue(outcome.bandStart >= 0)
        assertTrue(outcome.bandEnd <= 200)
        assertTrue(outcome.bandStart <= outcome.bandEnd)
    }

    // 空态 · 端角位亮度为零：落空态，文案键 dark。
    @Test
    fun `zero brightness lands empty`() {
        val host = assess(0, 360)
        val outcome = host.state().outcome
        assertEquals(SpinelightStage.Empty, host.stage())
        assertEquals(0, outcome.brightness)
        assertTrue(outcome.suggestion.contains("侧光"))
        assertEquals(1, host.stats().empty)
    }

    // 失败 · 角度为负：落失败态，文案键 angle。
    @Test
    fun `negative angle lands failed`() {
        val host = assess(-1, 360)
        assertEquals(SpinelightStage.Failed, host.stage())
        assertEquals("spine.light.angle", host.state().outcome.copyKey)
        assertEquals(1, host.stats().failed)
    }

    // 失败 · 角度超过三百六十同样落失败态。
    @Test
    fun `angle over three sixty lands failed`() {
        val host = assess(361, 360)
        assertEquals(SpinelightStage.Failed, host.stage())
        assertEquals("spine.light.angle", host.state().outcome.copyKey)
    }

    // 失败 · 书脊宽度为零：落失败态，文案键 width。
    @Test
    fun `zero width lands failed`() {
        val host = assess(180, 0)
        assertEquals(SpinelightStage.Failed, host.stage())
        assertEquals("spine.light.width", host.state().outcome.copyKey)
    }

    // 失败 · 书脊宽度为负同样落失败态。
    @Test
    fun `negative width lands failed`() {
        val host = assess(180, -4)
        assertEquals(SpinelightStage.Failed, host.stage())
        assertEquals("spine.light.width", host.state().outcome.copyKey)
    }

    // 降级 · 侧光且高光带窄：落降级态，需要第二次高光。
    @Test
    fun `side narrow band needs second highlight`() {
        val host = assess(90, 360)
        val outcome = host.state().outcome
        assertEquals(SpinelightStage.Degraded, host.stage())
        assertTrue(outcome.needSecond)
        assertEquals("spine.light.second", outcome.copyKey)
        assertEquals(1, host.stats().degraded)
    }

    // 正例 · 非侧光位不需要第二次高光。
    @Test
    fun `center band does not need second highlight`() {
        assertFalse(assess(180, 360).state().outcome.needSecond)
    }

    // 对称 · 一七〇与一九〇亮度相等，关于正背光位对称。
    @Test
    fun `brightness symmetric around center`() {
        val left = assess(170, 360).state().outcome.brightness
        val right = assess(190, 360).state().outcome.brightness
        assertEquals(left, right)
    }

    // 区间 · 亮度恒在 0–1000 之间。
    @Test
    fun `brightness stays in range`() {
        val samples = listOf(assess(0, 200), assess(90, 200), assess(180, 200), assess(270, 200))
        for (host in samples) {
            assertTrue(host.state().outcome.brightness in 0..1000)
        }
    }

    // 对账 · 高光带宽等于终点减起点。
    @Test
    fun `band width equals end minus start`() {
        val outcome = assess(180, 360).state().outcome
        assertEquals(outcome.bandEnd - outcome.bandStart, outcome.bandWidth)
    }

    // 公式 · 角度一八〇、宽三百六：高光带居中，起点九十、终点二百七十。
    @Test
    fun `band centered at half width`() {
        val outcome = assess(180, 360).state().outcome
        assertEquals(90, outcome.bandStart)
        assertEquals(270, outcome.bandEnd)
    }

    // 边界 · 角度三百六合法，端角位亮度为零落空态。
    @Test
    fun `angle three sixty valid but dark`() {
        val host = assess(360, 360)
        assertEquals(SpinelightStage.Empty, host.stage())
        assertEquals(0, host.state().outcome.brightness)
    }

    // 优先级 · 宽度非法优先于角度越界：宽度键先命中。
    @Test
    fun `invalid width outranks invalid angle`() {
        val host = assess(-1, 0)
        assertEquals(SpinelightStage.Failed, host.stage())
        assertEquals("spine.light.width", host.state().outcome.copyKey)
    }

    // 正例 · Reset 清空光照结果；累计事件统计不清零。
    @Test
    fun `reset clears verdict while stats retained`() {
        val host = assess(90, 360)
        host.accept(SpinelightEvent.Reset)
        assertEquals(SpinelightStage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 兜底 · 就绪建议为空串；空态、降级、失败建议均非空。
    @Test
    fun `suggestions never null across stages`() {
        val ready = assess(180, 360).state().outcome.suggestion
        val dark = assess(0, 360).state().outcome.suggestion
        val second = assess(90, 360).state().outcome.suggestion
        val failed = assess(-1, 360).state().outcome.suggestion
        assertEquals("", ready)
        assertTrue(dark.isNotEmpty())
        assertTrue(second.isNotEmpty())
        assertTrue(failed.isNotEmpty())
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = assess(180, 360)
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("degraded"))
        assertTrue(stats.snapshot().containsKey("empty"))
        assertTrue(SpinelightStats.Empty !== stats)
        assertEquals(0, SpinelightStats.Empty.snapshot()["failed"])
    }
}
