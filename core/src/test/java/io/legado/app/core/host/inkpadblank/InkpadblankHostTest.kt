package io.legado.app.core.host.inkpadblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六类异常输入各归确定对象，字段不 null、不崩、不传播 NaN 或无穷。
 * 另覆盖正常路径、幂等与空态统计。
 */
class InkpadblankHostTest {

    private val host = InkpadblankHost()
    private val stats = InkpadblankStats()

    /** 空笔锋：锋长为 0，归 EMPTY_TIP 场景。 */
    @Test
    fun `empty tip classified`() {
        val result = host.guard(InkpadBlankInput(0.0, 2.0, 15.0))
        assertEquals(InkpadBlankCode.EMPTY_TIP, result.scenario)
    }

    /** 零含墨：墨量为 0，归 ZERO_INK 场景。 */
    @Test
    fun `zero ink classified`() {
        val result = host.guard(InkpadBlankInput(25.0, 2.0, 0.0))
        assertEquals(InkpadBlankCode.ZERO_INK, result.scenario)
    }

    /** 负锋径：直径为负，归 NEG_DIAMETER 场景。 */
    @Test
    fun `negative diameter classified`() {
        val result = host.guard(InkpadBlankInput(25.0, -1.0, 15.0))
        assertEquals(InkpadBlankCode.NEG_DIAMETER, result.scenario)
    }

