package io.legado.app.core.notesidebar.stack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StackGrouper] 同类堆叠分组单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同类并组 / 异类分组、组内时刻升序、上限截断留痕、
 * 脏项剔除、类别空白归一、重复 id 保留首现、计数与清单恒等、两次调用逐字一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class StackGrouperTest {

    /** 夹具快捷构造候选条目；id / 类别 / 落点 / 时刻可覆写。 */
    private fun entry(
        id: String = "e",
        kind: String = "k",
        chapter: Int = 0,
        page: Int = 0,
        offset: Int = 0,
        at: Long = 0L,
    ): StackEntry = StackEntry(id, kind, chapter, page, offset, at)

    /** 夹具快捷发起分组，每组上限可覆写。 */
    private fun group(entries: List<StackEntry>, maxPerStack: Int = StackGrouper.DEFAULT_MAX_PER_STACK) =
        StackGrouper.group(entries, maxPerStack)

    @Test
    fun `空表出空堆叠且计数归零`() {
        // 红点：空表走进分组分支产出幽灵堆叠，或 inputCount 残留脏值。
        val outcome = group(emptyList())
        assertEquals(0, outcome.groups.size)
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.groupCount)
    }

    @Test
    fun `同类两条并入一枚堆叠`() {
        // 红点：同类条目各出一枚堆叠，或收纳计数对不上。
        val outcome = group(listOf(entry(id = "a", kind = "red"), entry(id = "b", kind = "red")))
        assertEquals(1, outcome.groups.size)
        assertEquals(2, outcome.groups.first().count)
    }

    @Test
    fun `异类条目各出一枚堆叠`() {
        // 红点：不同类别被并到同一枚堆叠，违反同类分组口径。
        val outcome = group(listOf(entry(id = "a", kind = "red"), entry(id = "b", kind = "blue")))
        assertEquals(2, outcome.groups.size)
        assertEquals("blue", outcome.groups[0].kind)
        assertEquals("red", outcome.groups[1].kind)
    }

    @Test
    fun `组内按时刻升序展开`() {
        // 红点：组内顺序被入参顺序或哈希打乱，展开序与时刻对不上。
        val outcome = group(
            listOf(entry(id = "c", at = 30L), entry(id = "a", at = 10L), entry(id = "b", at = 20L)),
        )
        assertEquals(listOf("a", "b", "c"), outcome.groups.first().entries.map { it.entryId })
    }

    @Test
    fun `超出堆叠上限截断并标记 truncated`() {
        // 红点：超上限条目原样全留，或堆叠未标 truncated。
        val outcome = group(
            listOf(entry(id = "a"), entry(id = "b"), entry(id = "c")),
            maxPerStack = 2,
        )
        assertEquals(2, outcome.groups.first().entries.size)
        assertEquals(true, outcome.groups.first().truncated)
        assertEquals(1, outcome.report.truncatedDropped)
    }

    @Test
    fun `截断条目逐条留痕可对账`() {
        // 红点：截断静默丢弃，报告里查不到被截条目身份。
        val outcome = group(
            listOf(entry(id = "a"), entry(id = "b"), entry(id = "c")),
            maxPerStack = 2,
        )
        assertEquals(1, outcome.report.traces.count { it.reason == "超出堆叠上限，截断留痕" })
        assertEquals("c", outcome.report.traces.last().entryId)
    }

    @Test
    fun `脏章序条目剔除留痕`() {
        // 红点：chapterIndex<0 被当合法条目分组，invalidDropped 未计数。
        val outcome = group(listOf(entry(id = "bad", chapter = -1)))
        assertEquals(0, outcome.groups.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `空条目 id 剔除留痕`() {
        // 红点：blank entryId 落进堆叠，身份空缺不可回显。
        val outcome = group(listOf(entry(id = "  ")))
        assertEquals(0, outcome.groups.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `类别空白条目归入默认类并留痕`() {
        // 红点：kind 空白被当脏数据剔除，或未归一到默认类。
        val outcome = group(listOf(entry(id = "a", kind = "  ")))
        assertEquals(1, outcome.groups.size)
        assertEquals(StackGrouper.DEFAULT_KIND, outcome.groups.first().kind)
        assertTrue(outcome.report.traces.any { it.reason == "kind 空白归入默认类" })
    }

    @Test
    fun `重复条目 id 保留首现后段判重剔除`() {
        // 红点：重复 id 双计进堆叠，或首现被后段覆盖。
        val outcome = group(listOf(entry(id = "dup", at = 1L), entry(id = "dup", at = 2L)))
        assertEquals(1, outcome.groups.first().count)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `堆叠计数与清单长度恒等`() {
        // 红点：分组过程丢身份，count 与 entries 长度对不上。
        val outcome = group(listOf(entry(id = "a", kind = "red"), entry(id = "b", kind = "blue"), entry(id = "c")))
        assertTrue(outcome.groups.all { it.countMatches })
    }

    @Test
    fun `同输入两次调用堆叠与留痕逐字一致`() {
        // 红点：分组含顺序不确定遍历，两次输出不等。
        val input = listOf(entry(id = "b", kind = "red", at = 2L), entry(id = "a", kind = "blue", at = 1L))
        val first = group(input)
        val second = group(input)
        assertEquals(first.groups, second.groups)
        assertEquals(first.report.traces, second.report.traces)
    }
}
