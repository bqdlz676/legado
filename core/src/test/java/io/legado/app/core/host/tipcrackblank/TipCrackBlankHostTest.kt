package io.legado.app.core.host.tipcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试：覆盖空梭身/零膛径/负梭长/全 NaN/极巨/极微六类，
 * 外加幂等、区间收口、空态与复位；所有分支断言确定对象，不允许 null。
 */
class TipCrackBlankHostTest {

    private val host = TipCrackBlankHost()
    private val nowMs = 1_700_000_000_000L

    @Test
    fun `空梭身补全标准默认形制`() {
        val state = host.resolve(BlankRequest(BlankKind.EMPTY_BODY, Double.NaN, Double.NaN, Double.NaN), nowMs)
        assertTrue(state is TipCrackBlankState.Degraded)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(100.0, r.repairedLengthMm, 1e-9)
        assertEquals(20.0, r.repairedWidthMm, 1e-9)
        assertEquals(8.0, r.repairedBoreMm, 1e-9)
        assertEquals(BlankCode.REPAIRED_DEFAULT, r.code)
    }

    @Test
    fun `零膛径抬到最小膛径下限`() {
        val state = host.resolve(BlankRequest(BlankKind.ZERO_BORE, 120.0, 22.0, 0.0), nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(3.0, r.repairedBoreMm, 1e-9)
        assertEquals(BlankCode.REPAIRED_CLAMP_LOW, r.code)
    }

    @Test
    fun `负梭长取绝对值后钳制到长度下限`() {
        val state = host.resolve(BlankRequest(BlankKind.NEG_LENGTH, -10.0, 22.0, 8.0), nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(60.0, r.repairedLengthMm, 1e-9)
        assertEquals(BlankCode.REPAIRED_ABS, r.code)
    }

    @Test
    fun `参数全 NaN 进 Failed 且仍带确定默认对象`() {
        val state = host.resolve(BlankRequest(BlankKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN), nowMs)
        assertTrue(state is TipCrackBlankState.Failed)
        val failed = state as TipCrackBlankState.Failed
        assertEquals(BlankCode.FAILED_NAN, failed.code)
        assertNotNull(failed.resolution)
        assertEquals(100.0, failed.resolution.repairedLengthMm, 1e-9)
    }

    @Test
    fun `极巨尺寸压到各维上限`() {
        val state = host.resolve(BlankRequest(BlankKind.HUGE, 300.0, 50.0, 25.0), nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(220.0, r.repairedLengthMm, 1e-9)
        assertEquals(40.0, r.repairedWidthMm, 1e-9)
        assertEquals(22.0, r.repairedBoreMm, 1e-9)
        assertEquals(BlankCode.REPAIRED_CLAMP_HIGH, r.code)
    }

    @Test
    fun `极微尺寸抬到各维下限`() {
        val state = host.resolve(BlankRequest(BlankKind.TINY, 30.0, 5.0, 1.0), nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(60.0, r.repairedLengthMm, 1e-9)
        assertEquals(12.0, r.repairedWidthMm, 1e-9)
        assertEquals(3.0, r.repairedBoreMm, 1e-9)
        assertEquals(BlankCode.REPAIRED_CLAMP_LOW, r.code)
    }

    @Test
    fun `六种情形解析结果均为非空确定对象`() {
        val kinds = listOf(
            BlankKind.EMPTY_BODY,
            BlankKind.ZERO_BORE,
            BlankKind.NEG_LENGTH,
            BlankKind.ALL_NAN,
            BlankKind.HUGE,
            BlankKind.TINY
        )
        for (kind in kinds) {
            val state = host.resolve(BlankRequest(kind, 120.0, 22.0, 8.0), nowMs)
            val resolution = when (state) {
                is TipCrackBlankState.Ready -> state.resolution
                is TipCrackBlankState.Degraded -> state.resolution
                is TipCrackBlankState.Failed -> state.resolution
                is TipCrackBlankState.Empty -> null
            }
            assertNotNull(resolution)
        }
    }

    @Test
    fun `修复后尺寸全部落在合法区间内`() {
        val state = host.resolve(BlankRequest(BlankKind.TINY, 1.0, -4.0, 0.2), nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertTrue(r.repairedLengthMm in 60.0..220.0)
        assertTrue(r.repairedWidthMm in 12.0..40.0)
        assertTrue(r.repairedBoreMm in 3.0..22.0)
    }

    @Test
    fun `合法入参经 resolveRaw 走 Ready`() {
        val state = host.resolveRaw(120.0, 22.0, 10.0, nowMs)
        assertTrue(state is TipCrackBlankState.Ready)
        assertEquals(BlankCode.OK, (state as TipCrackBlankState.Ready).resolution.code)
    }

    @Test
    fun `resolveRaw 全 NaN 推断为 ALL_NAN 兜底`() {
        val state = host.resolveRaw(Double.NaN, Double.NaN, Double.NaN, nowMs)
        assertTrue(state is TipCrackBlankState.Failed)
        assertEquals(BlankKind.ALL_NAN, (state as TipCrackBlankState.Failed).resolution.kind)
    }

    @Test
    fun `resolveRaw 负长推断为 NEG_LENGTH`() {
        val state = host.resolveRaw(-20.0, 22.0, 8.0, nowMs)
        val r = (state as TipCrackBlankState.Degraded).resolution
        assertEquals(BlankKind.NEG_LENGTH, r.kind)
    }

    @Test
    fun `恰好上限尺寸不触发极巨兜底`() {
        val state = host.resolveRaw(220.0, 40.0, 22.0, nowMs)
        assertTrue(state is TipCrackBlankState.Ready)
    }

    @Test
    fun `同一请求重复解析幂等一致`() {
        val request = BlankRequest(BlankKind.HUGE, 300.0, 50.0, 25.0)
        val first = host.resolve(request, nowMs)
        val second = host.resolve(request, nowMs)
        assertEquals(first, second)
    }

    @Test
    fun `统计空态基线全零`() {
        val fresh = TipCrackBlankHost()
        val stats = fresh.snapshot()
        assertEquals(0, stats.callCount)
        assertEquals(0, stats.repairedCount)
        assertEquals(0, stats.failedCount)
    }

    @Test
    fun `失败调用计入 failedCount 且带情形标签`() {
        host.resolveRaw(Double.NaN, Double.NaN, Double.NaN, nowMs)
        val stats = host.snapshot()
        assertEquals(1, stats.failedCount)
        assertEquals("ALL_NAN", stats.lastKind)
    }

    @Test
    fun `复位后回到 Empty 且计数清空`() {
        host.resolveRaw(120.0, 22.0, 10.0, nowMs)
        host.reset(nowMs + 1L)
        assertTrue(host.lastState is TipCrackBlankState.Empty)
        assertEquals(0, host.snapshot().callCount)
    }

    // 主路径：长 60、宽 12、膛 3 压下限等号，不属极微，合法收口 Ready。
    @Test
    fun `lower bound equal dimensions valid ready`() {
        val state = host.resolveRaw(60.0, 12.0, 3.0, nowMs)
        assertTrue(state is TipCrackBlankState.Ready)
    }

    // 边界：时刻 0L 等号为非负下限，合法落账，快照时刻落零。
    @Test
    fun `zero now ms accepted lower bound`() {
        val h = TipCrackBlankHost()
        h.resolveRaw(120.0, 22.0, 10.0, 0L)
        assertEquals(0L, h.snapshot().lastUpdateMs)
    }
}
