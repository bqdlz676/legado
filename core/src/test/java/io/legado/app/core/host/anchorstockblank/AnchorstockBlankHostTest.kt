package io.legado.app.core.host.anchorstockblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种异常输入各归确定类别，安全值收拢出界，全程不抛异常、不留 null。
 * 归类顺序见主机注释：全 NaN 优先，其次空桅 / 零帆 / 负角，再判极巨、极微。
 */
class AnchorstockBlankHostTest {

    private val host = AnchorstockBlankHost()

    @Test
    fun `空桅杆归入EMPTY_MAST`() {
        val record = host.resolve(0.0, 20.0, 90.0)
        assertEquals(AnchorstockBlankKind.EMPTY_MAST, record.kind)
        assertTrue(record.isFallback)
    }

    @Test
    fun `零帆面积归入ZERO_SAIL`() {
        val record = host.resolve(10.0, 0.0, 90.0)
        assertEquals(AnchorstockBlankKind.ZERO_SAIL, record.kind)
    }

    @Test
    fun `负受风角归入NEGATIVE_ANGLE`() {
        val record = host.resolve(10.0, 20.0, -5.0)
        assertEquals(AnchorstockBlankKind.NEGATIVE_ANGLE, record.kind)
    }

    @Test
    fun `参数全NaN归入ALL_NAN`() {
        val record = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(AnchorstockBlankKind.ALL_NAN, record.kind)
    }

    @Test
    fun `桅高超上限归入EXTREME_HIGH`() {
        val record = host.resolve(80.0, 20.0, 90.0)
        assertEquals(AnchorstockBlankKind.EXTREME_HIGH, record.kind)
    }

    @Test
    fun `桅高低于下限归入EXTREME_LOW`() {
        val record = host.resolve(0.1, 20.0, 90.0)
        assertEquals(AnchorstockBlankKind.EXTREME_LOW, record.kind)
    }

    @Test
    fun `合法输入归入NORMAL`() {
        val record = host.resolve(10.0, 20.0, 90.0)
        assertEquals(AnchorstockBlankKind.NORMAL, record.kind)
        assertFalse(record.isFallback)
    }

    @Test
    fun `兜底记录字段均为有限值`() {
        val record = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertFalse(record.safeMastHeight.isNaN())
        assertFalse(record.safeSailArea.isNaN())
        assertFalse(record.safeAngleDeg.isNaN())
        assertTrue(record.safeMastHeight.isFinite())
    }

    @Test
    fun `安全值收拢在合法区间内`() {
        val record = host.resolve(100.0, 500.0, 220.0)
        assertTrue(record.safeMastHeight <= AnchorstockBlankRecord.MAST_MAX)
        assertTrue(record.safeSailArea <= AnchorstockBlankRecord.AREA_MAX)
        assertTrue(record.safeAngleDeg <= AnchorstockBlankRecord.ANGLE_MAX)
    }

    @Test
    fun `同输入两次兜底结果一致幂等`() {
        val first = host.resolve(0.0, 0.0, -1.0)
        val second = host.resolve(0.0, 0.0, -1.0)
        assertEquals(first, second)
    }

