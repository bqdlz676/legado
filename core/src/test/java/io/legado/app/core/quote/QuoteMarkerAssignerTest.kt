package io.legado.app.core.quote

import io.legado.app.core.quote.MarkerRejectReason.BLANK_SOURCE_KEY
import io.legado.app.core.quote.MarkerRejectReason.DUPLICATE_ORDER
import io.legado.app.core.quote.MarkerRejectReason.EMPTY_COLLECTION
import io.legado.app.core.quote.MarkerRejectReason.EXCERPT_OVER_LIMIT
import io.legado.app.core.quote.MarkerRejectReason.KEY_TOO_LONG
import io.legado.app.core.quote.MarkerRejectReason.NON_POSITIVE_LIMIT
import io.legado.app.core.quote.MarkerState.Exhausted
import io.legado.app.core.quote.MarkerState.Numbered
import io.legado.app.core.quote.MarkerState.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteMarkerAssigner] 引文角标编号分配状态机单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按出现序升序编号不跳号；同来源复用首编号并累计次数；上限内
 * 全编号；达上限进耗满态并计未编号条数；空集 / 上限非正 / 超硬上限 / 空白键 / 超长键 /
 * 序号重复封闭拒绝；同输入幂等；乱序输入按出现序归一；结果确定不依赖哈希序。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class QuoteMarkerAssignerTest {

    /** 夹具：一条引文出现记录；[location] 不参与编号，仅留痕。 */
    private fun quote(key: String, order: Int, location: String = "出处-$order"): QuoteMarkerQuote =
        QuoteMarkerQuote(sourceKey = key, location = location, order = order)

    @Test
    fun `单条引文分配编号一`() {
        // 红点：首条未得编号 1，或次数 / 复用总数断言会红。
        val state = QuoteMarkerAssigner.assign(listOf(quote("君子曰：颍考叔纯孝", 0))) as Numbered
        assertEquals(1, state.records.single().number)
        assertEquals(1, state.records.single().reuseCount)
        assertEquals(0, state.totalReuseCount)
    }

    @Test
    fun `三条不同来源连续编号不跳号`() {
        // 红点：递增出现跳号 / 重号，编号序列断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲段引文", 0), quote("乙段引文", 1), quote("丙段引文", 2)),
        ) as Numbered
        assertEquals(listOf(1, 2, 3), state.records.map { it.number })
        assertEquals(0, state.totalReuseCount)
    }

    @Test
    fun `同来源再次出现复用首编号`() {
        // 红点：重复来源另起新号，复用编号 / 在册条数断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("同一句引文", 0), quote("同一句引文", 1)),
        ) as Numbered
        assertEquals(1, state.records.size)
        assertEquals(1, state.records.single().number)
        assertEquals("同一句引文", state.records.single().sourceKey)
    }

    @Test
    fun `同来源复用次数逐次累加`() {
        // 红点：次数不累加或重置，快照次数断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("反复引用的句子", 0), quote("反复引用的句子", 1), quote("反复引用的句子", 2)),
        ) as Numbered
        assertEquals(3, state.records.single().reuseCount)
        assertEquals(2, state.totalReuseCount)
    }

    @Test
    fun `复用后再遇新来源编号递增`() {
        // 红点：复用后新来源回填旧号或跳号，编号序列 / 次数断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("甲", 1), quote("乙", 2)),
        ) as Numbered
        assertEquals(listOf(1, 2), state.records.map { it.number })
        assertEquals(2, state.records.first { it.sourceKey == "甲" }.reuseCount)
        assertEquals(1, state.records.first { it.sourceKey == "乙" }.reuseCount)
        assertEquals(1, state.totalReuseCount)
    }

    @Test
    fun `出现序重复拒绝`() {
        // 红点：重复序号被放行并分配编号，或原因码不是序号重复，状态 / 字段断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 3), quote("乙", 3)),
        ) as Rejected
        assertEquals(DUPLICATE_ORDER, state.reasonCode)
        assertEquals(3, state.rejectedOrder)
        assertEquals("乙", state.rejectedKey)
    }

    @Test
    fun `来源键空白与纯空白拒绝`() {
        // 红点：空白键被登记成条目，或原因码不是空白键，状态 / 原因断言会红。
        val blank = QuoteMarkerAssigner.assign(listOf(quote("   \t\n", 0))) as Rejected
        assertEquals(BLANK_SOURCE_KEY, blank.reasonCode)
        val empty = QuoteMarkerAssigner.assign(listOf(quote("", 0))) as Rejected
        assertEquals(BLANK_SOURCE_KEY, empty.reasonCode)
    }

    @Test
    fun `引文集为空拒绝`() {
        // 红点：空集被补默认条目或落已编号态，状态 / 原因断言会红。
        val state = QuoteMarkerAssigner.assign(emptyList()) as Rejected
        assertEquals(EMPTY_COLLECTION, state.reasonCode)
        assertTrue(state.recordsOrEmpty().isEmpty())
    }

    @Test
    fun `编号上限零与负值拒绝`() {
        // 红点：非正上限被当作 1 或放行，原因码 / 状态断言会红。
        val zero = QuoteMarkerAssigner.assign(listOf(quote("甲", 0)), limit = 0) as Rejected
        assertEquals(NON_POSITIVE_LIMIT, zero.reasonCode)
        val negative = QuoteMarkerAssigner.assign(listOf(quote("甲", 0)), limit = -4) as Rejected
        assertEquals(NON_POSITIVE_LIMIT, negative.reasonCode)
    }

    @Test
    fun `引文数超过硬上限拒绝`() {
        // 红点：超硬上限批次被静默截断放行，或原因码不是超上限，状态 / 条数断言会红。
        val quotes = List(MAX_MARKER_NUMBER + 1) { i -> quote("超上限键-$i", i) }
        val state = QuoteMarkerAssigner.assign(quotes) as Rejected
        assertEquals(EXCERPT_OVER_LIMIT, state.reasonCode)
    }

    @Test
    fun `不同来源达到上限后进耗满态`() {
        // 红点：达上限后仍给新来源编号，或耗满态未带上限 / 在册清单，字段断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("乙", 1), quote("丙", 2)),
            limit = 2,
        ) as Exhausted
        assertEquals(2, state.limit)
        assertEquals(listOf(1, 2), state.records.map { it.number })
    }

    @Test
    fun `耗满态未编号条数留痕`() {
        // 红点：未编号条数漏计或计成在册条数，计数断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("乙", 1), quote("丙", 2), quote("丙", 3)),
            limit = 2,
        ) as Exhausted
        assertEquals(2, state.unnumberedCount)
        assertEquals(2, state.records.size)
    }

    @Test
    fun `同批输入两次分配逐字段一致幂等`() {
        // 红点：纯函数不幂等，两次独立分配出现编号 / 次数差异，逐字段比对断言会红。
        fun build(): MarkerState = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 2), quote("乙", 0), quote("甲", 1), quote("丙", 3)),
        )
        val first = build() as Numbered
        val second = build() as Numbered
        assertEquals(first.records.size, second.records.size)
        first.records.zip(second.records).forEach { (a, b) ->
            assertEquals(a.number, b.number)
            assertEquals(a.sourceKey, b.sourceKey)
            assertEquals(a.reuseCount, b.reuseCount)
        }
        assertEquals(first.totalReuseCount, second.totalReuseCount)
    }

    @Test
    fun `乱序输入按出现序归一编号`() {
        // 红点：编号跟随输入列表序而非出现序，编号序列断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("order五", 5), quote("order一", 1), quote("order三", 3)),
        ) as Numbered
        assertEquals(listOf("order一", "order三", "order五"), state.records.map { it.sourceKey })
        assertEquals(listOf(1, 2, 3), state.records.map { it.number })
    }

    @Test
    fun `大样本一百二十条编号连续在册抽样核对`() {
        // 红点：批量分配出现漏号 / 重号 / 条数不符，规模与抽样编号断言会红。
        val quotes = List(120) { i -> quote("批量键-$i", i) }
        val state = QuoteMarkerAssigner.assign(quotes) as Numbered
        assertEquals(120, state.records.size)
        assertEquals((1..120).toList(), state.records.map { it.number })
        assertEquals(1, state.records.first().number)
        assertEquals(60, state.records[59].number)
        assertEquals(120, state.records.last().number)
    }

    @Test
    fun `两种输入排列结果确定一致`() {
        // 红点：结果依赖哈希 / 遍历序，换一种排列编号错位，清单比对断言会红。
        val first = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("乙", 1), quote("甲", 2), quote("丙", 3)),
        ) as Numbered
        val second = QuoteMarkerAssigner.assign(
            listOf(quote("丙", 3), quote("甲", 2), quote("乙", 1), quote("甲", 0)),
        ) as Numbered
        assertEquals(first.records.map { it.number to it.sourceKey },
            second.records.map { it.number to it.sourceKey })
        assertEquals(first.totalReuseCount, second.totalReuseCount)
    }

    @Test
    fun `来源键超长拒绝临界长度放行`() {
        // 红点：超长键被放行，或临界长度键被误拒，长度 / 状态断言会红。
        val tooLong = QuoteMarkerAssigner.assign(
            listOf(quote("字".repeat(MAX_MARKER_SOURCE_KEY_LENGTH + 1), 0)),
        ) as Rejected
        assertEquals(KEY_TOO_LONG, tooLong.reasonCode)
        val boundary = QuoteMarkerAssigner.assign(
            listOf(quote("字".repeat(MAX_MARKER_SOURCE_KEY_LENGTH), 0)),
        ) as Numbered
        assertEquals(1, boundary.records.single().number)
    }

    @Test
    fun `复用总数为各条目复用次数减一之和`() {
        // 红点：复用总数口径错位（把首登次数也计入），总数断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("甲", 1), quote("乙", 2), quote("乙", 3), quote("乙", 4)),
        ) as Numbered
        assertEquals(3, state.totalReuseCount)
        assertEquals(2, state.records.first { it.sourceKey == "甲" }.reuseCount)
        assertEquals(3, state.records.first { it.sourceKey == "乙" }.reuseCount)
    }

    @Test
    fun `耗满后在册来源再次出现仍复用既有编号`() {
        // 红点：耗满后在册来源的复用被计入未编号，或复用次数不累加，字段断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("乙", 1), quote("丙", 2), quote("甲", 3)),
            limit = 2,
        ) as Exhausted
        assertEquals(1, state.unnumberedCount)
        val jia = state.records.first { it.sourceKey == "甲" }
        assertEquals(1, jia.number)
        assertEquals(2, jia.reuseCount)
    }

    @Test
    fun `耗满清单不含未编号来源`() {
        // 红点：未编号来源被写进在册清单，或挤掉既有条目，清单断言会红。
        val state = QuoteMarkerAssigner.assign(
            listOf(quote("甲", 0), quote("乙", 1), quote("丙", 2)),
            limit = 2,
        ) as Exhausted
        assertTrue(state.records.none { it.sourceKey == "丙" })
        assertFalse(state.records.any { it.number > 2 })
    }

    @Test
    fun `事件入口分配口径与直调一致`() {
        // 红点：事件入口与直调口径分叉，编号 / 复用断言会红。
        val event = MarkerEvent.Submit(
            listOf(quote("事件甲", 0), quote("事件乙", 1), quote("事件甲", 2)),
        )
        val viaEvent = QuoteMarkerAssigner.submitEvent(event) as Numbered
        val direct = QuoteMarkerAssigner.assign(event.quotes) as Numbered
        assertEquals(direct.records.map { it.number to it.sourceKey },
            viaEvent.records.map { it.number to it.sourceKey })
        assertEquals(direct.totalReuseCount, viaEvent.totalReuseCount)
    }

    /** 拒绝态无在册清单；测试辅助取空表，避免在断言里对 sealed 分支强转。 */
    private fun MarkerState.recordsOrEmpty(): List<MarkerNumberRecord> = when (this) {
        is Numbered -> records
        is Exhausted -> records
        is Rejected -> emptyList()
    }
}
