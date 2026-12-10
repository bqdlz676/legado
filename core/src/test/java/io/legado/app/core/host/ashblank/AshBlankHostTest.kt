package io.legado.app.core.host.ashblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种输入各返回确定对象，字段有限、孔数非负；
 * 另覆盖正常档、等值边界、幂等、统计空态与连续兜底稳定性。
 */
class AshBlankHostTest {

    @Test
    fun `空容积回退安全缺省且对象非空`() {
        val host = AshBlankHost()
        val snap = host.resolve(0.0, 2.0, 3.0)
        assertNotNull(snap)
        assertEquals(AshBlankKind.EMPTY_VOLUME, snap.kind)
        assertEquals(AshBlankError.FALLBACK_VOLUME, snap.errorCode)
        assertEquals(AshBlankConst.VOLUME_SAFE, snap.volume, 1.0e-12)
    }

    @Test
    fun `零孔保留炉体尺度并记零孔`() {
        val host = AshBlankHost()
        val snap = host.resolve(500.0, 2.0, 0.0)
        assertEquals(AshBlankKind.ZERO_HOLES, snap.kind)
        assertEquals(0, snap.holeCount)
        assertEquals(500.0, snap.volume, 1.0e-12)
    }

    @Test
    fun `负孔数回退单孔缺省`() {
        val host = AshBlankHost()
        val snap = host.resolve(500.0, 2.0, -4.0)
        assertEquals(AshBlankKind.NEGATIVE_HOLES, snap.kind)
        assertEquals(AshBlankConst.HOLES_SAFE, snap.holeCount)
    }

    @Test
    fun `全 NaN 三项均回安全缺省`() {
        val host = AshBlankHost()
        val snap = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(AshBlankKind.ALL_NAN, snap.kind)
        assertEquals(AshBlankError.FALLBACK_NAN, snap.errorCode)
        assertEquals(AshBlankConst.VOLUME_SAFE, snap.volume, 1.0e-12)
        assertEquals(AshBlankConst.DIA_SAFE, snap.holeDiameter, 1.0e-12)
        assertEquals(AshBlankConst.HOLES_SAFE, snap.holeCount)
    }

    @Test
    fun `极巨度量钳到安全大尺度`() {
        val host = AshBlankHost()
        val snap = host.resolve(1.0e301, 2.0, 3.0)
        assertEquals(AshBlankKind.HUGE, snap.kind)
        assertTrue(snap.volume <= AshBlankConst.HUGE_CLAMP)
        assertTrue(snap.volume.isFinite())
    }

    @Test
    fun `极微度量抬到最小有限下限`() {
        val host = AshBlankHost()
        val snap = host.resolve(1.0e-301, 2.0, 3.0)
        assertEquals(AshBlankKind.TINY, snap.kind)
        assertTrue(snap.volume >= AshBlankConst.TINY_FLOOR)
        assertTrue(snap.volume.isFinite())
    }

    @Test
    fun `正常输入走正常档不兜底`() {
        val host = AshBlankHost()
        val snap = host.resolve(800.0, 3.0, 5.0)
        assertEquals(AshBlankKind.NORMAL, snap.kind)
        assertEquals(AshBlankError.OK, snap.errorCode)
        assertEquals(5, snap.holeCount)
    }

    @Test
    fun `六类边界错误码与分类一一对应`() {
        val host = AshBlankHost()
        val cases = listOf(
            Triple(0.0, 2.0, 3.0) to AshBlankKind.EMPTY_VOLUME,
            Triple(500.0, 2.0, 0.0) to AshBlankKind.ZERO_HOLES,
            Triple(500.0, 2.0, -1.0) to AshBlankKind.NEGATIVE_HOLES,
            Triple(Double.NaN, 1.0, 1.0) to AshBlankKind.ALL_NAN,
            Triple(1.0e301, 1.0, 1.0) to AshBlankKind.HUGE,
            Triple(1.0e-301, 1.0, 1.0) to AshBlankKind.TINY
        )
        for ((inputs, expected) in cases) {
            val snap = host.resolve(inputs.first, inputs.second, inputs.third)
            assertEquals(expected, snap.kind)
        }
    }

    @Test
    fun `快照所有数值字段均有限`() {
        val host = AshBlankHost()
        val snap = host.resolve(Double.POSITIVE_INFINITY, Double.NaN, -2.0)
        assertTrue(snap.volume.isFinite())
        assertTrue(snap.holeDiameter.isFinite())
        assertTrue(snap.holeCount >= 0)
    }

    @Test
    fun `相同输入两次快照一致幂等`() {
        val host = AshBlankHost()
        val first = host.resolve(1.0e301, 2.0, -3.0)
        val second = host.resolve(1.0e301, 2.0, -3.0)
        assertEquals(first, second)
    }

    @Test
    fun `小数孔数收敛为非负整数`() {
        val host = AshBlankHost()
        val snap = host.resolve(300.0, 1.5, 3.7)
        assertEquals(3, snap.holeCount)
    }

