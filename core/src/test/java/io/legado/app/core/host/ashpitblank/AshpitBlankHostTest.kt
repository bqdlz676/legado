package io.legado.app.core.host.ashpitblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试口径：JUnit4；六类兜底逐一覆盖，外加正常态、幂等、空态、分账统计。
// 每条用例都断言兜底对象存在且字段确定，不允许 null 与异常逃逸。

class AshpitBlankHostTest {

    private fun newHost() = AshpitBlankHost()

    private fun resolve(host: AshpitBlankHost, spec: AshpitBlankSpec): AshpitBlankFallback {
        val state = host.dispatch(AshpitBlankEvent.Resolve(spec))
        assertTrue(state is AshpitBlankState.Resolved)
        return (state as AshpitBlankState.Resolved).fallback
    }

    @Test
    fun `正常入参归 VALID 且原值保留`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        assertEquals(BlankKind.VALID, fallback.kind)
        assertEquals(2.0, fallback.diameterM, 1e-12)
        assertEquals(4.0, fallback.heightM, 1e-12)
        assertEquals(10.0, fallback.chargeTons, 1e-12)
    }

    @Test
    fun `三项全零归空窑体并替换默认值`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(0.0, 0.0, 0.0))
        assertEquals(BlankKind.EMPTY_BODY, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
        assertEquals(AshpitBlankConst.DEFAULT_HEIGHT_M, fallback.heightM, 1e-12)
        // 装料量程下限 0.0，零装料落在量程内判可用不替换（Host:152-155；Model:105），chargeTons 保留 0.0。
        assertEquals(0.0, fallback.chargeTons, 1e-12)
    }

    @Test
    fun `零窑径归 ZERO_DIAMETER`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(0.0, 4.0, 10.0))
        assertEquals(BlankKind.ZERO_DIAMETER, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
    }

    @Test
    fun `负窑高归 NEGATIVE_HEIGHT`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(2.0, -3.0, 10.0))
        assertEquals(BlankKind.NEGATIVE_HEIGHT, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_HEIGHT_M, fallback.heightM, 1e-12)
    }

    @Test
    fun `三项全 NaN 归 ALL_NAN`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
        assertEquals(AshpitBlankConst.DEFAULT_HEIGHT_M, fallback.heightM, 1e-12)
        assertEquals(AshpitBlankConst.DEFAULT_CHARGE_TONS, fallback.chargeTons, 1e-12)
    }

    @Test
    fun `窑径极巨归 OVERSIZED`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(AshpitBlankConst.MAX_DIAMETER_M + 1.0, 4.0, 10.0)
        )
        assertEquals(BlankKind.OVERSIZED, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
    }

    @Test
    fun `窑高极巨归 OVERSIZED`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(2.0, AshpitBlankConst.MAX_HEIGHT_M + 1.0, 10.0)
        )
        assertEquals(BlankKind.OVERSIZED, fallback.kind)
    }

    @Test
    fun `装料极巨归 OVERSIZED`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(2.0, 4.0, AshpitBlankConst.MAX_CHARGE_TONS + 1.0)
        )
        assertEquals(BlankKind.OVERSIZED, fallback.kind)
    }

    @Test
    fun `窑径极微归 UNDERSIZED`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(AshpitBlankConst.MIN_DIAMETER_M / 2.0, 4.0, 10.0)
        )
        assertEquals(BlankKind.UNDERSIZED, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
    }

    @Test
    fun `零窑高归 UNDERSIZED`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(2.0, 0.0, 10.0))
        assertEquals(BlankKind.UNDERSIZED, fallback.kind)
    }

    @Test
    fun `装料负值归 UNDERSIZED`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(2.0, 4.0, -2.0))
        assertEquals(BlankKind.UNDERSIZED, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_CHARGE_TONS, fallback.chargeTons, 1e-12)
    }

    @Test
    fun `单项窑径 NaN 归零窑径并给默认口径`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(Double.NaN, 4.0, 10.0))
        assertEquals(BlankKind.ZERO_DIAMETER, fallback.kind)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, fallback.diameterM, 1e-12)
    }

    @Test
    fun `兜底对象字段全部确定不为空`() {
        val host = newHost()
        val fallback = resolve(
            host,
            AshpitBlankSpec(Double.NaN, -1.0, Double.NaN)
        )
        assertTrue(fallback.diameterM.isFinite())
        assertTrue(fallback.heightM.isFinite())
        assertTrue(fallback.chargeTons.isFinite())
    }

    @Test
    fun `同一规格重复兜底结果一致（幂等）`() {
        val host = newHost()
        val first = resolve(host, AshpitBlankSpec(0.0, -2.0, 3.0))
        val second = resolve(host, AshpitBlankSpec(0.0, -2.0, 3.0))
        assertEquals(first.kind, second.kind)
        assertEquals(first.diameterM, second.diameterM, 1e-12)
        assertEquals(first.heightM, second.heightM, 1e-12)
        assertEquals(first.chargeTons, second.chargeTons, 1e-12)
    }

    @Test
    fun `复位后回到 Idle 空态`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        val state = host.dispatch(AshpitBlankEvent.Reset)
        assertTrue(state is AshpitBlankState.Idle)
    }

    @Test
    fun `命中类别按类分账`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        resolve(host, AshpitBlankSpec(0.0, 0.0, 0.0))
        resolve(host, AshpitBlankSpec(0.0, 4.0, 10.0))
        resolve(host, AshpitBlankSpec(2.0, -3.0, 10.0))
        resolve(host, AshpitBlankSpec(Double.NaN, Double.NaN, Double.NaN))
        resolve(host, AshpitBlankSpec(99.0, 4.0, 10.0))
        resolve(host, AshpitBlankSpec(0.05, 4.0, 10.0))
        val snap = host.snapshot()
        assertEquals(7, snap.resolvedCount)
        assertEquals(1, snap.validCount)
        assertEquals(1, snap.emptyBodyCount)
        assertEquals(1, snap.zeroDiameterCount)
        assertEquals(1, snap.negativeHeightCount)
        assertEquals(1, snap.allNanCount)
        assertEquals(1, snap.oversizedCount)
        assertEquals(1, snap.undersizedCount)
    }

    @Test
    fun `空窑体严重度为严重且三项字段全部留痕修复`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(0.0, 0.0, 0.0))
        assertEquals(Severity.SEVERE, fallback.severity)
        // 仅窑径、窑高低于 0.1 被替换；装料零值在量程内不替换，故 repairedCount=2（Host:138-156）。
        assertEquals(2, fallback.repairedCount)
        assertEquals(2, fallback.repairs.size)
    }

    @Test
    fun `正常入参严重度为正常且无字段被替换`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        assertEquals(Severity.NORMAL, fallback.severity)
        assertEquals(0, fallback.repairedCount)
    }

    @Test
    fun `零窑径严重度为告警且窑径字段留痕`() {
        val host = newHost()
        val fallback = resolve(host, AshpitBlankSpec(0.0, 4.0, 10.0))
        assertEquals(Severity.WARNING, fallback.severity)
        val diameterRepair = fallback.repairs.first { it.field == AshpitBlankConst.FIELD_DIAMETER }
        assertTrue(diameterRepair.repaired)
        assertEquals(AshpitBlankConst.DEFAULT_DIAMETER_M, diameterRepair.after, 1e-12)
    }

    @Test
    fun `复位后快照回到全零空态`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        host.dispatch(AshpitBlankEvent.Reset)
        assertEquals(AshpitBlankStats.Empty, host.snapshot())
    }

    @Test
    fun `state 生命周期初始空闲兜底后已复位后空闲`() {
        val host = newHost()
        assertTrue(host.state() is AshpitBlankState.Idle)
        resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        assertTrue(host.state() is AshpitBlankState.Resolved)
        host.dispatch(AshpitBlankEvent.Reset)
        assertTrue(host.state() is AshpitBlankState.Idle)
    }

    @Test
    fun `严重度按提示告警严重分账`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(2.0, 4.0, 10.0))
        resolve(host, AshpitBlankSpec(0.0, 0.0, 0.0))
        resolve(host, AshpitBlankSpec(0.0, 4.0, 10.0))
        val snap = host.snapshot()
        assertEquals(1, snap.severeCount)
        assertEquals(1, snap.warningCount)
        assertEquals(0, snap.noticeCount)
    }

    /** 极巨与极微同属提示档，两笔各计一条 notice */
    @Test
    fun `oversizedAndUndersizedTallyNotice`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(99.0, 4.0, 10.0))
        resolve(host, AshpitBlankSpec(0.05, 4.0, 10.0))
        val snap = host.snapshot()
        assertEquals(2, snap.noticeCount)
        assertEquals(0, snap.warningCount)
        assertEquals(0, snap.severeCount)
    }

    /** 空窑体仅窑径、窑高两字段被替换，修复字段总数落账为 2 */
    @Test
    fun `repairedFieldCountTalliesReplacedFields`() {
        val host = newHost()
        resolve(host, AshpitBlankSpec(0.0, 0.0, 0.0))
        assertEquals(2, host.snapshot().repairedFieldCount)
    }
}
