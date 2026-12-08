package io.legado.app.core.host.tortoiseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 容错空态（blank）测试：六类异常输入各走固定兜底，另覆盖批量、空态与统计口径。
 * 每条用例断言归一值非空且有限，确保坏输入不会悬空或崩出异常。
 */
class TortoiseBlankHostTest {

    private val host = TortoiseBlankHost()
    private val stats = TortoiseBlankStats()

    /** 空蓍策：null 补零默认值。 */
    @Test
    fun `空蓍策补零`() {
        val record = host.classify(null, BlankKind.EMPTY_STALKS)
        assertEquals(0.0, record.normalized, 1e-9)
        assertEquals(BlankFallback.EMPTY_DEFAULT, record.fallback)
    }

    /** 零变数：零值保留，不做补全。 */
    @Test
    fun `零变数保留零`() {
        val record = host.classify(0.0, BlankKind.ZERO_CHANGES)
        assertEquals(0.0, record.normalized, 1e-9)
        assertEquals(BlankFallback.ZERO_DEFAULT, record.fallback)
    }

    /** 负根数：负值钳到零。 */
    @Test
    fun `负根数钳到零`() {
        val record = host.classify(-5.0, BlankKind.NEGATIVE_STALKS)
        assertEquals(0.0, record.normalized, 1e-9)
        assertEquals(BlankFallback.CLAMP_NEGATIVE, record.fallback)
    }

    /** 全 NaN：替换为零并标记待补录。 */
    @Test
    fun `NaN 替换为零`() {
        val record = host.classify(Double.NaN, BlankKind.ALL_NAN)
        assertEquals(0.0, record.normalized, 1e-9)
        assertEquals(BlankFallback.NAN_REPLACED, record.fallback)
    }

    /** 极巨：超过阈值钳到阈值本身。 */
    @Test
    fun `极巨钳到阈值`() {
        val record = host.classify(2e15, BlankKind.EXTREME_HUGE)
        assertEquals(host.hugeLimit(), record.normalized, 1e-9)
        assertEquals(BlankFallback.CLAMP_HUGE, record.fallback)
    }

    /** 极微：非零小值按零处理。 */
    @Test
    fun `极微按零处理`() {
        val record = host.classify(1e-12, BlankKind.EXTREME_TINY)
        assertEquals(0.0, record.normalized, 1e-9)
        assertEquals(BlankFallback.CLAMP_TINY, record.fallback)
    }

    /** 正常输入原样保留。 */
    @Test
    fun `正常输入原样保留`() {
        val record = host.classify(7.5, BlankKind.NORMAL)
        assertEquals(7.5, record.normalized, 1e-9)
        assertEquals(BlankFallback.OK, record.fallback)
    }

    /** 六类批量入参全部落成确定记录，接住条数符合预期。 */
    @Test
    fun `六类批量全部落地`() {
        val inputs = listOf(
            BlankKind.EMPTY_STALKS to null,
            BlankKind.ZERO_CHANGES to 0.0,
            BlankKind.NEGATIVE_STALKS to -3.0,
            BlankKind.ALL_NAN to Double.NaN,
            BlankKind.EXTREME_HUGE to 2e15,
            BlankKind.EXTREME_TINY to 1e-12
        )
        val outcome = host.batch(inputs)
        assertEquals(6, outcome.records.size)
        // recoveredCount=fallback!=OK（主件 96）；ZERO_DEFAULT 也是兜底接住码（枚举 ZERO_DEFAULT(2)），
        // 六类 fallback 均非 OK，recovered=6。
        assertEquals(6, outcome.recoveredCount)
        assertTrue(outcome.crashFree)
    }

    /** 非法入参：负根数配 null 按最保守口径补零。 */
    @Test
    fun `负根数空值补零`() {
        val record = host.classify(null, BlankKind.NEGATIVE_STALKS)
        assertEquals(0.0, record.normalized, 1e-9)
    }

    /** 极巨配 null 落到阈值。 */
    @Test
    fun `极巨空值落阈值`() {
        val record = host.classify(null, BlankKind.EXTREME_HUGE)
        assertEquals(host.hugeLimit(), record.normalized, 1e-9)
    }

    /** 极微负值同样滤为零。 */
    @Test
    fun `负极微滤为零`() {
        val record = host.classify(-1e-13, BlankKind.EXTREME_TINY)
        assertEquals(0.0, record.normalized, 1e-9)
    }

    /** 空批量：总条数零，接住条数零，不抛异常。 */
    @Test
    fun `空批量归零`() {
        val outcome = host.batch(emptyList())
        assertEquals(0, outcome.records.size)
        assertEquals(0, outcome.recoveredCount)
        assertTrue(outcome.crashFree)
    }

    /** 幂等：同类同值连判两次，兜底动作与归一值一致。 */
    @Test
    fun `重复判定结果一致`() {
        val first = host.classify(-9.0, BlankKind.NEGATIVE_STALKS)
        val second = host.classify(-9.0, BlankKind.NEGATIVE_STALKS)
        assertEquals(first.fallback, second.fallback)
        assertEquals(first.normalized, second.normalized, 1e-9)
    }

    /** 统计层：混合批量接住率可算，分布码齐全。 */
    @Test
    fun `统计接住率与分布`() {
        val inputs = listOf(
            BlankKind.NORMAL to 4.0,
            BlankKind.ALL_NAN to Double.NaN,
            BlankKind.NEGATIVE_STALKS to -2.0
        )
        val s = stats.summarize(host.batch(inputs))
        assertEquals(3, s.total)
        assertEquals(2, s.recovered)
        assertTrue(stats.allHandled(s))
        assertEquals(1, stats.countByFallback(s, BlankFallback.NAN_REPLACED.code))
    }

    /** 空态统计：接住率归零，未处理判否。 */
    @Test
    fun `空态统计不崩`() {
        val s = stats.summarize(host.batch(emptyList()))
        assertEquals(0.0, s.recoveryRate, 1e-9)
        assertTrue(!stats.allHandled(s))
    }

    /** 归一值恒为有限数：六类兜底结果均非 NaN 非无穷。 */
    @Test
    fun `归一值恒有限`() {
        val inputs = listOf(
            BlankKind.EMPTY_STALKS to null,
            BlankKind.ZERO_CHANGES to 0.0,
            BlankKind.NEGATIVE_STALKS to -1.0,
            BlankKind.ALL_NAN to Double.NaN,
            BlankKind.EXTREME_HUGE to 3e15,
            BlankKind.EXTREME_TINY to 2e-13
        )
        host.batch(inputs).records.forEach { record ->
            assertTrue(record.normalized.isFinite())
        }
    }

    /** 边界：极微阈值 1e-9 等号不小于阈值，不滤零，原样保留。 */
    @Test
    fun `极微阈值等号不滤零`() {
        val record = host.classify(host.tinyLimit(), BlankKind.EXTREME_TINY)
        assertEquals(host.tinyLimit(), record.normalized, 1e-12)
    }

    /** 边界：极巨阈值 1e15 等号不超过阈值，不钳限，原样保留。 */
    @Test
    fun `极巨阈值等号不钳限`() {
        val record = host.classify(host.hugeLimit(), BlankKind.EXTREME_HUGE)
        assertEquals(host.hugeLimit(), record.normalized, 1e-9)
    }
}
