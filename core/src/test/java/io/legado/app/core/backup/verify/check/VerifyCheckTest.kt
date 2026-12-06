package io.legado.app.core.backup.verify.check

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * check 包单测：单条裁决、整批四态、策略早停与上限、中文报告行。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class VerifyCheckTest {

    /** 夹具快捷构造单条结果。 */
    private fun item(path: String, verdict: Verdict, expected: ByteArray? = null, actual: ByteArray? = null) =
        VerifyItem(path = path, expected = expected, actual = actual, verdict = verdict)

    // —— 单条裁决 ——

    @Test
    fun `MATCH 计通过`() {
        assertTrue(item("a", Verdict.MATCH, byteArrayOf(1), byteArrayOf(1)).isOk())
    }

    @Test
    fun `MISMATCH 不计通过`() {
        assertFalse(item("a", Verdict.MISMATCH, byteArrayOf(1), byteArrayOf(2)).isOk())
    }

    @Test
    fun `MISSING 不计通过`() {
        assertFalse(item("a", Verdict.MISSING, byteArrayOf(1), null).isOk())
    }

    @Test
    fun `UNCHECKED 不计通过`() {
        assertFalse(item("a", Verdict.UNCHECKED, null, byteArrayOf(1)).isOk())
    }

    // —— 整批四态 ——

    @Test
    fun `全部通过落 ALL_PASS`() {
        val result = VerifyResult(listOf(item("a", Verdict.MATCH), item("b", Verdict.MATCH)))
        assertEquals(BatchState.ALL_PASS, result.state())
        assertEquals(2, result.passedCount())
        assertEquals(0, result.failedCount())
    }

    @Test
    fun `有通过有失败落 PARTIAL_FAIL`() {
        val result = VerifyResult(
            listOf(item("a", Verdict.MATCH), item("b", Verdict.MISMATCH)),
        )
        assertEquals(BatchState.PARTIAL_FAIL, result.state())
        assertEquals(1, result.passedCount())
        assertEquals(1, result.failedCount())
    }

    @Test
    fun `全部失败落 ALL_FAIL`() {
        val result = VerifyResult(
            listOf(item("a", Verdict.MISMATCH), item("b", Verdict.MISSING)),
        )
        assertEquals(BatchState.ALL_FAIL, result.state())
        assertEquals(0, result.passedCount())
        assertEquals(2, result.failedCount())
    }

    @Test
    fun `空清单落 EMPTY`() {
        assertEquals(BatchState.EMPTY, VerifyResult.EMPTY.state())
        assertEquals(0, VerifyResult.EMPTY.passedCount())
        assertEquals(0, VerifyResult.EMPTY.failedCount())
    }

    @Test
    fun `failures 只收不通过条目`() {
        val result = VerifyResult(
            listOf(
                item("a", Verdict.MATCH),
                item("b", Verdict.MISMATCH),
                item("c", Verdict.UNCHECKED),
            ),
        )
        assertEquals(2, result.failures().size)
        assertEquals("b", result.failures()[0].path)
        assertEquals("c", result.failures()[1].path)
    }

    // —— 策略：早停与上限 ——

    @Test
    fun `继续不限策略失败再多也不停`() {
        assertFalse(VerifyPolicy.CONTINUE_NO_LIMIT.shouldStop(999))
        assertTrue(VerifyPolicy.CONTINUE_NO_LIMIT.withinLimit(999))
    }

    @Test
    fun `首个失败即停策略零失败不停一失败即停`() {
        assertFalse(VerifyPolicy.STOP_ON_FIRST.shouldStop(0))
        assertTrue(VerifyPolicy.STOP_ON_FIRST.shouldStop(1))
    }

    @Test
    fun `失败上限达到才停`() {
        val policy = VerifyPolicy(stopOnFirstFailure = false, maxFailures = 2)
        assertFalse(policy.shouldStop(1))
        assertTrue(policy.shouldStop(2))
        assertTrue(policy.withinLimit(1))
        assertFalse(policy.withinLimit(2))
    }

    @Test
    fun `上限脏值抬到一无异常`() {
        // 0 与负数都抬到 1：一条都不许失败的语义太苛刻，且旧实现会抛 IAE，违背脏数据先钳后算。
        assertEquals(1, VerifyPolicy(stopOnFirstFailure = false, maxFailures = 0).maxFailures)
        assertEquals(1, VerifyPolicy(stopOnFirstFailure = false, maxFailures = -7).maxFailures)
        val clamped = VerifyPolicy(stopOnFirstFailure = false, maxFailures = -7)
        assertFalse(clamped.shouldStop(0))
        assertTrue(clamped.shouldStop(1))
    }

    // —— 中文报告行 ——

    @Test
    fun `全通过报告首行写全通过`() {
        val result = VerifyResult(listOf(item("a", Verdict.MATCH)))
        val lines = VerifyReport.lines(result)
        assertEquals("校验结论：全通过", lines[0])
        assertTrue(lines[1].contains("通过 1"))
    }

    @Test
    fun `失败明细行带路径与裁决措辞`() {
        val result = VerifyResult(
            listOf(item("books/a", Verdict.MISMATCH, byteArrayOf(1), byteArrayOf(2))),
        )
        val detail = VerifyReport.lines(result).last()
        assertTrue(detail.contains("books/a"))
        assertTrue(detail.contains("摘要不符"))
    }

    @Test
    fun `缺失摘要在报告里写无`() {
        val result = VerifyResult(listOf(item("books/b", Verdict.MISSING, byteArrayOf(1), null)))
        val detail = VerifyReport.lines(result).last()
        assertTrue(detail.contains("实际 无"))
    }

    @Test
    fun `空清单报告只有结论与汇总两行`() {
        val lines = VerifyReport.lines(VerifyResult.EMPTY)
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("空清单"))
    }
}
