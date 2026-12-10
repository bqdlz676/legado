package io.legado.app.core.host.readingvestry

import io.legado.app.core.host.readingvestry.ReadingvestryEvent
import io.legado.app.core.host.readingvestry.ReadingvestryHost
import io.legado.app.core.host.readingvestry.ReadingvestryMark
import io.legado.app.core.host.readingvestry.ReadingvestryStage
import io.legado.app.core.host.readingvestry.ReadingvestryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读圣器室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingvestryHostTest {

    private fun host(): ReadingvestryHost = ReadingvestryHost()

    @Test
    fun `codex below minimum clamped to one`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(0))
        assertEquals(1, h.state.spec.codexCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestryMark.CLAMPED, h.lastMark)
        // 册函已设、钳制置粘性降级，stage 按 degraded 落 Degraded，不因未齐套回 Empty。
        assertEquals(ReadingvestryStage.Degraded, h.stage)
    }

    @Test
    fun `codex above maximum clamped to one hundred twenty`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(150))
        assertEquals(120, h.state.spec.codexCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seal before codex rejected`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvestryMark.REJECTED, h.lastMark)
        assertEquals(ReadingvestryStage.Empty, h.stage)
    }

    @Test
    fun `seal below minimum clamped to zero`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        h.dispatch(ReadingvestryEvent.SetSeal(-1))
        assertEquals(0, h.state.spec.sealGrade)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seal above maximum clamped to five`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        h.dispatch(ReadingvestryEvent.SetSeal(9))
        assertEquals(5, h.state.spec.sealGrade)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `preciousness reaches one at full codex and seal`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(120))
        h.dispatch(ReadingvestryEvent.SetSeal(5))
        assertEquals(1f, h.state.preciousness, 0f)
    }

    @Test
    fun `preciousness near zero at minimal codex and seal`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(1))
        h.dispatch(ReadingvestryEvent.SetSeal(0))
        assertEquals(1f / 120f * 0.4f, h.state.preciousness, 1e-6f)
    }

    @Test
    fun `mouldy true when low seal and many codex`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(100))
        h.dispatch(ReadingvestryEvent.SetSeal(1))
        assertTrue(h.state.mouldy)
        assertEquals(1, h.stats.mouldyCount)
        assertEquals(ReadingvestryMark.MOULDY, h.lastMark)
        assertEquals(ReadingvestryStage.Degraded, h.stage)
    }

    @Test
    fun `mouldy false when seal above one`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(100))
        h.dispatch(ReadingvestryEvent.SetSeal(2))
        assertFalse(h.state.mouldy)
        assertEquals(0, h.stats.mouldyCount)
    }

    @Test
    fun `mouldy boundary equal codex does not trigger`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(80))
        h.dispatch(ReadingvestryEvent.SetSeal(1))
        assertFalse(h.state.mouldy)
        assertEquals(0, h.stats.mouldyCount)
    }

    @Test
    fun `mouldy includes seal zero`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(100))
        h.dispatch(ReadingvestryEvent.SetSeal(0))
        assertTrue(h.state.mouldy)
        assertEquals(1, h.stats.mouldyCount)
    }

    @Test
    fun `repeated same codex and seal counted idempotent`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingvestryMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears vestry and returns empty`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(100))
        h.dispatch(ReadingvestryEvent.SetSeal(1))
        h.dispatch(ReadingvestryEvent.Reset)
        assertEquals(ReadingvestryStage.Empty, h.stage)
        assertEquals(1, h.state.spec.codexCount)
        assertEquals(0, h.state.spec.sealGrade)
        assertFalse(h.state.mouldy)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        assertEquals(ReadingvestryStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(150))
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        assertEquals(ReadingvestryStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(150))
        h.dispatch(ReadingvestryEvent.SetSeal(1))
        h.dispatch(ReadingvestryEvent.SetSeal(1))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["mouldyCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = ReadingvestryStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        h.dispatch(ReadingvestryEvent.SetSeal(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位册数 60、等级未设取 0，珍藏度 = 60/120×0.4 + 0/5×0.6 = 0.2；等级未设前不判霉变。
    @Test
    fun `codex only blends zero seal part`() {
        val h = host()
        h.dispatch(ReadingvestryEvent.SetCodex(60))
        assertEquals(0.2f, h.state.preciousness, 1e-6f)
        assertFalse(h.state.mouldy)
    }
}
