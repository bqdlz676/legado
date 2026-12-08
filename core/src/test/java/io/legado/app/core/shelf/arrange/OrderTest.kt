package io.legado.app.core.shelf.arrange

import io.legado.app.core.shelf.arrange.order.ArrangeOrderBook
import io.legado.app.core.shelf.arrange.order.ArrangeOrderConstants
import io.legado.app.core.shelf.arrange.order.ArrangeOrderKey
import io.legado.app.core.shelf.arrange.order.ArrangeOrderSorter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArrangeOrderSorter] 四档排序单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：时间降序 / 文本升序 / 手动序升序、缺失沉底、书名兜底、id 末位兜底、
 * 缺失计数、位次编号、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class OrderTest {

    private fun book(
        id: String,
        title: String,
        author: String = "",
        lastReadAt: Long = 0L,
        manualOrder: Int = 0,
    ) = ArrangeOrderBook(id = id, title = title, author = author, lastReadAt = lastReadAt, manualOrder = manualOrder)

    @Test
    fun `recent read orders by timestamp descending`() {
        // 红点：时间档被排成升序或乱序，id 序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", lastReadAt = 100), book("2", "乙", lastReadAt = 300), book("3", "丙", lastReadAt = 200)),
            ArrangeOrderKey.RECENT_READ,
        )
        assertEquals(listOf("2", "3", "1"), report.ordered.map { it.book.id })
    }

    @Test
    fun `missing recent read sinks to bottom and flagged missing`() {
        // 红点：缺失时间按 -1 参与升 / 降序插到队首，或未打缺失标记，末位 / 标记断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", lastReadAt = 100), book("2", "未读", lastReadAt = ArrangeOrderConstants.MISSING_TIME)),
            ArrangeOrderKey.RECENT_READ,
        )
        assertEquals("2", report.ordered.last().book.id)
        assertTrue(report.ordered.last().missingPrimary)
    }

    @Test
    fun `title orders by dictionary ascending`() {
        // 红点：书名档次序错位，标题序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "乙"), book("2", "甲"), book("3", "丙")),
            ArrangeOrderKey.TITLE,
        )
        assertEquals(listOf("甲", "乙", "丙"), report.ordered.map { it.book.title })
    }

    @Test
    fun `blank title sinks to bottom in title key`() {
        // 红点：空白标题按空串排到队首，末位断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "有标题"), book("2", "   ")),
            ArrangeOrderKey.TITLE,
        )
        assertEquals("2", report.ordered.last().book.id)
        assertTrue(report.ordered.last().missingPrimary)
    }

    @Test
    fun `author orders by dictionary ascending`() {
        // 红点：作者档次序错位，作者序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", "鲁迅"), book("2", "乙", "巴金"), book("3", "丙", "茅盾")),
            ArrangeOrderKey.AUTHOR,
        )
        // author 档走 compareText（UTF-16 码元序，KDoc 明确不引 Collator / 拼音资产）；
        // 仓内无拼音回调，回落码元序：巴 U+5DF4 < 茅 U+8305 < 鲁 U+9C81。
        assertEquals(listOf("巴金", "茅盾", "鲁迅"), report.ordered.map { it.book.author })
    }

    @Test
    fun `blank author sinks to bottom in author key`() {
        // 红点：空白作者排到队首，末位 / 标记断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", "鲁迅"), book("2", "乙", "")),
            ArrangeOrderKey.AUTHOR,
        )
        assertEquals("2", report.ordered.last().book.id)
        assertTrue(report.ordered.last().missingPrimary)
    }

    @Test
    fun `manual order orders by sequence ascending`() {
        // 红点：手动序被排成降序，序号序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", manualOrder = 5), book("2", "乙", manualOrder = 1), book("3", "丙", manualOrder = 3)),
            ArrangeOrderKey.MANUAL,
        )
        assertEquals(listOf(1, 3, 5), report.ordered.map { it.book.manualOrder })
    }

    @Test
    fun `missing manual order sinks to bottom`() {
        // 红点：未排手动序者按 MIN_VALUE 插到队首，末位 / 标记断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲", manualOrder = 2), book("2", "乙", manualOrder = ArrangeOrderConstants.MISSING_MANUAL)),
            ArrangeOrderKey.MANUAL,
        )
        assertEquals("2", report.ordered.last().book.id)
        assertTrue(report.ordered.last().missingPrimary)
    }

    @Test
    fun `same primary value falls back to title deterministically`() {
        // 红点：并列主键未走书名兜底，两条并列条目次序抖动，标题序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "乙", lastReadAt = 200), book("2", "甲", lastReadAt = 200)),
            ArrangeOrderKey.RECENT_READ,
        )
        assertEquals(listOf("甲", "乙"), report.ordered.map { it.book.title })
    }

    @Test
    fun `same title falls back to id deterministically`() {
        // 红点：书名仍并列时未走 id 兜底，id 序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("b", "同名"), book("a", "同名")),
            ArrangeOrderKey.TITLE,
        )
        assertEquals(listOf("a", "b"), report.ordered.map { it.book.id })
    }

    @Test
    fun `missing count equals flagged entries`() {
        // 红点：缺失计数与逐条标记不一致，计数断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(
                book("1", "甲", lastReadAt = 100),
                book("2", "乙", lastReadAt = ArrangeOrderConstants.MISSING_TIME),
                book("3", "丙", lastReadAt = ArrangeOrderConstants.MISSING_TIME),
            ),
            ArrangeOrderKey.RECENT_READ,
        )
        assertEquals(2, report.missingCount)
        assertEquals(2, report.ordered.count { it.missingPrimary })
    }

    @Test
    fun `empty input yields empty report with zero missing`() {
        // 红点：空输入被塞入占位条目，双空断言会红。
        val report = ArrangeOrderSorter.sort(emptyList(), ArrangeOrderKey.TITLE)
        assertTrue(report.ordered.isEmpty())
        assertEquals(0, report.missingCount)
    }

    @Test
    fun `rank values are zero based sequential`() {
        // 红点：位次编号不从 0 起或跳号，rank 序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(book("1", "甲"), book("2", "乙"), book("3", "丙")),
            ArrangeOrderKey.TITLE,
        )
        assertEquals(listOf(0, 1, 2), report.ordered.map { it.rank })
    }

    @Test
    fun `same input twice yields identical report deterministically`() {
        // 红点：排序混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = listOf(book("1", "乙", lastReadAt = 200), book("2", "甲", lastReadAt = 200), book("3", "丙"))
        assertEquals(ArrangeOrderSorter.sort(input, ArrangeOrderKey.RECENT_READ),
            ArrangeOrderSorter.sort(input, ArrangeOrderKey.RECENT_READ))
    }

    @Test
    fun `two missing entries are still ordered by title among themselves`() {
        // 红点：双方都缺失时兜底链失效，缺失组内部次序不确定，标题序列断言会红。
        val report = ArrangeOrderSorter.sort(
            listOf(
                book("1", "乙", lastReadAt = ArrangeOrderConstants.MISSING_TIME),
                book("2", "甲", lastReadAt = ArrangeOrderConstants.MISSING_TIME),
            ),
            ArrangeOrderKey.RECENT_READ,
        )
        assertEquals(listOf("甲", "乙"), report.ordered.map { it.book.title })
    }
}
