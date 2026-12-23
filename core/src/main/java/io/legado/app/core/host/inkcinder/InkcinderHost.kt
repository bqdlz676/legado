package io.legado.app.core.host.inkcinder

import io.legado.app.core.host.inkcinder.CinderSpec
import io.legado.app.core.host.inkcinder.CinderState
import io.legado.app.core.host.inkcinder.InkcinderEvent
import io.legado.app.core.host.inkcinder.InkcinderMark
import io.legado.app.core.host.inkcinder.InkcinderStage
import io.legado.app.core.host.inkcinder.InkcinderStats
import kotlin.math.min

/**
 * 墨烬状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烬粒数 / 墨灰比钳制、
 * 余温折算与散尽判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① emberCount 钳到 [0, 40]，越界计 clamped。
 * - ② inkAshRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ warmth = min(1, emberCount/40×0.6 + (1 − inkAshRatio)×0.4)，钳到 [0, 1]。
 * - ④ warmth < 0.15 时 exhausted=true，计 exhausted。
 * - ⑤ 同粒数同灰比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / exhausted）/ Empty（未设烬粒）/ Failed。
 */
class InkcinderHost {

    private companion object {
        /** 烬粒数下限（判据①）。 */
        const val EMBER_MIN = 0

        /** 烬粒数上限（判据①）。 */
        const val EMBER_MAX = 40

        /** 墨灰比下限（判据②）。 */
        const val ASH_MIN = 0f

        /** 墨灰比上限（判据②）。 */
        const val ASH_MAX = 1f

        /** 烬粒数满档基准：40 粒时烬粒比为 1（判据③）。 */
        const val EMBER_BASE = 40f

        /** 烬粒项权重（判据③）。 */
        const val EMBER_WEIGHT = 0.6f

        /** 墨灰项权重（判据③）。 */
        const val ASH_WEIGHT = 0.4f

        /** 余温下限（判据③）。 */
        const val WARMTH_MIN = 0f

        /** 余温上限（判据③）。 */
        const val WARMTH_MAX = 1f

        /** 散尽闸门：余温严格小于 0.15 才散尽（判据④）。 */
        const val EXHAUST_GATE = 0.15f
    }

    /** 当前墨烬快照（不可变，外部只读）。 */
    var state: CinderState = CinderState(
        spec = CinderSpec(emberCount = 0, inkAshRatio = 0f),
        warmth = 0f,
        exhausted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcinderStage = InkcinderStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcinderMark = InkcinderMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcinderStats = InkcinderStats.Empty
        private set

    /** 当前烬粒数（已钳制）。 */
    private var emberCount: Int = 0

    /** 当前墨灰比（已钳制）。 */
    private var inkAshRatio: Float = 0f

    /** 是否已设烬粒（判据⑥ Empty 口径）。 */
    private var embersKnown: Boolean = false

    /** 是否已设墨灰比；未设前默认 0 不触发散尽标记，避免空数据误报。 */
    private var ashKnown: Boolean = false

    /** 当前散尽标记（快照回读）。 */
    private var exhausted: Boolean = false

    /** 上一态是否已散尽；散尽计数只在转入散尽时记一次，避免同态双计。 */
    private var wasExhausted: Boolean = false

    /** 当前余温（快照回读）。 */
    private var warmth: Float = 0f

    /** 上一条原始烬粒数；用于判据⑤幂等比对。 */
    private var rawEmbers: Int? = null

    /** 上一条原始墨灰比；用于判据⑤幂等比对。 */
    private var rawAsh: Float? = null

    /** 降级置位：发生过 clamped / exhausted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcinderEvent): CinderState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcinderEvent.SetEmbers -> onSetEmbers(event.n)
            is InkcinderEvent.SetAshRatio -> onSetAshRatio(event.a)
            InkcinderEvent.Reset -> onReset()
        }
    }

    private fun onSetEmbers(n: Int): CinderState {
        if (stage == InkcinderStage.Failed) {
            return reject()
        }
        embersKnown = true

        // 判据⑤：连续同粒数同灰比幂等，早退不改状态，避免重复累加散尽 / 钳制计数。
        val idempotent = rawEmbers != null && rawEmbers == n && rawAsh != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcinderMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < EMBER_MIN || n > EMBER_MAX
        emberCount = n.coerceIn(EMBER_MIN, EMBER_MAX)
        rawEmbers = n

        recomputeWarmth()
        val enteringExhausted = exhausted && !wasExhausted
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcinderMark.CLAMPED
            }
            enteringExhausted -> {
                degraded = true
                stats = stats.copy(exhaustedCount = stats.exhaustedCount + 1)
                lastMark = InkcinderMark.EXHAUSTED
            }
            else -> lastMark = InkcinderMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAshRatio(a: Float): CinderState {
        if (stage == InkcinderStage.Failed) {
            return reject()
        }
        // 判据⑥：未设烬粒时墨灰比上报被拒，快照保持 Empty。
        if (!embersKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("墨灰比非有限值：$a")
            return state
        }
        ashKnown = true

        // 判据⑤：连续同灰比同粒数幂等，早退不改状态。
        val idempotent = rawEmbers != null && rawAsh != null && rawAsh == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcinderMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ASH_MIN || a > ASH_MAX
        inkAshRatio = a.coerceIn(ASH_MIN, ASH_MAX)
        rawAsh = a

        recomputeWarmth()
        val enteringExhausted = exhausted && !wasExhausted
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkcinderMark.CLAMPED
        } else if (enteringExhausted) {
            degraded = true
            stats = stats.copy(exhaustedCount = stats.exhaustedCount + 1)
            lastMark = InkcinderMark.EXHAUSTED
        } else {
            lastMark = InkcinderMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：余温 = min(1, 粒数/40×0.6 + (1 − 灰比)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeWarmth() {
        val emberPart = emberCount.toFloat() / EMBER_BASE * EMBER_WEIGHT
        val ashPart = (ASH_MAX - inkAshRatio) * ASH_WEIGHT
        val rawWarmth = emberPart + ashPart
        warmth = min(WARMTH_MAX, rawWarmth.coerceIn(WARMTH_MIN, WARMTH_MAX))
        wasExhausted = exhausted
        exhausted = warmth < EXHAUST_GATE
    }

    private fun onReset(): CinderState {
        emberCount = 0
        inkAshRatio = 0f
        embersKnown = false
        ashKnown = false
        exhausted = false
        wasExhausted = false
        warmth = 0f
        rawEmbers = null
        rawAsh = null
        degraded = false
        stage = InkcinderStage.Empty
        reason = null
        lastMark = InkcinderMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcinderStage.Failed) {
            return
        }
        stage = when {
            !embersKnown -> InkcinderStage.Empty
            degraded -> InkcinderStage.Degraded
            else -> InkcinderStage.Ready
        }
    }

    private fun reject(): CinderState {
        lastMark = InkcinderMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkcinderStage.Failed
        lastMark = InkcinderMark.INVALID
    }

    private fun publish(): CinderState {
        state = CinderState(
            spec = CinderSpec(emberCount = emberCount, inkAshRatio = inkAshRatio),
            warmth = warmth,
            exhausted = exhausted,
        )
        return state
    }
}
