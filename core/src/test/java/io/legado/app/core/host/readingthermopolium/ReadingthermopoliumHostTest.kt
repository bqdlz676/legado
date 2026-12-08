package io.legado.app.core.host.readingthermopolium

import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumEvent
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumHost
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumMark
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumStage
import io.legado.app.core.host.readingthermopolium.ReadingthermopoliumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读酒食店状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingthermopoliumHostTest {

    private fun host(): ReadingthermopoliumHost = ReadingthermopoliumHost()

    @Test
    fun `fresh host starts empty with zero warmth and no jam`() {
        val h = host()
        assertEquals(ReadingthermopoliumStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `set jars seeds condition and leaves host non empty`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        assertTrue(h.stage != ReadingthermopoliumStage.Empty)
        assertEquals(20, h.state.spec.jarCount)
    }

    @Test
    fun `ready compliant spec yields moderate warmth without jam`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        // 20/60×0.5 + 3000/6000×0.5 ≈ 0.1667 + 0.25 = 0.4167，不判拥挤。
        assertEquals(0.4167f, h.state.warmth, 1e-3f)
        assertFalse(h.state.jammed)
        assertEquals(ReadingthermopoliumStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `jars below two clamps to two and counts clamped`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(0))
        assertEquals(2, h.state.spec.jarCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingthermopoliumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingthermopoliumStage.Degraded, h.stage)
    }

    @Test
    fun `jars above sixty clamps to sixty`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(80))
        assertEquals(60, h.state.spec.jarCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `counter below six hundred clamps to six hundred`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(100))
        assertEquals(600, h.state.spec.counterLengthMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingthermopoliumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `counter above six thousand clamps to six thousand`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(9000))
        assertEquals(6000, h.state.spec.counterLengthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `crowded jars jam and count jammed`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(50))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        assertTrue(h.state.jammed)
        // 拥挤由瓮数单字段决定，柜台事件只回读标记不重复累计，jammedCount 计一次。
        assertEquals(1, h.stats.jammedCount)
        assertEquals(ReadingthermopoliumMark.JAMMED, h.lastMark)
        assertEquals(ReadingthermopoliumStage.Degraded, h.stage)
    }

    @Test
    fun `jars equal forty does not jam`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(40))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        // 严格大于 40 才拥挤，闸门等号不成立。
        assertFalse(h.state.jammed)
        assertEquals(0, h.stats.jammedCount)
    }

    @Test
    fun `jars forty one just over gate jams`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(41))
        assertTrue(h.state.jammed)
        assertEquals(1, h.stats.jammedCount)
    }

    @Test
    fun `full jars and counter reach warmth one`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(60))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(6000))
        assertEquals(1f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `repeating same jars and counter is idempotent`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingthermopoliumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed jars is not idempotent`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        h.dispatch(ReadingthermopoliumEvent.SetJars(30))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `counter before jars is rejected and stays empty`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        assertEquals(ReadingthermopoliumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingthermopoliumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(50))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        h.dispatch(ReadingthermopoliumEvent.Reset)
        assertEquals(ReadingthermopoliumStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(80))
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        assertEquals(ReadingthermopoliumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(80))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingthermopoliumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次事件，eventTotal=2。
    @Test
    fun `event total accumulates on accepted pair`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(20))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设中位酒瓮 30、吧台未设取默认 6000，热度 = 30/60×0.5 + 6000/6000×0.5 = 0.75；瓮数未超 40 不拥挤。
    @Test
    fun `jars only blends default max counter part`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(30))
        assertEquals(0.75f, h.state.warmth, 1e-4f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `later counter event keeps jammed count without double count`() {
        val h = host()
        h.dispatch(ReadingthermopoliumEvent.SetJars(50))
        h.dispatch(ReadingthermopoliumEvent.SetCounter(3000))
        assertTrue(h.state.jammed)
        h.dispatch(ReadingthermopoliumEvent.SetCounter(2000))
        assertTrue(h.state.jammed)
        assertEquals(1, h.stats.jammedCount)
    }
}
