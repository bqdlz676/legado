package io.legado.app.core.host.ancestralhallstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 昭穆班位落阶纯 JVM 单测：边界值归属逐条钉死，改坏归属即变红。
 * 覆盖正常、边界（0/1/2/3/4/极大/NaN）、非法入参、幂等、外延空态、昭穆分账。
 */
class AncestralhallstepHostTest {

    private fun host() = AncestralhallstepHost()

    private fun assign(h: AncestralhallstepHost, distance: Double) {
        h.dispatch(StepEvent.Assign(distance = distance, nowMs = 0L))
    }

    @Test
    fun `initial state unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepRank.UNASSIGNED, h.state.rank)
        assertEquals(-1, h.state.rankIndex)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `distance zero falls to tai zu`() {
        val h = host()
        assign(h, 0.0)
        assertTrue(h.state.resolved)
        assertEquals(StepRank.TAI_ZU, h.state.rank)
        assertEquals(0, h.state.rankIndex)
        assertFalse(h.state.extended)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(1, h.stats.taiZuCount)
    }

    @Test
    fun `boundary one point zero belongs to zhao yi`() {
        val h = host()
        assign(h, 1.0)
        assertEquals(StepRank.ZHAO_YI, h.state.rank)
        assertEquals(1, h.state.rankIndex)
        assertTrue(h.state.boundaryNote.contains("1.0"))
    }

    @Test
    fun `boundary two point zero belongs to mu yi`() {
        val h = host()
        assign(h, 2.0)
        assertEquals(StepRank.MU_YI, h.state.rank)
        assertEquals(2, h.state.rankIndex)
        assertTrue(h.state.boundaryNote.contains("2.0"))
    }

    @Test
    fun `boundary three point zero belongs to zhao er`() {
        val h = host()
        assign(h, 3.0)
        assertEquals(StepRank.ZHAO_ER, h.state.rank)
        assertEquals(3, h.state.rankIndex)
        assertTrue(h.state.boundaryNote.contains("3.0"))
    }

    @Test
    fun `boundary four point zero belongs to mu er`() {
        val h = host()
        assign(h, 4.0)
        assertEquals(StepRank.MU_ER, h.state.rank)
        assertEquals(4, h.state.rankIndex)
        assertFalse(h.state.extended)
        assertTrue(h.state.boundaryNote.contains("4.0"))
    }

    @Test
    fun `half step one falls zhao yi`() {
        val h = host()
        assign(h, 0.5)
        assertEquals(StepRank.ZHAO_YI, h.state.rank)
    }

    @Test
    fun `half step two falls mu yi`() {
        val h = host()
        assign(h, 1.5)
        assertEquals(StepRank.MU_YI, h.state.rank)
    }

    @Test
    fun `half step three falls zhao er`() {
        val h = host()
        assign(h, 2.5)
        assertEquals(StepRank.ZHAO_ER, h.state.rank)
    }

    @Test
    fun `half step four falls mu er`() {
        val h = host()
        assign(h, 3.5)
        assertEquals(StepRank.MU_ER, h.state.rank)
    }

    @Test
    fun `beyond outer limit extends to mu er`() {
        val h = host()
        assign(h, 4.5)
        assertEquals(StepRank.MU_ER, h.state.rank)
        assertTrue(h.state.extended)
        assertEquals(StepReason.OUTER, h.state.reason)
        assertEquals(StepStage.Outer, h.stage)
        assertEquals(1, h.stats.outerCount)
    }

    @Test
    fun `huge distance still degrades to outer mu er`() {
        val h = host()
        assign(h, 9999.0)
        assertTrue(h.state.extended)
        assertEquals(StepRank.MU_ER, h.state.rank)
        assertEquals(StepMark.OUTER, h.lastMark)
    }

    @Test
    fun `negative distance fails without throwing`() {
        val h = host()
        assign(h, -1.0)
        assertEquals(StepRank.UNASSIGNED, h.state.rank)
        assertEquals(StepMark.NEGATIVE, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `nan distance returns invalid not exception`() {
        val h = host()
        assign(h, Double.NaN)
        assertEquals(StepMark.NAN_INPUT, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `infinite distance returns invalid`() {
        val h = host()
        assign(h, Double.POSITIVE_INFINITY)
        assertEquals(StepMark.INF_INPUT, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `repeated assign is idempotent on conclusion`() {
        val h = host()
        assign(h, 2.0)
        val first = h.state
        assign(h, 2.0)
        assertEquals(first, h.state)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        assign(h, 1.0)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `reset restores ready mark empty hint and unassigned rank`() {
        val h = host()
        assign(h, 2.0)
        h.dispatch(StepEvent.Reset)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
        assertEquals(StepRank.UNASSIGNED, h.state.rank)
        assertEquals(-1, h.state.rankIndex)
        assertFalse(h.state.extended)
    }

    @Test
    fun `within five rejects nan and infinity`() {
        val h = host()
        assertFalse(h.isWithinFive(Double.NaN))
        assertFalse(h.isWithinFive(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `zhao and mu counts split by side`() {
        val h = host()
        assign(h, 1.0)
        assign(h, 2.0)
        assign(h, 3.0)
        assign(h, 4.0)
        assertEquals(2, h.stats.zhaoCount)
        assertEquals(2, h.stats.muCount)
        assertEquals(1, h.stats.zhaoYiCount)
        assertEquals(1, h.stats.muYiCount)
        assertEquals(1, h.stats.zhaoErCount)
        assertEquals(1, h.stats.muErCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        assign(h, 1.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["outerCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["zhaoCount"])
        assertEquals(0, snap["muCount"])
    }

    @Test
    fun `boundary table lists five ranks in order`() {
        val h = host()
        val table = h.boundaryTable()
        assertEquals(5, table.size)
        assertEquals(StepRank.TAI_ZU, table[0])
        assertEquals(StepRank.MU_ER, table[4])
    }

    @Test
    fun `within five guard matches bounded distances`() {
        val h = host()
        assertTrue(h.isWithinFive(4.0))
        assertTrue(h.isWithinFive(0.0))
        assertFalse(h.isWithinFive(4.5))
        assertFalse(h.isWithinFive(-1.0))
    }

    @Test
    fun `unassigned note marks invalid input`() {
        val h = host()
        assign(h, -0.5)
        assertEquals("入参非法：未序", h.state.boundaryNote)
    }

    @Test
    fun `rank contains matches closed-open intervals`() {
        assertTrue(StepRank.TAI_ZU.contains(0.0))
        assertFalse(StepRank.TAI_ZU.contains(0.5))
        assertTrue(StepRank.ZHAO_YI.contains(1.0))
        assertTrue(StepRank.ZHAO_YI.contains(0.5))
        assertFalse(StepRank.ZHAO_YI.contains(0.0))
        assertTrue(StepRank.MU_ER.contains(4.0))
        assertTrue(StepRank.MU_ER.contains(3.5))
        assertFalse(StepRank.UNASSIGNED.contains(0.0))
    }

    @Test
    fun `rank side flags and hint keys`() {
        assertTrue(StepRank.ZHAO_YI.isZhao)
        assertFalse(StepRank.ZHAO_YI.isMu)
        assertTrue(StepRank.MU_YI.isMu)
        assertFalse(StepRank.TAI_ZU.isZhao)
        assertFalse(StepRank.TAI_ZU.isMu)

        val h = host()
        assign(h, 1.0)
        assertEquals("", h.lastHint)
        assertEquals("昭", h.state.sideLabel)
        assertEquals("ancestralhallstep-ready", h.state.messageKey)
        assertEquals("ancestralhallstep-advice-none", h.state.adviceKey)

        val outer = host()
        assign(outer, 4.5)
        assertEquals("ancestralhallstep-outer", outer.lastHint)

        val bad = host()
        assign(bad, -1.0)
        assertEquals("ancestralhallstep-negative-distance", bad.lastHint)
        assertEquals("ancestralhallstep-advice-check-distance", bad.state.adviceKey)
    }
}
