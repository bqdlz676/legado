package io.legado.app.core.host.strawbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试。
 * 覆盖：六类工厂各返确定对象、安全值夹取、有限性审计、分发入口、幂等、
 * 汇总分桶与原因完整性；全程不允许 null 与异常逃逸。
 */
class StrawbreakblankHostTest {

    private val host = StrawbreakblankHost()
    private val stats = StrawbreakblankStats()

    // 兜底一：空衣体，类别编号 1
    @Test
    fun emptyBodyKind1() {
        val m = host.emptyBody()
        assertEquals(1, m.kindCode)
        assertEquals("空衣体", m.kindLabel)
    }

    // 兜底二：零肩宽，类别编号 2
    @Test
    fun zeroShoulderKind2() {
        val m = host.zeroShoulder(80.0, 100.0)
        assertEquals(2, m.kindCode)
        assertEquals(0.0, m.sourceShoulder, 1e-9)
    }

    // 兜底三：负衣长，类别编号 3
    @Test
    fun negativeLengthKind3() {
        val m = host.negativeLength(-5.0, 40.0, 90.0)
        assertEquals(3, m.kindCode)
    }

    // 兜底四：全 NaN，类别编号 4；安全字段仍有限
    @Test
    fun allNaNKind4() {
        val m = host.allNaN()
        assertEquals(4, m.kindCode)
        assertTrue(m.safeArea.isFinite())
    }

    // 兜底五：极巨超限，类别编号 5
    @Test
    fun oversizedKind5() {
        val m = host.oversized(300.0, 200.0, 400.0)
        assertEquals(5, m.kindCode)
    }

    // 兜底六：极微低于下限，类别编号 6
    @Test
    fun undersizedKind6() {
        val m = host.undersized(5.0, 2.0, 8.0)
        assertEquals(6, m.kindCode)
    }

    // 安全字段全有限：六类兜底逐条复核派生面积字段
    @Test
    fun allSafeFieldsFinite() {
        val items = listOf(
            host.emptyBody(),
            host.zeroShoulder(80.0, 100.0),
            host.negativeLength(-5.0, 40.0, 90.0),
            host.allNaN(),
            host.oversized(300.0, 200.0, 400.0),
            host.undersized(5.0, 2.0, 8.0)
        )
        assertTrue(stats.allSafeFieldsFinite(items))
    }

    // 原因与恢复提示非空：兜底记录不能只有编号没有注记
    @Test
    fun reasonComplete() {
        val items = listOf(host.emptyBody(), host.allNaN(), host.oversized(300.0, 1.0, 1.0))
        assertTrue(stats.reasonComplete(items))
    }

    // 空衣体安全值落在可行区间中段
    @Test
    fun emptyBodySafeValuesInRange() {
        val m = host.emptyBody()
        val range = host.feasibleRange()
        assertTrue(m.safeLength in range.minLength..range.maxLength)
        assertTrue(m.safeShoulder in range.minShoulder..range.maxShoulder)
        assertTrue(m.safeHem in range.minHem..range.maxHem)
    }

    // 极巨输入：安全值夹在上限内，派生面积非负
    @Test
    fun oversizedClampedInsideRange() {
        val m = host.oversized(999.0, 999.0, 999.0)
        assertTrue(m.safeArea >= 0.0)
        assertTrue(m.safeGrass >= 0.0)
        assertTrue(m.safeCover >= 0.0)
    }

    // 极微输入：安全值夹在下限以上，不留零尺寸
    @Test
    fun undersizedClampedAboveFloor() {
        val m = host.undersized(-20.0, -2.0, -8.0)
        assertTrue(m.safeLength >= host.feasibleRange().minLength)
    }

    // 幂等：同一兜底工厂连调两次，对象相等
    @Test
    fun idempotentSameKindEqual() {
        val first = host.zeroShoulder(70.0, 90.0)
        val second = host.zeroShoulder(70.0, 90.0)
        assertEquals(first, second)
    }

    // 分发入口：成形输入不走兜底，kindCode 为 0
    @Test
    fun resolveNormalNotFallback() {
        val m = host.resolve(90.0, 42.0, 110.0)
        assertFalse(m.isFallback)
        assertEquals(0, m.kindCode)
    }

    // 分发入口：三件套全零落到空衣体
    @Test
    fun resolveEmptyBodyDispatch() {
        val m = host.resolve(0.0, 0.0, 0.0)
        assertEquals(1, m.kindCode)
    }

    // 分发入口：NaN 落到全 NaN 兜底
    @Test
    fun resolveNaNDispatch() {
        val m = host.resolve(Double.NaN, 40.0, 90.0)
        assertEquals(4, m.kindCode)
    }

    // 分发入口：零肩宽优先于其他档位
    @Test
    fun resolveZeroShoulderDispatch() {
        val m = host.resolve(80.0, 0.0, 90.0)
        assertEquals(2, m.kindCode)
    }

    // 分发入口：负衣长落到负长度兜底
    @Test
    fun resolveNegativeLengthDispatch() {
        val m = host.resolve(-3.0, 40.0, 90.0)
        assertEquals(3, m.kindCode)
    }

    // 汇总分桶：六类兜底各计一件，台账六个 key
    @Test
    fun statsTallySixKinds() {
        val items = listOf(
            host.emptyBody(),
            host.zeroShoulder(80.0, 100.0),
            host.negativeLength(-5.0, 40.0, 90.0),
            host.allNaN(),
            host.oversized(300.0, 200.0, 400.0),
            host.undersized(5.0, 2.0, 8.0)
        )
        val s = stats.summarize(items)
        assertEquals(6, s.fallbackCount)
        assertEquals(6, s.kindTally.size)
        assertEquals(0, s.rangeViolations)
        assertEquals(0, s.nonFiniteCount)
    }

    // 空表汇总：计数全零，不抛异常
    @Test
    fun statsEmptyListZero() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertEquals(0.0, stats.averageSafeCover(emptyList()), 1e-9)
    }

    // 主路径：衣长 30.0、肩宽 20.0、下摆 40.0 压在下限等号，成形不走兜底。
    @Test
    fun lowerBoundEqualInputsNormal() {
        val m = host.resolve(30.0, 20.0, 40.0)
        assertFalse(m.isFallback)
        assertEquals(0, m.kindCode)
    }

    // 边界：衣长 180.0、肩宽 120.0、下摆 240.0 压在上限等号，成形不走兜底。
    @Test
    fun upperBoundEqualInputsNormal() {
        val m = host.resolve(180.0, 120.0, 240.0)
        assertFalse(m.isFallback)
        assertEquals(0, m.kindCode)
    }
}