    @Test
    fun `负孔径归入空容积兜底`() {
        val host = AshBlankHost()
        val snap = host.resolve(300.0, -1.0, 2.0)
        assertEquals(AshBlankKind.EMPTY_VOLUME, snap.kind)
        assertTrue(snap.holeDiameter > 0.0)
    }

    @Test
    fun `正无穷度量归入极巨档`() {
        val host = AshBlankHost()
        val snap = host.resolve(Double.POSITIVE_INFINITY, 2.0, 2.0)
        assertEquals(AshBlankKind.HUGE, snap.kind)
        assertTrue(snap.volume.isFinite())
    }

    @Test
    fun `统计按分类档累计`() {
        val host = AshBlankHost()
        host.resolve(0.0, 2.0, 3.0)
        host.resolve(500.0, 2.0, 0.0)
        host.resolve(800.0, 3.0, 5.0)
        val stats = host.snapshot()
        assertEquals(3L, stats.totalCalls)
        assertEquals(1L, stats.normalCalls)
        assertEquals(2L, stats.fallbackCalls)
        assertEquals(1L, stats.countOf(AshBlankKind.EMPTY_VOLUME))
        assertEquals(1L, stats.countOf(AshBlankKind.ZERO_HOLES))
        assertTrue(stats.fallbackRate() > 0.0)
    }

    @Test
    fun `空态统计全部归零`() {
        val fresh = AshBlankHost().snapshot()
        assertEquals(0L, fresh.totalCalls)
        assertEquals(0L, fresh.fallbackCalls)
        assertEquals(0.0, fresh.fallbackRate(), 1.0e-12)
    }

    @Test
    fun `连续多轮兜底调用不崩溃且字段稳定`() {
        val host = AshBlankHost()
        repeat(20) { index ->
            val volume = if (index % 2 == 0) 0.0 else 1.0e301
            val snap = host.resolve(volume, Double.NaN, -index.toDouble())
            assertTrue(snap.volume.isFinite())
            assertTrue(snap.holeCount >= 0)
            assertTrue(snap.note.isNotEmpty())
        }
        assertEquals(20L, host.snapshot().totalCalls)
    }

    @Test
    fun `Input 重载与标量入口同口径`() {
        val snap = AshBlankHost().resolve(AshBlankInput(800.0, 3.0, 5.0))
        assertEquals(AshBlankKind.NORMAL, snap.kind)
        assertEquals(5, snap.holeCount)
    }

    @Test
    fun `批量兜底保留入参顺序与分类`() {
        val host = AshBlankHost()
        val snaps = host.resolveBatch(
            listOf(AshBlankInput(0.0, 2.0, 3.0), AshBlankInput(800.0, 3.0, 5.0))
        )
        assertEquals(2, snaps.size)
        assertEquals(AshBlankKind.EMPTY_VOLUME, snaps[0].kind)
        assertEquals(AshBlankKind.NORMAL, snaps[1].kind)
    }

    @Test
    fun `reset 后累计计数回到空台账`() {
        val host = AshBlankHost()
        host.resolve(0.0, 2.0, 3.0)
        host.reset()
        val fresh = host.snapshot()
        assertEquals(0L, fresh.totalCalls)
        assertEquals(0L, fresh.fallbackCalls)
    }

    @Test
    fun `统计按错误码与恢复力度分栏`() {
        val host = AshBlankHost()
        host.resolve(0.0, 2.0, 3.0)
        val stats = host.snapshot()
        assertEquals(1L, stats.countOf(AshBlankError.FALLBACK_VOLUME))
        assertEquals(1L, stats.countOf(RecoveryLevel.REPLACED))
    }

    @Test
    fun `兜底平均容积与全兜底判定`() {
        val host = AshBlankHost()
        host.resolve(0.0, 2.0, 3.0)
        val stats = host.snapshot()
        assertEquals(1.0, stats.averageFallbackVolume(), 1.0e-12)
        assertTrue(stats.allFallback())
        host.resolve(800.0, 3.0, 5.0)
        assertFalse(host.snapshot().allFallback())
        assertEquals(0.0, AshBlankStats().averageFallbackVolume(), 1.0e-12)
    }

    /** 兜底触发率：两条兜底、一条正常，占 2/3；未出现档位计数为 0 */
    @Test
    fun `fallbackRateAndMissingKindCount`() {
        val host = AshBlankHost()
        host.resolve(0.0, 2.0, 3.0)
        host.resolve(500.0, 2.0, 0.0)
        host.resolve(800.0, 3.0, 5.0)
        val stats = host.snapshot()
        assertEquals(2.0 / 3.0, stats.fallbackRate(), 1.0e-9)
        assertEquals(0L, stats.countOf(AshBlankKind.TINY))
    }

    /** NaN 孔数：连同全 NaN 档回退单孔缺省，孔数非负 */
    @Test
    fun `nanHolesFallbackToSafeCount`() {
        val snap = AshBlankHost().resolve(300.0, 1.5, Double.NaN)
        assertEquals(AshBlankKind.ALL_NAN, snap.kind)
        assertEquals(AshBlankConst.HOLES_SAFE, snap.holeCount)
    }
}
