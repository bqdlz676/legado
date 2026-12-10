package io.legado.app.core.host.readingpergola

import io.legado.app.core.host.readingpergola.ReadingpergolaEvent
import io.legado.app.core.host.readingpergola.ReadingpergolaHost
import io.legado.app.core.host.readingpergola.ReadingpergolaMark
import io.legado.app.core.host.readingpergola.ReadingpergolaStage
import io.legado.app.core.host.readingpergola.ReadingpergolaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 庭院阅读藤架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpergolaHostTest {

    @Test
    fun `fresh host starts empty with zero shade`() {
        val h = ReadingpergolaHost()
        assertEquals(ReadingpergolaStage.Empty, h.stage)
        assertEquals(0f, h.state.shade, 0.0001f)
        assertFalse(h.state.tooDark)
    }

    @Test
    fun `moderate height and vine land ready with computed shade`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        assertEquals(ReadingpergolaStage.Ready, h.stage)
        assertEquals(0.4571429f, h.state.shade, 0.0001f)
        assertFalse(h.state.tooDark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `height above five hundred clamps to max`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(600f))
        assertEquals(500f, h.state.spec.pergolaHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpergolaStage.Degraded, h.stage)
    }

    @Test
    fun `height below two twenty clamps to min`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(100f))
        assertEquals(220f, h.state.spec.pergolaHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `vine above one clamps to max`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(1.5f))
        assertEquals(1f, h.state.spec.vineCover, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `vine below zero clamps to min`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(-0.2f))
        assertEquals(0f, h.state.spec.vineCover, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dense vine marks too dark and degrades`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(220f))
        h.dispatch(ReadingpergolaEvent.SetVine(1f))
        assertEquals(1f, h.state.shade, 0.0001f)
        assertTrue(h.state.tooDark)
        assertEquals(1, h.stats.tooDarkCount)
        assertEquals(ReadingpergolaStage.Degraded, h.stage)
    }

    @Test
    fun `repeated height event is idempotent`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingpergolaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated vine event is idempotent`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        val before = h.stats.successCount
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingpergolaMark.IDEMPOTENT, h.lastMark)
        // 主件幂等分支落在 when 内部，早退不改状态但仍按合规事件计一次成功，故 successCount=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        h.dispatch(ReadingpergolaEvent.Reset)
        assertEquals(ReadingpergolaStage.Empty, h.stage)
        assertEquals(0f, h.state.shade, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(600f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingpergolaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set vine before height is rejected`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        assertEquals(ReadingpergolaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpergolaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height lands failed and rejected`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(Float.NaN))
        assertEquals(ReadingpergolaStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        assertEquals(ReadingpergolaStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `sparse vine is not too dark`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(500f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.3f))
        assertEquals(0.21f, h.state.shade, 0.0001f)
        assertFalse(h.state.tooDark)
        assertEquals(0, h.stats.tooDarkCount)
    }

    // 主路径：设架高 + 设藤蔓两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(300f))
        h.dispatch(ReadingpergolaEvent.SetVine(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设架高下限 220、藤蔓未设取 0，遮阴 = 0×(1−0) = 0，不过暗。
    @Test
    fun `height only blends zero vine part`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(220f))
        assertEquals(0f, h.state.shade, 0.0001f)
        assertFalse(h.state.tooDark)
    }

    // 过暗状态延续到架高事件时，架高事件只回读标记，不二次累计过暗计数。
    @Test
    fun `remaining too dark on height event does not increment count again`() {
        val h = ReadingpergolaHost()
        h.dispatch(ReadingpergolaEvent.SetHeight(220f))
        h.dispatch(ReadingpergolaEvent.SetVine(1f))
        assertTrue(h.state.tooDark)
        assertEquals(1, h.stats.tooDarkCount)
        h.dispatch(ReadingpergolaEvent.SetHeight(250f))
        assertTrue(h.state.tooDark)
        assertEquals(1, h.stats.tooDarkCount)
    }
}
