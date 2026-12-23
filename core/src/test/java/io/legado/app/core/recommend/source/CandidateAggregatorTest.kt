package io.legado.app.core.recommend.source

import io.legado.app.core.recommend.source.CandidateAggregator.RawCandidate
import io.legado.app.core.recommend.source.CandidateAggregator.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CandidateAggregator] 聚合纯函数单测（纯 JVM，只用 org.junit）。断言落到归一字段、来源权重、
 * 合并计数、重复 / 非法清单；覆盖多源归一、跨源同 id 合并封顶、空白 id、重复副本、脏权重夹紧。
 */
class CandidateAggregatorTest {

    private val now: Long = 1_700_000_000_000L

    private fun raw(
        id: String,
        kind: SourceKind = SourceKind.SHELF,
        author: String = "",
        tags: Set<String> = emptySet(),
        progress: Double = 0.0,
        lastOpenedAt: Long = now,
        finished: Boolean = false,
        abandoned: Boolean = false,
        weight: Double = CandidateAggregator.DEFAULT_SOURCE_WEIGHT,
    ): RawCandidate = RawCandidate(
        kind, id, "书-$id", author, tags, null, progress, lastOpenedAt,
        finished, abandoned, weight,
    )

    @Test
    fun `多路不同条目归一并保留首源与默认权重`() {
        // 红点：归一丢字段 / 首源错位 / 权重未带入，本用例字段与计数断言会红。
        val result = CandidateAggregator.aggregate(
            listOf(
                raw("a", kind = SourceKind.SHELF, author = "鲁迅", tags = setOf("小说")),
                raw("b", kind = SourceKind.HISTORY, progress = 0.4),
            ),
        )
        assertEquals(2, result.candidates.size)
        val first = result.candidates.first()
        assertEquals("a", first.id)
        assertEquals(SourceKind.SHELF, first.firstSource)
        assertEquals(1, first.sourceCount)
        assertEquals(CandidateAggregator.DEFAULT_SOURCE_WEIGHT, first.mergedWeight, 1e-9)
        assertTrue(result.duplicatedIds.isEmpty())
        assertTrue(result.invalidIds.isEmpty())
    }

    @Test
    fun `同id跨源合并权重累加封顶且来源计数递增`() {
        // 红点：重复 id 覆盖首条字段，或权重不封顶 / 计数不增，本用例合并权重与计数断言会红。
        val result = CandidateAggregator.aggregate(
            listOf(
                raw("dup", kind = SourceKind.SHELF, author = "首位作者"),
                raw("dup", kind = SourceKind.TAG, weight = 1.0),
                raw("dup", kind = SourceKind.DISCOVERY, weight = 1.0),
            ),
        )
        assertEquals(1, result.candidates.size)
        val merged = result.candidates.first()
        assertEquals("首位作者", merged.author)
        assertEquals(3, merged.sourceCount)
        assertEquals(CandidateAggregator.SOURCE_WEIGHT_CAP, merged.mergedWeight, 1e-9)
        assertEquals(setOf(SourceKind.SHELF, SourceKind.TAG, SourceKind.DISCOVERY), merged.sourceWeights.keys)
        assertEquals(listOf("dup", "dup"), result.duplicatedIds)
    }

    @Test
    fun `空白id入非法清单重复id副本记重复清单`() {
        // 红点：空白 id 被当合法键，或重复副本不留痕，本用例清单断言会红。
        val result = CandidateAggregator.aggregate(
            listOf(raw("   "), raw("x"), raw("x")),
        )
        assertEquals(listOf("   "), result.invalidIds)
        assertEquals(listOf("x"), result.duplicatedIds)
        assertEquals(1, result.candidates.size)
    }

    @Test
    fun `负权重与非有限权重夹紧为0`() {
        // 红点：脏权重原样进入总分把候选带偏，本用例权重断言会红。
        val result = CandidateAggregator.aggregate(
            listOf(raw("neg", weight = -3.0), raw("nan", weight = Double.NaN)),
        )
        assertEquals(0.0, result.candidates.first { it.id == "neg" }.mergedWeight, 1e-9)
        assertEquals(0.0, result.candidates.first { it.id == "nan" }.mergedWeight, 1e-9)
    }
}
