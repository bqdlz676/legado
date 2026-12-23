package io.legado.app.core.host.inklace

import io.legado.app.core.host.inklace.InklaceEvent
import io.legado.app.core.host.inklace.InklaceMark
import io.legado.app.core.host.inklace.InklaceStage
import io.legado.app.core.host.inklace.InklaceStats
import io.legado.app.core.host.inklace.LacSpec
import io.legado.app.core.host.inklace.LacState
import kotlin.math.min

/**
 * 紫胶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，胶比 / 熬煮钳制、
 * 浓度折算与焦化判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shellacRatio 钳到 [0, 1]，越界计 clamped。
 * - ② boilMinutes 钳到 [0, 90]，越界计 clamped。
 * - ③ purple = min(1, 胶比×0.8 + 煮/90×0.2)，钳到 [0, 1]。
 * - ④ boilMinutes > 75 时 scorched=true，计 scorched。
 * - ⑤ 同比同煮幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / scorched）/ Empty（未设胶比）/ Failed。
 */
class InklaceHost {

    private companion object {
        /** 虫胶占比下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 虫胶占比上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 胶比项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.8f

        /** 熬煮时长下限（判据②）。 */
        const val BOIL_MIN = 0

        /** 熬煮时长上限（判据②）。 */
        const val BOIL_MAX = 90

        /** 熬煮折算基准：90 分钟时熬煮项为 1（判据③）。 */
        const val BOIL_NORM = 90f

        /** 熬煮项权重（判据③）。 */
        const val BOIL_WEIGHT = 0.2f

        /** 绛紫浓度归一下限（判据③）。 */
        const val PURPLE_MIN = 0f

        /** 绛紫浓度归一上限（判据③）。 */
        const val PURPLE_MAX = 1f

        /** 焦化闸门：熬煮时长严格大于 75 分钟才判焦化（判据④）。 */
        const val SCORCHED_GATE = 75
    }

    /** 当前紫胶快照（不可变，外部只读）。 */
    var state: LacState = LacState(
        spec = LacSpec(shellacRatio = RATIO_MIN, boilMinutes = BOIL_MIN),
        purple = 0f,
        scorched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InklaceStage = InklaceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InklaceMark = InklaceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InklaceStats = InklaceStats.Empty
        private set

    /** 当前虫胶占比（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前熬煮时长（已钳制）。 */
    private var boil: Int = BOIL_MIN

    /** 是否已设胶比（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 是否已设熬煮；未设前不触发焦化标记，避免空数据误报。 */
    private var boilKnown: Boolean = false

    /** 当前焦化标记（快照回读）。 */
    private var scorched: Boolean = false

    /** 当前绛紫浓度（快照回读）。 */
    private var purple: Float = 0f

    /** 上一条原始胶比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始熬煮时长；用于判据⑤幂等比对。 */
    private var rawBoil: Int? = null

    /** 降级置位：发生过 clamped / scorched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InklaceEvent): LacState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InklaceEvent.SetRatio -> onSetRatio(event.v)
            is InklaceEvent.SetBoil -> onSetBoil(event.n)
            InklaceEvent.Reset -> onReset()
        }
    }

    private fun onSetRatio(v: Float): LacState {
        if (stage == InklaceStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("虫胶占比非有限值：$v")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同比同煮幂等，早退不改状态，避免重复累加焦化 / 钳制计数。
        val idempotent = rawRatio != null && rawRatio == v && rawBoil != null && rawBoil == boil
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklaceMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        rawBoil = boil

        recomputePurple()
        // 焦化由熬煮闸门判定；胶比事件只回读快照标记，不重复累计焦化计数，避免同态双计。
        scorched = ratioKnown && boil > SCORCHED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InklaceMark.CLAMPED
        } else {
            lastMark = InklaceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBoil(n: Int): LacState {
        if (stage == InklaceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设胶比时熬煮上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }
        boilKnown = true

        // 判据⑤：连续同煮同比幂等，早退不改状态。
        val idempotent = rawRatio != null && rawBoil != null && rawBoil == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklaceMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BOIL_MIN || n > BOIL_MAX
        boil = n.coerceIn(BOIL_MIN, BOIL_MAX)
        rawBoil = n

        recomputePurple()
        scorched = boil > SCORCHED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InklaceMark.CLAMPED
            }
            scorched -> {
                degraded = true
                stats = stats.copy(scorchedCount = stats.scorchedCount + 1)
                lastMark = InklaceMark.SCORCHED
            }
            else -> lastMark = InklaceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：绛紫 = min(1, 胶比×0.8 + 煮/90×0.2)，再钳到 [0, 1]。 */
    private fun recomputePurple() {
        val ratioPart = ratio * RATIO_WEIGHT
        val boilPart = boil.toFloat() / BOIL_NORM * BOIL_WEIGHT
        val rawPurple = ratioPart + boilPart
        purple = min(PURPLE_MAX, rawPurple.coerceIn(PURPLE_MIN, PURPLE_MAX))
    }

    private fun onReset(): LacState {
        ratio = RATIO_MIN
        boil = BOIL_MIN
        ratioKnown = false
        boilKnown = false
        scorched = false
        purple = 0f
        rawRatio = null
        rawBoil = null
        degraded = false
        stage = InklaceStage.Empty
        reason = null
        lastMark = InklaceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InklaceStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InklaceStage.Empty
            degraded -> InklaceStage.Degraded
            else -> InklaceStage.Ready
        }
    }

    private fun reject(): LacState {
        lastMark = InklaceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InklaceStage.Failed
        lastMark = InklaceMark.INVALID
    }

    private fun publish(): LacState {
        state = LacState(
            spec = LacSpec(shellacRatio = ratio, boilMinutes = boil),
            purple = purple,
            scorched = scorched,
        )
        return state
    }
}
