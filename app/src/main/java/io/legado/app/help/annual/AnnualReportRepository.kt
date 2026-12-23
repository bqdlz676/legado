package io.legado.app.help.annual

import android.content.Context
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReadDailyRecord
import io.legado.app.help.bubble.NotebookStore
import java.time.LocalDate
import java.time.ZoneId

/**
 * 年报数据适配层：Room 逐日明细 / 生字本记录 → 纯层 DTO。
 *
 * 职责边界：
 * - 纯聚合逻辑归 [AnnualReportAggregator]；本层只做实体转接、年份收口与兜底，不另立估算口径。
 * - 任一读取环节异常都由 [runCatching] 收口，回落空报告（`hasData=false`），不崩、不抛穿页面。
 * - 基线未闭合的指标（人物访问日志、气泡点击日志）传空表，纯层在报告上标注「无数据源，待接」。
 */
object AnnualReportRepository {

    /**
     * 读取指定年份年报。
     *
     * @param context 宿主上下文（读生字本 SharedPreferences 用）
     * @param year 统计年份
     */
    fun load(context: Context, year: Int): AnnualReport = runCatching {
        val records = appDb.readDailyRecordDao.all().map { it.toAnnualRecord() }
        val tokenCounts = tokenCountsOf(context, year)
        val personCounts = emptyMap<String, Int>()
        val bubbleClicks = emptyMap<String, Int>()
        AnnualReportAggregator.aggregate(
            records = records,
            tokenCounts = tokenCounts,
            personCounts = personCounts,
            bubbleClicks = bubbleClicks,
            year = year,
        )
    }.getOrElse {
        AnnualReportAggregator.aggregate(
            records = emptyList(),
            tokenCounts = emptyMap(),
            personCounts = emptyMap(),
            bubbleClicks = emptyMap(),
            year = year,
        ).copy(
            missingReasons = listOf("年报读取失败，已按空报告兜底"),
        )
    }

    /** 生字本词条年内计数：键为字 / 词条，值为出现次数；空条目不落库。 */
    private fun tokenCountsOf(context: Context, year: Int): Map<String, Int> {
        val zone = ZoneId.systemDefault()
        val yearStart = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val yearEnd = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return NotebookStore.list(context)
            .filter { it.timestamp in yearStart until yearEnd }
            .groupingBy { it.token }
            .eachCount()
    }

    private fun ReadDailyRecord.toAnnualRecord(): AnnualRecord = AnnualRecord(
        bookKey = bookUrl.ifBlank { bookName },
        bookName = bookName,
        author = author,
        readTimeMs = readTime,
        charsRead = charsRead,
        pages = pages,
        endedAt = lastSessionEnd,
    )
}
