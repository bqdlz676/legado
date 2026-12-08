package io.legado.app.core.host.inksaffron2

import kotlin.math.min

import io.legado.app.core.host.inksaffron2.Inksaffron2Event
import io.legado.app.core.host.inksaffron2.Inksaffron2Mark
import io.legado.app.core.host.inksaffron2.Inksaffron2Stage
import io.legado.app.core.host.inksaffron2.Inksaffron2State
import io.legado.app.core.host.inksaffron2.Inksaffron2Stats
import io.legado.app.core.host.inksaffron2.Inksaffron2Spec

/**
 * 藏红花黄状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，蕊份 / 日晒钳制、暖度折算与褪白判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① threadParts 钳到 [0, 14]，越界计 clamped。
 * - ② sunHours 钳到 [0, 72]，越界计 clamped。
 * - ③ warmth = min(1, 蕊份/14×0.75 + (72−日晒)/72×0.25)，钳到 [0,1]。
 * - ④ 日晒 > 48 时 faded = true，计 faded。
 * - ⑤ 同一 (蕊份, 日晒) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / faded）/ Empty（未设蕊份）/ Failed。
 */
class Inksaffron2Host {

    private companion object {
        /** 蕊份下限（判据①）。 */
        const val THREAD_MIN = 0

        /** 蕊份上限（判据①）。 */
        const val THREAD_MAX = 14

        /** 日晒下限 h（判据②）。 */
        const val SUN_MIN = 0

        /** 日晒上限 h（判据②）。 */
        const val SUN_MAX = 72

        /** 蕊份项权重（判据③）。 */
        const val THREAD_WEIGHT = 0.75f

        /** 日晒项权重（判据③）。 */
        const val SUN_WEIGHT = 0.25f

        /** 暖度归一上限（判据③）。 */
        const val WARMTH_MAX = 1f

        /** 褪白闸门：日晒严格大于该值判 faded（判据④）。 */
        const val FADED_ABOVE = 48
    }

    /** 当前藏红花黄快照（不可变，外部只读）。 */
    var state: Inksaffron2State = Inksaffron2State(
        spec = Inksaffron2Spec(threadParts = 0, sunHours = 0),
        warmth = 0f,
        faded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inksaffron2Stage = Inksaffron2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inksaffron2Mark = Inksaffron2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inksaffron2Stats = Inksaffron2Stats.Empty
        private set

    /** 蕊份是否已设置；未设置落 Empty（判据⑥）。 */
    private var threadsSet: Boolean = false

    /** 当前归一后的蕊份。 */
    private var threads: Int = 0

    /** 当前归一后的日晒时长（h）。 */
    private var sun: Int = 0

    /** 日晒是否已设置；未设置前不触发褪白判定（边界守卫）。 */
    private var sunSet: Boolean = false

    /** 当前金黄暖度。 */
    private var warmth: Float = 0f

    /** 当前是否褪白。 */
    private var faded: Boolean = false

    /** 降级置位：发生过 clamped / faded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inksaffron2Event): Inksaffron2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inksaffron2Event.SetThreads -> onSetThreads(event.n)
            is Inksaffron2Event.SetSun -> onSetSun(event.h)
            Inksaffron2Event.Reset -> onReset()
        }
    }

    private fun onSetThreads(n: Int): Inksaffron2State {
        if (stage == Inksaffron2Stage.Failed) {
            return reject()
        }
        val clamped = n < THREAD_MIN || n > THREAD_MAX
        val threadsClamped = n.coerceIn(THREAD_MIN, THREAD_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (threadsSet && threads == threadsClamped && sun == this.sun) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksaffron2Mark.IDEMPOTENT
            return publish()
        }
        threads = threadsClamped
        threadsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (faded) {
            degraded = true
            stats = stats.copy(fadedCount = stats.fadedCount + 1)
        }
        lastMark = when {
            clamped -> Inksaffron2Mark.CLAMPED
            faded -> Inksaffron2Mark.FADED
            else -> Inksaffron2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSun(h: Int): Inksaffron2State {
        if (stage == Inksaffron2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设蕊份时日晒动作被拒，快照保持空态。
        if (!threadsSet) {
            return reject()
        }
        val clamped = h < SUN_MIN || h > SUN_MAX
        val sunClamped = h.coerceIn(SUN_MIN, SUN_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (sunSet && sun == sunClamped && threads == this.threads) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksaffron2Mark.IDEMPOTENT
            return publish()
        }
        sun = sunClamped
        sunSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (faded) {
            degraded = true
            stats = stats.copy(fadedCount = stats.fadedCount + 1)
        }
        lastMark = when {
            clamped -> Inksaffron2Mark.CLAMPED
            faded -> Inksaffron2Mark.FADED
            else -> Inksaffron2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 暖度 = min(1, 蕊份/14×0.75 + (72−日晒)/72×0.25)，钳到 [0,1]；褪白 = 日晒 > 48（判据③④）。 */
    private fun recompute() {
        val threadTerm = threads.toFloat() / THREAD_MAX * THREAD_WEIGHT
        val sunTerm = if (sunSet) {
            (SUN_MAX - sun).toFloat() / SUN_MAX * SUN_WEIGHT
        } else {
            0f
        }
        warmth = min(WARMTH_MAX, threadTerm + sunTerm).coerceIn(0f, WARMTH_MAX)
        faded = threadsSet && sunSet && sun > FADED_ABOVE
    }

    private fun onReset(): Inksaffron2State {
        threadsSet = false
        threads = 0
        sun = 0
        sunSet = false
        warmth = 0f
        faded = false
        degraded = false
        stage = Inksaffron2Stage.Empty
        reason = null
        lastMark = Inksaffron2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inksaffron2Stage.Failed) {
            return
        }
        stage = when {
            !threadsSet -> Inksaffron2Stage.Empty
            degraded -> Inksaffron2Stage.Degraded
            else -> Inksaffron2Stage.Ready
        }
    }

    private fun reject(): Inksaffron2State {
        lastMark = Inksaffron2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Inksaffron2State {
        state = Inksaffron2State(
            spec = Inksaffron2Spec(threadParts = threads, sunHours = sun),
            warmth = warmth,
            faded = faded,
        )
        return state
    }
}
