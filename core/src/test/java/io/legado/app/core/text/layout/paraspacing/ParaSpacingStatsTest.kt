package io.legado.app.core.text.layout.paraspacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段距缩进统计单测：计数、体裁分布、均值与峰值和输入一致；空序列归零；汇总累加加权。纯 JVM 夹具。
 */
class ParaSpacingStatsTest {

    private val base: ParaSpec =
        ParaSpec.of("PROSE", gapLines = 1, indentChars = 2, firstLineOnly = true)

    private fun sample(): ParaSpacingStats {
        val paras = listOf(
            ParaSpec.of("HEADING", 0, 0, false),
            ParaSpec.of("PROSE", 1, 2, true),
            ParaSpec.of("VERSE", 2, 0, false),
        )
        val unified = Unify.unify(paras, base)
        val gaps = unified.paras.map { Gap.gap(it.spec, lineHeightPx = 20f) }
        val indents = unified.paras.map {
            Indent.indent(it.spec, charWidthPx = 10f, lineWidthPx = 100f)
        }
        return ParaSpacingStats.record(unified, gaps, indents)
    }

    // ⑪ 统计与输入一致：段数、四类体裁、各标记计数、平均段距、平均缩进、最大缩进。
    @Test
    fun `record matches inputs`() {
        val stats = sample()

        assertEquals(3, stats.paraCount)
        assertEquals(1, stats.proseCount)
        assertEquals(1, stats.verseCount)
        assertEquals(0, stats.listCount)
        assertEquals(1, stats.headingCount)

        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.tooAiryCount)
        assertEquals(0, stats.snappedCount)
        assertEquals(1, stats.firstOnlyCount)
        assertEquals(2, stats.wholeParaCount)
        assertEquals(0, stats.tooDeepCount)
        assertEquals(2, stats.unifiedCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(1, stats.headingExtraCount)

        // 归一后段距：标题 0、标题后正文 1 行、诗行 0；行高 20px。
        assertEquals(20f / 3f, stats.averageGapPx, 1e-6f)
        assertEquals(20f / 3f, stats.averageIndentPx, 1e-6f)
        assertEquals(20f, stats.maxIndentPx, 1e-6f)
    }

    // 空输入：emptyCount 记 1，段数与均值归零，不除零。
    @Test
    fun `empty record stays zero`() {
        val unified = Unify.unify(emptyList(), base)
        val stats = ParaSpacingStats.record(unified, emptyList(), emptyList())

        assertEquals(1, stats.emptyCount)
        assertEquals(0, stats.paraCount)
        assertEquals(0f, stats.averageGapPx, 1e-6f)
        assertEquals(0f, stats.averageIndentPx, 1e-6f)
        assertEquals(0f, stats.maxIndentPx, 1e-6f)
    }

    // 汇总：计数累加，均值按段数加权，最大缩进取峰值。
    @Test
    fun `aggregate sums counts and weights averages`() {
        val stats = ParaSpacingStats.aggregate(listOf(sample(), sample()))

        assertEquals(6, stats.paraCount)
        assertEquals(2, stats.proseCount)
        assertEquals(2, stats.headingCount)
        assertEquals(2, stats.headingExtraCount)
        assertEquals(4, stats.unifiedCount)
        assertEquals(20f / 3f, stats.averageGapPx, 1e-6f)
        assertEquals(20f / 3f, stats.averageIndentPx, 1e-6f)
        assertEquals(20f, stats.maxIndentPx, 1e-6f)
    }
}
