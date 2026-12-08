package io.legado.app.core.host.readinghorreum

import kotlin.math.min

/**
 * 阅读谷仓状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，囤间 / 气窗钳制、
 * 干爽折算与霉变判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bayCount 钳到 [1, 12]，越界计 clamped。
 * - ② ventCount 钳到 [0, 16]，越界计 clamped。
 * - ③ dryness = min(1, 囤间/12×0.4 + 气窗/16×0.6)，钳到 [0, 1]。
 * - ④ ventCount < 3 时 mouldy=true，计 mouldy；霉变判定需气窗齐套，且只在 false→true
 *   跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同囤间同气窗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / mouldy）/ Empty（未设囤间）/ Failed。
 */
class ReadinghorreumHost {

    private companion object {
        /** 囤间下限（判据①）。 */
        const val BAY_MIN = 1

        /** 囤间上限（判据①）。 */
        const val BAY_MAX = 12

        /** 气窗下限（判据②）。 */
        const val VENT_MIN = 0

        /** 气窗上限（判据②）。 */
        const val VENT_MAX = 16

        /** 囤间满档折算分母（判据③）。 */
        const val BAY_BASE = 12f

        /** 气窗满档折算分母（判据③）。 */
        const val VENT_BASE = 16f

        /** 囤间在干爽存书中的权重（判据③）。 */
        const val BAY_WEIGHT = 0.4f

        /** 气窗在干爽存书中的权重（判据③）。 */
        const val VENT_WEIGHT = 0.6f

        /** 干爽归一下限（判据③）。 */
        const val DRYNESS_MIN = 0f

        /** 干爽归一上限（判据③）。 */
        const val DRYNESS_MAX = 1f

        /** 霉变触发气窗阈值（判据④）。 */
        const val MOULD_THRESHOLD = 3
    }

    /** 当前谷仓快照（不可变，外部只读）。 */
    var state: HorreumState = HorreumState(
        spec = HorreumSpec(bayCount = 0, ventCount = 0),
        dryness = 0f,
        mouldy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinghorreumStage = ReadinghorreumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinghorreumMark = ReadinghorreumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinghorreumStats = ReadinghorreumStats.Empty
        private set

    /** 是否已设囤间（判据⑥ Empty 口径）。 */
    private var bayKnown: Boolean = false

    /** 当前归一后的囤间数。 */
    private var bayCount: Int = 0

    /** 当前归一后的气窗数。 */
    private var ventCount: Int = 0

    /** 上一条原始囤间数；判据⑤幂等比对用。 */
    private var rawBay: Int? = null

    /** 上一条原始气窗数；判据⑤幂等比对用。 */
    private var rawVent: Int? = null

    /** 当前干爽存书归一值（快照回读）。 */
    private var dryness: Float = 0f

    /** 当前霉变标记（快照回读）。 */
    private var mouldy: Boolean = false

    /** 降级置位：发生过 clamped / mouldy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinghorreumEvent): HorreumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinghorreumEvent.SetBays -> onSetBays(event.n)
            is ReadinghorreumEvent.SetVents -> onSetVents(event.v)
            ReadinghorreumEvent.Reset -> onReset()
        }
    }

    private fun onSetBays(n: Int): HorreumState {
        if (stage == ReadinghorreumStage.Failed) {
            return reject()
        }

        // 判据⑤：原始入参与上一条完全相同则幂等，不改状态。
        if (bayKnown && rawBay == n && rawVent != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinghorreumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAY_MIN || n > BAY_MAX
        bayCount = n.coerceIn(BAY_MIN, BAY_MAX)
        bayKnown = true
        rawBay = n
        recompute()
        // 判据④：霉变归属气窗维度；气窗未上报时不据默认零值误置霉变标记 / 降级锁存。
        mouldy = rawVent != null && ventCount < MOULD_THRESHOLD

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ReadinghorreumMark.CLAMPED
            else -> ReadinghorreumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVents(v: Int): HorreumState {
        if (stage == ReadinghorreumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设囤间时气窗上报被拒，快照保持 Empty。
        if (!bayKnown) {
            return reject()
        }

        // 判据⑤：原始入参与上一条完全相同则幂等，不改状态。
        if (bayKnown && rawVent == v && rawBay != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinghorreumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < VENT_MIN || v > VENT_MAX
        ventCount = v.coerceIn(VENT_MIN, VENT_MAX)
        rawVent = v
        recompute()
        val wasMouldy = mouldy
        val mouldyNow = ventCount < MOULD_THRESHOLD
        mouldy = mouldyNow

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (mouldyNow) {
            degraded = true
            if (!wasMouldy) {
                stats = stats.copy(mouldyCount = stats.mouldyCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadinghorreumMark.CLAMPED
            mouldyNow -> ReadinghorreumMark.MOULDY
            else -> ReadinghorreumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：干爽 = min(1, 囤间/12×0.4 + 气窗/16×0.6) 钳到 [0,1]；霉变由气窗事件判定。 */
    private fun recompute() {
        val bayPart = bayCount.toFloat() / BAY_BASE * BAY_WEIGHT
        val ventPart = ventCount.toFloat() / VENT_BASE * VENT_WEIGHT
        dryness = min(DRYNESS_MAX, (bayPart + ventPart).coerceIn(DRYNESS_MIN, DRYNESS_MAX))
    }

    private fun onReset(): HorreumState {
        bayCount = 0
        ventCount = 0
        bayKnown = false
        rawBay = null
        rawVent = null
        dryness = 0f
        mouldy = false
        degraded = false
        stage = ReadinghorreumStage.Empty
        reason = null
        lastMark = ReadinghorreumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinghorreumStage.Failed) {
            return
        }
        stage = when {
            !bayKnown -> ReadinghorreumStage.Empty
            degraded -> ReadinghorreumStage.Degraded
            else -> ReadinghorreumStage.Ready
        }
    }

    private fun reject(): HorreumState {
        lastMark = ReadinghorreumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): HorreumState {
        state = HorreumState(
            spec = HorreumSpec(bayCount = bayCount, ventCount = ventCount),
            dryness = dryness,
            mouldy = mouldy,
        )
        return state
    }
}
