package io.legado.app.core.host.goalbadge

import io.legado.app.core.host.goalbadge.BadgeDef
import io.legado.app.core.host.goalbadge.BadgeId
import io.legado.app.core.host.goalbadge.BadgeState
import io.legado.app.core.host.goalbadge.GoalbadgeEvent
import io.legado.app.core.host.goalbadge.GoalbadgeMark
import io.legado.app.core.host.goalbadge.GoalbadgeStage
import io.legado.app.core.host.goalbadge.GoalbadgeStats
import io.legado.app.core.host.goalbadge.GoalbadgeStatsRecorder

/** 连读天数合法上界。 */
private const val MAX_STREAK = 366

/** 累计册数合法上界。 */
private const val MAX_BOOKS = 500

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的徽章快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class BadgeResult(
    val state: BadgeState,
    val mark: GoalbadgeMark,
    val reason: String?,
)

/**
 * 激励徽章判定状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径：
 * - 输入负数按非法输入驳回；超上界钳到上界并计 clamped。
 * - 命中阈值即应得；已授予徽章重复命中只记 duplicate，不再入账。
 * - 册数徽章只看累计册数，连读徽章只看连读天数，门槛 0 表示不看该项。
 * - Reset 收回已授予记录；累计统计不清零。
 */
class GoalbadgeHost {

    private val awarded = mutableSetOf<BadgeId>()
    private var lastNewly: List<BadgeId> = emptyList()
    private var evaluations: Int = 0
    private var hasInvalid: Boolean = false
    private var hasClamped: Boolean = false
    private val recorder = GoalbadgeStatsRecorder()

    private val defs: List<BadgeDef> = listOf(
        BadgeDef(BadgeId.FIRST_BOOK, "初读之痕", 0, 1),
        BadgeDef(BadgeId.SHELF_FIVE, "坐拥五卷", 0, 5),
        BadgeDef(BadgeId.SHELF_TWELVE, "卷帙十二", 0, 12),
        BadgeDef(BadgeId.STREAK_THREE, "三日不绝", 3, 0),
        BadgeDef(BadgeId.STREAK_TEN, "旬日连诵", 10, 0),
        BadgeDef(BadgeId.STREAK_MONTH, "月轮长明", 30, 0),
    )

    /** 投递一个徽章事件，返回迁移回执；入口收口封闭事件，壳层不直改授予集合，保证去重与统计口径一致。 */
    fun accept(event: GoalbadgeEvent): BadgeResult {
        recorder.recordEvent()
        return when (event) {
            is GoalbadgeEvent.Evaluate -> onEvaluate(event.streakDays, event.totalBooks)
            is GoalbadgeEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): GoalbadgeStats = recorder.snapshot()

    /** 当前徽章只读快照。 */
    fun state(): BadgeState = BadgeState(awarded.toSet(), lastNewly.toList(), evaluations)

    /** 当前宿主显式状态。 */
    fun stage(): GoalbadgeStage = refreshStage()

    private fun onEvaluate(streakDays: Int, totalBooks: Int): BadgeResult {
        if (streakDays < 0 || totalBooks < 0) {
            recorder.recordInvalid()
            hasInvalid = true
            return BadgeResult(state(), GoalbadgeMark.INVALID, "判定字段含负数，本轮未采纳")
        }
        var clamped = false
        val streak = streakDays.coerceIn(0, MAX_STREAK)
        if (streak != streakDays) {
            clamped = true
        }
        val books = totalBooks.coerceIn(0, MAX_BOOKS)
        if (books != totalBooks) {
            clamped = true
        }
        hasClamped = clamped
        if (clamped) {
            recorder.recordClamped()
        }
        val newly = mutableListOf<BadgeId>()
        for (def in defs) {
            val hit = streak >= def.needStreak && books >= def.needBooks
            if (!hit) {
                continue
            }
            if (awarded.contains(def.id)) {
                recorder.recordDuplicate()
            } else {
                awarded.add(def.id)
                newly.add(def.id)
                recorder.recordBadgeEarned()
            }
        }
        lastNewly = newly.toList()
        evaluations += 1
        recorder.recordEvaluation()
        return BadgeResult(state(), if (clamped) GoalbadgeMark.CLAMPED else GoalbadgeMark.OK, null)
    }

    private fun onReset(): BadgeResult {
        awarded.clear()
        lastNewly = emptyList()
        evaluations = 0
        hasInvalid = false
        hasClamped = false
        return BadgeResult(state(), GoalbadgeMark.OK, null)
    }

    private fun refreshStage(): GoalbadgeStage = when {
        evaluations == 0 -> GoalbadgeStage.Empty
        hasInvalid || hasClamped -> GoalbadgeStage.Degraded
        else -> GoalbadgeStage.Ready
    }
}
