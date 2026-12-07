package io.legado.app.core.host.pinyingroup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PinyinGroupHost 单测：覆盖分组、组内排序、# 归并、边界与非法输入，断言成员数与顺序。
 */
class PinyinGroupHostTest {

    private val host = PinyinGroupHost()
    private val stamp = 1733500800000L

    @Test
    fun `三个字母分入A B Z三组各一人`() {
        val state = host.group(listOf("Ao", "Bai", "Zou"), stamp)
        val ready = state as PinyinGroupState.Ready
        assertEquals(3, ready.groupCount)
        assertEquals(3, ready.total)
        assertEquals('A', ready.groups[0].letter)
        assertEquals('B', ready.groups[1].letter)
        assertEquals('Z', ready.groups[2].letter)
    }

    @Test
    fun `同组成员按字典序升序排列`() {
        val state = host.group(listOf("Wu", "Wang", "Li"), stamp)
        val ready = state as PinyinGroupState.Ready
        val wGroup = ready.groups.first { it.letter == 'W' }
        assertEquals(listOf("Wang", "Wu"), wGroup.ordered)
        assertEquals(2, wGroup.count)
    }

    @Test
    fun `数字与标点条目归入井号组并降级`() {
        val state = host.group(listOf("123", "#abc"), stamp)
        assertTrue(state is PinyinGroupState.Degraded)
        val degraded = state as PinyinGroupState.Degraded
        assertEquals(2, degraded.unmatched)
        val hashGroup = degraded.groups.first { it.letter == '#' }
        assertEquals(2, hashGroup.count)
    }

    @Test
    fun `空列表返回Empty态`() {
        val state = host.group(emptyList(), stamp)
        assertTrue(state is PinyinGroupState.Empty)
        assertEquals("条目列表为空", (state as PinyinGroupState.Empty).reason)
    }

    @Test
    fun `全部条目归入井号组时降级计数等于总数`() {
        val state = host.group(listOf("9", "!"), stamp)
        val degraded = state as PinyinGroupState.Degraded
        assertEquals(2, degraded.total)
        assertEquals(2, degraded.unmatched)
        assertEquals(1, degraded.groupCount)
    }

    @Test
    fun `字母与数字混合时字母组与井号组并存`() {
        val state = host.group(listOf("Wang", "123"), stamp)
        val degraded = state as PinyinGroupState.Degraded
        assertEquals(2, degraded.groupCount)
        assertEquals(1, degraded.unmatched)
    }

    @Test
    fun `成员总数等于各组计数之和`() {
        val state = host.group(listOf("Wang", "Wu", "Li"), stamp)
        val ready = state as PinyinGroupState.Ready
        assertEquals(3, ready.total)
        assertEquals(3, ready.groups.sumOf { it.count })
    }

    @Test
    fun `分组输出顺序为A到Z井号置末`() {
        val state = host.group(listOf("Zoo", "Apple", "1"), stamp)
        val degraded = state as PinyinGroupState.Degraded
        assertEquals(listOf('A', 'Z', '#'), degraded.groups.map { it.letter })
    }

    @Test
    fun `重复条目各自计入同组成员`() {
        val state = host.group(listOf("Wang", "Wang"), stamp)
        val ready = state as PinyinGroupState.Ready
        val wGroup = ready.groups.first { it.letter == 'W' }
        assertEquals(2, wGroup.count)
        assertEquals(listOf("Wang", "Wang"), wGroup.ordered)
    }

    @Test
    fun `Ready态时间戳由入参透传`() {
        val state = host.group(listOf("Li"), stamp)
        assertEquals(stamp, state.nowMs)
    }

    @Test
    fun `单字母组仅产出一个分组`() {
        val state = host.group(listOf("La", "Li"), stamp)
        val ready = state as PinyinGroupState.Ready
        assertEquals(1, ready.groupCount)
        assertEquals(listOf("La", "Li"), ready.groups[0].ordered)
    }

    @Test
    fun `空字符串条目归入井号组`() {
        val state = host.group(listOf("", "Li"), stamp)
        val degraded = state as PinyinGroupState.Degraded
        assertEquals(1, degraded.unmatched)
        assertTrue(degraded.groups.any { it.letter == '#' })
    }

    @Test
    fun `统计累计分组个数与批次`() {
        val stats = PinyinGroupStats.EMPTY
            .record(host.group(listOf("Li", "La"), stamp))
            .record(host.group(listOf("1"), stamp))
            .record(host.group(emptyList(), stamp))
        assertEquals(3, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(2, stats.groupSum)
    }

    @Test
    fun `小写首字母归一到大写字母组`() {
        val state = host.group(listOf("apple", "Banana"), stamp)
        val ready = state as PinyinGroupState.Ready
        assertEquals(listOf('A', 'B'), ready.groups.map { it.letter })
    }

    @Test
    fun `Empty态时间戳由入参透传`() {
        val state = host.group(emptyList(), 1733500803000L)
        assertEquals(1733500803000L, state.nowMs)
    }
}
