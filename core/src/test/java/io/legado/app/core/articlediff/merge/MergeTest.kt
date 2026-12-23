package io.legado.app.core.articlediff.merge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArticleMerger] 正文合并纯函数单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：一致段 / 左右独有、冲突段按偏好定来源且两侧留存、
 * 守恒校验、空白段剔除、偏好 null 按 BOTH 兜底、重复段按条数守恒。
 */
class MergeTest {

    @Test
    fun `一致段记 BOTH 且无冲突`() {
        val result = ArticleMerger.merge(listOf("甲"), listOf("甲"), MergePreference.LEFT_FIRST, 1L)
        assertEquals(1, result.segments.size)
        assertEquals(MergedSegment.Source.BOTH, result.segments.first().source)
        assertFalse(result.segments.first().conflict)
    }

    @Test
    fun `左侧独有段留存 LEFT`() {
        val result = ArticleMerger.merge(listOf("甲"), emptyList(), MergePreference.BOTH, 2L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.LEFT, seg.source)
        assertEquals("甲", seg.leftText)
        assertTrue(seg.rightText.isEmpty())
    }

    @Test
    fun `右侧独有段留存 RIGHT`() {
        val result = ArticleMerger.merge(emptyList(), listOf("乙"), MergePreference.BOTH, 3L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.RIGHT, seg.source)
        assertEquals("乙", seg.rightText)
        assertTrue(seg.leftText.isEmpty())
    }

    @Test
    fun `冲突段 LEFT_FIRST 取左侧但两侧原文留存`() {
        val result = ArticleMerger.merge(listOf("旧"), listOf("新"), MergePreference.LEFT_FIRST, 4L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.LEFT, seg.source)
        assertEquals("旧", seg.leftText)
        assertEquals("新", seg.rightText)
        assertTrue(seg.conflict)
    }

    @Test
    fun `冲突段 RIGHT_FIRST 取右侧`() {
        val result = ArticleMerger.merge(listOf("旧"), listOf("新"), MergePreference.RIGHT_FIRST, 5L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.RIGHT, seg.source)
        assertTrue(seg.conflict)
    }

    @Test
    fun `冲突段 BOTH 两侧并存`() {
        val result = ArticleMerger.merge(listOf("旧"), listOf("新"), MergePreference.BOTH, 6L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.BOTH, seg.source)
        assertTrue(seg.conflict)
    }

    @Test
    fun `混合输入守恒且只记一处冲突`() {
        val left = listOf("甲", "旧", "独左")
        val right = listOf("甲", "新")
        val result = ArticleMerger.merge(left, right, MergePreference.LEFT_FIRST, 7L)
        assertTrue(result.conserved)
        assertEquals(1, result.conflictCount)
    }

    @Test
    fun `留存计数两侧各自不丢段`() {
        val left = listOf("甲", "旧", "独左")
        val right = listOf("甲", "新")
        val result = ArticleMerger.merge(left, right, MergePreference.BOTH, 8L)
        assertEquals(3, result.retainedLeftCount)
        assertEquals(2, result.retainedRightCount)
    }

    @Test
    fun `双侧空清单空段且守恒成立`() {
        val result = ArticleMerger.merge(emptyList(), emptyList(), MergePreference.BOTH, 9L)
        assertTrue(result.segments.isEmpty())
        assertTrue(result.conserved)
    }

    @Test
    fun `空白段剔除不进结果稿`() {
        val result = ArticleMerger.merge(listOf(" ", "甲"), listOf("", "甲"), MergePreference.BOTH, 10L)
        assertEquals(1, result.segments.size)
        assertTrue(result.conserved)
    }

    @Test
    fun `偏好 null 按 BOTH 兜底两侧留存`() {
        val result = ArticleMerger.merge(listOf("旧"), listOf("新"), null, 11L)
        val seg = result.segments.first()
        assertEquals(MergedSegment.Source.BOTH, seg.source)
        assertTrue(seg.conflict)
        assertEquals("旧", seg.leftText)
        assertEquals("新", seg.rightText)
    }

    @Test
    fun `重复段守恒按条数核对不去重`() {
        val result = ArticleMerger.merge(listOf("同", "同"), listOf("同", "同"), MergePreference.BOTH, 12L)
        assertTrue(result.conserved)
        assertEquals(2, result.segments.size)
        assertEquals(2, result.retainedLeftCount)
    }
}
