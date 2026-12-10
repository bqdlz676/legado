package io.legado.app.core.host.goalpace

import io.legado.app.core.host.goalpace.GoalpaceEvent
import io.legado.app.core.host.goalpace.GoalpaceMark
import io.legado.app.core.host.goalpace.GoalpaceStage
import io.legado.app.core.host.goalpace.GoalpaceStats
import io.legado.app.core.host.goalpace.GoalpaceStatsRecorder
import io.legado.app.core.host.goalpace.PaceState
import io.legado.app.core.host.goalpace.PaceTarget

/** 目标册数合法下界。 */
private const val MIN_GOAL = 0

/** 目标册数合法上界。 */
private const val MAX_GOAL = 500

/** 已读册数合法上界。 */
private const val MAX_FINISHED = 500

/** 剩余天数合法上界。 */
private const val MAX_DAYS = 366

/** 册均页数合法下界。 */
private const val MIN_PAGES_BOOK = 1

/** 册均页数合法上界。 */
private const val MAX_PAGES_BOOK = 2000

/** 日常投入页数合法上界。 */
private const val MAX_BASELINE = 2000

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的配速快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class GoalpaceResult(
    val state: PaceState,
    val mark: GoalpaceMark,
    val reason: String?,
)

/**
 * 目标配速状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径：
 * - 字段负数按非法输入驳回，不进快照；超上界钳到上界并计 clamped。
 * - needBooks = max(0, 目标册数 - 已读册数)。
 * - 剩余天数为正：pagesPerDay = ceil(缺口册数 × 册均页数 / 剩余天数)；
 *   富余册数 = floor(剩余天数 × 日常页数 / 册均页数) - 缺口册数。
 * - 剩余天数为 0 且仍有缺口：pagesPerDay 记 0，进入 Failed。
 * - Reset 回到未设目标初始态；累计统计不清零。
 */
class GoalpaceHost {

    private var target: PaceTarget? = null
    private var needBooks: Int = 0
    private var pagesPerDay: Int = 0
    private var slackBooks: Int = 0
    private var onTrack: Boolean = false
    private var failed: Boolean = false
    private var hasClamped: Boolean = false
    private var hasInvalid: Boolean = false
    private val recorder = GoalpaceStatsRecorder()

    /** 投递一个配速事件，返回迁移回执；入口收口封闭事件，缺口与在轨折算只此一处改内部目标，壳层不就地改进度。 */
    fun accept(event: GoalpaceEvent): GoalpaceResult {
        recorder.recordEvent()
        return when (event) {
            is GoalpaceEvent.SetTarget -> onSetTarget(event.target)
            is GoalpaceEvent.Refresh -> onRefresh(event.finishedBooks, event.remainingDays)
            is GoalpaceEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): GoalpaceStats = recorder.snapshot()

    /** 当前配速只读快照。 */
    fun state(): PaceState = PaceState(target, needBooks, pagesPerDay, slackBooks, onTrack)

    /** 当前宿主显式状态。 */
    fun stage(): GoalpaceStage = refreshStage()

    private fun onSetTarget(raw: PaceTarget): GoalpaceResult {
        if (raw.goalBooks < MIN_GOAL || raw.finishedBooks < MIN_GOAL ||
            raw.remainingDays < MIN_GOAL || raw.pagesPerBook < MIN_PAGES_BOOK ||
            raw.baselineDailyPages < MIN_GOAL
        ) {
            recorder.recordInvalid()
            hasInvalid = true
            return GoalpaceResult(state(), GoalpaceMark.INVALID, "配速字段含负数，目标未采纳")
        }
        var clamped = false
        val goal = raw.goalBooks.coerceIn(MIN_GOAL, MAX_GOAL)
        if (goal != raw.goalBooks) {
            clamped = true
        }
        val finished = raw.finishedBooks.coerceIn(MIN_GOAL, MAX_FINISHED)
        if (finished != raw.finishedBooks) {
            clamped = true
        }
        val days = raw.remainingDays.coerceIn(MIN_GOAL, MAX_DAYS)
        if (days != raw.remainingDays) {
            clamped = true
        }
        val pagesBook = raw.pagesPerBook.coerceIn(MIN_PAGES_BOOK, MAX_PAGES_BOOK)
        if (pagesBook != raw.pagesPerBook) {
            clamped = true
        }
        val baseline = raw.baselineDailyPages.coerceIn(MIN_GOAL, MAX_BASELINE)
        if (baseline != raw.baselineDailyPages) {
            clamped = true
        }
        if (clamped) {
            recorder.recordClamped()
            hasClamped = true
        }
        target = PaceTarget(goal, finished, days, pagesBook, baseline)
        recompute()
        return GoalpaceResult(state(), if (clamped) GoalpaceMark.CLAMPED else GoalpaceMark.OK, null)
    }

    private fun onRefresh(finishedBooks: Int, remainingDays: Int): GoalpaceResult {
        val current = target
        if (current == null) {
            recorder.recordRejected()
            return GoalpaceResult(state(), GoalpaceMark.REJECTED, "尚未设定目标，进度刷新被驳回")
        }
        if (finishedBooks < MIN_GOAL || remainingDays < MIN_GOAL) {
            recorder.recordInvalid()
            hasInvalid = true
            return GoalpaceResult(state(), GoalpaceMark.INVALID, "进度字段含负数，刷新未采纳")
        }
        var clamped = false
        val finished = finishedBooks.coerceIn(MIN_GOAL, MAX_FINISHED)
        if (finished != finishedBooks) {
            clamped = true
        }
        val days = remainingDays.coerceIn(MIN_GOAL, MAX_DAYS)
        if (days != remainingDays) {
            clamped = true
        }
        if (clamped) {
            recorder.recordClamped()
            hasClamped = true
        }
        target = PaceTarget(current.goalBooks, finished, days, current.pagesPerBook, current.baselineDailyPages)
        recompute()
        return GoalpaceResult(state(), if (clamped) GoalpaceMark.CLAMPED else GoalpaceMark.OK, null)
    }

    private fun onReset(): GoalpaceResult {
        target = null
        needBooks = 0
        pagesPerDay = 0
        slackBooks = 0
        onTrack = false
        failed = false
        hasClamped = false
        hasInvalid = false
        return GoalpaceResult(state(), GoalpaceMark.OK, null)
    }

    private fun recompute() {
        val current = target ?: return
        needBooks = (current.goalBooks - current.finishedBooks).coerceAtLeast(MIN_GOAL)
        if (current.remainingDays == MIN_GOAL) {
            pagesPerDay = 0
            slackBooks = -needBooks
            onTrack = needBooks == MIN_GOAL
            failed = needBooks > MIN_GOAL
        } else {
            val totalPages = needBooks * current.pagesPerBook
            pagesPerDay = ceilDiv(totalPages, current.remainingDays)
            val capacityBooks = current.remainingDays * current.baselineDailyPages / current.pagesPerBook
            slackBooks = capacityBooks - needBooks
            onTrack = slackBooks >= MIN_GOAL
            failed = false
        }
        if (onTrack) {
            recorder.recordReached()
        }
        if (failed) {
            recorder.recordFailed()
        }
    }

    private fun ceilDiv(numerator: Int, denominator: Int): Int =
        (numerator + denominator - 1) / denominator

    private fun refreshStage(): GoalpaceStage = when {
        target == null -> GoalpaceStage.Empty
        failed -> GoalpaceStage.Failed
        hasInvalid || hasClamped -> GoalpaceStage.Degraded
        else -> GoalpaceStage.Ready
    }
}
