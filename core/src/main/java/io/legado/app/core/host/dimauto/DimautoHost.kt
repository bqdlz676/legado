package io.legado.app.core.host.dimauto

import io.legado.app.core.host.dimauto.AutoGrade
import io.legado.app.core.host.dimauto.AutoState
import io.legado.app.core.host.dimauto.DimautoEvent
import io.legado.app.core.host.dimauto.DimautoMark
import io.legado.app.core.host.dimauto.DimautoStage
import io.legado.app.core.host.dimauto.DimautoStats

/**
 * 时段自动定档状态机迁移器（纯 JVM，可单测，不取系统钟）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 白天：亮度 < 0.35 落 DIM、< 0.70 落 NORMAL、否则 BRIGHT；夜间：< 0.25 落 DARK、
 *   < 0.55 落 DIM、否则 NORMAL。
 * - ② 昼夜分支：时刻落在 [sunrise, sunset) 为白天，其余（日出前 / 日落后）为夜间。
 * - ③ 亮度越界钳到 [0, 1]，越界计 `clamped`。
 * - ④ 跨夜连续：日出前凌晨与日落后深夜同走夜间分支，相邻两条夜间读数计 `continuity`。
 * - ⑤ 时刻顺序非法（nowMs 为负 / 日出日落越界 / 日出 ≥ 日落）或亮度非有限，进 Failed。
 * - ⑥ 四态 Ready / Degraded（亮度被钳制）/ Empty（未下发时刻或亮度）/ Failed（携带 reason）。
 */
class DimautoHost {

    private companion object {
        const val DAY_MS = 86_400_000L

        const val NIGHT_DARK = 0.25f
        const val NIGHT_DIM = 0.55f
        const val DAY_DIM = 0.35f
        const val DAY_BRIGHT = 0.70f

        const val MIN_BRIGHT = 0f
        const val MAX_BRIGHT = 1f
    }

    /** 当前定档快照（不可变，外部只读）。 */
    var state: AutoState = AutoState(
        grade = AutoGrade.DIM,
        isNight = true,
        brightness = 0f,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，Failed 一旦落定不被常规事件覆盖。 */
    var stage: DimautoStage = DimautoStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DimautoMark = DimautoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DimautoStats = DimautoStats.Empty
        private set

    private var sunriseMs: Long = 0L
    private var sunsetMs: Long = 0L
    private var clockSet: Boolean = false
    private var nowMs: Long = 0L
    private var brightness: Float = 0f
    private var everSet: Boolean = false
    private var degraded: Boolean = false
    private var wasNight: Boolean = false
    private var lastClamped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DimautoEvent): AutoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DimautoEvent.SetClock -> onSetClock(event.nowMs, event.sunriseMs, event.sunsetMs)
            is DimautoEvent.SetBrightness -> onSetBrightness(event.raw)
            is DimautoEvent.Reset -> onReset()
        }
    }

    private fun onSetClock(now: Long, sunrise: Long, sunset: Long): AutoState {
        if (stage == DimautoStage.Failed) {
            reject()
            return state
        }
        if (now < 0L || sunrise < 0L || sunrise >= DAY_MS || sunset <= sunrise || sunset > DAY_MS) {
            fail("时刻非法：now=$now sunrise=$sunrise sunset=$sunset")
            return state
        }
        nowMs = now
        sunriseMs = sunrise
        sunsetMs = sunset
        clockSet = true
        everSet = true
        lastClamped = false
        recompute(updateNight = true)
        return state
    }

    private fun onSetBrightness(raw: Float): AutoState {
        if (stage == DimautoStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("亮度含非有限浮点值：$raw")
            return state
        }
        val b = raw.coerceIn(MIN_BRIGHT, MAX_BRIGHT)
        lastClamped = b != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        brightness = b
        everSet = true
        if (clockSet) {
            recompute(updateNight = false)
        } else {
            refreshStage()
        }
        return state
    }

    private fun onReset(): AutoState {
        sunriseMs = 0L
        sunsetMs = 0L
        clockSet = false
        nowMs = 0L
        brightness = 0f
        everSet = false
        degraded = false
        wasNight = false
        lastClamped = false
        reason = null
        lastMark = DimautoMark.PLAIN
        state = AutoState(
            grade = AutoGrade.DIM,
            isNight = true,
            brightness = 0f,
            nowMs = 0L,
        )
        stage = DimautoStage.Empty
        return state
    }

    /** 按当前时刻与亮度重算档位；跨夜连续只在时刻刷新时认相邻两条夜间读数。 */
    private fun recompute(updateNight: Boolean) {
        val mod = nowMs % DAY_MS
        val night = mod < sunriseMs || mod >= sunsetMs
        val grade = gradeFor(night, brightness)
        val continuityHit = night && wasNight
        val continuityCounted = continuityHit && updateNight
        if (updateNight) {
            wasNight = night
        }
        if (continuityCounted) {
            stats = stats.copy(continuityCount = stats.continuityCount + 1)
        }
        state = AutoState(
            grade = grade,
            isNight = night,
            brightness = brightness,
            nowMs = nowMs,
        )
        val nextMark = when {
            lastClamped -> DimautoMark.CLAMPED
            continuityCounted -> DimautoMark.CONTINUITY
            night -> DimautoMark.NIGHT
            else -> DimautoMark.DAY
        }
        // 亮度回读事件不覆写时刻事件刚落账的连续性标记（归属维度锁存）。
        lastMark = if (!updateNight && nextMark == DimautoMark.NIGHT && lastMark == DimautoMark.CONTINUITY) {
            DimautoMark.CONTINUITY
        } else {
            nextMark
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun gradeFor(night: Boolean, b: Float): AutoGrade = when {
        night && b < NIGHT_DARK -> AutoGrade.DARK
        night && b < NIGHT_DIM -> AutoGrade.DIM
        night -> AutoGrade.NORMAL
        b < DAY_DIM -> AutoGrade.DIM
        b < DAY_BRIGHT -> AutoGrade.NORMAL
        else -> AutoGrade.BRIGHT
    }

    private fun refreshStage() {
        stage = when {
            stage == DimautoStage.Failed -> DimautoStage.Failed
            !everSet -> DimautoStage.Empty
            degraded -> DimautoStage.Degraded
            else -> DimautoStage.Ready
        }
    }

    private fun reject() {
        lastMark = DimautoMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = DimautoStage.Failed
        lastMark = DimautoMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
