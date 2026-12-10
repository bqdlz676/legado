package io.legado.app.core.host.tuningpegblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种异常输入各归确定类别，安全值收拢出界，全程不抛异常、不留 null。
 * 归类顺序见主机注释：全 NaN 优先，其次空琴体 / 零琴长 / 负板厚，再判极巨、极微。
 */
class TuningpegBlankHostTest {

    private val host = TuningpegBlankHost()

    @Test
    fun `琴长残缺归入EMPTY_BODY`() {
        val record = host.resolve(Double.NaN, 20.0, 6.0)
        assertEquals(TuningpegBlankKind.EMPTY_BODY, record.kind)
        assertTrue(record.isFallback)
    }

    @Test
    fun `零琴长归入ZERO_LENGTH`() {
        val record = host.resolve(0.0, 20.0, 6.0)
        assertEquals(TuningpegBlankKind.ZERO_LENGTH, record.kind)
    }

    @Test
    fun `负面板厚归入NEGATIVE_THICKNESS`() {
        val record = host.resolve(120.0, 20.0, -2.0)
        assertEquals(TuningpegBlankKind.NEGATIVE_THICKNESS, record.kind)
    }

    @Test
    fun `参数全NaN归入ALL_NAN`() {
        val record = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(TuningpegBlankKind.ALL_NAN, record.kind)
    }

    @Test
    fun `琴长超上限归入EXTREME_HIGH`() {
        val record = host.resolve(150.0, 20.0, 6.0)
        assertEquals(TuningpegBlankKind.EXTREME_HIGH, record.kind)
    }

    @Test
    fun `肩宽超上限归入EXTREME_HIGH`() {
        val record = host.resolve(120.0, 35.0, 6.0)
        assertEquals(TuningpegBlankKind.EXTREME_HIGH, record.kind)
    }

    @Test
    fun `琴长低于下限归入EXTREME_LOW`() {
        val record = host.resolve(50.0, 20.0, 6.0)
        assertEquals(TuningpegBlankKind.EXTREME_LOW, record.kind)
    }

    @Test
    fun `板厚低于下限归入EXTREME_LOW`() {
        val record = host.resolve(120.0, 20.0, 1.0)
        assertEquals(TuningpegBlankKind.EXTREME_LOW, record.kind)
    }

    @Test
    fun `合法输入归入NORMAL`() {
        val record = host.resolve(120.0, 20.0, 6.0)
        assertEquals(TuningpegBlankKind.NORMAL, record.kind)
        assertFalse(record.isFallback)
    }

    @Test
    fun `兜底记录字段均为有限值`() {
        val record = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertFalse(record.safeLengthCm.isNaN())
        assertFalse(record.safeShoulderCm.isNaN())
        assertFalse(record.safeThicknessMm.isNaN())
        assertTrue(record.safeLengthCm.isFinite())
    }

    @Test
    fun `安全值收拢在合法区间内`() {
        val record = host.resolve(1e12, 1e12, 1e12)
        assertTrue(record.safeLengthCm <= TuningpegBlankRecord.LENGTH_MAX)
        assertTrue(record.safeShoulderCm <= TuningpegBlankRecord.SHOULDER_MAX)
        assertTrue(record.safeThicknessMm <= TuningpegBlankRecord.THICK_MAX)
    }

    @Test
    fun `同输入两次兜底结果一致幂等`() {
        val first = host.resolve(0.0, 0.0, -1.0)
        val second = host.resolve(0.0, 0.0, -1.0)
        assertEquals(first, second)
    }

    @Test
    fun `空批统计返回全零快照`() {
        val stats = TuningpegBlankStats()
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.fallbackRatio, 1e-9)
        assertEquals(TuningpegBlankStats.Empty, snapshot)
    }

    @Test
    fun `统计按类别累加兜底条数`() {
        val stats = TuningpegBlankStats()
        stats.add(host.resolve(0.0, 20.0, 6.0))
        stats.add(host.resolve(120.0, 20.0, -2.0))
        stats.add(host.resolve(120.0, 20.0, 6.0))
        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.totalCount)
        assertEquals(2, snapshot.fallbackCount)
        assertEquals(1, snapshot.normalCount)
        assertEquals(0, snapshot.criticalCount)
    }

    @Test
    fun `严重度分级与四态映射一致`() {
        assertEquals(0, host.severity(TuningpegBlankKind.NORMAL))
        assertEquals(1, host.severity(TuningpegBlankKind.ZERO_LENGTH))
        assertEquals(2, host.severity(TuningpegBlankKind.NEGATIVE_THICKNESS))
        assertEquals(3, host.severity(TuningpegBlankKind.ALL_NAN))
        val normal = host.resolve(120.0, 20.0, 6.0)
        val degraded = host.resolve(0.0, 20.0, 6.0)
        val failed = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertTrue(host.resolveState(normal) is TuningpegBlankState.Ready)
        assertTrue(host.resolveState(degraded) is TuningpegBlankState.Degraded)
        assertTrue(host.resolveState(failed) is TuningpegBlankState.Failed)
    }
}