    /** 全 NaN：三项均非有限，归 ALL_NAN 场景。 */
    @Test
    fun `all nan classified`() {
        val result = host.guard(InkpadBlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(InkpadBlankCode.ALL_NAN, result.scenario)
    }

    /** 极巨值：锋长超阈值，归 EXTREME_HUGE 场景。 */
    @Test
    fun `extreme huge classified`() {
        val result = host.guard(InkpadBlankInput(1e15, 2.0, 15.0))
        assertEquals(InkpadBlankCode.EXTREME_HUGE, result.scenario)
    }

    /** 极微值：锋长低于微阈值且为正，归 EXTREME_MICRO 场景。 */
    @Test
    fun `extreme micro classified`() {
        val result = host.guard(InkpadBlankInput(1e-15, 2.0, 15.0))
        assertEquals(InkpadBlankCode.EXTREME_MICRO, result.scenario)
    }

    /** 六类兜底结果：场景文案与说明均非空，不出现 null 字段。 */
    @Test
    fun `fallback labels and messages are nonempty`() {
        val cases = listOf(
            InkpadBlankInput(0.0, 2.0, 15.0),
            InkpadBlankInput(25.0, 2.0, 0.0),
            InkpadBlankInput(25.0, -1.0, 15.0),
            InkpadBlankInput(Double.NaN, Double.NaN, Double.NaN),
            InkpadBlankInput(1e15, 2.0, 15.0),
            InkpadBlankInput(1e-15, 2.0, 15.0)
        )
        assertTrue(cases.all {
            val r = host.guard(it)
            r.scenarioLabel.isNotEmpty() && r.message.isNotEmpty()
        })
    }

    /** 六类异常路径全部标记降级；正常路径不降级。 */
    @Test
    fun `degraded flag matches scenario`() {
        val degraded = host.guard(InkpadBlankInput(0.0, 2.0, 15.0))
        val nominal = host.guard(InkpadBlankInput(25.0, 2.0, 15.0))
        assertTrue(degraded.degraded)
        assertFalse(nominal.degraded)
    }

    /** 空态兜底：斜率、字数、衰减均回落定标零值。 */
    @Test
    fun `fallback values are zeroed`() {
        val emptyTip = host.guard(InkpadBlankInput(0.0, 2.0, 15.0))
        val zeroInk = host.guard(InkpadBlankInput(25.0, 2.0, 0.0))
        assertEquals(0.0, emptyTip.slope, 1e-9)
        assertEquals(0, emptyTip.writableChars)
        assertEquals(0.0, zeroInk.decay, 1e-9)
    }

    /** 正常输入：归 OK 场景，斜率为正，字数按耗墨定标取整。 */
    @Test
    fun `normal input stays nominal`() {
        val result = host.guard(InkpadBlankInput(25.0, 2.0, 15.0))
        assertEquals(InkpadBlankCode.OK, result.scenario)
        assertTrue(result.slope > 0.0)
        assertEquals(100, result.writableChars)
    }

    /** 幂等：同一输入兜底两次结果相等。 */
    @Test
    fun `guard is idempotent`() {
        val input = InkpadBlankInput(25.0, 2.0, 15.0)
        assertEquals(host.guard(input), host.guard(input))
    }

    /** 空态统计：空列表返回零计数报告。 */
    @Test
    fun `stats empty list returns zero report`() {
        val report = stats.summarize(emptyList())
        assertEquals(0, report.sampleCount)
        assertEquals(0, report.degradedCount)
    }

    /** 批量统计：六类场景逐条归桶，计数与输入条数对齐。 */
    @Test
    fun `stats tally six scenarios`() {
        val cases = listOf(
            InkpadBlankInput(0.0, 2.0, 15.0),
            InkpadBlankInput(25.0, 2.0, 0.0),
            InkpadBlankInput(25.0, -1.0, 15.0),
            InkpadBlankInput(Double.NaN, Double.NaN, Double.NaN),
            InkpadBlankInput(1e15, 2.0, 15.0),
            InkpadBlankInput(1e-15, 2.0, 15.0)
        )
        val results = cases.map { host.guard(it) }
        val report = stats.summarize(results)
        assertEquals(6, report.sampleCount)
        assertEquals(6, report.degradedCount)
        assertEquals(1, stats.countOf(results, InkpadBlankCode.EMPTY_TIP))
        assertEquals(1, stats.countOf(results, InkpadBlankCode.EXTREME_HUGE))
    }

    /** 极巨路径：结果字段不出现 NaN 或无穷大。 */
    @Test
    fun `huge result keeps finite fallback fields`() {
        val result = host.guard(InkpadBlankInput(1e15, 2.0, 15.0))
        assertTrue(result.slope.isFinite())
        assertTrue(result.decay.isFinite())
    }

    /** 极微路径：不崩，降级标记成立，字段有限。 */
    @Test
    fun `micro result does not crash`() {
        val result = host.guard(InkpadBlankInput(1e-15, 2.0, 15.0))
        assertTrue(result.degraded)
        assertTrue(result.slope.isFinite())
    }

    /** 字段完整性：所有兜底结果文案非空，统计复核通过。 */
    @Test
    fun `fields complete across cases`() {
        val results = listOf(
            host.guard(InkpadBlankInput(0.0, 2.0, 15.0)),
            host.guard(InkpadBlankInput(25.0, 2.0, 15.0))
        )
        assertTrue(stats.fieldsComplete(results))
    }

    /** 极巨阈值等号：恰为 1e12 不判极巨，落正常路径。 */
    @Test
    fun `huge boundary equal threshold stays nominal`() {
        val result = host.guard(InkpadBlankInput(InkpadBlankRef.HUGE, 2.0, 15.0))
        assertEquals(InkpadBlankCode.OK, result.scenario)
    }

    /** 极微阈值等号：恰为 1e-12 不判极微，落正常路径。 */
    @Test
    fun `micro boundary equal threshold stays nominal`() {
        val result = host.guard(InkpadBlankInput(InkpadBlankRef.MICRO, 2.0, 15.0))
        assertEquals(InkpadBlankCode.OK, result.scenario)
    }

    /** 归类优先级：非有限优先于负径，锋径 NaN 归 ALL_NAN。 */
    @Test
    fun `non finite wins over negative diameter`() {
        val result = host.guard(InkpadBlankInput(25.0, Double.NaN, 15.0))
        assertEquals(InkpadBlankCode.ALL_NAN, result.scenario)
    }

    /** 降级码识别：六类空态判真，正常码判假。 */
    @Test
    fun `degraded scenario code recognized`() {
        assertTrue(host.isDegradedScenario(InkpadBlankCode.EMPTY_TIP))
        assertFalse(host.isDegradedScenario(InkpadBlankCode.OK))
    }
}
