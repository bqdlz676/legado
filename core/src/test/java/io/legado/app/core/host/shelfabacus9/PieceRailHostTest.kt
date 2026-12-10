package io.legado.app.core.host.shelfabacus9

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * shelfabacus9 算筹轨距状态机纯 JVM 单测。
 *
 * 判据回源 W618 §A：rail [0,16]、bead [0,24]；
 * piece(bead) = bead/16.0（bead<=12），否则 0.75 + (bead-12)/12.0*0.25；
 * score = round(5000.0*rail/16.0 + 5000.0*piece(bead))。
 * 断言按字段全等比对，改坏即红。
 */
class PieceRailHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `ar9 empty state score zero and keys`() {
        val host = PieceRailHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("railMilli", "beadPieceMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // Fit 正常路径：基准 (8,12)=6250，无钳制，success +1。
    @Test
    fun `ar9 fit normal baseline eight twelve six two five zero`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(8, 12))
        assertEquals(8, host.state().rail)
        assertEquals(12, host.state().bead)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["railClampCount"])
        assertEquals(0, host.statsSnapshot()["beadClampCount"])
        assertEquals(6250.0, host.score(), 1e-6)
        assertEquals(6250, host.snapshot()["scoreMilli"])
    }

    // ShiftRail 正常路径：轨距加增量。
    @Test
    fun `ar9 shift rail normal increases rail`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(10, 6))
        host.dispatch(PieceRailEvent.ShiftRail(4))
        assertEquals(14, host.state().rail)
        assertEquals(6, host.state().bead)
    }

    // ShiftBead 正常路径：珠位加增量。
    @Test
    fun `ar9 shift bead normal increases bead`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(10, 6))
        host.dispatch(PieceRailEvent.ShiftBead(4))
        assertEquals(10, host.state().rail)
        assertEquals(10, host.state().bead)
    }

    // 钳制上界：rail 钳 16、bead 钳 24，各计一次钳制。
    @Test
    fun `ar9 clamp upper bounds`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.ShiftRail(200))
        host.dispatch(PieceRailEvent.ShiftBead(200))
        assertEquals(16, host.state().rail)
        assertEquals(24, host.state().bead)
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0。
    @Test
    fun `ar9 clamp lower bounds`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(16, 24))
        host.dispatch(PieceRailEvent.ShiftRail(-200))
        host.dispatch(PieceRailEvent.ShiftBead(-200))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 幂等：空态 ShiftRail(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `ar9 idempotent zero delta shift rail`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.ShiftRail(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准满值：(16,24)=10000，三个毫值均为 10000。
    @Test
    fun `ar9 baseline max sixteen twenty four ten thousand`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(16, 24))
        assertEquals(10000, host.snapshot()["railMilli"])
        assertEquals(10000, host.snapshot()["beadPieceMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准珠位第二段：(8,18)=6875，piece=0.875，beadPieceMilli=8750。
    @Test
    fun `ar9 baseline bead second segment eight eighteen six eight seven five`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(8, 18))
        assertEquals(6875, host.snapshot()["scoreMilli"])
        assertEquals(8750, host.snapshot()["beadPieceMilli"])
    }

    // 基准零值：(0,0)=0；空态 Fit(0,0) 无钳制算幂等。
    @Test
    fun `ar9 baseline zero zero`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准：(16,0)=5000，珠位毫值 0。
    @Test
    fun `ar9 baseline sixteen zero five thousand`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(16, 0))
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["beadPieceMilli"])
    }

    // 基准：(12,12)=7500，railMilli=7500。
    @Test
    fun `ar9 baseline twelve twelve seven five zero zero`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(12, 12))
        assertEquals(7500, host.snapshot()["scoreMilli"])
        assertEquals(7500, host.snapshot()["railMilli"])
    }

    // 快照毫值逐条：(8,12) railMilli 5000、beadPieceMilli 7500、scoreMilli 6250。
    @Test
    fun `ar9 snapshot milli values eight twelve`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(8, 12))
        assertEquals(5000, host.snapshot()["railMilli"])
        assertEquals(7500, host.snapshot()["beadPieceMilli"])
        assertEquals(6250, host.snapshot()["scoreMilli"])
    }

    // Fit 负入参钳到下界：不拒绝、不抛异常，两字段各计一次钳制。
    @Test
    fun `ar9 fit negative clamped to lower bound`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(-5, -5))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["railClampCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：8/4 → ShiftRail8 → ShiftBead8 = 16/12，score 8750。
    @Test
    fun `ar9 multi event final state and score`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(8, 4))
        host.dispatch(PieceRailEvent.ShiftRail(8))
        host.dispatch(PieceRailEvent.ShiftBead(8))
        assertEquals(16, host.state().rail)
        assertEquals(12, host.state().bead)
        assertEquals(8750, host.snapshot()["scoreMilli"])
        assertEquals(7500, host.snapshot()["beadPieceMilli"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ar9 invariant event total equals breakdown`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(12, 8))
        host.dispatch(PieceRailEvent.ShiftRail(0))
        host.dispatch(PieceRailEvent.Fit(-1, 5))
        host.dispatch(PieceRailEvent.ShiftBead(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零。
    @Test
    fun `ar9 reset restores empty`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Fit(16, 24))
        host.dispatch(PieceRailEvent.Reset)
        assertEquals(PieceRailModel(0, 0), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `ar9 reset on empty is idempotent`() {
        val host = PieceRailHost()
        host.dispatch(PieceRailEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
