package io.legado.app.core.host.shelffoot

import io.legado.app.core.host.shelffoot.FootSpec
import io.legado.app.core.host.shelffoot.FootState
import io.legado.app.core.host.shelffoot.ShelffootEvent
import io.legado.app.core.host.shelffoot.ShelffootMark
import io.legado.app.core.host.shelffoot.ShelffootStage
import io.legado.app.core.host.shelffoot.ShelffootStats
import kotlin.math.min

/**
 * 书架地脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，脚垫厚度与地面坡度钳制、
 * 水平裕度折算与需调平判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① padThicknessMm 钳到 [0, 30]，越界计 clamped。
 * - ② floorSlopeDeg 钳到 [0, 5]，越界计 clamped。
 * - ③ levelMargin = min(1, padThicknessMm/30 × 0.5 + (1 − floorSlopeDeg/5) × 0.5)，钳到 [0, 1]。
 * - ④ levelMargin < 0.3 时 needsLeveling=true，计 needsLeveling。
 * - ⑤ 同厚度同坡度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needsLeveling）/ Empty（未设脚垫）/ Failed。
 */
class ShelffootHost {

    private companion object {
        /** 脚垫厚度下限（判据①）。 */
        const val PAD_MIN = 0f

        /** 脚垫厚度上限（判据①）。 */
        const val PAD_MAX = 30f

        /** 地面坡度下限（判据②）。 */
        const val SLOPE_MIN = 0f

        /** 地面坡度上限（判据②）。 */
        const val SLOPE_MAX = 5f

        /** 水平裕度归一化厚度分母（判据③）。 */
        const val PAD_DIVISOR = 30f

        /** 水平裕度归一化坡度分母（判据③）。 */
        const val SLOPE_DIVISOR = 5f

        /** 水平裕度上限（判据③）。 */
        const val MARGIN_MAX = 1f

        /** 需调平阈值：裕度低于该值判需调平（判据④，严格小于）。 */
        const val LEVEL_THRESHOLD = 0.3f
    }

    /** 当前地脚快照（不可变，外部只读）。 */
    var state: FootState = FootState(
        spec = FootSpec(padThicknessMm = 0f, floorSlopeDeg = 0f),
        levelMargin = 0f,
        needsLeveling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelffootStage = ShelffootStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelffootMark = ShelffootMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelffootStats = ShelffootStats.Empty
        private set

    /** 当前脚垫厚度（已钳制）。 */
    private var padThicknessMm: Float = 0f

    /** 当前地面坡度（已钳制）。 */
    private var floorSlopeDeg: Float = 0f

    /** 是否已设脚垫（判据⑥ Empty 口径）。 */
    private var padKnown: Boolean = false

    /** 当前需调平标志（快照回读）。 */
    private var needsLeveling: Boolean = false

    /** 当前水平裕度（快照回读）。 */
    private var levelMargin: Float = 0f

    /** 上一条原始脚垫厚度；用于判据⑤幂等比对。 */
    private var rawPad: Float? = null

    /** 上一条原始地面坡度；用于判据⑤幂等比对。 */
    private var rawSlope: Float? = null

    /** 降级置位：发生过 clamped / needsLeveling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelffootEvent): FootState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelffootEvent.SetPad -> onSetPad(event.t)
            is ShelffootEvent.SetSlope -> onSetSlope(event.s)
            ShelffootEvent.Reset -> onReset()
        }
    }

    private fun onSetPad(t: Float): FootState {
        if (stage == ShelffootStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("脚垫厚度非有限值：$t")
            return state
        }
        padKnown = true

        // 判据⑤：连续同厚度同坡度幂等，早退不改状态，避免重复累加调平 / 钳制计数。
        val idempotent = rawPad != null && rawPad == t && rawSlope != null && rawSlope == floorSlopeDeg
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffootMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < PAD_MIN || t > PAD_MAX
        padThicknessMm = t.coerceIn(PAD_MIN, PAD_MAX)
        rawPad = t

        recomputeMargin()
        needsLeveling = levelMargin < LEVEL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffootMark.CLAMPED
            }
            needsLeveling -> {
                degraded = true
                stats = stats.copy(needsLevelingCount = stats.needsLevelingCount + 1)
                lastMark = ShelffootMark.NEEDS_LEVELING
            }
            else -> lastMark = ShelffootMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSlope(s: Float): FootState {
        if (stage == ShelffootStage.Failed) {
            return reject()
        }
        // 判据⑥：未设脚垫时坡度动作被拒，快照保持 Empty。
        if (!padKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("地面坡度非有限值：$s")
            return state
        }

        // 判据⑤：连续同坡度同厚度幂等，早退不改状态。
        val idempotent = rawSlope != null && rawSlope == s && rawPad != null && rawPad == padThicknessMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffootMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SLOPE_MIN || s > SLOPE_MAX
        floorSlopeDeg = s.coerceIn(SLOPE_MIN, SLOPE_MAX)
        rawSlope = s

        recomputeMargin()
        needsLeveling = levelMargin < LEVEL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffootMark.CLAMPED
            }
            needsLeveling -> {
                degraded = true
                stats = stats.copy(needsLevelingCount = stats.needsLevelingCount + 1)
                lastMark = ShelffootMark.NEEDS_LEVELING
            }
            else -> lastMark = ShelffootMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FootState {
        padThicknessMm = 0f
        floorSlopeDeg = 0f
        padKnown = false
        needsLeveling = false
        levelMargin = 0f
        rawPad = null
        rawSlope = null
        degraded = false
        stage = ShelffootStage.Empty
        reason = null
        lastMark = ShelffootMark.PLAIN
        return publish()
    }

    /** 判据③：水平裕度 = min(1, 厚度/30 × 0.5 + (1 − 坡度/5) × 0.5)，钳到 [0, 1]。 */
    private fun recomputeMargin() {
        val raw = padThicknessMm / PAD_DIVISOR * 0.5f + (1f - floorSlopeDeg / SLOPE_DIVISOR) * 0.5f
        levelMargin = min(MARGIN_MAX, raw.coerceIn(0f, MARGIN_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelffootStage.Failed) {
            return
        }
        stage = when {
            !padKnown -> ShelffootStage.Empty
            degraded -> ShelffootStage.Degraded
            else -> ShelffootStage.Ready
        }
    }

    private fun reject(): FootState {
        lastMark = ShelffootMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelffootStage.Failed
        lastMark = ShelffootMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): FootState {
        state = FootState(
            spec = FootSpec(padThicknessMm = padThicknessMm, floorSlopeDeg = floorSlopeDeg),
            levelMargin = levelMargin,
            needsLeveling = needsLeveling,
        )
        return state
    }
}
