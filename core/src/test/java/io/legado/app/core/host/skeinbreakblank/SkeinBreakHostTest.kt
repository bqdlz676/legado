package io.legado.app.core.host.skeinbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底场景测试：逐场景验证出口字段确定、非空、落在工程区间。
 */
class SkeinBreakHostTest {

    private fun model(
        count: Int = 10,
        rate: Double = 0.3,
        circumference: Double = 1.0,
        target: Double = 100.0
    ) = SkeinBreakModel(count, rate, circumference, target)

    @Test
    fun `空丝车计数归零 其余参数收口`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.EMPTY_REEL,
            model(count = 0)
        )
        assertEquals(0, dossier.recoveredCount)
        assertEquals(0.3, dossier.recoveredRate, 1e-9)
    }

    @Test
    fun `零茧层率比例固定为零`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.ZERO_SHELL_RATE,
            model(rate = 0.0)
        )
        assertEquals(0.0, dossier.recoveredRate, 1e-9)
    }

    @Test
    fun `负茧数夹到下界零`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.NEGATIVE_COCOON,
            model(count = -7)
        )
        assertEquals(0, dossier.recoveredCount)
    }

    @Test
    fun `全 NaN 回退工艺默认常量`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.ALL_NAN,
            model(
                rate = Double.NaN,
                circumference = Double.NaN,
                target = Double.NaN
            )
        )
        assertEquals(SkeinBreakModel.DEFAULT_RATE, dossier.recoveredRate, 1e-9)
        assertEquals(SkeinBreakModel.DEFAULT_CIRCUMFERENCE, dossier.recoveredCircumference, 1e-9)
        assertEquals(0.0, dossier.recoveredTarget, 1e-9)
    }

    @Test
    fun `极巨各字段夹到工程上限`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.OVERSIZED,
            model(
                count = 9_999_999,
                rate = 2.0,
                circumference = 500.0,
                target = 9_000_000_000.0
            )
        )
        assertEquals(SkeinBreakModel.COUNT_MAX, dossier.recoveredCount)
        assertEquals(SkeinBreakModel.RATE_MAX, dossier.recoveredRate, 1e-9)
        assertEquals(SkeinBreakModel.CIRCUMFERENCE_MAX, dossier.recoveredCircumference, 1e-9)
        assertEquals(SkeinBreakModel.TARGET_MAX, dossier.recoveredTarget, 1e-9)
    }

    @Test
    fun `极微各字段夹到工程下限`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.TINY,
            model(count = -5, rate = -1.0, circumference = 0.001, target = -3.0)
        )
        assertEquals(0, dossier.recoveredCount)
        assertEquals(SkeinBreakModel.RATE_MIN, dossier.recoveredRate, 1e-9)
        assertEquals(SkeinBreakModel.CIRCUMFERENCE_MIN, dossier.recoveredCircumference, 1e-9)
        assertEquals(0.0, dossier.recoveredTarget, 1e-9)
    }

    @Test
    fun `出口字段全部非空`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.ALL_NAN, model())
        assertNotNull(dossier.caseCode)
        assertNotNull(dossier.note)
    }

    @Test
    fun `六种场景逐一兜底均不抛异常`() {
        SkeinBreakCase.values().forEach { kase ->
            val dossier = SkeinBreakHost.settle(kase, model())
            assertNotNull(dossier)
        }
    }

    @Test
    fun `两次兜底结果一致 幂等`() {
        val first = SkeinBreakHost.settle(SkeinBreakCase.OVERSIZED, model())
        val second = SkeinBreakHost.settle(SkeinBreakCase.OVERSIZED, model())
        assertEquals(first.recoveredCount, second.recoveredCount)
        assertEquals(first.recoveredRate, second.recoveredRate, 1e-9)
        assertEquals(first.recoveredCircumference, second.recoveredCircumference, 1e-9)
    }

    @Test
    fun `兜底后计数恒非负`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.NEGATIVE_COCOON, model(count = -100))
        assertTrue(dossier.recoveredCount >= 0)
    }

    @Test
    fun `兜底后比例落在零到一`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.OVERSIZED, model(rate = 5.0))
        assertTrue(dossier.recoveredRate in 0.0..1.0)
    }

    @Test
    fun `兜底后周长恒为正`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.TINY, model(circumference = 0.0))
        assertTrue(dossier.recoveredCircumference > 0.0)
    }

    @Test
    fun `场景 code 原样保留`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.EMPTY_REEL, model())
        assertEquals("空丝车", dossier.caseCode)
    }

    @Test
    fun `六种场景处置说明互不相同`() {
        val notes = SkeinBreakCase.values().map { kase ->
            SkeinBreakHost.settle(kase, model()).note
        }
        assertEquals(6, notes.distinct().size)
    }

    @Test
    fun `确定标记恒为真`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.ALL_NAN, model())
        assertTrue(dossier.deterministic)
    }

    @Test
    fun `兜底后目标长恒非负`() {
        val dossier = SkeinBreakHost.settle(SkeinBreakCase.TINY, model(target = -20.0))
        assertTrue(dossier.recoveredTarget >= 0.0)
    }

    // 主路径：周长 0.1、比例 0.0、目标 0.0 为下界等号合法，常规收口回读原值不夹。
    @Test
    fun `lower bound equal values stay unclamped`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.EMPTY_REEL,
            model(rate = 0.0, circumference = 0.1, target = 0.0)
        )
        assertEquals(0.0, dossier.recoveredRate, 1e-9)
        assertEquals(0.1, dossier.recoveredCircumference, 1e-9)
        assertEquals(0.0, dossier.recoveredTarget, 1e-9)
    }

    // 边界：周长 100.0、比例 1.0、目标上限为上界等号合法，常规收口回读原值不夹。
    @Test
    fun `upper bound equal values stay unclamped`() {
        val dossier = SkeinBreakHost.settle(
            SkeinBreakCase.EMPTY_REEL,
            model(
                rate = 1.0,
                circumference = 100.0,
                target = SkeinBreakModel.TARGET_MAX
            )
        )
        assertEquals(1.0, dossier.recoveredRate, 1e-9)
        assertEquals(100.0, dossier.recoveredCircumference, 1e-9)
        assertEquals(SkeinBreakModel.TARGET_MAX, dossier.recoveredTarget, 1e-9)
    }
}