    @Test
    fun `空批统计返回全零快照`() {
        val stats = AnchorstockBlankStats()
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.fallbackRatio, 1e-9)
    }

    @Test
    fun `统计按类别累加兜底条数`() {
        val stats = AnchorstockBlankStats()
        stats.add(host.resolve(0.0, 20.0, 90.0))
        stats.add(host.resolve(10.0, 0.0, 90.0))
        stats.add(host.resolve(10.0, 20.0, 90.0))
        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.totalCount)
        assertEquals(2, snapshot.fallbackCount)
        assertEquals(1, snapshot.normalCount)
    }

    @Test
    fun `负帆面积归入EXTREME_LOW`() {
        val record = host.resolve(10.0, -3.0, 90.0)
        assertEquals(AnchorstockBlankKind.EXTREME_LOW, record.kind)
    }

    @Test
    fun `角度超上限归入EXTREME_HIGH`() {
        val record = host.resolve(10.0, 20.0, 200.0)
        assertEquals(AnchorstockBlankKind.EXTREME_HIGH, record.kind)
    }

    @Test
    fun `兜底占比按总数折算`() {
        val stats = AnchorstockBlankStats()
        stats.add(host.resolve(0.0, 20.0, 90.0))
        stats.add(host.resolve(10.0, 20.0, 90.0))
        assertEquals(0.5, stats.snapshot().fallbackRatio, 1e-9)
    }

    @Test
    fun `极巨极微数值不抛异常`() {
        val record = host.resolve(1e12, 1e12, 1e12)
        assertTrue(record.kind == AnchorstockBlankKind.EXTREME_HIGH)
        assertTrue(record.safeMastHeight.isFinite())
    }

    @Test
    fun `严重度分级符合类别`() {
        assertEquals(0, host.severity(AnchorstockBlankKind.NORMAL))
        assertEquals(1, host.severity(AnchorstockBlankKind.EMPTY_MAST))
        assertEquals(2, host.severity(AnchorstockBlankKind.NEGATIVE_ANGLE))
        assertEquals(3, host.severity(AnchorstockBlankKind.ALL_NAN))
    }

    @Test
    fun `只归类接口返回对应类别`() {
        val kind = host.classify(10.0, 0.0, 90.0)
        assertEquals(AnchorstockBlankKind.ZERO_SAIL, kind)
    }

    @Test
    fun `single-field sanitizers clamp to bounds`() {
        assertEquals(60.0, host.safeMastHeight(100.0), 1e-9)
        assertEquals(0.5, host.safeMastHeight(0.1), 1e-9)
        assertEquals(0.5, host.safeMastHeight(Double.NaN), 1e-9)
        assertEquals(400.0, host.safeSailArea(500.0), 1e-9)
        assertEquals(0.0, host.safeSailArea(-3.0), 1e-9)
        assertEquals(180.0, host.safeAngle(200.0), 1e-9)
        assertEquals(0.0, host.safeAngle(-5.0), 1e-9)
        val all = host.resolveAll(listOf(Triple(10.0, 20.0, 90.0), Triple(0.0, 20.0, 90.0)))
        assertEquals(2, all.size)
        assertEquals(AnchorstockBlankKind.NORMAL, all[0].kind)
        assertEquals(AnchorstockBlankKind.EMPTY_MAST, all[1].kind)
    }

    @Test
    fun `stats collect ratios critical and dominant`() {
        val stats = AnchorstockBlankStats()
        val records = listOf(
            host.resolve(10.0, 20.0, 90.0),
            host.resolve(0.0, 20.0, 90.0),
            host.resolve(10.0, 0.0, 90.0),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(100.0, 20.0, 90.0),
            host.resolve(0.1, 20.0, 90.0)
        )
        val snap = stats.collect(records)
        assertEquals(6, snap.totalCount)
        assertEquals(5, snap.fallbackCount)
        assertEquals(1, snap.normalCount)
        assertEquals(5.0 / 6.0, snap.fallbackRatio, 1e-9)
        assertEquals(1.0 / 6.0, stats.ratioOf(AnchorstockBlankKind.NORMAL), 1e-9)
        assertEquals(1, stats.countOf(AnchorstockBlankKind.ZERO_SAIL))
        assertEquals(3, stats.criticalCount())
        assertEquals(AnchorstockBlankKind.NORMAL, stats.mostFrequentKind())
        assertFalse(stats.isAllFallback())
        assertEquals(1, stats.normalCount())
        assertEquals(0, snap.dominantKindCode)
        assertEquals("正常", snap.dominantKindLabel)
        assertEquals(1, snap.countByKind[2])
    }

    @Test
    fun `stats reset all fallback and kind from code`() {
        val stats = AnchorstockBlankStats()
        stats.add(host.resolve(0.0, 20.0, 90.0))
        stats.add(host.resolve(10.0, 0.0, 90.0))
        stats.reset()
        assertEquals(0, stats.snapshot().totalCount)
        stats.collect(listOf(host.resolve(0.0, 20.0, 90.0), host.resolve(10.0, 0.0, 90.0)))
        assertTrue(stats.isAllFallback())
        assertEquals(0, stats.normalCount())
        assertEquals(AnchorstockBlankKind.EMPTY_MAST, AnchorstockBlankKind.fromCode(1))
        assertEquals(AnchorstockBlankKind.NORMAL, AnchorstockBlankKind.fromCode(99))
    }
}
