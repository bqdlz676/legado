package io.legado.app.core.host.swiperule

import io.legado.app.core.host.swiperule.RuleDir
import io.legado.app.core.host.swiperule.RuleEvent
import io.legado.app.core.host.swiperule.RuleMark
import io.legado.app.core.host.swiperule.RuleSnapshot
import io.legado.app.core.host.swiperule.RuleStage
import io.legado.app.core.host.swiperule.RuleVerdict
import io.legado.app.core.host.swiperule.SwiperuleStats
import kotlin.math.max
import kotlin.math.min

/**
 * 滑动判定迁移器（纯 JVM，可单测）。
 *
 * 判定口径（阈值入参，整数几何）：
 * - 主轴 = max(|dx|, |dy|)，次轴 = min(...)；主轴为零记静止；
 * - 次轴 / 主轴超过斜滑千分比判斜滑；主轴位移不足最小距离判短滑；
 * - 方向由主轴符号决定；左滑 / 上滑翻下一页，右滑 / 下滑翻上一页；
 * - 时长非正、时刻为负、阈值越界：落对应拒收或非法态，不抛异常；
 * - 四态 Ready / Degraded(有损耗) / Empty(无样本) / Failed(非法入参)。
 */
class SwiperuleHost {

    /** 初始占位快照：静止未判定。 */
    var state: RuleSnapshot = RuleSnapshot(
        dir = RuleDir.NONE,
        verdict = RuleVerdict.IGNORE_IDLE,
        dx = 0,
        dy = 0,
        majorPx = 0,
        minorPx = 0,
        effective = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RuleStage = RuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RuleMark = RuleMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SwiperuleStats = SwiperuleStats.Empty
        private set

    /** 最小有效位移（px），默认 30。 */
    private var minDistancePx: Int = 30

    /** 斜滑判定千分比，默认 300（次轴 / 主轴 > 0.3 即斜滑）。 */
    private var diagPermille: Int = 300

    /** 是否完成过至少一次滑动判定。 */
    private var analyzedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: RuleEvent): RuleSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RuleEvent.Fling -> onFling(event.sx, event.sy, event.ex, event.ey, event.durationMs, event.nowMs)
            is RuleEvent.Configure -> onConfigure(event.minDistancePx, event.diagPermille)
            RuleEvent.Reset -> onReset()
        }
    }

    /** 一次滑动裁决。 */
    fun fling(
        sx: Int,
        sy: Int,
        ex: Int,
        ey: Int,
        durationMs: Long,
        nowMs: Long,
    ): RuleSnapshot {
        if (nowMs < 0L) {
            return markInvalid("negative-fling-time", "fling time is negative")
        }
        if (durationMs <= 0L) {
            return markInvalid("duration-non-positive", "duration is non-positive")
        }
        val dx = ex - sx
        val dy = ey - sy
        val adx = abs(dx)
        val ady = abs(dy)
        val major = max(adx, ady)
        val minor = min(adx, ady)
        analyzedOnce = true

        if (major == 0) {
            state = RuleSnapshot(
                dir = RuleDir.NONE,
                verdict = RuleVerdict.IGNORE_IDLE,
                dx = dx,
                dy = dy,
                majorPx = major,
                minorPx = minor,
                effective = false,
            )
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = RuleMark.IDLE
            lastHint = "idle-motion"
            refreshStage()
            return state
        }

        val dir = resolveDir(dx, dy, adx, ady)
        if (minor * 1000 > major * diagPermille) {
            state = RuleSnapshot(
                dir = dir,
                verdict = RuleVerdict.IGNORE_DIAGONAL,
                dx = dx,
                dy = dy,
                majorPx = major,
                minorPx = minor,
                effective = false,
            )
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = RuleMark.DIAG
            lastHint = "diagonal-swipe"
            refreshStage()
            return state
        }

        if (major < minDistancePx) {
            state = RuleSnapshot(
                dir = dir,
                verdict = RuleVerdict.IGNORE_SHORT,
                dx = dx,
                dy = dy,
                majorPx = major,
                minorPx = minor,
                effective = false,
            )
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = RuleMark.SHORT
            lastHint = "distance-below-min"
            refreshStage()
            return state
        }

        val verdict = when (dir) {
            RuleDir.LEFT -> RuleVerdict.FLIP_NEXT
            RuleDir.RIGHT -> RuleVerdict.FLIP_PREV
            RuleDir.UP -> RuleVerdict.FLIP_NEXT
            RuleDir.DOWN -> RuleVerdict.FLIP_PREV
            RuleDir.NONE -> RuleVerdict.IGNORE_IDLE
        }
        state = RuleSnapshot(
            dir = dir,
            verdict = verdict,
            dx = dx,
            dy = dy,
            majorPx = major,
            minorPx = minor,
            effective = true,
        )
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = RuleMark.FLIP
        lastHint = ""
        refreshStage()
        return state
    }

    /** 重设阈值；负值位移 / 千分比越界落非法态，不覆盖既有阈值。 */
    fun configure(minDistancePx: Int, diagPermille: Int): RuleSnapshot {
        if (minDistancePx < 0) {
            return markInvalid("negative-min-distance", "min distance is negative")
        }
        if (diagPermille < 0 || diagPermille > 1000) {
            return markInvalid("diag-permille-out-of-range", "diag permille out of 0..1000")
        }
        this.minDistancePx = minDistancePx
        this.diagPermille = diagPermille
        lastMark = RuleMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFling(
        sx: Int,
        sy: Int,
        ex: Int,
        ey: Int,
        durationMs: Long,
        nowMs: Long,
    ): RuleSnapshot = fling(sx, sy, ex, ey, durationMs, nowMs)

    private fun onConfigure(minDistancePx: Int, diagPermille: Int): RuleSnapshot =
        configure(minDistancePx, diagPermille)

    /** 主轴符号定向：横轴为主走左右，纵轴为主走上下。 */
    private fun resolveDir(dx: Int, dy: Int, adx: Int, ady: Int): RuleDir = when {
        adx >= ady -> if (dx > 0) RuleDir.RIGHT else RuleDir.LEFT
        else -> if (dy > 0) RuleDir.DOWN else RuleDir.UP
    }

    private fun markInvalid(hint: String, cause: String): RuleSnapshot {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = RuleMark.INVALID
        lastHint = hint
        stage = RuleStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): RuleSnapshot {
        state = RuleSnapshot(
            dir = RuleDir.NONE,
            verdict = RuleVerdict.IGNORE_IDLE,
            dx = 0,
            dy = 0,
            majorPx = 0,
            minorPx = 0,
            effective = false,
        )
        minDistancePx = 30
        diagPermille = 300
        analyzedOnce = false
        // 累计 finishedCount 不清零：Reset 只复位快照/阈值/标记，有效翻页留存。
        stage = RuleStage.Empty
        reason = ""
        lastMark = RuleMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == RuleStage.Failed) return
        stage = when {
            stats.rejectedCount > 0 || stats.clampedCount > 0 -> RuleStage.Degraded
            !analyzedOnce -> RuleStage.Empty
            else -> RuleStage.Ready
        }
    }

    private fun abs(v: Int): Int = if (v < 0) -v else v
}
