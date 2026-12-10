package io.legado.app.core.host.goalnote

import io.legado.app.core.host.goalnote.GoalnoteEvent
import io.legado.app.core.host.goalnote.GoalnoteMark
import io.legado.app.core.host.goalnote.GoalnoteStage
import io.legado.app.core.host.goalnote.GoalnoteStats
import io.legado.app.core.host.goalnote.GoalnoteStatsRecorder
import io.legado.app.core.host.goalnote.NoteDeltas
import io.legado.app.core.host.goalnote.NoteMetric
import io.legado.app.core.host.goalnote.NoteState
import io.legado.app.core.host.goalnote.NoteTrend
import io.legado.app.core.host.goalnote.WeekData

/** 册数合法上界。 */
private const val MAX_BOOKS = 500

/** 页数合法上界。 */
private const val MAX_PAGES = 100_000

/** 分钟数合法上界。 */
private const val MAX_MINUTES = 100_000

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的复盘要素快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class NoteResult(
    val state: NoteState,
    val mark: GoalnoteMark,
    val reason: String?,
)

/**
 * 目标复盘要素状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径：
 * - 两周任一字段为负按非法输入驳回；超上界钳到上界并计 clamped。
 * - 差值 = 本周 - 上周；走向按页数环比判定；主增长指标取三项正向差值最大者。
 * - 册数增长率在上周册数为 0 时记 0.0，不做除零。
 * - Reset 清空已提交数据；累计统计不清零。
 */
class GoalnoteHost {

    private var thisWeek: WeekData? = null
    private var lastWeek: WeekData? = null
    private var deltas: NoteDeltas? = null
    private var trend: NoteTrend = NoteTrend.FLAT
    private var leading: NoteMetric = NoteMetric.NONE
    private var hasData: Boolean = false
    private var hasInvalid: Boolean = false
    private var hasClamped: Boolean = false
    private val recorder = GoalnoteStatsRecorder()

    /** 投递一个复盘事件，返回迁移回执；入口收口封闭提交，环比差值与主指标折算只此一处改内部快照，壳层不就地改周数据。 */
    fun accept(event: GoalnoteEvent): NoteResult {
        recorder.recordEvent()
        return when (event) {
            is GoalnoteEvent.Submit -> onSubmit(event.thisWeek, event.lastWeek)
            is GoalnoteEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): GoalnoteStats = recorder.snapshot()

    /** 当前复盘要素只读快照。 */
    fun state(): NoteState = NoteState(thisWeek, lastWeek, deltas, trend, leading, hasData)

    /** 当前宿主显式状态。 */
    fun stage(): GoalnoteStage = refreshStage()

    private fun onSubmit(rawThis: WeekData, rawLast: WeekData): NoteResult {
        if (rawThis.books < 0 || rawThis.pages < 0 || rawThis.minutes < 0 ||
            rawLast.books < 0 || rawLast.pages < 0 || rawLast.minutes < 0
        ) {
            recorder.recordInvalid()
            hasInvalid = true
            return NoteResult(state(), GoalnoteMark.INVALID, "周数据含负数，本轮未采纳")
        }
        var clamped = false
        val books = rawThis.books.coerceIn(0, MAX_BOOKS)
        if (books != rawThis.books) {
            clamped = true
        }
        val pages = rawThis.pages.coerceIn(0, MAX_PAGES)
        if (pages != rawThis.pages) {
            clamped = true
        }
        val minutes = rawThis.minutes.coerceIn(0, MAX_MINUTES)
        if (minutes != rawThis.minutes) {
            clamped = true
        }
        val lastBooks = rawLast.books.coerceIn(0, MAX_BOOKS)
        if (lastBooks != rawLast.books) {
            clamped = true
        }
        val lastPages = rawLast.pages.coerceIn(0, MAX_PAGES)
        if (lastPages != rawLast.pages) {
            clamped = true
        }
        val lastMinutes = rawLast.minutes.coerceIn(0, MAX_MINUTES)
        if (lastMinutes != rawLast.minutes) {
            clamped = true
        }
        hasClamped = clamped
        if (clamped) {
            recorder.recordClamped()
        }
        val safeThis = WeekData(books, pages, minutes)
        val safeLast = WeekData(lastBooks, lastPages, lastMinutes)
        val deltaBooks = safeThis.books - safeLast.books
        val deltaPages = safeThis.pages - safeLast.pages
        val deltaMinutes = safeThis.minutes - safeLast.minutes
        val bookRate = if (safeLast.books == 0) {
            0.0
        } else {
            deltaBooks.toDouble() / safeLast.books
        }
        thisWeek = safeThis
        lastWeek = safeLast
        deltas = NoteDeltas(deltaBooks, deltaPages, deltaMinutes, bookRate)
        trend = when {
            deltaPages > 0 -> NoteTrend.UP
            deltaPages < 0 -> NoteTrend.DOWN
            else -> NoteTrend.FLAT
        }
        leading = pickLeading(deltaBooks, deltaPages, deltaMinutes)
        hasData = true
        recorder.recordSubmitted()
        if (trend == NoteTrend.UP) {
            recorder.recordUp()
        } else if (trend == NoteTrend.DOWN) {
            recorder.recordDown()
        }
        return NoteResult(state(), if (clamped) GoalnoteMark.CLAMPED else GoalnoteMark.OK, null)
    }

    private fun onReset(): NoteResult {
        thisWeek = null
        lastWeek = null
        deltas = null
        trend = NoteTrend.FLAT
        leading = NoteMetric.NONE
        hasData = false
        hasInvalid = false
        hasClamped = false
        return NoteResult(state(), GoalnoteMark.OK, null)
    }

    private fun pickLeading(deltaBooks: Int, deltaPages: Int, deltaMinutes: Int): NoteMetric {
        var best = 0
        var metric = NoteMetric.NONE
        if (deltaBooks > best) {
            best = deltaBooks
            metric = NoteMetric.BOOKS
        }
        if (deltaPages > best) {
            best = deltaPages
            metric = NoteMetric.PAGES
        }
        if (deltaMinutes > best) {
            best = deltaMinutes
            metric = NoteMetric.MINUTES
        }
        return metric
    }

    private fun refreshStage(): GoalnoteStage = when {
        !hasData -> GoalnoteStage.Empty
        hasInvalid || hasClamped -> GoalnoteStage.Degraded
        else -> GoalnoteStage.Ready
    }
}
