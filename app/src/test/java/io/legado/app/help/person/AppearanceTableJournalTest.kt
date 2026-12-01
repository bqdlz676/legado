package io.legado.app.help.person

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Q-819（收 Q-816 验收复核 O6）：出场表落盘链路 JVM 单测。
 *
 * 覆盖路径（走 [PersonDirectory] 公开薄委托，不触 internal 私有入口）：
 *  a) journal 追加一行 → 落盘行可按行解码回放；persist 压实后入主表、journal 清空；
 *  b) 主表缺失仅留 journal → restore 从 journal 重放出该记录；
 *  c) journal 中间插入坏行 / 半行垃圾 → restore 不抛、其余记录完整；
 *  d) 追加越过压实阈值（200）触发自动压实 → journal 清空、主表收录全部有效行；
 *  e) 人桶超限淘汰的记录不被追加闭包写回，压实后主表 / journal 均无该条；
 *  f) 同书同章重复登记 → 桶内覆盖旧记录，压实后只留新句。
 *
 * 可达性与隔离口径（降级说明见回执 §三）：
 * - [AppearanceTable] 为 `internal object`，无 clear/reset 入口，单例内存表跨用例共享；
 *   本类不依赖复位，每用例使用独立 personId/bookId 前缀，断言按前缀过滤，不读全表计数。
 * - 异步 `journalIo` 单线程队列：不做固定 sleep 后断言，统一用 [waitUntil] 轮询（上限 2s）。
 * - 全部 IO 落在 [TemporaryFolder] 临时目录，不碰真实 filesDir / 用户目录。
 */
class AppearanceTableJournalTest {

    @get:Rule
    val temporary = TemporaryFolder()

    /** journal 文件派生名与生产侧 `journalFile` 同口径：`<主表名>.journal`，同目录。 */
    private fun journalOf(main: File): File = File(main.parentFile, "${main.name}.journal")

