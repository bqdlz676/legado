package io.legado.app.help.annual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 年报纯聚合层单测：指标归并、空数据兜底、榜序稳定、最慢书与推送时刻边界。
 * 纯 JVM 口径，不依赖 Android 实体 / Room / Context。
 */
class AnnualReportTest {

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun epoch(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun record(
        bookKey: String,
        bookName: String,
        readTimeMs: Long,
        charsRead: Int,
        endedAt: Long,
        author: String = "",
        pages: Int = 0,
    ) = AnnualRecord(
        bookKey = bookKey,
        bookName = bookName,
        author = author,
        readTimeMs = readTimeMs,
        charsRead = charsRead,
        pages = pages,
        endedAt = endedAt,
    )

    @Test
    fun `aggregate sums yearly records and ranks tokens and persons`() {
        val records = listOf(
            record("a", "左传", 3_600_000L, 1200, epoch(2026, 3, 2, 22), pages = 30),
            record("a", "左传", 1_800_000L, 800, epoch(2026, 4, 5, 22), pages = 20),
            record("b", "史记", 600_000L, 300, epoch(2026, 5, 10, 8), pages = 10),
            // 上年记录，不计入本年
            record("c", "春秋", 9_000_000L, 5000, epoch(2025, 12, 31, 23)),
        )
        val tokenCounts = mapOf("左传" to 5, "春秋" to 3, "史记" to 2, "郑" to 4)
        val personCounts = mapOf("郑伯克段" to 3, "共叔段" to 2)
        val bubbleClicks = mapOf("气泡" to 12)

        val report = AnnualReportAggregator.aggregate(
            records = records,
            tokenCounts = tokenCounts,
            personCounts = personCounts,
            bubbleClicks = bubbleClicks,
            year = 2026,
        )

        assertTrue(report.hasData)
        assertEquals(2, report.bookCount)
        assertEquals(100L, report.totalMinutes)
        assertEquals(2300L, report.totalChars)
        assertEquals(12, report.totalBubbleClicks)
        assertEquals(22, report.topHour)
        assertEquals("晚上 10 点", report.hourLabel)
        assertEquals("夜读型读者", report.readerPersona)

        assertEquals(listOf("左传", "郑", "春秋", "史记"), report.topTokens.map { it.token })
        assertEquals(listOf(5, 4, 3, 2), report.topTokens.map { it.count })
        assertEquals(listOf("郑伯克段", "共叔段"), report.topPersons.map { it.name })

        assertTrue(report.slowestBook.available)
        assertEquals("左传", report.slowestBook.title)
        assertEquals(90L, report.slowestBook.totalMinutes)
        assertNull(report.slowestBook.averageChapterMinutes)
    }

    @Test
    fun `empty data returns zeroed report with no data flag`() {
        val report = AnnualReportAggregator.aggregate(
            records = emptyList(),
            tokenCounts = emptyMap(),
            personCounts = emptyMap(),
            bubbleClicks = emptyMap(),
            year = 2026,
        )

        assertFalse(report.hasData)
        assertEquals(0, report.bookCount)
        assertEquals(0L, report.totalMinutes)
        assertEquals(0L, report.totalChars)
        assertEquals(0, report.totalBubbleClicks)
        assertNull(report.topHour)
        assertEquals("", report.hourLabel)
        assertTrue(report.topTokens.isEmpty())
        assertTrue(report.topPersons.isEmpty())
        assertFalse(report.slowestBook.available)
        assertFalse(report.tokenSourceOpen)
        assertFalse(report.personSourceOpen)
        assertFalse(report.bubbleClickSourceOpen)
        assertTrue(report.missingReasons.isNotEmpty())
    }

    @Test
    fun `token and person rankings break ties by name ascending and cap at top n`() {
        val tokenCounts = linkedMapOf(
            "乙" to 5, "甲" to 5, "丁" to 5, "丙" to 5,
            "庚" to 5, "己" to 5, "辛" to 5, "戊" to 5,
            "壬" to 5, "癸" to 5, "子" to 5, "丑" to 5,
        )
        val personCounts = linkedMapOf(
            "乙人物" to 3, "甲人物" to 3, "丙人物" to 3,
            "丁人物" to 3, "戊人物" to 3, "己人物" to 3,
        )

        val report = AnnualReportAggregator.aggregate(
            records = listOf(record("a", "书", 60_000L, 10, epoch(2026, 2, 1, 10))),
            tokenCounts = tokenCounts,
            personCounts = personCounts,
            bubbleClicks = emptyMap(),
            year = 2026,
        )

        assertEquals(AnnualReportAggregator.TOKEN_TOP_N, report.topTokens.size)
        // 平局按 Kotlin String 自然序（UTF-16 / Unicode 码位升序）排列，非天干语义序；下列为码位序真实序列。
        assertEquals(
            listOf("丁", "丑", "丙", "乙", "壬", "子", "己", "庚", "戊", "甲"),
            report.topTokens.map { it.token },
        )
        assertEquals(AnnualReportAggregator.PERSON_TOP_N, report.topPersons.size)
        assertEquals(
            listOf("丁人物", "丙人物", "乙人物", "己人物", "戊人物"),
            report.topPersons.map { it.name },
        )
    }

    @Test
    fun `slowest book picks largest yearly dwell time`() {
        val records = listOf(
            record("a", "快读", 120_000L, 200, epoch(2026, 3, 1, 9)),
            record("b", "慢读", 1_200_000L, 600, epoch(2026, 3, 2, 21)),
        )

        val report = AnnualReportAggregator.aggregate(
            records = records,
            tokenCounts = emptyMap(),
            personCounts = emptyMap(),
            bubbleClicks = emptyMap(),
            year = 2026,
        )

        assertTrue(report.slowestBook.available)
        assertEquals("慢读", report.slowestBook.title)
        assertEquals(20L, report.slowestBook.totalMinutes)
    }

    @Test
    fun `push time stays this year before deadline and rolls to next year after`() {
        val zone = this.zone
        fun expected(year: Int): Long =
            LocalDateTime.of(year, 12, 31, 20, 0).atZone(zone).toInstant().toEpochMilli()

        val beforeDeadline = epoch(2026, 6, 1, 10)
        assertEquals(expected(2026), AnnualReportAggregator.nextAnnualPushTime(beforeDeadline))

        val eveningBefore = epoch(2026, 12, 31, 19)
        assertEquals(expected(2026), AnnualReportAggregator.nextAnnualPushTime(eveningBefore))

        val exactlyDeadline = LocalDateTime.of(2026, 12, 31, 20, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected(2027), AnnualReportAggregator.nextAnnualPushTime(exactlyDeadline))

        val nextYearEarly = epoch(2027, 1, 1, 8)
        assertEquals(expected(2027), AnnualReportAggregator.nextAnnualPushTime(nextYearEarly))
    }

    @Test
    fun `records outside target year are excluded from every metric`() {
        val outside = record("c", "去年的书", 9_000_000L, 9000, epoch(2025, 11, 3, 22))
        val inside = record("a", "今年的书", 600_000L, 300, epoch(2026, 11, 3, 22))

        val report = AnnualReportAggregator.aggregate(
            records = listOf(outside, inside),
            tokenCounts = emptyMap(),
            personCounts = emptyMap(),
            bubbleClicks = emptyMap(),
            year = 2026,
        )

        assertEquals(1, report.bookCount)
        assertEquals(10L, report.totalMinutes)
        assertEquals(300L, report.totalChars)
    }
}
