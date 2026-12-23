package io.legado.app.core.recoreason

import io.legado.app.core.recoreason.why.WhyDedup
import io.legado.app.core.recoreason.why.WhyFiller
import io.legado.app.core.recoreason.why.WhyMark
import io.legado.app.core.recoreason.why.WhyReason
import io.legado.app.core.recoreason.why.WhyTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recoreason/why 单测（纯 JVM，只用 org.junit）。
 * 覆盖：槽位全命中实填、缺参兜底词与缺失留痕、空白取值视同缺参、重复槽位记一次、
 * 构造校验、文案归一去重保首条、异文不去重、空输入。
 */
class WhyTest {

    private fun template(
        id: String = "tpl-1",
        text: String = "喜欢{tag}的{author}",
        slots: Set<String> = setOf("tag", "author"),
    ) = WhyTemplate(templateId = id, text = text, slots = slots)

    private fun reason(id: String, text: String, factorKey: String = "tag") =
        WhyReason(
            id = id,
            text = text,
            factorKey = factorKey,
            mark = WhyMark.TEMPLATE_FILLED,
            missingSlots = emptyList(),
        )

    @Test
    fun `模板槽位全部命中实填`() {
        val outcome = WhyFiller.fill(
            template(),
            params = mapOf("tag" to "武侠", "author" to "金庸"),
            reasonId = "r-1",
            factorKey = "tag",
        )
        assertEquals(WhyMark.TEMPLATE_FILLED, outcome.mark)
        assertTrue(outcome.missingSlots.isEmpty())
        assertTrue(outcome.text.contains("武侠"))
        assertTrue(outcome.text.contains("金庸"))
    }

    @Test
    fun `缺参槽位走中性兜底并留痕`() {
        val outcome = WhyFiller.fill(
            template(),
            params = mapOf("tag" to "武侠"),
            reasonId = "r-2",
            factorKey = "tag",
        )
        assertEquals(WhyMark.SLOT_FALLBACK, outcome.mark)
        assertTrue(outcome.missingSlots.contains("author"))
        assertTrue(outcome.text.contains(WhyFiller.SLOT_FALLBACK_WORD))
    }

    @Test
    fun `取值空白视同缺参`() {
        val outcome = WhyFiller.fill(
            template(),
            params = mapOf("tag" to "  ", "author" to "金庸"),
            reasonId = "r-3",
            factorKey = "tag",
        )
        assertEquals(WhyMark.SLOT_FALLBACK, outcome.mark)
        assertTrue(outcome.missingSlots.contains("tag"))
        assertFalse(outcome.missingSlots.contains("author"))
    }

    @Test
    fun `重复缺失槽位只记一次`() {
        val repeated = WhyTemplate(
            templateId = "tpl-2",
            text = "{tag}配{tag}",
            slots = setOf("tag"),
        )
        val outcome = WhyFiller.fill(repeated, params = emptyMap(), reasonId = "r-4", factorKey = "tag")
        assertEquals(1, outcome.missingSlots.size)
        assertEquals("tag", outcome.missingSlots.first())
    }

    @Test
    fun `模板空白标识构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            WhyTemplate(templateId = "  ", text = "喜欢{tag}", slots = setOf("tag"))
        }
    }

    @Test
    fun `去重保首条丢弃重复文案`() {
        val result = WhyDedup.dedupe(
            listOf(
                reason("r-1", "喜欢武侠的金庸"),
                reason("r-2", "喜欢武侠的金庸"),
            ),
        )
        assertEquals(1, result.kept.size)
        assertEquals(1, result.droppedCount)
        assertEquals("r-1", result.kept.first().id)
    }

    @Test
    fun `连续空白折叠后判重`() {
        val result = WhyDedup.dedupe(
            listOf(
                reason("r-1", "武侠 小说"),
                reason("r-2", "武侠  小说"),
            ),
        )
        assertEquals(1, result.kept.size)
        assertEquals(1, result.droppedCount)
    }

    @Test
    fun `异文文案不去重`() {
        val result = WhyDedup.dedupe(
            listOf(
                reason("r-1", "喜欢武侠的金庸"),
                reason("r-2", "喜欢科幻的古龙"),
            ),
        )
        assertEquals(2, result.kept.size)
        assertEquals(0, result.droppedCount)
    }

    @Test
    fun `空输入去重返空回执`() {
        val result = WhyDedup.dedupe(emptyList())
        assertTrue(result.kept.isEmpty())
        assertEquals(0, result.droppedCount)
    }

    @Test
    fun `回执文案与因子键恒非空白`() {
        val outcome = WhyFiller.fill(template(), params = emptyMap(), reasonId = "r-9", factorKey = "tag")
        assertTrue(outcome.text.isNotBlank())
        assertTrue(outcome.factorKey.isNotBlank())
    }
}
