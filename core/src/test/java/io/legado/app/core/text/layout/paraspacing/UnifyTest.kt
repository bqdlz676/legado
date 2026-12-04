package io.legado.app.core.text.layout.paraspacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段距归一单测：同类共享、相邻取小、空输入留痕、标题后加空距。纯 JVM 夹具。
 */
class UnifyTest {

    private val base: ParaSpec = ParaSpec.of("PROSE", gapLines = 1, indentChars = 2, firstLineOnly = true)

    // ⑩-a 连续同类段落共享同一 gap：段内取最小，被改动段标 unified。
    @Test
    fun `same kind run shares smallest gap`() {
        val paras = listOf(
            ParaSpec.of("PROSE", 1, 2, true),
            ParaSpec.of("PROSE", 2, 2, true),
            ParaSpec.of("PROSE", 1, 2, true),
        )
        val result = Unify.unify(paras, base)

        assertFalse(result.empty)
        assertEquals(1, result.paras[0].spec.gapLines)
        assertEquals(1, result.paras[1].spec.gapLines)
        assertEquals(1, result.paras[2].spec.gapLines)
        assertTrue(result.paras[1].unified)
        assertFalse(result.paras[0].unified)
        assertEquals(1, result.unifiedCount)
    }

    // ⑩-b 相邻两段 gap 不一致：取较小者，被改动段标 unified。
    @Test
    fun `adjacent mismatch takes smaller gap with unified`() {
        val paras = listOf(
            ParaSpec.of("PROSE", 2, 2, true),
            ParaSpec.of("VERSE", 1, 0, false),
        )
        val result = Unify.unify(paras, base)

        assertEquals(1, result.paras[0].spec.gapLines)
        assertEquals(1, result.paras[1].spec.gapLines)
        assertTrue(result.paras[0].unified)
        assertEquals(1, result.unifiedCount)
    }

    // ⑩-c 输入为空：标 empty，序列为空，计数归零。
    @Test
    fun `empty input marked empty`() {
        val result = Unify.unify(emptyList(), base)
        assertTrue(result.empty)
        assertTrue(result.paras.isEmpty())
        assertEquals(0, result.unifiedCount)
        assertEquals(0, result.headingExtraCount)
    }

    // ⑩-d HEADING 段后一段：强制加一行空距，标 headingExtra。
    @Test
    fun `paragraph after heading gets extra gap`() {
        val paras = listOf(
            ParaSpec.of("HEADING", 0, 0, false),
            ParaSpec.of("PROSE", 1, 2, true),
        )
        val result = Unify.unify(paras, base)

        assertFalse(result.paras[0].headingExtra)
        assertTrue(result.paras[1].headingExtra)
        // 相邻取小后为 0，标题后再补一行空距。
        assertEquals(1, result.paras[1].spec.gapLines)
        assertEquals(1, result.headingExtraCount)
    }
}
