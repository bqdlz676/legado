package io.legado.app.core.a2.annotate2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * annotate2 三件（Span / Style / AnnotateStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：互不相交 DISJOINT、完全包含 ABSORBED、部分重叠 MERGED
 * 取并集；样式高优先级覆盖低优先级，同级冲突标 conflict 保留先入者；统计计数与平均
 * 长度逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Annotate2Test {

    /** 正常：互不相交区间判 DISJOINT。 */
    @Test
    fun disjointRangesAreDisjoint() {
        val result = SpanRelations.relate(AnnotationSpan(2, 5), AnnotationSpan(8, 10))
        assertEquals(SpanRelation.DISJOINT, result.relation)
    }

    /** 正常：外层完全包住内层，判 ABSORBED。 */
    @Test
    fun outerContainsInnerIsAbsorbed() {
        val result = SpanRelations.relate(AnnotationSpan(1, 10), AnnotationSpan(3, 6))
        assertEquals(SpanRelation.ABSORBED, result.relation)
    }

    /** 边界：两端相等互为包含，判 ABSORBED。 */
    @Test
    fun equalRangesAreAbsorbed() {
        val result = SpanRelations.relate(AnnotationSpan(3, 6), AnnotationSpan(3, 6))
        assertEquals(SpanRelation.ABSORBED, result.relation)
    }

    /** 正常：部分重叠判 MERGED，并集取两端 min/max。 */
    @Test
    fun partialOverlapIsMergedWithUnion() {
        val result = SpanRelations.relate(AnnotationSpan(2, 6), AnnotationSpan(4, 9))
        assertEquals(SpanRelation.MERGED, result.relation)
        assertEquals(2, result.union.start)
        assertEquals(9, result.union.end)
    }

    /** 边界：端点相接不算重叠，判 DISJOINT，并集仍取 min/max。 */
    @Test
    fun touchingEndsAreDisjoint() {
        val result = SpanRelations.relate(AnnotationSpan(2, 5), AnnotationSpan(5, 8))
        assertEquals(SpanRelation.DISJOINT, result.relation)
        assertEquals(2, result.union.start)
        assertEquals(8, result.union.end)
    }

    /** 正常：来者级别更高，覆盖既有，胜者为来者。 */
    @Test
    fun higherLevelUpgradesExisting() {
        val resolution = StyleResolver.resolve(
            AnnotationStyle(StyleLevel.UNDERLINE, "线"),
            AnnotationStyle(StyleLevel.HIGHLIGHT, "Highlight"),
        )
        assertEquals(StyleDecision.UPGRADE_INCOMING, resolution.decision)
        assertEquals(StyleLevel.HIGHLIGHT, resolution.winner.level)
        assertFalse(resolution.conflict)
    }

    /** 正常：来者级别更低，拒绝降级，保留既有胜者。 */
    @Test
    fun lowerLevelDowngradeIsRejected() {
        val resolution = StyleResolver.resolve(
            AnnotationStyle(StyleLevel.ANNOTATION, "注"),
            AnnotationStyle(StyleLevel.UNDERLINE, "线"),
        )
        assertEquals(StyleDecision.DOWNGRADE_REJECTED, resolution.decision)
        assertEquals(StyleLevel.ANNOTATION, resolution.winner.level)
        assertFalse(resolution.conflict)
    }

    /** 非法：同级相叠标 conflict，保留先入者，不被后入覆盖。 */
    @Test
    fun sameLevelConflictKeepsFirstIn() {
        val resolution = StyleResolver.resolve(
            AnnotationStyle(StyleLevel.HIGHLIGHT, "先"),
            AnnotationStyle(StyleLevel.HIGHLIGHT, "后"),
        )
        assertEquals(StyleDecision.CONFLICT_KEEP_FIRST, resolution.decision)
        assertEquals("先", resolution.winner.label)
        assertTrue(resolution.conflict)
    }

    /** 对账：关系计数区分 absorbed 与 merged，互不相交不计。 */
    @Test
    fun statsCountAbsorbedAndMerged() {
        val recorder = AnnotateStatsRecorder()
        recorder.recordRelation(SpanRelations.relate(AnnotationSpan(1, 10), AnnotationSpan(3, 6)))
        recorder.recordRelation(SpanRelations.relate(AnnotationSpan(2, 6), AnnotationSpan(4, 9)))
        recorder.recordRelation(SpanRelations.relate(AnnotationSpan(2, 5), AnnotationSpan(8, 10)))
        val stats = recorder.snapshot()
        assertEquals(1L, stats.absorbedCount)
        assertEquals(1L, stats.mergedCount)
    }

    /** 对账：同级冲突计入 conflict，平均区间长度按标注条数摊。 */
    @Test
    fun statsCountConflictAndAverageLength() {
        val recorder = AnnotateStatsRecorder()
        recorder.record(AnnotationSpan(0, 4))
        recorder.record(AnnotationSpan(1, 5))
        recorder.recordStyle(
            StyleResolver.resolve(
                AnnotationStyle(StyleLevel.HIGHLIGHT, "先"),
                AnnotationStyle(StyleLevel.HIGHLIGHT, "后"),
            ),
        )
        val stats = recorder.snapshot()
        assertEquals(2L, stats.annotateCount)
        assertEquals(1L, stats.conflictCount)
        assertEquals((4.0 + 4.0) / 2.0, stats.avgLength, 1e-9)
    }

    /** 兜底：无记录时平均长度返 0，不除零。 */
    @Test
    fun emptyRecorderBaselineIsZero() {
        val stats = AnnotateStatsRecorder().snapshot()
        assertEquals(0.0, stats.avgLength, 1e-9)
        assertEquals(AnnotateStats.Empty, stats)
    }
}
