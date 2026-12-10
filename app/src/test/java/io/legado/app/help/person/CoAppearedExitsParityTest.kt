package io.legado.app.help.person

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Q-837：共现两出口对拍 JVM 单测（纯 JVM，JUnit4）。
 *
 * 背景（Q-831 验收复核登记「已入队」）：[PersonDirectory.coAppearedPersonIds] 与
 * [PersonDirectory.coAppearedCount] 共用私有 `aggregateCoAppeared`，但此前没有对拍用例保障
 * 「集合大小 == 计数出口返回值、列表出口按章数降序」。本类锁定两条出口的一致性：
 * - 计数 == 名单出口（limit 足够大）size；
 * - 名单按 Pair.second 降序，同值按 personId 升序；`take(limit)` 截断生效；
 * - 空主键 / 无共现两种边界，两出口同返 0 / 空表。
 *
 * 隔离口径：[AppearanceTable] 为 internal object，无 clear/reset 入口，单例内存表跨用例共享；
 * 与既有 [AppearanceCoAppearedCountTest] 同一口径：本类每用例使用独立 personId / bookId
 * 前缀（q836-*），章键 (bookId, chapterId) 同样带前缀，断言按前缀人物取数，不读全表总数；
 * 不 import internal 符号，只走 [PersonDirectory] 公开薄委托。
 */
class CoAppearedExitsParityTest {

    private fun record(
        personId: String,
        bookId: String,
        chapterId: String,
        order: Int = 1,
        line: String = "q836 句",
    ) {
        PersonDirectory.recordAppearance(
            AppearanceRecord(
                personId = personId,
                bookId = bookId,
                chapterId = chapterId,
                order = order,
                chapterTitle = "卷一",
                line = line,
                eventTime = null,
            ),
        )
    }

    /**
     * 灌入对拍样本：a 在 ch1/ch2/ch3；b 与 a 共现 ch1/ch2（2 章）；d 与 a 共现 ch2/ch3
     * （2 章）；c 与 a 共现 ch1（1 章）；e 他书同章号（不计）；f 同书他章（不计）。
     * 期望 a 的共现名单：b(2)、d(2)、c(1)；b/d 同值按主键升序 b < d。
     */
    private fun seedParityFixture() {
        val book = "book:q836-a"
        record("q836:a", book, "ch1")
        record("q836:a", book, "ch2")
        record("q836:a", book, "ch3")
        record("q836:b", book, "ch1")
        record("q836:b", book, "ch2")
        record("q836:d", book, "ch2")
        record("q836:d", book, "ch3")
        record("q836:c", book, "ch1")
        record("q836:e", "book:q836-e", "ch1")
        record("q836:f", book, "ch4")
    }

    @Test
    fun `计数出口等于名单出口规模 名单按章数降序同值主键升序`() {
        seedParityFixture()

        val count = PersonDirectory.coAppearedCount("q836:a")
        val ids = PersonDirectory.coAppearedPersonIds("q836:a", limit = 100)

        assertEquals("对拍：共现计数 == 名单出口（足够大 limit）大小", count, ids.size)
        assertEquals("共现者应为 b / d / c 三人（e 他书、f 他章、自己均不计）", 3, count)

        // 排序口径：章数降序 → personId 升序；b/d 同为 2 章，按主键 b < d。
        val expected = listOf("q836:b" to 2, "q836:d" to 2, "q836:c" to 1)
        assertEquals("名单排序：章数降序，同值 personId 升序", expected, ids)

        // 独立复算排序性质：名单必须与「章数降序 + 主键升序」的稳定排序结果逐对相等。
        val resorted = ids.sortedWith(
            compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first },
        )
        assertEquals("名单顺序与重排序结果一致", resorted, ids)
    }

    @Test
    fun `limit 截断生效 计数出口不受 limit 影响`() {
        seedParityFixture()

        val limited2 = PersonDirectory.coAppearedPersonIds("q836:a", limit = 2)
        assertEquals("limit=2 名单只取前两条", 2, limited2.size)
        assertEquals("前两条为章数最高的 b / d", listOf("q836:b" to 2, "q836:d" to 2), limited2)

        val limited1 = PersonDirectory.coAppearedPersonIds("q836:a", limit = 1)
        assertEquals("limit=1 只取首条", 1, limited1.size)
        assertEquals("首条为章数最高且主键最前的 b", "q836:b" to 2, limited1.first())

        val limited0 = PersonDirectory.coAppearedPersonIds("q836:a", limit = 0)
        assertEquals(emptyList<Pair<String, Int>>(), limited0)

        assertEquals("计数出口不做 limit 截断，仍为真值 3", 3, PersonDirectory.coAppearedCount("q836:a"))
    }

    @Test
    fun `空主键边界两出口同返 0 与空表`() {
        assertEquals("空串主键计数为 0", 0, PersonDirectory.coAppearedCount(""))
        assertEquals(emptyList<Pair<String, Int>>(), PersonDirectory.coAppearedPersonIds(""))

        assertEquals("纯空白主键计数为 0", 0, PersonDirectory.coAppearedCount("   "))
        assertEquals(emptyList<Pair<String, Int>>(), PersonDirectory.coAppearedPersonIds("   "))
    }

    @Test
    fun `无共现边界 未在册与单人独处两出口同返 0 与空表`() {
        assertEquals("未在册且无章记录的主键计数为 0", 0, PersonDirectory.coAppearedCount("q836:no-body"))
        assertEquals(emptyList<Pair<String, Int>>(), PersonDirectory.coAppearedPersonIds("q836:no-body"))

        record("q836:alone", "book:q836-alone", "ch1")
        assertEquals("单人在章内无其他人物，计数为 0", 0, PersonDirectory.coAppearedCount("q836:alone"))
        assertEquals(emptyList<Pair<String, Int>>(), PersonDirectory.coAppearedPersonIds("q836:alone"))
    }
}
