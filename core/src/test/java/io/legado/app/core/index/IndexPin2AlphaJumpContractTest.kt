package io.legado.app.core.index

import io.legado.app.core.index.AlphaJumpState.ALPHABET
import io.legado.app.core.index.AlphaJumpState.AlphaJumpEvent
import io.legado.app.core.index.AlphaJumpState.AlphaJumpResult
import io.legado.app.core.index.AlphaJumpState.HASH_BUCKET
import io.legado.app.core.index.AlphaJumpState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AlphaJumpPlanner] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AlphaJumpPlanner] / [AlphaJumpState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。桶序与兜底桶
 * 沿用 [ALPHABET] / [HASH_BUCKET] 当前取值；源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔与 WB205 边界〕WB205 三件钉别名归并 / 去重 / 热度排序；本件只钉「条目名首字符分桶 +
 * 空组相邻兜底 + 非法请求拒绝」，不做条目去重、别名归并与分页窗口。
 */
class IndexPin2AlphaJumpContractTest {

    private fun groupedOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Grouped -> result
        else -> error("预期 Grouped，实得 $result")
    }

    private fun hitOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.JumpHit -> result
        else -> error("预期 JumpHit，实得 $result")
    }

    private fun adjacentOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.JumpAdjacent -> result
        else -> error("预期 JumpAdjacent，实得 $result")
    }

    private fun rejectedOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Rejected -> result
        else -> error("预期 Rejected，实得 $result")
    }

    private fun emptyOf(result: AlphaJumpResult) = when (result) {
        is AlphaJumpResult.Empty -> result
        else -> error("预期 Empty，实得 $result")
    }

    private fun groupOf(result: AlphaJumpResult.Grouped, key: String) =
        result.groups.firstOrNull { it.key == key } ?: error("预期存在桶 $key")

    // ---- 分桶公开入口 ----

    /** 桶键归一：ASCII 字母大写入字母桶，其余字符与空串入兜底 `#` 桶。 */
    @Test
    fun pin_bucketKeyOf_letterUppercased_nonLetterToHash_emptyToHash() {
        // AlphaJumpPlanner.kt:170-175 trim + 小写折叠后取首字符；a–z 大写化，其余归 HASH_BUCKET
        assertEquals("A", AlphaJumpPlanner.bucketKeyOf("apple"))
        assertEquals("B", AlphaJumpPlanner.bucketKeyOf("Banana"))
        assertEquals(HASH_BUCKET, AlphaJumpPlanner.bucketKeyOf("阿房宫"))
        assertEquals(HASH_BUCKET, AlphaJumpPlanner.bucketKeyOf("1号路"))
        assertEquals(HASH_BUCKET, AlphaJumpPlanner.bucketKeyOf(""))
    }

    /** 空集拒绝与全空白合法空态互斥：空表落 Rejected，全空白条目落 Empty。 */
    @Test
    fun pin_emptyEntriesRejected_distinctFromLegalEmpty() {
        // AlphaJumpPlanner.kt:52-60 条目集为空 → Rejected(EMPTY_ENTRIES)
        val rejected = rejectedOf(AlphaJumpPlanner.plan(emptyList()))
        assertEquals(RejectReason.EMPTY_ENTRIES, rejected.reason)
        assertEquals("", rejected.rawRequest)

        // AlphaJumpPlanner.kt:75-77 归一后无可入桶条目 → Empty（合法空白形态，不按拒绝）
        val legalEmpty = emptyOf(AlphaJumpPlanner.plan(listOf("   ", "\t", "")))
        assertTrue(legalEmpty.events.any { it is AlphaJumpEvent.EntryBlank })
    }

    /** 桶快照不变量：count 恒等于 endIndex - startIndex，区间为入参表下标。 */
    @Test
    fun pin_groupSnapshot_countEqualsEndMinusStart() {
        // AlphaJumpPlanner.kt:88-93 AlphaGroup(startIndex, endIndex = last + 1, count)
        // AlphaJumpState.kt:56 count = endIndex - startIndex
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "ant", "Apple")))
        val a = groupOf(result, "A")
        assertEquals(0, a.startIndex)
        assertEquals(3, a.endIndex)
        assertEquals(3, a.count)
        assertEquals(a.endIndex - a.startIndex, a.count)
    }

    // ---- 跳转分支 ----

    /** 单字符非字母请求不归为非法：归一映射到 `#` 桶并命中其起始偏移。 */
    @Test
    fun pin_singleNonLetterRequest_mapsToHashBucket() {
        // AlphaJumpPlanner.kt:181-185 归一后恰一单字符；非 a–z 归 HASH_BUCKET
        // AlphaJumpPlanner.kt:126-128 命中非空桶返回起始偏移
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("阿房宫", "Apple")))
        val hit = hitOf(AlphaJumpPlanner.jump(grouped, "1"))
        assertEquals(HASH_BUCKET, hit.letter)
        assertEquals(0, hit.offset)
    }

    /** 空组兜底优先向右：右侧存在下一非空组时落该组并发 FallbackToNext 留痕。 */
    @Test
    fun pin_fallbackNext_rightNeighborChosenWhenExists() {
        // AlphaJumpPlanner.kt:131-141 先按排位找右侧下一非空组
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Cherry")))
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "B"))
        assertEquals("B", adjacent.requestedLetter)
        assertEquals("C", adjacent.actualLetter)
        assertEquals(1, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToNext })
    }

    /** 右侧无可用时向左兜底：落上一非空组并发 FallbackToPrev 留痕。 */
    @Test
    fun pin_fallbackPrev_leftNeighborChosenWhenNoRight() {
        // AlphaJumpPlanner.kt:142-151 右侧为空再按排位找左侧上一非空组
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "Banana")))
        val adjacent = adjacentOf(AlphaJumpPlanner.jump(grouped, "Z"))
        assertEquals("Z", adjacent.requestedLetter)
        assertEquals("B", adjacent.actualLetter)
        assertEquals(1, adjacent.offset)
        assertTrue(adjacent.events.any { it is AlphaJumpEvent.FallbackToPrev })
    }

    /** 非法请求：多字符 / 空串 / 纯空白归一后均非单字符，落 INVALID_LETTER 拒绝。 */
    @Test
    fun pin_invalidRequest_multiCharAndBlankRejected() {
        // AlphaJumpPlanner.kt:114-123 normalizeRequest 为 null → INVALID_LETTER
        // AlphaJumpPlanner.kt:183 归一后长度必须恰为 1
        val grouped = groupedOf(AlphaJumpPlanner.plan(listOf("Apple")))
        val multi = rejectedOf(AlphaJumpPlanner.jump(grouped, "AB"))
        assertEquals(RejectReason.INVALID_LETTER, multi.reason)
        assertEquals("AB", multi.rawRequest)

        val empty = rejectedOf(AlphaJumpPlanner.jump(grouped, ""))
        assertEquals(RejectReason.INVALID_LETTER, empty.reason)

        val blank = rejectedOf(AlphaJumpPlanner.jump(grouped, "   "))
        assertEquals(RejectReason.INVALID_LETTER, blank.reason)
    }

    // ---- 事件留痕 ----

    /** 留痕口径：纯空白条目发 EntryBlank，有效条目逐条发 EntryAssigned。 */
    @Test
    fun pin_events_blankEntryRecorded_assignedEntryRecorded() {
        // AlphaJumpPlanner.kt:65-68 纯空白条目剔出发 EntryBlank
        // AlphaJumpPlanner.kt:69-71 有效条目入桶并发 EntryAssigned
        val result = groupedOf(AlphaJumpPlanner.plan(listOf("Apple", "   ", "Banana")))
        val blankEvents = result.events.filterIsInstance<AlphaJumpEvent.EntryBlank>()
        val assignedEvents = result.events.filterIsInstance<AlphaJumpEvent.EntryAssigned>()
        assertEquals(1, blankEvents.size)
        assertEquals(2, assignedEvents.size)
    }

    // ---- 幂等 ----

    /** 纯函数：同条目表两次分组一致，同快照两次跳转一致。 */
    @Test
    fun pin_idempotent_planAndJumpDeterministic() {
        // AlphaJumpPlanner.kt:24 纯函数约束：同输入两次调用结论逐字段一致
        val entries = listOf("Apple", "阿房宫", "Banana", "1号路")
        val first = AlphaJumpPlanner.plan(entries)
        val second = AlphaJumpPlanner.plan(entries)
        assertEquals(first, second)
        val grouped = groupedOf(first)
        assertEquals(AlphaJumpPlanner.jump(grouped, "M"), AlphaJumpPlanner.jump(grouped, "M"))
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // AlphaJumpState.kt:39 非字母兜底桶键为 "#"（移动端索引节惯例，规格无逐字条文）
        assertEquals("#", HASH_BUCKET)
        // AlphaJumpState.kt:48 字母桶全集为大写 A–Z 保序，共 26 桶（兜底取值）
        assertEquals(26, ALPHABET.size)
        assertEquals("A", ALPHABET.first())
        assertEquals("Z", ALPHABET.last())
    }
}
