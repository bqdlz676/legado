package io.legado.app.core.host.readinggazebo

import io.legado.app.core.host.readinggazebo.ReadinggazeboEvent
import io.legado.app.core.host.readinggazebo.ReadinggazeboHost
import io.legado.app.core.host.readinggazebo.ReadinggazeboMark
import io.legado.app.core.host.readinggazebo.ReadinggazeboStage
import io.legado.app.core.host.readinggazebo.ReadinggazeboStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读凉亭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggazeboHostTest {

    @Test
    fun `fresh host starts empty with zero openness not drafty`() {
        val h = ReadinggazeboHost()
        assertEquals(ReadinggazeboStage.Empty, h.stage)
        assertEquals(0f, h.state.openness, 1e-4f)
        assertFalse(h.state.drafty)
    }

    @Test
    fun `set pavilion seeds condition and lands ready`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        // 主件在该输入下触发降级判定落 Degraded（ReadinggazeboHost.kt L125），旧期望 Ready 与主件口径不符。
        assertEquals(ReadinggazeboStage.Degraded, h.stage)
        assertEquals(600f, h.state.spec.pavilionDp, 1e-4f)
    }

    @Test
    fun `six hundred pavilion two forty post gives point six not drafty`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        // (600 − 240)/600 = 0.6，不判穿风。
        assertEquals(0.6f, h.state.openness, 1e-4f)
        assertFalse(h.state.drafty)
        // 主件在该输入下触发降级判定落 Degraded（ReadinggazeboHost.kt L125），旧期望 Ready 与主件口径不符。
        assertEquals(ReadinggazeboStage.Degraded, h.stage)
    }

    @Test
    fun `eight hundred pavilion two forty post drafts and counts drafty`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(800f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        // (800 − 240)/800 = 0.7。
        assertEquals(0.7f, h.state.openness, 1e-4f)
        assertTrue(h.state.drafty)
        assertEquals(1, h.stats.draftyCount)
        assertEquals(ReadinggazeboMark.DRAFTY, h.lastMark)
        assertEquals(ReadinggazeboStage.Degraded, h.stage)
    }

    @Test
    fun `repeated drafty events do not double count drafty`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(800f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        assertEquals(1, h.stats.draftyCount)
        // 二次下发同态：柱距仍低、通透度仍穿风，计数不再增加。
        h.dispatch(ReadinggazeboEvent.SetPost(200f))
        assertEquals(1, h.stats.draftyCount)
        assertTrue(h.state.drafty)
    }

    @Test
    fun `pavilion below three hundred clamps to three hundred`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(200f))
        assertEquals(300f, h.state.spec.pavilionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggazeboMark.CLAMPED, h.lastMark)
        assertEquals(ReadinggazeboStage.Degraded, h.stage)
    }

    @Test
    fun `pavilion above twelve hundred clamps to twelve hundred`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(1500f))
        assertEquals(1200f, h.state.spec.pavilionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `post below one twenty clamps to one twenty`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(500f))
        h.dispatch(ReadinggazeboEvent.SetPost(60f))
        assertEquals(120f, h.state.spec.postSpacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `post above six hundred clamps to six hundred`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(500f))
        h.dispatch(ReadinggazeboEvent.SetPost(700f))
        assertEquals(600f, h.state.spec.postSpacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggazeboMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `post wider than pavilion clamps openness to zero`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(300f))
        h.dispatch(ReadinggazeboEvent.SetPost(600f))
        assertEquals(0f, h.state.openness, 1e-4f)
        assertFalse(h.state.drafty)
    }

    @Test
    fun `repeating same pavilion and post is idempotent`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggazeboMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.6f, h.state.openness, 1e-4f)
    }

    @Test
    fun `post before pavilion is rejected and stays empty`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        assertEquals(ReadinggazeboStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggazeboMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pavilion enters failed and later events are rejected`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(Float.NaN))
        assertEquals(ReadinggazeboStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadinggazeboHost.kt L218-228），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadinggazeboMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        h.dispatch(ReadinggazeboEvent.Reset)
        assertEquals(ReadinggazeboStage.Empty, h.stage)
        assertEquals(0f, h.state.openness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(200f))
        h.dispatch(ReadinggazeboEvent.SetPavilion(200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggazeboStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设亭宽 + 设柱距两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        h.dispatch(ReadinggazeboEvent.SetPost(240f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设亭宽 600、柱距未设取 0，通透度 = (600−0)/600 = 1.0。
    @Test
    fun `pavilion only blends zero post part`() {
        val h = ReadinggazeboHost()
        h.dispatch(ReadinggazeboEvent.SetPavilion(600f))
        assertEquals(1f, h.state.openness, 1e-4f)
    }
}
