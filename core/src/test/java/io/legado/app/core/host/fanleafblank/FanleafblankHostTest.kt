package io.legado.app.core.host.fanleafblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fanleafblank 六种兜底测试：六类异常输入各返确定对象，
 * 覆盖判定优先级、零值兜底、非有限数、幂等、批量顺序与汇总分类。
 */
class FanleafblankHostTest {

    private val host = FanleafblankHost()

    @Test
    fun `空扇骨归空扇骨类`() {
        val r = host.classify(0, 150.0, 90.0)
        assertEquals(BLANK_EMPTY_BONES, r.reasonCode)
        assertTrue(r.matched)
    }

    @Test
    fun `零骨长归零骨长类`() {
        val r = host.classify(12, 0.0, 90.0)
        assertEquals(BLANK_ZERO_LENGTH, r.reasonCode)
        assertTrue(r.matched)
    }

    @Test
    fun `负开度归负开度类`() {
        val r = host.classify(12, 150.0, -5.0)
        assertEquals(BLANK_NEG_ANGLE, r.reasonCode)
        assertTrue(r.matched)
    }

    @Test
    fun `双 NaN 归参数全 NaN 类`() {
        val r = host.classify(12, Double.NaN, Double.NaN)
        assertEquals(BLANK_ALL_NAN, r.reasonCode)
        assertTrue(r.matched)
    }

    @Test
    fun `骨数超上限归极巨`() {
        val r = host.classify(100, 150.0, 90.0)
        assertEquals(BLANK_OVERSIZE, r.reasonCode)
    }

    @Test
    fun `骨长超上限归极巨`() {
        val r = host.classify(12, 2000.0, 90.0)
        assertEquals(BLANK_OVERSIZE, r.reasonCode)
    }

    @Test
    fun `开度角超半圆归极巨`() {
        val r = host.classify(12, 150.0, 200.0)
        assertEquals(BLANK_OVERSIZE, r.reasonCode)
    }

    @Test
    fun `骨数低于下限归极微`() {
        val r = host.classify(1, 150.0, 90.0)
        assertEquals(BLANK_UNDERSIZE, r.reasonCode)
    }

    @Test
    fun `骨长低于下限归极微`() {
        val r = host.classify(12, 5.0, 90.0)
        assertEquals(BLANK_UNDERSIZE, r.reasonCode)
    }

    @Test
    fun `健康输入未命中兜底`() {
        val r = host.classify(12, 150.0, 90.0)
        assertEquals(BLANK_OK, r.reasonCode)
        assertFalse(r.matched)
    }

    @Test
    fun `三项下限闭端输入仍成立`() {
        // 骨数 2=MIN_BONES、骨长 10.0=MIN_LENGTH、开度角 0.0，均在闭区间内，不归极微也不归负开度。
        val r = host.classify(2, 10.0, 0.0)
        assertEquals(BLANK_OK, r.reasonCode)
        assertFalse(r.matched)
    }

    @Test
    fun `三项上限闭端输入仍成立`() {
        // 骨数 64=MAX_BONES、骨长 1000.0=MAX_LENGTH、开度角 180.0=MAX_ANGLE，等于上限不触发极巨。
        val r = host.classify(64, 1000.0, 180.0)
        assertEquals(BLANK_OK, r.reasonCode)
        assertFalse(r.matched)
    }

    // 手算：极巨判定 `> MAX` 严格高于，紧邻上界外第一值即归极巨：
    // 骨数 65>64、骨长 1000.1>1000.0、开度角 180.1>180.0。
    @Test
    fun `紧邻三上限外第一值归极巨`() {
        assertEquals(BLANK_OVERSIZE, host.classify(65, 150.0, 90.0).reasonCode)
        assertEquals(BLANK_OVERSIZE, host.classify(12, 1000.1, 90.0).reasonCode)
        assertEquals(BLANK_OVERSIZE, host.classify(12, 150.0, 180.1).reasonCode)
    }

    // 手算：极微骨长判定 `>0.0 && < MIN_LENGTH(10.0)`，紧邻下限外第一值 9.999<10.0 归极微。
    @Test
    fun `紧邻骨长下限外第一值归极微`() {
        assertEquals(BLANK_UNDERSIZE, host.classify(12, 9.999, 90.0).reasonCode)
    }

