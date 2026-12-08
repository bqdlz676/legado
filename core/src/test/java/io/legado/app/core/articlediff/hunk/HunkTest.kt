package io.legado.app.core.articlediff.hunk

import io.legado.app.core.articlediff.hunk.HunkMerger.HunkAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HunkMerger] 差异区间归并纯函数单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：MATCH / INSERT / DELETE / REPLACE 分类、移动识别不判删增、
 * 相邻同类区并、重复段移动只配一次、nowMs 留存。
 */
class HunkTest {

    @Test
    fun `全一致条目记匹配区间`() {
        val anchors = listOf(
            HunkAnchor("甲", "甲", matched = true),
            HunkAnchor("乙", "乙", matched = true),
        )
        val result = HunkMerger.analyze(anchors, 1L)
        // matchCount 数归并后的 MATCH 区间：两条相邻 matched 已并为一个区间，故为 1，不是条目数 2。
        assertEquals(1, result.matchCount)
        assertEquals(0, result.insertCount)
        assertEquals(0, result.deleteCount)
        assertEquals(0, result.replaceCount)
    }

    @Test
    fun `左侧独有记删除区间`() {
        val result = HunkMerger.analyze(
            listOf(HunkAnchor(leftText = "甲", rightText = null, matched = false)),
            2L,
        )
        assertEquals(1, result.deleteCount)
    }

    @Test
    fun `右侧独有记新增区间`() {
        val result = HunkMerger.analyze(
            listOf(HunkAnchor(leftText = null, rightText = "乙", matched = false)),
            3L,
        )
        assertEquals(1, result.insertCount)
    }

    @Test
    fun `同位不同文记替换区间`() {
        val result = HunkMerger.analyze(
            listOf(HunkAnchor(leftText = "旧", rightText = "新", matched = false)),
            4L,
        )
        assertEquals(1, result.replaceCount)
    }

    @Test
    fun `同文本挪位置识别为移动不判删增`() {
        val anchors = listOf(
            HunkAnchor(leftText = "挪", rightText = null, matched = false),
            HunkAnchor(leftText = null, rightText = "挪", matched = false),
        )
        val result = HunkMerger.analyze(anchors, 5L)
        assertEquals(2, result.movedCount)
        assertEquals(0, result.deleteCount)
        assertEquals(0, result.insertCount)
        assertTrue(result.hunks.any { it.kind == HunkKind.MOVED })
    }

    @Test
    fun `相邻同类条目合并为一个区间并留痕并入条数`() {
        val anchors = listOf(
            HunkAnchor(leftText = null, rightText = "a", matched = false),
            HunkAnchor(leftText = null, rightText = "b", matched = false),
        )
        val result = HunkMerger.analyze(anchors, 6L)
        assertEquals(1, result.insertCount)
        assertEquals(1, result.collapsedCount)
        assertEquals(2, result.hunks.first().rightTexts.size)
    }

    @Test
    fun `不同类别相邻不合并`() {
        val anchors = listOf(
            HunkAnchor(leftText = null, rightText = "a", matched = false),
            HunkAnchor(leftText = "b", rightText = null, matched = false),
        )
        val result = HunkMerger.analyze(anchors, 7L)
        assertEquals(2, result.hunks.size)
    }

    @Test
    fun `空锚点清单产出空区间`() {
        val result = HunkMerger.analyze(emptyList(), 8L)
        assertTrue(result.hunks.isEmpty())
        assertEquals(0, result.movedCount)
    }

    @Test
    fun `nowMs 原样留存不取系统钟`() {
        val result = HunkMerger.analyze(emptyList(), 42L)
        assertEquals(42L, result.nowMs)
    }

    @Test
    fun `移动区间两侧文本并存可回源`() {
        val anchors = listOf(
            HunkAnchor(leftText = "挪", rightText = null, matched = false),
            HunkAnchor(leftText = null, rightText = "挪", matched = false),
        )
        val moved = HunkMerger.analyze(anchors, 9L).hunks.first { it.kind == HunkKind.MOVED }
        assertTrue(moved.leftTexts.contains("挪"))
        assertTrue(moved.rightTexts.contains("挪"))
    }

    @Test
    fun `重复段落移动只配一次其余仍记删除`() {
        val anchors = listOf(
            HunkAnchor(leftText = "x", rightText = null, matched = false),
            HunkAnchor(leftText = "x", rightText = null, matched = false),
            HunkAnchor(leftText = null, rightText = "x", matched = false),
        )
        val result = HunkMerger.analyze(anchors, 10L)
        assertEquals(2, result.movedCount)
        assertEquals(1, result.deleteCount)
    }
}