    /** 轮询等待条件成立：上限 2s、20ms 节拍；超时由末轮断言打红，不允许固定 sleep 后直接断言。 */
    private fun waitUntil(timeoutMs: Long = 2000L, check: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (check()) return
            Thread.sleep(20)
        }
        assertTrue("等待落盘条件超时", check())
    }

    private fun newMain(prefix: String): File =
        File(temporary.newFolder(prefix), "$prefix-main.txt")

    // ---- a) 追加后可回放 ----

    @Test
    fun `journal 追加一行后可解码回放 压实后主表收录该行`() {
        val main = newMain("a")
        // 先 restore 一次缓存 lastMainFile：登记入口签名不带文件，未缓存前条目只入内存不落盘。
        PersonDirectory.restoreAppearances(main)
        val rec = AppearanceRecord(
            personId = "jt:a", bookId = "book:jt-a", chapterId = "ch1",
            order = 1, chapterTitle = "卷一", line = "追加回放句", eventTime = "前722",
        )
        PersonDirectory.recordAppearance(rec)

        val journal = journalOf(main)
        waitUntil { journal.isFile && journal.readLines().any { it.startsWith("jt:a\t") } }
        val journalLines = journal.readLines()
        assertEquals("journal 应只追加本用例这一行", 1, journalLines.size)
        val decoded = AppearanceRecord.decode(journalLines.single())
        assertNotNull(decoded)
        assertEquals(rec.personId, decoded!!.personId)
        assertEquals(rec.bookId, decoded.bookId)
        assertEquals(rec.chapterId, decoded.chapterId)
        assertEquals(rec.order, decoded.order)
        assertEquals(rec.line, decoded.line)
        assertEquals(rec.eventTime, decoded.eventTime)

        PersonDirectory.persistAppearances(main)
        assertTrue("压实后主表应存在", main.isFile)
        assertTrue("压实后主表应含该记号的持久化行", main.readLines().any { it.startsWith("jt:a\t") })
        assertFalse("压实后 journal 应清空删除", journal.exists())
    }

    // ---- b) journal 独存 ----

    @Test
    fun `主表缺失仅留 journal restore 能重放出该记录`() {
        val main = newMain("b")
        PersonDirectory.restoreAppearances(main)
        val rec = AppearanceRecord(
            personId = "jt:b", bookId = "book:jt-b", chapterId = "ch1",
            order = 1, chapterTitle = "卷一", line = "仅 journal 句",
        )
        PersonDirectory.recordAppearance(rec)

        val journal = journalOf(main)
        waitUntil { journal.isFile && journal.readLines().any { it.startsWith("jt:b\t") } }
        // 主表本就未写出；显式再删一次，确保此刻只有 journal 在场。
        if (main.exists()) main.delete()
        assertFalse(main.exists())

        PersonDirectory.restoreAppearances(main)

        // restore 回放后压实：主表由 journal 重写出，journal 随之清空。
        assertTrue("仅 journal 恢复后应重建主表", main.isFile)
        val restored = PersonDirectory.appearancesOf("jt:b")
        assertEquals(1, restored.size)
        assertEquals("卷一", restored.first().chapterTitle)
        assertEquals("仅 journal 句", restored.first().line)
        assertFalse("回放压实后 journal 应删除", journal.exists())
    }

    // ---- c) 坏行跳过 ----

    @Test
    fun `journal 中间坏行与半行被跳过 其余记录完整`() {
        val main = newMain("c")
        PersonDirectory.restoreAppearances(main)
        val journal = journalOf(main)
        val good1 = AppearanceRecord("jt:c1", "book:jt-c", "ch1", 1, "卷一", "完好行一")
        val good2 = AppearanceRecord("jt:c2", "book:jt-c", "ch2", 2, "卷二", "完好行二")
        journal.writeText(
            listOf(
                AppearanceRecord.encode(good1),
                "坏行\t列数不足",
                "### 垃圾半行无制表符",
                AppearanceRecord.encode(good2),
            ).joinToString("\n") + "\n"
        )

        // 主表不存在，仅回放手工构造的 journal；坏行 decode 返 null 跳过，不抛异常。
        PersonDirectory.restoreAppearances(main)

        val r1 = PersonDirectory.appearancesOf("jt:c1")
        val r2 = PersonDirectory.appearancesOf("jt:c2")
        assertEquals(1, r1.size)
        assertEquals(1, r2.size)
        assertEquals("完好行一", r1.first().line)
        assertEquals("完好行二", r2.first().line)
    }

    // ---- d) 压实清空 journal ----

    @Test
    fun `追加越过阈值触发自动压实 journal 清空 主表收录全部有效行`() {
        val main = newMain("d")
        PersonDirectory.restoreAppearances(main)
        // 先压实一次复位待压实计数，避免跨用例残留 pending 影响阈值判定。
        PersonDirectory.persistAppearances(main)

        // 阈值 200（生产 JOURNAL_COMPACT_THRESHOLD）；取 205 条独立 personId / chapterId，
        // 同书为当前在读书，跨书 / 人桶裁剪均不触发。
        val n = 205
        val records = (1..n).map { i ->
            AppearanceRecord(
                personId = "jt:d$i", bookId = "book:jt-d", chapterId = "ch$i",
                order = i, chapterTitle = "卷$i", line = "压实句$i",
            )
        }
        PersonDirectory.recordAppearances(records)

        val journal = journalOf(main)
        waitUntil {
            (!journal.exists() || journal.readLines().isEmpty()) &&
                main.isFile && main.readLines().count { it.startsWith("jt:d") } == n
        }
        assertFalse("压实后 journal 应为空或已删除", journal.exists() && journal.readLines().isNotEmpty())
        val keptInMain = main.readLines().count { it.startsWith("jt:d") }
        assertEquals(n, keptInMain)
    }

    // ---- e) 淘汰不复活 ----

    @Test
    fun `人桶超限淘汰的记录不被追加闭包写回 压实后主表 journal 均无该条`() {
        val main = newMain("e")
        PersonDirectory.restoreAppearances(main)
        PersonDirectory.persistAppearances(main)

        val pid = "jt:e"
        val book = "book:jt-e"
        // 第一批 150 条先入桶并压实落盘；此时内存表与主表均为 ch1..ch150，pending 归零。
        val firstBatch = (1..150).map { i ->
            AppearanceRecord(pid, book, "ch$i", i, "卷$i", "句$i")
        }
        PersonDirectory.recordAppearances(firstBatch)
        PersonDirectory.persistAppearances(main)

        // 第二批 51 条：桶内 150 + 51 = 201，超每人上限 200，最旧的 ch1（order=1）被淘汰。
        val secondBatch = (151..201).map { i ->
            AppearanceRecord(pid, book, "ch$i", i, "卷$i", "句$i")
        }
        PersonDirectory.recordAppearances(secondBatch)

        val journal = journalOf(main)
        waitUntil { journal.isFile && journal.readLines().size >= secondBatch.size }
        val journalLines = journal.readLines()
        assertFalse(
            "被淘汰的 ch1 不应进 journal",
            journalLines.any { it.startsWith("$pid\t$book\tch1\t") }
        )

        val kept = PersonDirectory.appearancesOf(pid)
        assertEquals("人桶裁剪后应留 200 条", 200, kept.size)
        assertFalse("内存表不应复活 ch1", kept.any { it.chapterId == "ch1" })

        PersonDirectory.persistAppearances(main)
        val mainLines = main.readLines()
        assertFalse(
            "压实后主表不应含已淘汰的 ch1",
            mainLines.any { it.startsWith("$pid\t$book\tch1\t") }
        )
        assertFalse("压实后 journal 应删除", journal.exists())
    }

    // ---- f) 幂等覆盖（O6 第六条路径）----

    @Test
    fun `同书同章重复登记桶内覆盖旧记录 压实后只留新句`() {
        val main = newMain("f")
        PersonDirectory.restoreAppearances(main)
        val first = AppearanceRecord("jt:f", "book:jt-f", "ch1", 1, "卷一", "旧句")
        val second = AppearanceRecord("jt:f", "book:jt-f", "ch1", 1, "卷一", "新句")
        PersonDirectory.recordAppearance(first)
        PersonDirectory.recordAppearance(second)

        val journal = journalOf(main)
        waitUntil { journal.isFile && journal.readLines().count { it.startsWith("jt:f\t") } >= 2 }

        PersonDirectory.persistAppearances(main)
        val restored = PersonDirectory.appearancesOf("jt:f")
        assertEquals(1, restored.size)
        assertEquals("新句", restored.first().line)
    }
}
