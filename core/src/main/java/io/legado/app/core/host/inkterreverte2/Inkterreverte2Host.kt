package io.legado.app.core.host.inkterreverte2

import kotlin.math.min

import io.legado.app.core.host.inkterreverte2.Inkterreverte2Event
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Mark
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Stage
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Stats
import io.legado.app.core.host.inkterreverte2.Terreverte2Spec
import io.legado.app.core.host.inkterreverte2.Terreverte2State

/**
 * 土绿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，土份 / 铁比钳制与
 * 发浑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① earthParts 钳到 [0, 16]，越界计 clamped。
 * - ② ironRatio 钳到 [0, 1]；NaN / Inf 落 Failed，计 INVALID（不增 success / rejected）。
 * - ③ olive = 土份/16×0.7 + 铁比×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ ironRatio > 0.65f 时 muddy=true，计 muddy（0.65 不判）。
 * - ⑤ 同土份 / 铁比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / muddy）/ Empty（未设土份）/ Failed；铁比先于土份被挡回。
 *
 * 幂等口径（D5）：守卫按本维原始入参 + 已设标志比对，不拿钳制后回读值比对。
 */
class Inkterreverte2Host {

    private companion object {
        /** 土份下限（判据①）。 */
        const val EARTH_MIN = 0

        /** 土份上限（判据①）。 */
        const val EARTH_MAX = 16

        /** 铁比下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁比上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 发浑阈值：铁比严格大于此值判 muddy（判据④）。 */
        const val MUDDY_ABOVE = 0.65f

        /** 土份折合橄榄调权重（判据③）。 */
        const val WEIGHT_EARTH = 0.7f

        /** 铁比折合橄榄调权重（判据③）。 */
        const val WEIGHT_IRON = 0.3f

        /** 橄榄调满分（判据③）。 */
        const val SCORE_MAX = 1f
    }

    /** 当前土绿快照（不可变，外部只读）；未设土份时规格为零值。 */
    var state: Terreverte2State = Terreverte2State(
        spec = Terreverte2Spec(earthParts = 0, ironRatio = 0f),
        olive = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkterreverte2Stage = Inkterreverte2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkterreverte2Mark = Inkterreverte2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkterreverte2Stats = Inkterreverte2Stats.Empty
        private set

    /** 当前土份；null 表示未设土份（Empty）。 */
    private var earth: Int? = null

    /** 当前铁比（判据②）。 */
    private var iron: Float = 0f

    /** 是否已设过土份；未设落 Empty（判据⑥）。 */
    private var earthSet: Boolean = false

    /** 铁比是否已设过；用于区分首次下发与同值幂等。 */
    private var ironSet: Boolean = false

    /** 上一条原始土份；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawEarth: Int? = null

    /** 上一条原始铁比；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawIron: Float? = null

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkterreverte2Event): Terreverte2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkterreverte2Event.SetEarth -> onSetEarth(event.n)
            is Inkterreverte2Event.SetIron -> onSetIron(event.v)
            is Inkterreverte2Event.Reset -> onReset()
        }
    }

    private fun onSetEarth(raw: Int): Terreverte2State {
        if (stage == Inkterreverte2Stage.Failed) {
            return reject()
        }
        if (earthSet && lastRawEarth != null && raw == lastRawEarth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkterreverte2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < EARTH_MIN || raw > EARTH_MAX
        earth = raw.coerceIn(EARTH_MIN, EARTH_MAX)
        earthSet = true
        lastRawEarth = raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkterreverte2Mark.CLAMPED else Inkterreverte2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(raw: Float): Terreverte2State {
        if (stage == Inkterreverte2Stage.Failed) {
            return reject()
        }
        // 判据⑥：铁比先于土份被挡回——未设土份态下的铁比动作落 rejected。
        if (!earthSet) {
            return reject()
        }
        // 判据②：非有限浮点（NaN / Inf）落 Failed，不增 success / rejected。
        if (raw.isNaN() || raw.isInfinite()) {
            fail("铁比含非有限浮点值：$raw")
            return state
        }
        if (ironSet && lastRawIron != null && raw == lastRawIron) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkterreverte2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        // 判据④：只在 false→true 跃迁时落一次发浑坏账，同态不双计；旧值须在变更前取。
        val wasMuddy = muddyOf()
        val clamped = raw < IRON_MIN || raw > IRON_MAX
        iron = raw.coerceIn(IRON_MIN, IRON_MAX)
        ironSet = true
        lastRawIron = raw
        val muddyNow = iron > MUDDY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddyNow) {
            degraded = true
            if (!wasMuddy) {
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
            }
        }
        lastMark = when {
            muddyNow -> Inkterreverte2Mark.MUDDY
            clamped -> Inkterreverte2Mark.CLAMPED
            else -> Inkterreverte2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Terreverte2State {
        earth = null
        iron = 0f
        earthSet = false
        ironSet = false
        lastRawEarth = null
        lastRawIron = null
        degraded = false
        reason = null
        stage = Inkterreverte2Stage.Empty
        lastMark = Inkterreverte2Mark.PLAIN
        return publish()
    }

    /** 橄榄调：土份/16×0.7 + 铁比×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun oliveOf(): Float {
        val storedEarth = earth ?: 0
        val earthPart = storedEarth / EARTH_MAX.toFloat() * WEIGHT_EARTH
        val ironPart = iron * WEIGHT_IRON
        val raw = min(SCORE_MAX, earthPart + ironPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发浑：铁比严格大于 0.65；铁比未设前不按默认值误判（判据④）。 */
    private fun muddyOf(): Boolean = ironSet && iron > MUDDY_ABOVE

    private fun refreshStage() {
        if (stage == Inkterreverte2Stage.Failed) {
            return
        }
        stage = when {
            !earthSet -> Inkterreverte2Stage.Empty
            degraded -> Inkterreverte2Stage.Degraded
            else -> Inkterreverte2Stage.Ready
        }
    }

    private fun reject(): Terreverte2State {
        lastMark = Inkterreverte2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkterreverte2Stage.Failed
        lastMark = Inkterreverte2Mark.INVALID
    }

    private fun publish(): Terreverte2State {
        val spec = Terreverte2Spec(earthParts = earth ?: 0, ironRatio = iron)
        state = Terreverte2State(
            spec = spec,
            olive = oliveOf(),
            muddy = muddyOf(),
        )
        return state
    }
}
