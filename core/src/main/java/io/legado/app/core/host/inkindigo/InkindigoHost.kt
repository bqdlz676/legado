package io.legado.app.core.host.inkindigo

import kotlin.math.abs
import kotlin.math.min

/**
 * 靛青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，发酵 / 石灰钳制、
 * 纯度折算与发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fermentRatio 钳到 [0, 1]，越界计 clamped。
 * - ② limeRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ purity = min(1, 发酵×0.6 + (1-|石灰-0.4|/1.0)×0.4)，钳到 [0, 1]。
 * - ④ limeRatio > 0.8 时 greyish=true，计 greyish。
 * - ⑤ 同发酵同石灰幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / greyish）/ Empty（未设发酵）/ Failed。
 */
class InkindigoHost {

    private companion object {
        /** 发酵度下限（判据①）。 */
        const val FERMENT_MIN = 0f

        /** 发酵度上限（判据①）。 */
        const val FERMENT_MAX = 1f

        /** 石灰比例下限（判据②）。 */
        const val LIME_MIN = 0f

        /** 石灰比例上限（判据②）。 */
        const val LIME_MAX = 1f

        /** 石灰理想配比：偏离 0.4 越远纯度越低（判据③）。 */
        const val LIME_IDEAL = 0.4f

        /** 石灰偏离归一跨度（判据③）。 */
        const val LIME_SPAN = 1.0f

        /** 发酵权重（判据③）。 */
        const val FERMENT_WEIGHT = 0.6f

        /** 石灰权重（判据③）。 */
        const val LIME_WEIGHT = 0.4f

        /** 纯度归一上限（判据③）。 */
        const val PURITY_MAX = 1f

        /** 发灰阈值：石灰严格大于该值判发灰（判据④）。 */
        const val GREY_THRESHOLD = 0.8f
    }

    /** 当前靛青快照（不可变，外部只读）。 */
    var state: IndigoState = IndigoState(
        spec = IndigoSpec(fermentRatio = 0f, limeRatio = 0f),
        purity = 0f,
        greyish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkindigoStage = InkindigoStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkindigoMark = InkindigoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkindigoStats = InkindigoStats.Empty
        private set

    /** 当前发酵度（已钳制）。 */
    private var fermentRatio: Float = 0f

    /** 当前石灰比例（已钳制）。 */
    private var limeRatio: Float = 0f

    /** 是否已设发酵度（判据⑥ Empty 口径）。 */
    private var fermentKnown: Boolean = false

    /** 当前发灰标记（快照回读）。 */
    private var greyish: Boolean = false

    /** 当前纯度（快照回读）。 */
    private var purity: Float = 0f

    /** 上一条原始发酵度；用于判据⑤幂等比对。 */
    private var rawFerment: Float? = null

    /** 上一条原始石灰比例；用于判据⑤幂等比对。 */
    private var rawLime: Float? = null

    /** 降级置位：发生过 clamped / greyish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkindigoEvent): IndigoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkindigoEvent.SetFerment -> onSetFerment(event.f)
            is InkindigoEvent.SetLime -> onSetLime(event.l)
            InkindigoEvent.Reset -> onReset()
        }
    }

    private fun onSetFerment(f: Float): IndigoState {
        if (stage == InkindigoStage.Failed) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("发酵度非有限值：$f")
            return state
        }
        fermentKnown = true

        // 判据⑤：连续同发酵同石灰幂等，早退不改状态，避免重复累加发灰 / 钳制计数。
        val idempotent = rawFerment != null && rawFerment == f && rawLime != null && rawLime == limeRatio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkindigoMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < FERMENT_MIN || f > FERMENT_MAX
        fermentRatio = f.coerceIn(FERMENT_MIN, FERMENT_MAX)
        rawFerment = f
        rawLime = limeRatio

        recomputePurity()
        // 发灰由石灰比闸门判定：发酵度事件只回读快照标记，不重复累计发灰计数，避免同态双计。
        greyish = limeRatio > GREY_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindigoMark.CLAMPED
            }
            greyish -> lastMark = InkindigoMark.GREYISH
            else -> lastMark = InkindigoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLime(l: Float): IndigoState {
        if (stage == InkindigoStage.Failed) {
            return reject()
        }
        // 判据⑥：未设发酵度时石灰上报被拒，快照保持 Empty。
        if (!fermentKnown) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("石灰比非有限值：$l")
            return state
        }

        // 判据⑤：连续同石灰同发酵幂等，早退不改状态。
        val idempotent = rawFerment != null && rawLime != null && rawLime == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkindigoMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LIME_MIN || l > LIME_MAX
        limeRatio = l.coerceIn(LIME_MIN, LIME_MAX)
        rawLime = l

        recomputePurity()
        greyish = limeRatio > GREY_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindigoMark.CLAMPED
            }
            greyish -> {
                degraded = true
                stats = stats.copy(greyishCount = stats.greyishCount + 1)
                lastMark = InkindigoMark.GREYISH
            }
            else -> lastMark = InkindigoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): IndigoState {
        fermentRatio = 0f
        limeRatio = 0f
        fermentKnown = false
        greyish = false
        purity = 0f
        rawFerment = null
        rawLime = null
        degraded = false
        stage = InkindigoStage.Empty
        reason = null
        lastMark = InkindigoMark.PLAIN
        return publish()
    }

    /** 判据③：纯度 = min(1, 发酵×0.6 + (1-|石灰-0.4|/1.0)×0.4)，再钳到 [0, 1]。 */
    private fun recomputePurity() {
        val fermentPart = fermentRatio * FERMENT_WEIGHT
        val limeDeviation = abs(limeRatio - LIME_IDEAL) / LIME_SPAN
        val limePart = (1f - limeDeviation) * LIME_WEIGHT
        val raw = fermentPart + limePart
        purity = min(PURITY_MAX, raw.coerceIn(0f, PURITY_MAX))
    }

    private fun refreshStage() {
        if (stage == InkindigoStage.Failed) {
            return
        }
        stage = when {
            !fermentKnown -> InkindigoStage.Empty
            degraded -> InkindigoStage.Degraded
            else -> InkindigoStage.Ready
        }
    }

    private fun reject(): IndigoState {
        lastMark = InkindigoMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkindigoStage.Failed
        lastMark = InkindigoMark.INVALID
        // fail() 自身也是一次非法入参拒收，计入 rejectedCount；其后 Failed 态事件再由 reject() 累加。
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): IndigoState {
        state = IndigoState(
            spec = IndigoSpec(fermentRatio = fermentRatio, limeRatio = limeRatio),
            purity = purity,
            greyish = greyish,
        )
        return state
    }
}
