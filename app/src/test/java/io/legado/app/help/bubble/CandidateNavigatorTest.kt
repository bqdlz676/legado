package io.legado.app.help.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 候选「还有 N 种解释」循环 / 列表导航验收（切片-02 §4：顶部一行「还有 N 种解释」，
 * 点击循环或弹列表）。
 *
 * 覆盖：剩余计数与文案、首尾相接循环、按裸 query 点选定位、空表 / 单项边界。
 */
class CandidateNavigatorTest {

    private fun candidates() = listOf(
        BubbleCandidate(query = "晋", display = "晋（诸侯国）"),
        BubbleCandidate(query = "晋州", display = "晋州（地名）"),
        BubbleCandidate(query = "晋卿", display = "晋卿（典故）"),
    )

    // ---------- 1. 剩余计数与顶部文案 ----------

    @Test
    fun `多候选 剩余数为总数减一 文案还有 N 种解释`() {
        val cycle = BubbleCandidateCycle(candidates())
        assertEquals(3, cycle.size)
        assertEquals(2, cycle.remaining)
        assertEquals("还有 2 种解释", cycle.remainingLabel)
        assertEquals("晋", cycle.current?.query)
    }

    // ---------- 2. 循环切换：首尾相接 ----------

    @Test
    fun `next prev 首尾相接循环 回到首项`() {
        val cycle = BubbleCandidateCycle(candidates())

        assertEquals("晋州", cycle.next()?.query)
        assertEquals("晋卿", cycle.next()?.query)
        // 再右切一圈回到首项。
        assertEquals("晋", cycle.next()?.query)

        // 首项左切回退到末项。
        assertEquals("晋卿", cycle.prev()?.query)
    }

    // ---------- 3. 点选列表条目：按裸 query 定位 ----------

    @Test
    fun `select 按裸 query 定位 当前项切换 未知 query 不改下标`() {
        val cycle = BubbleCandidateCycle(candidates())

        assertEquals("晋州", cycle.select("晋州")?.query)
        assertEquals(1, cycle.index)

        assertNull(cycle.select("无此候选"))
        assertEquals("晋州", cycle.current?.query)
    }

    // ---------- 4. 边界：空表 / 单项 ----------

    @Test
    fun `空表 无候选可切 返回 null 文案仅此一种`() {
        val cycle = BubbleCandidateCycle(emptyList())
        assertEquals(0, cycle.size)
        assertEquals(0, cycle.remaining)
        assertNull(cycle.current)
        assertNull(cycle.next())
        assertNull(cycle.prev())
        assertEquals("仅此一种解释", cycle.remainingLabel)
    }

    // ---------- 5. 气泡候选清单经 candidateCycle 暴露 ----------

    @Test
    fun `气泡候选清单 经 candidateCycle 暴露剩余数与循环`() {
        val content = BubbleContent(
            kind = BubbleKind.WORD,
            token = "晋",
            phonetic = null,
            headline = "晋",
            body = "",
            detail = "",
            actions = emptyList(),
            candidates = candidates(),
            source = "测试",
        )
        assertEquals(2, content.candidateCycle.remaining)
        assertEquals("还有 2 种解释", content.candidateCycle.remainingLabel)
        assertEquals("晋州", content.candidateCycle.next()?.query)
    }

    @Test
    fun `单项候选 剩余为零 文案仅此一种解释`() {
        val cycle = BubbleCandidateCycle(listOf(BubbleCandidate(query = "抽", display = "抽")))
        assertEquals(1, cycle.size)
        assertEquals(0, cycle.remaining)
        assertEquals("仅此一种解释", cycle.remainingLabel)
        assertEquals("抽", cycle.next()?.query)
    }
}
