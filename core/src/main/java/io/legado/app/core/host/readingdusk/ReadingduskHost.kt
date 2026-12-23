package io.legado.app.core.host.readingdusk

import io.legado.app.core.host.readingdusk.DuskSpec
import io.legado.app.core.host.readingdusk.DuskState
import io.legado.app.core.host.readingdusk.ReadingduskEvent
import io.legado.app.core.host.readingdusk.ReadingduskMark
import io.legado.app.core.host.readingdusk.ReadingduskStage
import io.legado.app.core.host.readingdusk.ReadingduskStats

/**
 * 黄昏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，日落钳制 / 分钟回绕与
 * 色温曲线收口在本类，接线侧只能发事件不能就地改状态；适用条件：不读取系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① duskMinute 钳到 [960, 1380]，越界计 clamped。
 * - ② nowMinute 归一化到 [0, 1440)，越界取模回绕计 wrapped。
 * - ③ 日落前 60 分钟 warmth 由 0 升到 0.55，日落后 40 分钟由 0.55 降到 0.1，钳到 [0.1, 0.55]。
 * - ④ 超过日落后 40 分钟置 ended=true，计 ended。
 * - ⑤ 早于日落前一小时 warmth 恒 0，计 idle。
 * - ⑥ 四态 Ready / Degraded（clamped / wrapped / ended）/ Empty（未设日落）/ Failed。
 */
class ReadingduskHost {

    private companion object {
        /** 日落时刻区间：16:00–23:00（判据①）。 */
        const val DUSK_MIN = 960
        const val DUSK_MAX = 1380

        /** 一天分钟数（判据②）。 */
        const val DAY_MINUTES = 1440

        /** 日落前预热窗口（分钟，判据③⑤）。 */
        const val BEFORE_MINUTES = 60

        /** 日落后余晖窗口（分钟，判据③④）。 */
        const val AFTER_MINUTES = 40

        /** 色温峰值与下限（判据③）。 */
        const val WARMTH_PEAK = 0.55f
        const val WARMTH_FLOOR = 0.1f
    }

    /** 当前黄昏快照（不可变，外部只读）；未设日落时刻色温为 0。 */
    var state: DuskState = DuskState(DuskSpec(duskMinute = DUSK_MIN, nowMinute = 0), warmth = 0f, ended = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingduskStage = ReadingduskStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingduskMark = ReadingduskMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingduskStats = ReadingduskStats.Empty
        private set

    /** 当前日落时刻；null 表示未设日落（判据⑥）。 */
    private var dusk: Int? = null

    /** 当前归一化后的分钟数（判据②）。 */
    private var now: Int = 0

    /** 最近一次原始 Tick 分钟数，供幂等比对。 */
    private var rawNow: Int = 0

    /** 当前是否已结束（判据④）。 */
    private var ended: Boolean = false

    /** 降级置位：发生过 clamped / wrapped / ended 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingduskEvent): DuskState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingduskEvent.SetDusk -> onSetDusk(event.minute)
            is ReadingduskEvent.Tick -> onTick(event.nowMinute)
            is ReadingduskEvent.Reset -> onReset()
        }
    }

    private fun onSetDusk(minute: Int): DuskState {
        if (stage == ReadingduskStage.Failed) {
            return reject()
        }
        val clamped = minute < DUSK_MIN || minute > DUSK_MAX
        val nextDusk = minute.coerceIn(DUSK_MIN, DUSK_MAX)
        // 判据幂等：日落时刻与当前值完全相同，重复事件不改状态。
        val current = dusk
        if (current != null && nextDusk == current && minute == current) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingduskMark.IDEMPOTENT
            return publish()
        }
        dusk = nextDusk
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingduskMark.CLAMPED
        } else {
            lastMark = ReadingduskMark.PLAIN
        }
        evaluate()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(n: Int): DuskState {
        if (stage == ReadingduskStage.Failed) {
            return reject()
        }
        // 判据②：负数与超 1440 一律取模回绕到 [0, 1440)。
        val wrapped = n < 0 || n >= DAY_MINUTES
        val nextNow = ((n % DAY_MINUTES) + DAY_MINUTES) % DAY_MINUTES
        // 判据幂等：原始分钟与当前值完全相同，重复事件不改状态。
        if (now == nextNow && n == rawNow) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingduskMark.IDEMPOTENT
            return publish()
        }
        rawNow = n
        now = nextNow
        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            lastMark = ReadingduskMark.WRAPPED
        } else {
            lastMark = ReadingduskMark.PLAIN
        }
        evaluate()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 按日落与当前分钟重算色温与结束标记（判据③④⑤）。 */
    private fun evaluate() {
        val d = dusk
        if (d == null) {
            warmth = 0f
            ended = false
            return
        }
        val n = now
        ended = n > d + AFTER_MINUTES
        when {
            ended -> {
                degraded = true
                warmth = WARMTH_FLOOR
                stats = stats.copy(endedCount = stats.endedCount + 1)
                lastMark = ReadingduskMark.ENDED
            }
            n < d - BEFORE_MINUTES -> {
                warmth = 0f
                stats = stats.copy(idleCount = stats.idleCount + 1)
                lastMark = ReadingduskMark.IDLE
            }
            n <= d -> {
                val rise = (n - (d - BEFORE_MINUTES)).toFloat() / BEFORE_MINUTES.toFloat()
                warmth = (WARMTH_PEAK * rise).coerceIn(WARMTH_FLOOR, WARMTH_PEAK)
            }
            else -> {
                val fall = (n - d).toFloat() / AFTER_MINUTES.toFloat()
                warmth = (WARMTH_PEAK - (WARMTH_PEAK - WARMTH_FLOOR) * fall)
                    .coerceIn(WARMTH_FLOOR, WARMTH_PEAK)
            }
        }
    }

    /** 当前色温，供 [publish] 读取。 */
    private var warmth: Float = 0f

    private fun onReset(): DuskState {
        dusk = null
        now = 0
        rawNow = 0
        ended = false
        warmth = 0f
        degraded = false
        stage = ReadingduskStage.Empty
        reason = null
        lastMark = ReadingduskMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingduskStage.Failed) {
            return
        }
        stage = when {
            dusk == null -> ReadingduskStage.Empty
            degraded -> ReadingduskStage.Degraded
            else -> ReadingduskStage.Ready
        }
    }

    private fun reject(): DuskState {
        lastMark = ReadingduskMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): DuskState {
        state = DuskState(
            spec = DuskSpec(duskMinute = dusk ?: DUSK_MIN, nowMinute = now),
            warmth = warmth,
            ended = ended,
        )
        return state
    }
}
