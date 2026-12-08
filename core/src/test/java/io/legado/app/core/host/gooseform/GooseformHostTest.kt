package io.legado.app.core.host.gooseform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雁阵纹压印·阵形排布纯 JVM 单测：正例（阵形成立）/ 边界（单雁、平角、满角、雁数封顶）/
 * 非法（雁数为负、阵角越界、雁数为零）三类齐，断言均为具体值。
 */
class GooseformHostTest {

    private fun host() = GooseformHost()

    private fun form(h: GooseformHost, count: Int, angle: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Form(gooseCount = count, angleDeg = angle, nowMs = nowMs))
    }

    @Test
    fun `ready formation with ten geese at forty five degrees`() {
        val h = host()
        form(h, 10, 45)
        assertEquals(16, h.state.stepX)
        assertEquals(4, h.state.stepY)
        assertEquals(144, h.state.formationWidth)
        assertEquals(36, h.state.formationHeight)
        assertFalse(h.state.needTrim)
        assertEquals(10, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded when goose count exceeds the cap`() {
        val h = host()
        form(h, 13, 90)
        assertEquals(8, h.state.stepY)
        assertEquals(192, h.state.formationWidth)
        assertEquals(96, h.state.formationHeight)
        assertTrue(h.state.needTrim)
        assertEquals(12, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(FormMark.TRIM, h.lastMark)
        assertEquals("gooseform-need-trim", h.lastHint)
        assertEquals(1, h.stats.trimCount)
    }

    @Test
    fun `single goose leaves zero span`() {
        val h = host()
        form(h, 1, 30)
        assertEquals(2, h.state.stepY)
        assertEquals(0, h.state.formationWidth)
        assertEquals(0, h.state.formationHeight)
        assertFalse(h.state.needTrim)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `zero angle gives flat row with zero height`() {
        val h = host()
        form(h, 8, 0)
        assertEquals(0, h.state.stepY)
        assertEquals(112, h.state.formationWidth)
        assertEquals(0, h.state.formationHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `straight angle drops full step per goose`() {
        val h = host()
        form(h, 5, 180)
        assertEquals(16, h.state.stepY)
        assertEquals(64, h.state.formationWidth)
        assertEquals(64, h.state.formationHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `empty when goose count is zero`() {
        val h = host()
        form(h, 0, 45)
        assertEquals(0, h.state.formationWidth)
        assertEquals(FormMark.COUNT_ZERO, h.lastMark)
        assertEquals("gooseform-count-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when angle is below zero`() {
        val h = host()
        form(h, 5, -1)
        assertEquals(FormMark.ANGLE_INVALID, h.lastMark)
        assertEquals("gooseform-angle-invalid", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `empty when angle exceeds one hundred eighty`() {
        val h = host()
        form(h, 5, 181)
        assertEquals(FormMark.ANGLE_INVALID, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `failed when goose count is negative`() {
        val h = host()
        form(h, -3, 90)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("gooseform-invalid-count", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `degraded when formation width exceeds the cap`() {
        val h = host()
        form(h, 20, 0)
        assertEquals(304, h.state.formationWidth)
        assertTrue(h.state.needTrim)
        assertEquals(12, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `count equal to cap stays ready`() {
        val h = host()
        form(h, 12, 180)
        assertEquals(176, h.state.formationWidth)
        assertEquals(176, h.state.formationHeight)
        assertFalse(h.state.needTrim)
        assertEquals(12, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `eleven geese at one hundred twenty degrees`() {
        val h = host()
        form(h, 11, 120)
        assertEquals(10, h.state.stepY)
        assertEquals(160, h.state.formationWidth)
        assertEquals(100, h.state.formationHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `wide formation with seventeen geese degrades`() {
        val h = host()
        form(h, 17, 90)
        assertEquals(256, h.state.formationWidth)
        assertTrue(h.state.needTrim)
        assertEquals(12, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `two geese at right angle offsets`() {
        val h = host()
        form(h, 2, 90)
        assertEquals(16, h.state.formationWidth)
        assertEquals(8, h.state.formationHeight)
        assertEquals(16, h.offsetXAt(1))
        assertEquals(8, h.offsetYAt(1))
    }

    @Test
    fun `negative count beats invalid angle into failed`() {
        val h = host()
        form(h, -1, 999)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
    }

    @Test
    fun `per goose offsets on four geese at sixty degrees`() {
        val h = host()
        form(h, 4, 60)
        assertEquals(5, h.state.stepY)
        assertEquals(48, h.state.formationWidth)
        assertEquals(15, h.state.formationHeight)
        assertEquals(0, h.offsetXAt(0))
        assertEquals(0, h.offsetYAt(0))
        assertEquals(48, h.offsetXAt(3))
        assertEquals(15, h.offsetYAt(3))
    }

    @Test
    fun `six geese at one hundred thirty five degrees`() {
        val h = host()
        form(h, 6, 135)
        assertEquals(12, h.state.stepY)
        assertEquals(80, h.state.formationWidth)
        assertEquals(60, h.state.formationHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `reset clears result but keeps cumulative stats`() {
        val h = host()
        form(h, 10, 45)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.state.formationWidth)
        assertEquals(0, h.state.formationHeight)
        assertFalse(h.state.needTrim)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(10, h.stats.countTotal)
        assertEquals(45, h.stats.angleTotal)
    }

    @Test
    fun `下标为负按零起算偏移`() {
        val h = host()
        form(h, 2, 90)
        assertEquals(0, h.offsetXAt(-1))
        assertEquals(0, h.offsetYAt(-1))
    }

    @Test
    fun `阵宽恰满二百四十不触发减雁`() {
        val h = host()
        form(h, 16, 0)
        assertEquals(240, h.state.formationWidth)
        assertFalse(h.state.needTrim)
        assertEquals(FormStage.Ready, h.stage)
    }
}
