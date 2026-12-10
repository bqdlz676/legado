package io.legado.app.core.host.carriageboxblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种坏输入各回确定对象，另覆盖幂等、有限值自检、正常态与清洗夹取。
 */
class CarriageBoxBlankHostTest {

    private fun normalize(diameter: Double, track: Double, axle: Double, load: Double, wheels: Int): BlankResult {
        return CarriageBoxBlankHost.normalize(BlankInput(diameter, track, axle, load, wheels))
    }

    private fun normalSample(): BlankInput {
        return BlankInput(0.84, 1.435, 2.0, 10.0, 2)
    }

    @Test
    fun `空车轮回退默认双轮并标类别`() {
        val result = normalize(0.84, 1.435, 2.0, 10.0, 0)
        assertEquals(BlankKind.EMPTY_WHEELS, result.kind)
        assertEquals(BlankDefaults.WHEEL_COUNT, result.wheelCount)
        assertTrue(result.fallbackApplied)
    }

    @Test
    fun `零轮径回退默认直径并标类别`() {
        val result = normalize(0.0, 1.435, 2.0, 10.0, 2)
        assertEquals(BlankKind.ZERO_DIAMETER, result.kind)
        assertEquals(BlankDefaults.DIAMETER, result.diameter, 1e-12)
    }

    @Test
    fun `负轴长回退默认轴长并标类别`() {
        val result = normalize(0.84, 1.435, -1.5, 10.0, 2)
        assertEquals(BlankKind.NEG_AXLE, result.kind)
        assertEquals(BlankDefaults.AXLE, result.axle, 1e-12)
    }

    @Test
    fun `四项全 NaN 回退全套默认并标类别`() {
        val result = normalize(Double.NaN, Double.NaN, Double.NaN, Double.NaN, 2)
        assertEquals(BlankKind.ALL_NAN, result.kind)
        assertEquals(BlankDefaults.DIAMETER, result.diameter, 1e-12)
        assertEquals(BlankDefaults.TRACK, result.track, 1e-12)
        assertEquals(BlankDefaults.AXLE, result.axle, 1e-12)
        assertEquals(BlankDefaults.LOAD, result.load, 1e-12)
    }

    @Test
    fun `极巨值压到量级上限`() {
        val result = normalize(2.0e15, 1.435, 2.0, 10.0, 2)
        assertEquals(BlankKind.HUGE, result.kind)
        assertEquals(BlankDefaults.HUGE_LIMIT, result.diameter, 1e-6)
    }

    @Test
    fun `极微值抬到量级下限`() {
        val result = normalize(1.0e-12, 1.435, 2.0, 10.0, 2)
        assertEquals(BlankKind.TINY, result.kind)
        assertEquals(BlankDefaults.TINY_FLOOR, result.diameter, 1e-12)
    }

    @Test
    fun `正常输入标 OK 无兜底旗标`() {
        val result = CarriageBoxBlankHost.normalize(normalSample())
        assertEquals(BlankKind.OK, result.kind)
        assertFalse(result.fallbackApplied)
    }

    @Test
    fun `兜底结果字段全部有限非空`() {
        val result = normalize(Double.NaN, -1.0, 3.0e16, -5.0, 0)
        assertTrue(result.allFinite())
        assertTrue(result.flags.isNotEmpty())
    }

    @Test
    fun `重复兜底幂等逐字段一致`() {
        val first = normalize(0.0, 1.435, -2.0, Double.NaN, 0)
        val second = normalize(0.0, 1.435, -2.0, Double.NaN, 0)
        assertTrue(first.sameAs(second))
    }

    @Test
    fun `单项 NaN 字段各自回退不崩溃`() {
        val result = normalize(Double.NaN, 1.435, 2.0, 10.0, 2)
        assertEquals(BlankDefaults.DIAMETER, result.diameter, 1e-12)
        assertTrue(result.allFinite())
    }

    @Test
    fun `无穷大回退默认`() {
        val result = normalize(0.84, Double.POSITIVE_INFINITY, 2.0, 10.0, 2)
        assertEquals(BlankDefaults.TRACK, result.track, 1e-12)
        assertTrue(result.allFinite())
    }

    @Test
    fun `负载重回退零`() {
        val result = normalize(0.84, 1.435, 2.0, -3.0, 2)
        assertEquals(0.0, result.load, 1e-12)
    }

    @Test
    fun `负轮距回退默认`() {
        val result = normalize(0.84, -0.5, 2.0, 10.0, 2)
        assertEquals(BlankDefaults.TRACK, result.track, 1e-12)
    }

    @Test
    fun `坏类别统计注记标为降级`() {
        val result = normalize(0.0, 1.435, 2.0, 10.0, 2)
        val stats = CarriageBoxBlankHost.buildStats(result)
        assertTrue(stats.isDegraded())
        assertEquals("零轮径", stats.kindLabel())
    }

    @Test
    fun `默认输入归一后为正常态`() {
        val result = CarriageBoxBlankHost.normalize(CarriageBoxBlankHost.defaultInput())
        assertEquals(BlankKind.OK, result.kind)
        assertTrue(result.allFinite())
    }

