package io.legado.app.core.quote

import io.legado.app.core.quote.FootnoteRejectReason.EMPTY_KEY
import io.legado.app.core.quote.FootnoteRejectReason.KEY_TOO_LONG
import io.legado.app.core.quote.FootnoteRejectReason.NUMBER_OVERFLOW
import io.legado.app.core.quote.FootnoteRemoval.NotFound
import io.legado.app.core.quote.FootnoteRemoval.Removed
import io.legado.app.core.quote.FootnoteState.Capped
import io.legado.app.core.quote.FootnoteState.Merged
import io.legado.app.core.quote.FootnoteState.Numbered
import io.legado.app.core.quote.FootnoteState.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteFootnoteIndexer] 引文脚注编号状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：新键从 1 递增不跳号；同键复用编号并累加次数；删除后编号退役
 * 不复用；满册截断；空键 / 超长键 / 溢出封闭拒绝；归一查重；同输入幂等；快照按编号升序。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteFootnoteIndexerTest {

    /** 新建空编号器夹具。 */
    private fun newIndexer(): QuoteFootnoteIndexer = QuoteFootnoteIndexer.empty()

    @Test
    fun `新键首次登记分配编号一`() {
        // 红点：首键未得编号 1，或次数 / 最大编号断言会红。
        val idx = newIndexer()
        val state = idx.register("君子曰：颍考叔纯孝", "考叔纯孝") as Numbered
        assertEquals(1, state.entry.number)
        assertEquals(1, state.entry.referenceCount)
        assertEquals(1, state.maxNumber)
        assertEquals("君子曰：颍考叔纯孝", state.entry.normalizedKey)
    }

    @Test
    fun `三个新键编号递增不跳号`() {
        // 红点：递增出现跳号 / 重号，编号序列断言会红。
        val idx = newIndexer()
        idx.register("甲段引文", "摘要甲")
        idx.register("乙段引文", "摘要乙")
        idx.register("丙段引文", "摘要丙")
        assertEquals(listOf(1, 2, 3), idx.snapshot().map { it.number })
    }

    @Test
    fun `同键再次登记复用既有编号`() {
        // 红点：重复键另起新号，复用编号断言会红。
        val idx = newIndexer()
        idx.register("同一句引文", "首登摘要")
        val again = idx.register("同一句引文", "再次摘要") as Merged
        assertEquals(1, again.existingNumber)
        assertEquals(1, again.entry.number)
    }

    @Test
    fun `同键引用次数逐次累加`() {
        // 红点：次数不累加或重置，快照次数断言会红。
        val idx = newIndexer()
        idx.register("反复引用的句子", "摘要")
        idx.register("反复引用的句子", "摘要")
        val third = idx.register("反复引用的句子", "摘要") as Merged
        assertEquals(3, third.newCount)
        assertEquals(3, idx.snapshot().single().referenceCount)
    }

    @Test
    fun `删除条目后编号保留不复用`() {
        // 红点：删除后退役号被回填给新键，或其余在册编号被重排，编号序列断言会红。
        val idx = newIndexer()
        idx.register("甲", "摘要甲")
        idx.register("乙", "摘要乙")
        idx.register("丙", "摘要丙")
        val removed = idx.remove("乙") as Removed
        assertEquals(2, removed.number)
        idx.register("丁", "摘要丁")
        assertEquals(listOf(1, 3, 4), idx.snapshot().map { it.number })
        assertFalse(idx.snapshot().any { it.number == 2 })
    }

    @Test
    fun `在册满九百九十九后新键落截断态`() {
        // 红点：满册后仍分配新号，或截断态未带上限 / 在册数，状态字段断言会红。
        val idx = newIndexer()
        repeat(MAX_FOOTNOTE_NUMBER) { i ->
            idx.register("满册键-$i", "摘要-$i")
        }
        assertEquals(MAX_FOOTNOTE_NUMBER, idx.size)
        val capped = idx.register("满册之后的新键", "摘要") as Capped
        assertEquals(MAX_FOOTNOTE_NUMBER, capped.limit)
        assertEquals(MAX_FOOTNOTE_NUMBER, capped.currentCount)
        assertEquals("满册之后的新键", capped.rejectedKey)
    }

    @Test
    fun `空键与纯空白键拒绝`() {
        // 红点：空键被登记成条目，或原因码不是空键，状态 / 原因断言会红。
        val idx = newIndexer()
        val blank = idx.register("   \t\n", "空白摘要") as Rejected
        assertEquals(EMPTY_KEY, blank.reasonCode)
        val empty = idx.register("", "空摘要") as Rejected
        assertEquals(EMPTY_KEY, empty.reasonCode)
        assertEquals(0, idx.size)
    }

    @Test
    fun `超长键拒绝恰好四百码元放行`() {
        // 红点：401 码元被放行，或 400 码元被误拒，长度 / 状态断言会红。
        val idx = newIndexer()
        val tooLong = idx.register("字".repeat(MAX_FOOTNOTE_KEY_LENGTH + 1), "超长摘要") as Rejected
        assertEquals(KEY_TOO_LONG, tooLong.reasonCode)
        val boundary = idx.register("字".repeat(MAX_FOOTNOTE_KEY_LENGTH), "临界摘要") as Numbered
        assertEquals(1, boundary.entry.number)
        assertEquals(1, idx.size)
    }

    @Test
    fun `大小写与全角半角归一后查重合并`() {
        // 红点：全角 / 大小写 / 包裹空白未归一被当成不同键，编号序列与次数断言会红。
        val idx = newIndexer()
        idx.register("ＡＢＣ", "摘要一")
        idx.register("abc", "摘要二")
        val third = idx.register(" abc ", "摘要三") as Merged
        assertEquals(1, third.existingNumber)
        assertEquals(3, third.newCount)
        assertEquals("abc", idx.snapshot().single().normalizedKey)
    }

    @Test
    fun `同批输入两次推进快照逐字段一致`() {
        // 红点：纯函数不幂等，两次独立推进快照出现编号 / 次数差异，逐字段比对断言会红。
        fun build(): QuoteFootnoteIndexer {
            val idx = newIndexer()
            idx.register("引文甲", "摘要甲")
            idx.register("引文乙", "摘要乙")
            idx.register("引文甲", "再引甲")
            idx.remove("引文乙")
            idx.register("引文丙", "摘要丙")
            return idx
        }
        val first = build().snapshot()
        val second = build().snapshot()
        assertEquals(first.size, second.size)
        first.zip(second).forEach { (a, b) ->
            assertEquals(a.number, b.number)
            assertEquals(a.normalizedKey, b.normalizedKey)
            assertEquals(a.excerptSummary, b.excerptSummary)
            assertEquals(a.referenceCount, b.referenceCount)
        }
    }

    @Test
    fun `快照按编号升序稳定输出`() {
        // 红点：快照未按编号升序，或顺序随插入 / 删除漂移，序列断言会红。
        val idx = newIndexer()
        idx.register("甲", "摘要甲")
        idx.register("乙", "摘要乙")
        idx.register("丙", "摘要丙")
        idx.remove("乙")
        idx.register("丁", "摘要丁")
        val numbers = idx.snapshot().map { it.number }
        assertEquals(numbers.sorted(), numbers)
        assertEquals(listOf(1, 3, 4), numbers)
    }

    @Test
    fun `批量五十键编号连续在册`() {
        // 红点：批量插入出现漏号 / 重号 / 条数不符，规模与序列断言会红。
        val idx = newIndexer()
        repeat(50) { i ->
            idx.register("批量键-$i", "摘要-$i")
        }
        assertEquals(50, idx.size)
        assertEquals((1..50).toList(), idx.snapshot().map { it.number })
    }

    @Test
    fun `删除后新增编号接在最大号之后`() {
        // 红点：删除后新键回填退役号，或编号未接在最大号之后，编号断言会红。
        val idx = newIndexer()
        idx.register("甲", "摘要甲")
        idx.register("乙", "摘要乙")
        idx.remove("甲")
        val next = idx.register("丙", "摘要丙") as Numbered
        assertEquals(3, next.entry.number)
        assertEquals(listOf(2, 3), idx.snapshot().map { it.number })
    }

    @Test
    fun `删除未命中登记表不变`() {
        // 红点：未命中删除改动在册条目，或返回态不是未命中，规模 / 状态断言会红。
        val idx = newIndexer()
        idx.register("在册键", "摘要")
        val missing = idx.remove("不在册键") as NotFound
        assertEquals("不在册键", missing.key)
        assertEquals(1, idx.size)
        assertEquals(1, idx.snapshot().single().number)
    }

    @Test
    fun `摘要首登写入重复登记不覆盖`() {
        // 红点：重复登记覆盖首登摘要，摘要字段断言会红。
        val idx = newIndexer()
        idx.register("同一句引文", "首登摘要")
        idx.register("同一句引文", "后补摘要")
        assertEquals("首登摘要", idx.snapshot().single().excerptSummary)
    }

    @Test
    fun `合并态携带既有编号与累加后次数`() {
        // 红点：合并态漏带既有编号或次数口径错位，字段断言会红。
        val idx = newIndexer()
        idx.register("合并键", "摘要一")
        idx.register("合并键", "摘要二")
        val merged = idx.register("合并键", "摘要三") as Merged
        assertEquals(1, merged.existingNumber)
        assertEquals(3, merged.newCount)
        assertEquals(3, merged.entry.referenceCount)
    }

    @Test
    fun `新建编号器为空表零编号`() {
        // 红点：空表带出默认编号 / 默认条目，规模 / 最大号断言会红。
        val idx = newIndexer()
        assertEquals(0, idx.size)
        assertEquals(0, idx.maxNumber)
        assertTrue(idx.snapshot().isEmpty())
    }

    @Test
    fun `截断态不改动在册条目`() {
        // 红点：截断把新键写进登记表，或挤掉既有条目，规模 / 快照断言会红。
        val idx = newIndexer()
        repeat(MAX_FOOTNOTE_NUMBER) { i ->
            idx.register("截断键-$i", "摘要-$i")
        }
        idx.register("被截断的新键", "摘要")
        assertEquals(MAX_FOOTNOTE_NUMBER, idx.size)
        assertTrue(idx.snapshot().none { it.normalizedKey == "被截断的新键" })
    }

    @Test
    fun `删除空键返回未命中`() {
        // 红点：删除空键误删在册条目，或返回退役态，状态 / 规模断言会红。
        val idx = newIndexer()
        idx.register("在册键", "摘要")
        val missing = idx.remove("   ") as NotFound
        assertEquals(1, idx.size)
        assertEquals("   ", missing.key)
    }

    @Test
    fun `退役编号耗尽后新键落编号溢出拒绝`() {
        // 红点：满册删除腾出空间后复用退役号，或溢出未走封闭拒绝态，状态 / 原因断言会红。
        val idx = newIndexer()
        repeat(MAX_FOOTNOTE_NUMBER) { i ->
            idx.register("溢出键-$i", "摘要-$i")
        }
        repeat(500) { i ->
            idx.remove("溢出键-$i")
        }
        assertEquals(499, idx.size)
        val overflow = idx.register("腾出空间后的新键", "摘要") as Rejected
        assertEquals(NUMBER_OVERFLOW, overflow.reasonCode)
        assertEquals(499, idx.size)
    }

    @Test
    fun `事件入口登记与删除口径与直调一致`() {
        // 红点：事件入口与直调口径分叉，编号 / 退役断言会红。
        val idx = newIndexer()
        val added = idx.addEvent(FootnoteEvent.Add("事件引文键", "事件摘要")) as Numbered
        assertEquals(1, added.entry.number)
        val removed = idx.removeEvent(FootnoteEvent.Remove("事件引文键")) as Removed
        assertEquals(1, removed.number)
        assertTrue(idx.snapshot().isEmpty())
    }
}
