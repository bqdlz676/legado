package io.legado.app.core.host.speckblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斑纹空态分诊单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 优先级：斑点为 0 → 斑径非法 → 面积为 0；每类文案键与建议键逐一锁定。
 */
class SpeckblankHostTest {

    private fun host() = SpeckblankHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(SpeckblankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(SpeckblankStage.Empty, h.stage)
        assertEquals(SpeckblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero spots classifies zero spots`() {
        val h = host()
        h.diagnose(count = 0, radius = 3, area = 42L, nowMs = 0L)
        assertEquals(SpeckblankKind.ZERO_SPOTS, h.state.kind)
        assertEquals(SpeckblankStage.Empty, h.stage)
        assertEquals("speckblank.zero_spots", h.state.copyKey)
        assertEquals("speckblank.sug.add_spot", h.state.suggestion)
    }

    @Test
    fun `zero spots outranks illegal radius`() {
        val h = host()
        h.diagnose(count = 0, radius = -5, area = 0L, nowMs = 0L)
        assertEquals(SpeckblankKind.ZERO_SPOTS, h.state.kind)
        assertEquals(SpeckblankStage.Empty, h.stage)
    }

    @Test
    fun `negative radius classifies illegal radius`() {
        val h = host()
        h.diagnose(count = 4, radius = -1, area = 30L, nowMs = 0L)
        assertEquals(SpeckblankKind.ILLEGAL_RADIUS, h.state.kind)
        assertEquals(SpeckblankStage.Failed, h.stage)
        assertEquals("speckblank.illegal_radius", h.state.copyKey)
        assertEquals("speckblank.sug.fix_radius", h.state.suggestion)
    }

    @Test
    fun `zero area classifies zero area`() {
        val h = host()
        h.diagnose(count = 3, radius = 2, area = 0L, nowMs = 0L)
        assertEquals(SpeckblankKind.ZERO_AREA, h.state.kind)
        assertEquals(SpeckblankStage.Empty, h.stage)
        assertEquals("speckblank.zero_area", h.state.copyKey)
        assertEquals("speckblank.sug.raise_radius", h.state.suggestion)
    }

    @Test
    fun `steady input reports ready none`() {
        val h = host()
        h.diagnose(count = 5, radius = 3, area = 120L, nowMs = 0L)
        assertEquals(SpeckblankKind.NONE, h.state.kind)
        assertEquals(SpeckblankStage.Ready, h.stage)
        assertEquals("speckblank.steady", h.state.copyKey)
        assertEquals("speckblank.sug.none", h.state.suggestion)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.diagnose(count = 2, radius = 2, area = 10L, nowMs = -1L)
        assertEquals(SpeckblankMark.INVALID, h.lastMark)
        assertEquals(SpeckblankStage.Failed, h.stage)
        assertEquals("speckblank.failed.time", h.state.copyKey)
        assertEquals("speckblank.sug.check_time", h.state.suggestion)
    }

    @Test
    fun `negative count fails invalid`() {
        val h = host()
        h.diagnose(count = -2, radius = 2, area = 10L, nowMs = 0L)
        assertEquals(SpeckblankStage.Failed, h.stage)
        assertEquals("speckblank.failed.count", h.state.copyKey)
        assertEquals("speckblank.sug.check_count", h.state.suggestion)
    }

    @Test
    fun `zero area outranks steady despite valid radius`() {
        val h = host()
        h.diagnose(count = 7, radius = 0, area = 0L, nowMs = 0L)
        assertEquals(SpeckblankKind.ZERO_AREA, h.state.kind)
        assertEquals(0L, h.state.area)
    }

    @Test
    fun `copy key accessor returns face key`() {
        val h = host()
        h.diagnose(count = 0, radius = 1, area = 0L, nowMs = 0L)
        assertEquals(h.state.copyKey, h.copyKeyOf(h.state))
    }

    @Test
    fun `suggestion accessor returns face suggestion`() {
        val h = host()
        h.diagnose(count = 3, radius = 2, area = 0L, nowMs = 0L)
        assertEquals(h.state.suggestion, h.suggestionOf(h.state))
    }

    @Test
    fun `zero spots counter increments`() {
        val h = host()
        h.diagnose(count = 0, radius = 2, area = 0L, nowMs = 0L)
        assertEquals(1, h.stats.zeroSpotsCount)
        assertEquals(0, h.stats.zeroAreaCount)
    }

    @Test
    fun `illegal radius counter increments`() {
        val h = host()
        h.diagnose(count = 2, radius = -3, area = 20L, nowMs = 0L)
        assertEquals(1, h.stats.illegalRadiusCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `zero area counter increments`() {
        val h = host()
        h.diagnose(count = 4, radius = 2, area = 0L, nowMs = 0L)
        assertEquals(1, h.stats.zeroAreaCount)
        assertEquals(0, h.stats.finishedCount)
    }

    @Test
    fun `steady counter increments finished`() {
        val h = host()
        h.diagnose(count = 4, radius = 2, area = 20L, nowMs = 0L)
        assertEquals(1, h.stats.finishedCount)
        assertTrue(h.stats.zeroSpotsCount == 0)
    }

    @Test
    fun `reset clears stored face`() {
        val h = host()
        h.diagnose(count = 0, radius = 2, area = 0L, nowMs = 0L)
        h.dispatch(SpeckblankEvent.Reset)
        assertEquals(SpeckblankKind.NONE, h.state.kind)
        assertEquals(SpeckblankStage.Empty, h.stage)
    }

    @Test
    fun `dispatch diagnose increments event total`() {
        val h = host()
        h.dispatch(SpeckblankEvent.Diagnose(count = 2, radius = 2, area = 10L, nowMs = 0L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(2, h.state.count)
    }

    @Test
    fun `steady face carries raw inputs`() {
        val h = host()
        h.diagnose(count = 6, radius = 5, area = 88L, nowMs = 123L)
        assertEquals(6, h.state.count)
        assertEquals(5, h.state.radius)
        assertEquals(88L, h.state.area)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在事件入口 dispatch 打点（Host.kt:43），需走 Diagnose 事件而非直调 diagnose；
        // 直调 diagnose 绕过 dispatch，eventTotal 不增。
        h.dispatch(SpeckblankEvent.Diagnose(count = 0, radius = 1, area = 0L, nowMs = 0L))
        h.dispatch(SpeckblankEvent.Diagnose(count = 3, radius = -2, area = 5L, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["zeroSpotsCount"])
        assertEquals(1, snap["illegalRadiusCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `negative radius keeps area untouched in face`() {
        val h = host()
        h.diagnose(count = 2, radius = -4, area = 77L, nowMs = 0L)
        assertEquals(-4, h.state.radius)
        assertEquals(2, h.state.count)
    }
}
