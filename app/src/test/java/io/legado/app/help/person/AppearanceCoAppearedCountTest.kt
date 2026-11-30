package io.legado.app.help.person

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Q-827：只计数共现接口 [PersonDirectory.coAppearedCount] 边界验收（纯 JVM，JUnit4）。
 *
 * 口径锁定（与生产 [AppearanceTable.coAppearedCount] 逐字对齐）：
 * - 统计「其他人物与己方在同一书同一章共现过的不同人物个数」；自己不计入；
 * - 覆盖键 bookId + chapterId：同书同章多段重复登记只占一个章键，不重复计人；
 * - 跨书（bookId 不同）或跨章（chapterId 不同）即便 chapterId 相同也不计共现；
 * - 空主键 / 归并失败 / 己方章集合为空 → 0。
 *
 * 隔离口径：[AppearanceTable] 为 internal object，无 clear/reset 入口，单例内存表跨用例共享；
 * 本类每用例使用独立 personId / bookId 前缀（q827-*），断言按前缀人物计数，不读全表总数。
 */
class AppearanceCoAppearedCountTest {

    private fun record(
        personId: String,
        bookId: String,
        chapterId: String,
        order: Int = 1,
        line: String = "q827 句",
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

    @Test
    fun `空主键与归并失败返回 0 不建桶不遍历`() {
        assertEquals("空串主键应返回 0", 0, PersonDirectory.coAppearedCount(""))
        assertEquals("纯空白主键应返回 0", 0, PersonDirectory.coAppearedCount("   "))
        assertEquals("未在册且无章记录的主键应返回 0", 0, PersonDirectory.coAppearedCount("q827:nobody"))
    }

    @Test
    fun `单人无共现返回 0`() {
        record("q827:a1", "book:q827-a", "ch1")

        assertEquals("单人在章内无其他人物，共现人数应为 0", 0, PersonDirectory.coAppearedCount("q827:a1"))
    }

    @Test
    fun `自己不计入共现 双向各算对方一人`() {
        record("q827:b1", "book:q827-b", "ch1")
        record("q827:b2", "book:q827-b", "ch1")
        // b1 另在 ch2 单独出场：多章不改变共现基数，自己仍不被算成共现者。
        record("q827:b1", "book:q827-b", "ch2")

        assertEquals("b1 的共现者只有 b2，应为 1（不含自己）", 1, PersonDirectory.coAppearedCount("q827:b1"))
        assertEquals("b2 的共现者只有 b1，应为 1（不含自己）", 1, PersonDirectory.coAppearedCount("q827:b2"))
    }

    @Test
    fun `同书同章多段重复登记只算一人一次`() {
        // d1 / d2 各在 ch1 重复登记三段（order / line 不同）：覆盖键 bookId+chapterId 下只占一条，
        // 共现人数按不同 personId 去重，不因段数翻倍。
        repeat(3) { i ->
            record("q827:d1", "book:q827-d", "ch1", order = i + 1, line = "重复段 $i")
            record("q827:d2", "book:q827-d", "ch1", order = i + 1, line = "重复段 $i")
        }

        assertEquals("d1 重复三段仍只与 d2 共现，应为 1", 1, PersonDirectory.coAppearedCount("q827:d1"))
        assertEquals("d2 重复三段仍只与 d1 共现，应为 1", 1, PersonDirectory.coAppearedCount("q827:d2"))
    }

    @Test
    fun `跨书与跨章不计入共现`() {
        // e1 / e2 chapterId 相同但 bookId 不同：不同书不算同章共现。
        record("q827:e1", "book:q827-e1", "ch1")
        record("q827:e2", "book:q827-e2", "ch1")
        // f1 / f2 同书但 chapterId 不同：不同章不算同章共现。
        record("q827:f1", "book:q827-f", "ch1")
        record("q827:f2", "book:q827-f", "ch2")

        assertEquals("不同书同章号不计共现，e1 应为 0", 0, PersonDirectory.coAppearedCount("q827:e1"))
        assertEquals("同书不同章不计共现，f1 应为 0", 0, PersonDirectory.coAppearedCount("q827:f1"))
    }
}