    @Test
    fun `同优先级同码条目归并为一条队列项`() {
        // 两条 OVERSIZE 同码 5、同优先级 5，队列按 (priority, code) 排序后聚成一条、条数记 2，不重复排位。
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(100, 150.0, 90.0),
                FanleafblankInput(101, 150.0, 90.0),
            ),
        )
        val queue = FanleafblankStats().repairQueue(results)
        assertEquals(1, queue.size)
        assertEquals(BLANK_OVERSIZE, queue.first().code)
        assertEquals(2, queue.first().count)
    }

    @Test
    fun `兜底对象永不为 null`() {
        val r = host.classify(0, Double.NaN, -1.0)
        assertNotNull(r)
        assertNotNull(r.caseKey)
        assertNotNull(r.reasonLabel)
    }

    @Test
    fun `命中兜底三件数值固定回零`() {
        val r = host.classify(100, 2000.0, 200.0)
        assertEquals(0.0, r.fallbackArcMm, 1e-9)
        assertEquals(0.0, r.fallbackAreaSqMm, 1e-9)
        assertEquals(0.0, r.fallbackThicknessMm, 1e-9)
    }

    @Test
    fun `无穷大角度归非有限数类`() {
        val r = host.classify(12, 150.0, Double.POSITIVE_INFINITY)
        assertEquals(BLANK_ALL_NAN, r.reasonCode)
    }

    @Test
    fun `非有限数优先于空扇骨判定`() {
        val r = host.classify(0, Double.NaN, 90.0)
        assertEquals(BLANK_ALL_NAN, r.reasonCode)
    }

    @Test
    fun `零骨长优先于负开度判定`() {
        val r = host.classify(12, 0.0, -5.0)
        assertEquals(BLANK_ZERO_LENGTH, r.reasonCode)
    }

    @Test
    fun `同一入参两次判定一致幂等`() {
        val first = host.classify(1, 5.0, 90.0)
        val second = host.classify(1, 5.0, 90.0)
        assertEquals(first.reasonCode, second.reasonCode)
        assertEquals(first.caseKey, second.caseKey)
    }

    @Test
    fun `批量判定顺序与入参一致`() {
        val inputs = listOf(
            FanleafblankInput(0, 150.0, 90.0),
            FanleafblankInput(12, 0.0, 90.0),
            FanleafblankInput(12, 150.0, 90.0),
        )
        val results = host.evaluateAll(inputs)
        assertEquals(3, results.size)
        assertEquals(BLANK_EMPTY_BONES, results[0].reasonCode)
        assertEquals(BLANK_ZERO_LENGTH, results[1].reasonCode)
        assertEquals(BLANK_OK, results[2].reasonCode)
    }

    @Test
    fun `空台账汇总回零值不抛异常`() {
        val report = FanleafblankStats().summarize(emptyList())
        assertEquals(0, report.total)
        assertEquals(0, report.matchedCount)
        assertEquals(0.0, report.matchedRatio, 1e-9)
    }

    @Test
    fun `汇总按原因码分类落位`() {
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(0, 150.0, 90.0),
                FanleafblankInput(12, 0.0, 90.0),
                FanleafblankInput(12, 150.0, 90.0),
            ),
        )
        val report = FanleafblankStats().summarize(results)
        assertEquals(3, report.total)
        assertEquals(2, report.matchedCount)
        assertEquals(1, report.healthyCount)
        assertEquals(1, report.tally[BLANK_EMPTY_BONES])
        assertEquals(1, report.tally[BLANK_ZERO_LENGTH])
        assertEquals(1, report.tally[BLANK_OK])
    }

    @Test
    fun `按码拉取清单只含该类条目`() {
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(100, 150.0, 90.0),
                FanleafblankInput(12, 5.0, 90.0),
            ),
        )
        val big = FanleafblankStats().listByCode(results, BLANK_OVERSIZE)
        assertEquals(1, big.size)
        assertEquals("oversize", big[0].caseKey)
    }

    @Test
    fun `命中最多的类别可直取`() {
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(100, 150.0, 90.0),
                FanleafblankInput(101, 150.0, 90.0),
                FanleafblankInput(12, 5.0, 90.0),
            ),
        )
        assertEquals(BLANK_OVERSIZE, FanleafblankStats().dominantCase(results))
    }

    @Test
    fun `补录队列按优先级升序首位与待补条数`() {
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(0, 150.0, 90.0),
                FanleafblankInput(12, 0.0, 90.0),
                FanleafblankInput(12, 150.0, 90.0),
            ),
        )
        val stats = FanleafblankStats()
        val queue = stats.repairQueue(results)
        assertEquals(2, queue.size)
        assertEquals(BLANK_EMPTY_BONES, queue.first().code)
        assertEquals(BLANK_ZERO_LENGTH, queue[1].code)
        assertEquals(BLANK_EMPTY_BONES, stats.firstInQueue(results)!!.code)
        assertEquals(2, stats.pendingCount(results))
        assertEquals(setOf("empty_bones", "zero_length"), stats.matchedKeys(results))
        assertEquals(listOf("空扇骨", "零骨长"), stats.matchedLabels(results))
    }

    @Test
    fun `健康占比优先级阈值与按优先级归组`() {
        val results = host.evaluateAll(
            listOf(
                FanleafblankInput(0, 150.0, 90.0),
                FanleafblankInput(12, 0.0, 90.0),
                FanleafblankInput(12, 150.0, 90.0),
            ),
        )
        val stats = FanleafblankStats()
        val report = stats.summarize(results)
        assertEquals(1.0 / 3.0, report.healthyRatio, 1e-9)
        assertEquals(1, stats.queueWithinPriority(results, 1).size)
        assertEquals(2, stats.queueWithinPriority(results, 2).size)
        assertEquals(mapOf(1 to 1, 2 to 1), stats.pendingByPriority(results))
        assertTrue(host.healthySample(results).size == 1)
        assertEquals(1, host.healthyCount(results))
    }
}
