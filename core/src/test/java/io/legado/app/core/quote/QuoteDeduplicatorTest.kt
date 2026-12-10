package io.legado.app.core.quote

import io.legado.app.core.quote.DedupRejectReason.BLANK_BOOK_ID
import io.legado.app.core.quote.DedupRejectReason.BLANK_TEXT
import io.legado.app.core.quote.DedupRejectReason.NEGATIVE_CHAPTER_INDEX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteDeduplicator] 重复摘录去重与合并单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同书同章归一文本完全相同去重、保留最新时间戳；短串被
 * 长串包含则合并保留长串并累计来源次数；跨书跨章不合并；短于 [MIN_COMPARABLE_LENGTH]
 * 不判包含；空白文本 / 空白书 id / 负章下标拒绝；输出按章下标与文本升序稳定、同输入
 * 幂等、保留与移除条数守恒。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteDeduplicatorTest {

    /** 夹具快捷构造一条摘录；时间戳默认 1。 */
    private fun rec(
        id: String,
        bookId: String = "B1",
        chapterIndex: Int = 0,
        text: String,
        timestamp: Long = 1L,
    ) = QuoteExcerptRecord(id, bookId, chapterIndex, text, timestamp)

    /** 夹具快捷去重。 */
    private fun dedup(vararg records: QuoteExcerptRecord): DedupState =
        QuoteDeduplicator.deduplicate(records.toList())

    @Test
    fun `完全相同去重保留最新时间戳`() {
        // 红点：旧时间戳被保留、移除条数算错，或来源次数 / id 留痕丢失，断言会红。
        val old = rec("r1", text = "颍考叔纯孝", timestamp = 100)
        val new = rec("r2", text = "颍考叔纯孝", timestamp = 200)
        val state = dedup(old, new) as DedupState.Deduplicated
        assertEquals(1, state.retainedCount)
        assertEquals(1, state.removedCount)
        val kept = state.retained.single()
        assertEquals(200, kept.record.timestamp)
        assertEquals("r2", kept.record.id)
        assertEquals(2, kept.sourceCount)
        assertEquals(listOf("r1", "r2"), kept.sourceIds)
    }

    @Test
    fun `空白差异视为相同`() {
        // 红点：连续空白 / 首尾空白 / 全角空白未归一，两条被判不同而双双保留，条数断言会红。
        val a = rec("r1", text = "君子 曰", timestamp = 1)
        val b = rec("r2", text = "　君子　曰\n", timestamp = 2)
        val state = dedup(a, b) as DedupState.Deduplicated
        assertEquals(1, state.retainedCount)
        assertEquals(1, state.removedCount)
        assertEquals(2, state.retained.single().sourceCount)
    }

    @Test
    fun `包含关系合并保留长串`() {
        // 红点：短串未并入长串（两条都保留），或误保留短串，保留文本 / 次数断言会红。
        val short = rec("r1", text = "纯孝", timestamp = 1)
        val long = rec("r2", text = "颍考叔纯孝", timestamp = 2)
        val state = dedup(short, long) as DedupState.Deduplicated
        val kept = state.retained.single()
        assertEquals("颍考叔纯孝", kept.record.text)
        assertEquals(2, kept.sourceCount)
        assertEquals(1, state.removedCount)
    }

    @Test
    fun `来源次数累计且来源 id 不丢`() {
        // 红点：合并只留长串自身次数、丢短串来源 id，次数 / id 清单断言会红。
        val long = rec("r1", text = "颍考叔纯孝纯孝", timestamp = 1)
        val shortOne = rec("r2", text = "纯孝", timestamp = 2)
        val shortTwo = rec("r3", text = "考叔", timestamp = 3)
        val state = dedup(long, shortOne, shortTwo) as DedupState.Deduplicated
        val kept = state.retained.single()
        assertEquals(3, kept.sourceCount)
        assertEquals(3, kept.sourceIds.size)
        assertTrue(kept.sourceIds.containsAll(listOf("r1", "r2", "r3")))
    }

    @Test
    fun `跨章不合并`() {
        // 红点：跨章短串被并入长串，保留条数断言会红。
        val short = rec("r1", chapterIndex = 0, text = "纯孝")
        val long = rec("r2", chapterIndex = 1, text = "颍考叔纯孝")
        val state = dedup(short, long) as DedupState.NoDuplicates
        assertEquals(2, state.retained.size)
        assertEquals(0, state.retained.count { it.sourceCount > 1 })
    }

    @Test
    fun `跨书不合并`() {
        // 红点：不同 bookId 的包含摘录被并入同一长串，保留条数断言会红。
        val short = rec("r1", bookId = "B1", text = "纯孝")
        val long = rec("r2", bookId = "B2", text = "颍考叔纯孝")
        val state = dedup(short, long) as DedupState.NoDuplicates
        assertEquals(2, state.retained.size)
    }

    @Test
    fun `短文本不判包含`() {
        // 红点：单字短串被误并入长串，或短于阈值仍做子串判定，保留条数断言会红。
        val short = rec("r1", text = "孝")
        val long = rec("r2", text = "颍考叔纯孝")
        val state = dedup(short, long) as DedupState.NoDuplicates
        assertEquals(2, state.retained.size)
    }

    @Test
    fun `空白文本拒绝`() {
        // 红点：纯空白摘录被当作有效条目去重，未落拒绝分支，状态断言会红。
        val state = dedup(rec("r1", text = "   \t\n")) as DedupState.Rejected
        assertEquals(BLANK_TEXT, state.reasonCode)
        assertEquals("r1", state.rejectedId)
        assertTrue(state.reason.isNotBlank())
    }

    @Test
    fun `空白书 id 拒绝`() {
        // 红点：空白 bookId 通过校验进入分组，未落拒绝分支，状态断言会红。
        val state = dedup(rec("r1", bookId = "  ", text = "颍考叔纯孝")) as DedupState.Rejected
        assertEquals(BLANK_BOOK_ID, state.reasonCode)
        assertEquals("r1", state.rejectedId)
    }

    @Test
    fun `负章下标拒绝`() {
        // 红点：负 chapterIndex 被按 0 兜底参与分组，未落拒绝分支，状态断言会红。
        val state = dedup(rec("r1", chapterIndex = -1, text = "颍考叔纯孝")) as DedupState.Rejected
        assertEquals(NEGATIVE_CHAPTER_INDEX, state.reasonCode)
        assertEquals("r1", state.rejectedId)
        assertTrue(state.reason.contains("-1"))
    }

    @Test
    fun `无重复原样返回`() {
        // 红点：互不相同的三条被误判重 / 误合并，保留条数或次数断言会红。
        val state = dedup(
            rec("r1", text = "君子曰学不可以已"),
            rec("r2", text = "青取之于蓝而青于蓝"),
            rec("r3", text = "冰寒于水"),
        ) as DedupState.NoDuplicates
        assertEquals(3, state.retained.size)
        assertTrue(state.retained.all { it.sourceCount == 1 })
    }

    @Test
    fun `保留与移除条数守恒`() {
        // 红点：移除条数与保留条数之和不等于输入条数，守恒断言会红。
        val input = listOf(
            rec("r1", text = "重复摘录甲", timestamp = 1),
            rec("r2", text = "重复摘录甲", timestamp = 2),
            rec("r3", text = "重复摘录乙", timestamp = 1),
            rec("r4", text = "重复摘录乙", timestamp = 2),
            rec("r5", text = "丙"),
            rec("r6", text = "丁"),
        )
        val state = QuoteDeduplicator.deduplicate(input) as DedupState.Deduplicated
        assertEquals(input.size, state.retainedCount + state.removedCount)
        assertEquals(4, state.retainedCount)
        assertEquals(2, state.removedCount)
    }

    @Test
    fun `输出按章下标与文本升序稳定`() {
        // 红点：输出顺序依赖输入序或哈希序，位置断言会红。
        val r1 = rec("r1", chapterIndex = 1, text = "乙章条目")
        val r2 = rec("r2", chapterIndex = 0, text = "甲章条目")
        val r3 = rec("r3", chapterIndex = 0, text = "丙章条目")
        val state = dedup(r1, r2, r3) as DedupState.NoDuplicates
        assertEquals(listOf("r2", "r3", "r1"), state.retained.map { it.record.id })
    }

    @Test
    fun `同输入两次调用幂等`() {
        // 红点：两次调用分支 / 保留序列不一致，相等断言会红。
        val input = listOf(
            rec("r1", text = "颍考叔纯孝", timestamp = 1),
            rec("r2", text = "纯孝", timestamp = 2),
            rec("r3", text = "独立条目", timestamp = 3),
        )
        val first = QuoteDeduplicator.deduplicate(input)
        val second = QuoteDeduplicator.deduplicate(input)
        assertEquals(first, second)
    }

    @Test
    fun `单条摘录原样保留次数为一`() {
        // 红点：单条被错误计数或落去重态，状态 / 次数断言会红。
        val state = dedup(rec("r1", text = "独立条目")) as DedupState.NoDuplicates
        val kept = state.retained.single()
        assertEquals(1, kept.sourceCount)
        assertEquals(listOf("r1"), kept.sourceIds)
    }

    @Test
    fun `三条链式包含逐层并入最长串`() {
        // 红点：链式包含只合并一层、短链残留在外，保留条数 / 次数断言会红。
        val short = rec("r1", text = "纯孝", timestamp = 1)
        val middle = rec("r2", text = "考叔纯孝", timestamp = 2)
        val long = rec("r3", text = "颍考叔考叔纯孝", timestamp = 3)
        val state = dedup(short, middle, long) as DedupState.Deduplicated
        val kept = state.retained.single()
        assertEquals("颍考叔考叔纯孝", kept.record.text)
        assertEquals(3, kept.sourceCount)
        assertEquals(2, state.removedCount)
    }

    @Test
    fun `大样本抽样条数守恒且有序`() {
        // 红点：混合样本守恒破缺、输出乱序，条数 / 序断言会红。
        val input = mutableListOf<QuoteExcerptRecord>()
        repeat(20) { i ->
            input += rec("e$i-a", text = "重复摘录$i", timestamp = 1)
            input += rec("e$i-b", text = "重复摘录$i", timestamp = 2)
        }
        repeat(10) { i ->
            input += rec("c$i-s", text = "孝$i", timestamp = 1)
            input += rec("c$i-l", text = "考叔孝$i", timestamp = 2)
        }
        val state = QuoteDeduplicator.deduplicate(input) as DedupState.Deduplicated
        assertEquals(60, state.retainedCount + state.removedCount)
        assertEquals(30, state.retainedCount)
        assertEquals(30, state.removedCount)
        val keys = state.retained.map { it.record.chapterIndex to it.record.text }
        assertEquals(keys, keys.sortedWith(compareBy({ it.first }, { it.second })))
    }

    @Test
    fun `时间戳并列按 id 字典序兜底`() {
        // 红点：并列时间戳下保留对象不确定、依赖哈希序，id 断言会红。
        val b = rec("r-b", text = "颍考叔纯孝", timestamp = 100)
        val a = rec("r-a", text = "颍考叔纯孝", timestamp = 100)
        val state = dedup(b, a) as DedupState.Deduplicated
        assertEquals("r-a", state.retained.single().record.id)
    }

    @Test
    fun `空输入落无需去重空表`() {
        // 红点：空输入造默认条目或落拒绝分支，状态 / 条数断言会红。
        val state = QuoteDeduplicator.deduplicate(emptyList()) as DedupState.NoDuplicates
        assertTrue(state.retained.isEmpty())
    }

    @Test
    fun `submit 事件与入口同口径`() {
        // 红点：事件适配走了另一套口径，两次结果相等断言会红。
        val input = listOf(
            rec("r1", text = "颍考叔纯孝", timestamp = 1),
            rec("r2", text = "纯孝", timestamp = 2),
        )
        val viaEvent = QuoteDeduplicator.submit(DedupEvent.Submit(input))
        val direct = QuoteDeduplicator.deduplicate(input)
        assertEquals(direct, viaEvent)
    }

    @Test
    fun `最短可比长度常量为二`() {
        // 红点：阈值被改成其它值而无规格依据，常量断言会红。
        assertEquals(2, MIN_COMPARABLE_LENGTH)
    }
}
