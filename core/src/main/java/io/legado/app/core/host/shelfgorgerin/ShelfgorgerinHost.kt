package io.legado.app.core.host.shelfgorgerin

import kotlin.math.min

/**
 * 柱颈带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带高与收颈比
 * 钳制、承托稳度折算与压颈判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandHeightMm 钳到 [1, 60]，越界计 clamped。
 * - ② neckRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ support = min(1, 带高/60×0.55 + 收颈比×0.45)，钳到 [0, 1]。
 * - ④ 收颈比 > 0.85 时 pinched=true，计 pinched。
 * - ⑤ 同带高同收颈比重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / pinched）/ Empty（未设带高）/ Failed。
 */
class ShelfgorgerinHost {

    private companion object {
        /** 带高下限（判据①）。 */
        const val HEIGHT_MIN = 1f

        /** 带高上限（判据①）。 */
        const val HEIGHT_MAX = 60f

        /** 收颈比下限（判据②）。 */
        const val NECK_MIN = 0f

        /** 收颈比上限（判据②）。 */
        const val NECK_MAX = 1f

        /** 带高折算分母：满稳度对应带高 60（判据③）。 */
        const val HEIGHT_BASE = 60f

        /** 带高权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.55f

        /** 收颈比权重（判据③）。 */
        const val NECK_WEIGHT = 0.45f

        /** 稳度归一上限（判据③）。 */
        const val SUPPORT_MAX = 1f

        /** 压颈闸门：收颈比严格大于该值判压颈（判据④，不含等号）。 */
        const val PINCH_GATE = 0.85f
    }

    /** 当前柱颈带快照（不可变，外部只读）。 */
    var state: GorgerinState = GorgerinState(
        spec = GorgerinSpec(bandHeightMm = HEIGHT_MIN, neckRatio = NECK_MIN),
        support = 0f,
        pinched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfgorgerinStage = ShelfgorgerinStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfgorgerinMark = ShelfgorgerinMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfgorgerinStats = ShelfgorgerinStats.Empty
        private set

    /** 当前带高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前收颈比（已钳制）。 */
    private var neck: Float = NECK_MIN

    /** 是否已设带高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前压颈标记（快照回读）。 */
    private var pinched: Boolean = false

    /** 当前承托稳度（快照回读）。 */
    private var support: Float = 0f

    /** 上一条原始带高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始收颈比；用于判据⑤幂等比对。 */
    private var rawNeck: Float? = null

    /** 降级置位：发生过 clamped / pinched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfgorgerinEvent): GorgerinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfgorgerinEvent.SetHeight -> onSetHeight(event.v)
            is ShelfgorgerinEvent.SetNeck -> onSetNeck(event.v)
            ShelfgorgerinEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): GorgerinState {
        if (stage == ShelfgorgerinStage.Failed) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("height non-finite")
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val idempotent = rawHeight != null && rawNeck != null && rawHeight == v && rawNeck == neck
        rawHeight = v
        heightKnown = true

        recomputeSupport()
        pinched = isPinched()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfgorgerinMark.CLAMPED
            }
            pinched -> {
                // 压颈归属收颈比维度：带高事件只回读标记，不重复累计 pinchedCount。
                degraded = true
                lastMark = ShelfgorgerinMark.PINCHED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfgorgerinMark.IDEMPOTENT
            }
            else -> lastMark = ShelfgorgerinMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetNeck(v: Float): GorgerinState {
        if (stage == ShelfgorgerinStage.Failed) {
            return reject()
        }
        // 判据⑥：未设带高时收颈比上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("neck non-finite")
            return publish()
        }

        val clamped = v < NECK_MIN || v > NECK_MAX
        neck = v.coerceIn(NECK_MIN, NECK_MAX)
        val idempotent = rawHeight != null && rawNeck != null && rawNeck == v && rawHeight == height
        rawNeck = v

        recomputeSupport()
        pinched = isPinched()
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfgorgerinMark.IDEMPOTENT
        } else {
            // 钳制归钳制、坏标记归坏标记，两条判定独立分别累计；主标记只记一个（钳制优先）。
            if (clamped) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
            }
            if (pinched) {
                degraded = true
                stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
            }
            lastMark = when {
                clamped -> ShelfgorgerinMark.CLAMPED
                pinched -> ShelfgorgerinMark.PINCHED
                else -> ShelfgorgerinMark.PLAIN
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GorgerinState {
        height = HEIGHT_MIN
        neck = NECK_MIN
        heightKnown = false
        pinched = false
        support = 0f
        rawHeight = null
        rawNeck = null
        degraded = false
        stage = ShelfgorgerinStage.Empty
        reason = null
        lastMark = ShelfgorgerinMark.PLAIN
        return publish()
    }

    /** 判据③：稳度 = min(1, 带高/60×0.55 + 收颈比×0.45)，再钳到 [0, 1]。 */
    private fun recomputeSupport() {
        val heightRatio = height / HEIGHT_BASE
        val raw = heightRatio * HEIGHT_WEIGHT + neck * NECK_WEIGHT
        support = min(SUPPORT_MAX, raw.coerceIn(0f, SUPPORT_MAX))
    }

    /** 判据④：收颈比 > 0.85 判压颈；取值已钳制，不会越界。 */
    private fun isPinched(): Boolean {
        return neck > PINCH_GATE
    }

    private fun refreshStage() {
        if (stage == ShelfgorgerinStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfgorgerinStage.Empty
            degraded -> ShelfgorgerinStage.Degraded
            else -> ShelfgorgerinStage.Ready
        }
    }

    private fun reject(): GorgerinState {
        lastMark = ShelfgorgerinMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfgorgerinStage.Failed
        lastMark = ShelfgorgerinMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): GorgerinState {
        state = GorgerinState(
            spec = GorgerinSpec(bandHeightMm = height, neckRatio = neck),
            support = support,
            pinched = pinched,
        )
        return state
    }
}
