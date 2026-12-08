package io.legado.app.core.host.inkindianyellow

import io.legado.app.core.host.inkindianyellow.IndianyellowSpec
import io.legado.app.core.host.inkindianyellow.IndianyellowState
import io.legado.app.core.host.inkindianyellow.InkindianyellowEvent
import io.legado.app.core.host.inkindianyellow.InkindianyellowMark
import io.legado.app.core.host.inkindianyellow.InkindianyellowStage
import io.legado.app.core.host.inkindianyellow.InkindianyellowStats
import kotlin.math.min

/**
 * 印度黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浓缩度 / 时长钳制、
 * 澄澈度折算与结皮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① concentrateRatio 钳到 [0, 1]，越界计 clamped。
 * - ② evaporateMinutes 钳到 [0, 240]，越界计 clamped。
 * - ③ radiance = min(1, 浓缩度×0.6 + 时长/240×0.4)，钳到 [0, 1]。
 * - ④ evaporateMinutes < 60 时 skinned=true，计 skinned。
 * - ⑤ 同浓同时长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / skinned）/ Empty（未设浓缩）/ Failed。
 */
class InkindianyellowHost {

    private companion object {
        /** 浓缩度下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 浓缩度上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 浓缩度项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.6f

        /** 时长下限（分钟，判据②）。 */
        const val MIN_MIN = 0

        /** 时长上限（分钟，判据②）。 */
        const val MIN_MAX = 240

        /** 时长折算基准：240 分钟时时长效为 1（判据③）。 */
        const val MIN_BASE = 240f

        /** 时长项权重（判据③）。 */
        const val MIN_WEIGHT = 0.4f

        /** 澄澈度下限（判据③）。 */
        const val RADIANCE_MIN = 0f

        /** 澄澈度上限（判据③）。 */
        const val RADIANCE_MAX = 1f

        /** 结皮闸门：时长严格小于 60 分钟才计入（判据④）。 */
        const val SKIN_GATE = 60
    }

    /** 当前黄墨快照（不可变，外部只读）。 */
    var state: IndianyellowState = IndianyellowState(
        spec = IndianyellowSpec(concentrateRatio = RATIO_MIN, evaporateMinutes = MIN_MIN),
        radiance = 0f,
        skinned = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkindianyellowStage = InkindianyellowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkindianyellowMark = InkindianyellowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkindianyellowStats = InkindianyellowStats.Empty
        private set

    /** 当前浓缩度（已钳制）。 */
    private var concentrate: Float = RATIO_MIN

    /** 当前蒸发时长（已钳制）。 */
    private var minutes: Int = MIN_MIN

    /** 是否已设浓缩度（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 是否已设蒸发时长；结皮判定需两维齐套（判据④）。 */
    private var minutesSet: Boolean = false

    /** 当前结皮标记（快照回读）。 */
    private var skinned: Boolean = false

    /** 当前澄澈度（快照回读）。 */
    private var radiance: Float = 0f

    /** 上一条原始浓缩度；用于判据⑤幂等比对。 */
    private var rawConcentrate: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / skinned 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkindianyellowEvent): IndianyellowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkindianyellowEvent.SetConcentrate -> onSetConcentrate(event.r)
            is InkindianyellowEvent.SetMinutes -> onSetMinutes(event.m)
            InkindianyellowEvent.Reset -> onReset()
        }
    }

    private fun onSetConcentrate(r: Float): IndianyellowState {
        if (stage == InkindianyellowStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("浓缩度非有限值：$r")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同浓同时长幂等，早退不改状态，避免重复累加结皮 / 钳制计数。
        val idempotent = rawConcentrate != null && rawConcentrate == r && rawMinutes != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkindianyellowMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        concentrate = r.coerceIn(RATIO_MIN, RATIO_MAX)
        rawConcentrate = r

        recomputeRadiance()
        // 判据④：次维时长未上报时不据默认零值判结皮；齐套后按 false→true 跃迁落账一次。
        val wasSkinned = skinned
        val skinnedNow = minutesSet && minutes < SKIN_GATE
        skinned = skinnedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindianyellowMark.CLAMPED
            }
            skinnedNow -> {
                degraded = true
                if (!wasSkinned) {
                    stats = stats.copy(skinnedCount = stats.skinnedCount + 1)
                }
                lastMark = InkindianyellowMark.SKINNED
            }
            else -> lastMark = InkindianyellowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): IndianyellowState {
        if (stage == InkindianyellowStage.Failed) {
            return reject()
        }
        // 判据⑥：未设浓缩度时时长上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }

        // 判据⑤：连续同时长同浓幂等，早退不改状态。
        val idempotent = rawConcentrate != null && rawMinutes != null && rawMinutes == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkindianyellowMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MIN_MIN || m > MIN_MAX
        minutes = m.coerceIn(MIN_MIN, MIN_MAX)
        minutesSet = true
        rawMinutes = m

        recomputeRadiance()
        val wasSkinned = skinned
        val skinnedNow = minutes < SKIN_GATE
        skinned = skinnedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindianyellowMark.CLAMPED
            }
            skinnedNow -> {
                degraded = true
                if (!wasSkinned) {
                    stats = stats.copy(skinnedCount = stats.skinnedCount + 1)
                }
                lastMark = InkindianyellowMark.SKINNED
            }
            else -> lastMark = InkindianyellowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：澄澈度 = min(1, 浓缩度×0.6 + 时长/240×0.4)，再钳到 [0, 1]。 */
    private fun recomputeRadiance() {
        val ratioPart = concentrate * RATIO_WEIGHT
        val minutePart = minutes.toFloat() / MIN_BASE * MIN_WEIGHT
        val rawRadiance = ratioPart + minutePart
        radiance = min(RADIANCE_MAX, rawRadiance.coerceIn(RADIANCE_MIN, RADIANCE_MAX))
    }

    private fun onReset(): IndianyellowState {
        concentrate = RATIO_MIN
        minutes = MIN_MIN
        ratioKnown = false
        minutesSet = false
        skinned = false
        radiance = 0f
        rawConcentrate = null
        rawMinutes = null
        degraded = false
        stage = InkindianyellowStage.Empty
        reason = null
        lastMark = InkindianyellowMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkindianyellowStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkindianyellowStage.Empty
            degraded -> InkindianyellowStage.Degraded
            else -> InkindianyellowStage.Ready
        }
    }

    private fun reject(): IndianyellowState {
        lastMark = InkindianyellowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkindianyellowStage.Failed
        lastMark = InkindianyellowMark.INVALID
    }

    private fun publish(): IndianyellowState {
        state = IndianyellowState(
            spec = IndianyellowSpec(concentrateRatio = concentrate, evaporateMinutes = minutes),
            radiance = radiance,
            skinned = skinned,
        )
        return state
    }
}
