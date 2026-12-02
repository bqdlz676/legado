package io.legado.app.core.index

import io.legado.app.core.index.AlphaJumpState.AlphaJumpEvent
import io.legado.app.core.index.AlphaJumpState.AlphaJumpResult
import io.legado.app.core.index.AlphaJumpState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AlphaJumpPlanner] 首字母分组与跳转纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：分桶起止下标与条数、空组清单、命中偏移、空组先右后左兜底并回报实际
 * 字母、非字母归 `#`、大小写折叠、非法字母拒绝、空集拒绝、纯空白入空内容态、幂等、固定桶序、
 * 单组、唯一非空组双向兜底、重复字母并入同桶、`#` 桶命中与空 `#` 组留痕。
 */
class AlphaJumpPlannerTest {

    private fun groupedOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Grouped -> result
        else -> error("预期 Grouped，实际 $result")
    }

    private fun hitOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.JumpHit -> result
        else -> error("预期 JumpHit，实际 $result")
    }

    private fun adjacentOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.JumpAdjacent -> result
        else -> error("预期 JumpAdjacent，实际 $result")
    }

    private fun rejectedOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    private fun emptyOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Empty -> result
        else -> error("预期 Empty，实际 $result")
    }

    private fun groupOf(result: AlphaJumpResult.Grouped, key: String) =
        result.groups.firstOrNull { it.key == key } ?: error("预期存在桶 $key")

    @Test
    fun `分组建立_每桶起止下标与条数正确`() {
        val result = groupedOf(
            AlphaJumpPlanner.plan(listOf("Apple", "Banana", "Cherry", "阿房宫", "1号路", "Delta")),
        )
        val a = groupOf(result, "A")
        assertEquals(0, a.startIndex)
        assertEquals(1, a.endIndex)
        assertEquals(1, a.count)
        val hash = groupOf(result, "#")
        assertEquals(3, hash.startIndex)
        assertEquals(5, hash.endIndex)
        assertEquals(2, hash.count)
        val d = groupOf(result, "D")
        assertEquals(5, d.startIndex)
        assertEquals(6, d.endIndex)
        assertEquals(1, d.count)
    }

    @Test
    fun `空组记录_未命中字母列入空组清单且按固定序排列`() {
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Banana")))
        assertTrue(result.emptyGroups.contains("C"))
        assertTrue(result.emptyGroups.contains("Z"))
        assertTrue(result.emptyGroups.contains("#"))
        assertEquals("C", result.emptyGroups.first())
        assertEquals("#", result.emptyGroups.last())
        assertTrue(result.emptyGroups.indexOf("C") < result.emptyGroups.indexOf("Z"))
    }

    @Test
    fun `跳转命中_非空桶返回其起始偏移`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Banana", "Cherry")))
        val hit = hitOf(AlphaJumpPlanner.jump(grouped, "B"))
        assertEquals("B", hit.letter)
        assertEquals(1, hit.offset)
    }

    @Test
    fun `小写请求归一_折叠后命中对应大写桶`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Banana")))
        val hit = hitOf(AlphaJumpPlanner.jump(grouped, "b"))
        assertEquals("B", hit.letter)
        assertEquals(1, hit.offset)
    }

    @Test
    fun `空组跳转_右侧无本桶时落到下一非空组并回报实际字母`() {
        val grouped = groupedOf(
            AlphaJumpPlanner.plan(listOf("Apple", "Banana", "Cherry", "阿房宫", "1号路", "Delta")),
        )
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "E"))
        assertEquals("E", adjacent.requestedLetter)
        assertEquals("#", adjacent.actualLetter)
        assertEquals(3, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToNext })
    }

    @Test
    fun `末尾空组_右侧无可用时落上一非空组并回报实际字母`() {
        val grouped = groupedOf(
            AlphaJumpPlanner.plan(listOf("Apple", "Banana", "Cherry", "Delta")),
        )
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "Z"))
        assertEquals("Z", adjacent.requestedLetter)
        assertEquals("D", adjacent.actualLetter)
        assertEquals(3, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToPrev })
    }

    @Test
    fun `非字母归井_中文数字符号与希腊字母全部入井号桶`() {
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("阿房宫", "1号路", "!标记", "Ωmega")))
        val hash = groupOf(result, "#")
        assertEquals(4, hash.count)
        assertEquals(0, hash.startIndex)
        assertEquals(4, hash.endIndex)
        assertEquals(1, result.groupCount)
    }

    @Test
    fun `大小写折叠_大小写不同条目并入同一字母桶`() {
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("apple", "Banana", "APRICOT")))
        val a = groupOf(result, "A")
        assertEquals(2, a.count)
        assertEquals(1, groupOf(result, "B").count)
    }

    @Test
    fun `非法字母拒绝_多字符请求原因码INVALID_LETTER`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple")))
        val rejected = rejectedOf(AlphaJumpPlanner.jump(grouped, "AB"))
        assertEquals(RejectReason.INVALID_LETTER, rejected.reason)
        assertEquals("AB", rejected.rawRequest)
    }

    @Test
    fun `非法字母拒绝_空串与纯空白请求均拒绝`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple")))
        val empty = rejectedOf(AlphaJumpPlanner.jump(grouped, ""))
        assertEquals(RejectReason.INVALID_LETTER, empty.reason)
        val blank = rejectedOf(AlphaJumpPlanner.jump(grouped, "   "))
        assertEquals(RejectReason.INVALID_LETTER, blank.reason)
    }

    @Test
    fun `空集拒绝_入参表为空原因码EMPTY_ENTRIES`() {
        val rejected = rejectedOf(AlphaJumpPlanner.plan(emptyList()))
        assertEquals(RejectReason.EMPTY_ENTRIES, rejected.reason)
        assertEquals("", rejected.rawRequest)
    }

    @Test
    fun `幂等_两次分组与跳转结果逐字段一致`() {
        val entries = listOf("Apple", "阿房宫", "Banana", "1号路")
        val first = AlphaJumpPlanner.plan(entries)
        val second = AlphaJumpPlanner.plan(entries)
        assertEquals(first, second)
        val grouped = groupedOf(first)
        assertEquals(AlphaJumpPlanner.jump(grouped, "M"), AlphaJumpPlanner.jump(grouped, "M"))
    }

    @Test
    fun `分组序稳定_非空桶按A到Z后接井号排列`() {
        val result = groupedOf(
            AlphaJumpPlanner.plan(listOf("Delta", "Apple", "阿房宫", "Banana", "Cherry")),
        )
        assertEquals(listOf("A", "B", "C", "D", "#"), result.groups.map { it.key })
    }

    @Test
    fun `单组_仅一个非空桶_左右空组兜底都落该组`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple")))
        assertEquals(1, grouped.groupCount)
        val hit = hitOf(AlphaJumpPlanner.jump(grouped, "A"))
        assertEquals(0, hit.offset)
        val left = adjacentOf(AlphaJumpPlanner.jump(grouped, "M"))
        assertEquals("A", left.actualLetter)
        assertEquals(0, left.offset)
        val right = adjacentOf(AlphaJumpPlanner.jump(grouped, "Z"))
        assertEquals("A", right.actualLetter)
        assertEquals(0, right.offset)
    }

    @Test
    fun `唯一非空组在末尾_左侧请求向右兜底到该组`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Zebra")))
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "A"))
        assertEquals("A", adjacent.requestedLetter)
        assertEquals("Z", adjacent.actualLetter)
        assertEquals(0, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToNext })
    }

    @Test
    fun `重复字母_同名多条并入同桶区间连续计数累加`() {
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "ant", "Apple")))
        val a = groupOf(result, "A")
        assertEquals(3, a.count)
        assertEquals(0, a.startIndex)
        assertEquals(3, a.endIndex)
    }

    @Test
    fun `纯空白条目_归一后剔除_全空白入空内容态`() {
        val result = emptyOf(AlphaJumpPlanner.plan(listOf("   ", "\t", "")))
        assertTrue(result.events.any { it is AlphaJumpEvent.EntryBlank })
    }

    @Test
    fun `初始态_initial为空且不带事件留痕`() {
        val initial = emptyOf(AlphaJumpPlanner.initial())
        assertTrue(initial.events.isEmpty())
    }

    @Test
    fun `井号桶命中_请求井号落到井号组起始偏移`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("阿房宫", "Apple")))
        val hit = hitOf(AlphaJumpPlanner.jump(grouped, "#"))
        assertEquals("#", hit.letter)
        assertEquals(0, hit.offset)
    }

    @Test
    fun `空井号组_清单列入且请求井号向左兜底到字母桶`() {
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Banana")))
        assertTrue(grouped.emptyGroups.contains("#"))
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "#"))
        assertEquals("#", adjacent.requestedLetter)
        assertEquals("B", adjacent.actualLetter)
        assertEquals(1, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToPrev })
    }
}
