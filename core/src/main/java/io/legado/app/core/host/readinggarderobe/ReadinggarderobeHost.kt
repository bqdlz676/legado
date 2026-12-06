package io.legado.app.core.host.readinggarderobe

import kotlin.math.min

/**
 * 阅读更衣前室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挂位钳制、
 * 入室从容折算与潮闷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pegCount 钳到 [4, 40]，越界计 clamped。
 * - ② dehumidifyRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ composure = min(1, 挂位/40×0.4 + 除湿率×0.6)，钳到 [0, 1]。
 * - ④ dehumidifyRatio < 0.3 时 muggy=true，计 muggy。
 * - ⑤ 同挂位同除湿率幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / muggy）/ Empty（未设挂位）/ Failed。
 */
class ReadinggarderobeHost {

    private companion object {
        /** 挂位下限（判据①）。 */
        const val PEG_MIN = 4

        /** 挂位上限（判据①）。 */
        const val PEG_MAX = 40

        /** 挂位折算基准：满从容对应挂位 40（判据③）。 */
        const val PEG_BASE = 40f

        /** 除湿率下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 除湿率上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 挂位项权重（判据③）。 */
        const val PEG_WEIGHT = 0.4f

        /** 除湿率项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.6f

        /** 从容归一上限（判据③）。 */
        const val COMPOSURE_MAX = 1f

        /** 潮闷闸门：除湿率严格小于 0.3 判潮闷（判据④）。 */
        const val MUGGY_GATE = 0.3f
    }

    /** 当前前室快照（不可变，外部只读）。 */
    var state: GarderobeState = GarderobeState(
        spec = GarderobeSpec(pegCount = 0, dehumidifyRatio = 0f),
        composure = 0f,
        muggy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggarderobeStage = ReadinggarderobeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggarderobeMark = ReadinggarderobeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggarderobeStats = ReadinggarderobeStats.Empty
        private set

    /** 当前挂位数（已钳制）。 */
    private var pegs: Int = 0

    /** 当前除湿率（已钳制）。 */
    private var ratio: Float = 0f

    /** 是否已设挂位（判据⑥ Empty 口径）。 */
    private var pegsKnown: Boolean = false

    /** 是否已设除湿率；未设前不触发潮闷标记，避免空数据误报。 */
    private var ratioKnown: Boolean = false

    /** 当前潮闷标记（快照回读）。 */
    private var muggy: Boolean = false

    /** 当前入室从容（快照回读）。 */
    private var composure: Float = 0f

    /** 上一条原始挂位；用于判据⑤幂等比对。 */
    private var rawPegs: Int? = null

    /** 上一条原始除湿率；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / muggy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggarderobeEvent): GarderobeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggarderobeEvent.SetPegs -> onSetPegs(event.n)
            is ReadinggarderobeEvent.SetDehumidify -> onSetDehumidify(event.r)
            ReadinggarderobeEvent.Reset -> onReset()
        }
    }

    private fun onSetPegs(n: Int): GarderobeState {
        if (stage == ReadinggarderobeStage.Failed) {
            return reject()
        }
        pegsKnown = true

        // 判据⑤：连续同挂位同除湿率幂等，早退不改状态，避免重复累加潮闷 / 钳制计数。
        val idempotent = rawPegs != null && rawPegs == n && rawRatio != null && rawRatio == ratio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggarderobeMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PEG_MIN || n > PEG_MAX
        pegs = n.coerceIn(PEG_MIN, PEG_MAX)
        rawPegs = n
        rawRatio = ratio

        recomputeComposure()
        // 潮闷由除湿率闸门判定：挂位事件只回读快照标记，不重复累计潮闷计数，避免同态双计。
        muggy = ratio < MUGGY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadinggarderobeMark.CLAMPED
        } else {
            lastMark = ReadinggarderobeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDehumidify(r: Float): GarderobeState {
        if (stage == ReadinggarderobeStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("除湿率非有限值：$r")
            return state
        }
        // 判据⑥：未设挂位时除湿率上报被拒，快照保持 Empty。
        if (!pegsKnown) {
            return reject()
        }
        ratioKnown = true

        // 判据⑤：连续同除湿率同挂位幂等，早退不改状态。
        val idempotent = rawPegs != null && rawRatio != null && rawRatio == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggarderobeMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = r

        recomputeComposure()
        muggy = ratio < MUGGY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggarderobeMark.CLAMPED
            }
            muggy -> {
                degraded = true
                stats = stats.copy(muggyCount = stats.muggyCount + 1)
                lastMark = ReadinggarderobeMark.MUGGY
            }
            else -> lastMark = ReadinggarderobeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：从容 = min(1, 挂位/40×0.4 + 除湿率×0.6)，再钳到 [0, 1]。 */
    private fun recomputeComposure() {
        val pegPart = pegs.toFloat() / PEG_BASE * PEG_WEIGHT
        val ratioPart = ratio * RATIO_WEIGHT
        val rawComposure = pegPart + ratioPart
        composure = min(COMPOSURE_MAX, rawComposure.coerceIn(0f, COMPOSURE_MAX))
    }

    private fun onReset(): GarderobeState {
        pegs = 0
        ratio = 0f
        pegsKnown = false
        ratioKnown = false
        muggy = false
        composure = 0f
        rawPegs = null
        rawRatio = null
        degraded = false
        stage = ReadinggarderobeStage.Empty
        reason = null
        lastMark = ReadinggarderobeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinggarderobeStage.Failed) {
            return
        }
        stage = when {
            !pegsKnown -> ReadinggarderobeStage.Empty
            degraded -> ReadinggarderobeStage.Degraded
            else -> ReadinggarderobeStage.Ready
        }
    }

    private fun reject(): GarderobeState {
        lastMark = ReadinggarderobeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadinggarderobeStage.Failed
        lastMark = ReadinggarderobeMark.INVALID
    }

    private fun publish(): GarderobeState {
        state = GarderobeState(
            spec = GarderobeSpec(pegCount = pegs, dehumidifyRatio = ratio),
            composure = composure,
            muggy = muggy,
        )
        return state
    }
}