    @Test
    fun `极巨夹取后不越上限`() {
        val result = normalize(0.84, 1.435, 2.0, 5.0e18, 2)
        assertTrue(result.load <= BlankDefaults.HUGE_LIMIT)
        assertEquals(BlankKind.HUGE, result.kind)
    }

    @Test
    fun `极微抬升后不低于下限`() {
        val result = normalize(0.84, 1.435, 2.0, 1.0e-15, 2)
        assertTrue(result.load >= BlankDefaults.TINY_FLOOR)
        assertEquals(BlankKind.TINY, result.kind)
    }

    @Test
    fun `统计摘要含类别与轮径`() {
        val result = normalize(0.84, 1.435, 2.0, 10.0, 2)
        val stats = CarriageBoxBlankHost.buildStats(result)
        assertTrue(stats.summary.contains("正常"))
    }

    @Test
    fun `field report carries four fields and touched flag`() {
        val input = BlankInput(Double.NaN, 1.435, 2.0, 10.0, 2)
        val result = CarriageBoxBlankHost.normalize(input)
        val report = CarriageBoxBlankHost.fieldReport(input, result)
        assertEquals(4, report.size)
        assertTrue(report.first { it.field == BlankField.DIAMETER }.touched)
    }

    @Test
    fun `default result detector distinguishes clean and adjusted`() {
        assertTrue(CarriageBoxBlankHost.isDefaultResult(
            CarriageBoxBlankHost.normalize(CarriageBoxBlankHost.defaultInput())))
        assertFalse(CarriageBoxBlankHost.isDefaultResult(normalize(0.0, 1.435, 2.0, 10.0, 2)))
    }

    @Test
    fun `degraded kinds list six entries`() {
        assertEquals(6, CarriageBoxBlankHost.degradedKinds().size)
    }

    @Test
    fun `matches degraded分流 bad true normal false`() {
        assertTrue(CarriageBoxBlankHost.matchesDegraded(BlankInput(0.0, 1.435, 2.0, 10.0, 2)))
        assertFalse(CarriageBoxBlankHost.matchesDegraded(normalSample()))
    }

    @Test
    fun `magnitude band three tiers`() {
        val stats = CarriageBoxBlankHost.buildStats(CarriageBoxBlankHost.normalize(normalSample()))
        assertEquals("极巨", stats.magnitudeBand(2.0e15))
        assertEquals("极微", stats.magnitudeBand(1.0e-12))
        assertEquals("常规", stats.magnitudeBand(0.84))
    }

    @Test
    fun `issue split magnitude vs assembly`() {
        val huge = CarriageBoxBlankHost.buildStats(normalize(2.0e15, 1.435, 2.0, 10.0, 2))
        assertTrue(huge.isMagnitudeIssue())
        assertFalse(huge.isAssemblyIssue())
        val empty = CarriageBoxBlankHost.buildStats(normalize(0.84, 1.435, 2.0, 10.0, 0))
        assertTrue(empty.isAssemblyIssue())
    }

    @Test
    fun `flags text empty fallback and join`() {
        val stats = CarriageBoxBlankHost.buildStats(CarriageBoxBlankHost.normalize(normalSample()))
        assertEquals("无旗标", stats.flagsText(emptyList()))
        assertEquals("a、b", stats.flagsText(listOf("a", "b")))
        assertTrue(stats.hasNoFlag())
    }

    @Test
    fun `snapshot exposes kind count and summary keys`() {
        val stats = CarriageBoxBlankHost.buildStats(CarriageBoxBlankHost.normalize(normalSample()))
        val snap = stats.snapshot()
        assertEquals("OK", snap["kind"])
        assertEquals(0, snap["flagCount"])
        assertTrue(snap.containsKey("summary"))
    }

    @Test
    fun `magnitude boundaries equality stay regular`() {
        val stats = CarriageBoxBlankHost.buildStats(CarriageBoxBlankHost.normalize(normalSample()))
        assertEquals("常规", stats.magnitudeBand(BlankDefaults.HUGE_LIMIT))
        assertEquals("常规", stats.magnitudeBand(BlankDefaults.TINY_FLOOR))
    }

    @Test
    fun `assembly issue covers negative axle and zero diameter`() {
        val negAxle = CarriageBoxBlankHost.buildStats(normalize(0.84, 1.435, -1.5, 10.0, 2))
        assertTrue(negAxle.isAssemblyIssue())
        val zeroDiameter = CarriageBoxBlankHost.buildStats(normalize(0.0, 1.435, 2.0, 10.0, 2))
        assertTrue(zeroDiameter.isAssemblyIssue())
    }

    @Test
    fun `stats empty baseline and rank key`() {
        assertEquals(BlankKind.OK, CarriageBoxBlankStats.Empty.kind)
        assertEquals(0, CarriageBoxBlankStats.Empty.flagCount)
        assertEquals(BlankKind.OK.ordinal, CarriageBoxBlankHost.buildStats(CarriageBoxBlankHost.normalize(normalSample())).rankKey())
    }

    @Test
    fun `negative wheel count routes empty wheels`() {
        val result = normalize(0.84, 1.435, 2.0, 10.0, -1)
        assertEquals(BlankKind.EMPTY_WHEELS, result.kind)
    }
}
