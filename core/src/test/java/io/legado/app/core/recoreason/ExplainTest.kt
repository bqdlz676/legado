package io.legado.app.core.recoreason

import io.legado.app.core.recoreason.explain.ExplainCandidate
import io.legado.app.core.recoreason.explain.ExplainMark
import io.legado.app.core.recoreason.explain.ExplainPicker
import io.legado.app.core.recoreason.explain.ExplainReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recoreason/explain 单测（纯 JVM，只用 org.junit）。
 * 覆盖：分数降序 TopN、同分按因子序、无理由通用兜底、候选内理由分量截断、
 * 空输入留痕、limit 零不截断、未列因子排末位、同分量因子键字典序、兜底计数与留痕一致。
 */
class ExplainTest {

    private fun candidate(
        id: String,
        score: Double,
        reasons: List<ExplainReason> = emptyList(),
    ) = ExplainCandidate(id = id, score = score, reasons = reasons)

    private fun reason(factorKey: String, weight: Double, text: String = "推荐理由") =
        ExplainReason(factorKey = factorKey, text = text, weight = weight)

    @Test
    fun `按分数降序挑拣 TopN`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate("a1", 0.9, listOf(reason("tag", 1.0))),
                candidate("a2", 0.8, listOf(reason("tag", 1.0))),
                candidate("a3", 0.7, listOf(reason("tag", 1.0))),
            ),
            factorOrder = listOf("tag"),
            limit = 2,
        )
        assertEquals(2, result.items.size)
        assertEquals("a1", result.items.first().candidateId)
    }

    @Test
    fun `同分按因子序排列`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate("a1", 0.8, listOf(reason("author", 1.0))),
                candidate("a2", 0.8, listOf(reason("tag", 1.0))),
            ),
            factorOrder = listOf("tag", "author"),
        )
        assertEquals("a2", result.items.first().candidateId)
        assertEquals("a1", result.items.last().candidateId)
    }

    @Test
    fun `无理由候选挂通用兜底句`() {
        val result = ExplainPicker.pick(
            candidates = listOf(candidate("a1", 0.8)),
            factorOrder = listOf("tag"),
        )
        val item = result.items.first()
        assertEquals(ExplainMark.FALLBACK, item.mark)
        assertEquals(1, item.reasons.size)
        assertEquals(ExplainPicker.GENERIC_FACTOR_KEY, item.reasons.first().factorKey)
        assertTrue(item.reasons.first().text.contains(ExplainPicker.GENERIC_REASON_TEXT))
        assertEquals(1, result.fallbackCount)
    }

    @Test
    fun `候选内理由按分量截断`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate(
                    "a1",
                    0.9,
                    listOf(reason("author", 0.4), reason("tag", 0.9)),
                ),
            ),
            factorOrder = listOf("tag"),
            reasonCount = 1,
        )
        assertEquals(1, result.items.first().reasons.size)
        assertEquals("tag", result.items.first().reasons.first().factorKey)
    }

    @Test
    fun `空输入留痕空队列`() {
        val result = ExplainPicker.pick(emptyList(), factorOrder = listOf("tag"))
        assertTrue(result.items.isEmpty())
        assertEquals(1, result.trace.size)
        assertEquals(ExplainMark.EMPTY_INPUT, result.trace.first().mark)
    }

    @Test
    fun `limit 零不截断候选`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate("a1", 0.9, listOf(reason("tag", 1.0))),
                candidate("a2", 0.8, listOf(reason("tag", 1.0))),
                candidate("a3", 0.7, listOf(reason("tag", 1.0))),
            ),
            factorOrder = listOf("tag"),
            limit = 0,
        )
        assertEquals(3, result.items.size)
    }

    @Test
    fun `因子序未列入排末位`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate("a1", 0.8, listOf(reason("series", 1.0))),
                candidate("a2", 0.8, listOf(reason("tag", 1.0))),
            ),
            factorOrder = listOf("tag"),
        )
        assertEquals("a2", result.items.first().candidateId)
        assertEquals("a1", result.items.last().candidateId)
    }

    @Test
    fun `同分量理由按因子键字典序`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate(
                    "a1",
                    0.9,
                    listOf(reason("b", 0.5), reason("a", 0.5)),
                ),
            ),
            factorOrder = listOf("tag"),
        )
        assertEquals("a", result.items.first().reasons.first().factorKey)
    }

    @Test
    fun `兜底计数与留痕条数一致`() {
        val result = ExplainPicker.pick(
            candidates = listOf(
                candidate("a1", 0.8),
                candidate("a2", 0.7, listOf(reason("tag", 1.0))),
                candidate("a3", 0.6),
            ),
            factorOrder = listOf("tag"),
        )
        val fallbackTrace = result.trace.count { it.mark == ExplainMark.FALLBACK }
        assertEquals(result.fallbackCount, fallbackTrace)
        assertEquals(2, result.fallbackCount)
    }
}
