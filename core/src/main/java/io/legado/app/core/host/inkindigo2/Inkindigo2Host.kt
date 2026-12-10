package io.legado.app.core.host.inkindigo2

import kotlin.math.min

/**
 * 靛青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，发酵比 / 石灰比钳制、
 * 浓度折算与开缸判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fermentRatio ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ② limeRatio ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ③ depth = min(1, ferment×0.7 + lime×0.28)，钳到 [0, 1]。
 * - ④ Open 后 depth 严格大于 0.5 判 vatOpen=true 入 Deep。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Shallow / Steeping / Deep / Reset 四态穷尽。
 */
class Inkindigo2Host(initial: IndigoSpec) {

    private companion object {
        /** 发酵比下限（判据①）。 */
        const val FERMENT_MIN = 0f

        /** 发酵比上限（判据①）。 */
        const val FERMENT_MAX = 1f

        /** 石灰比下限（判据②）。 */
        const val LIME_MIN = 0f

        /** 石灰比上限（判据②）。 */
        const val LIME_MAX = 1f

        /** 发酵项权重（判据③）。 */
        const val FERMENT_WEIGHT = 0.7f

        /** 石灰项权重（判据③）。 */
        const val LIME_WEIGHT = 0.28f

        /** 浓度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 开缸闸门：浓度严格大于 0.5 判已开缸（判据④）。 */
        const val OPEN_GATE = 0.5f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: IndigoSpec = initial

    /** 当前发酵比（已钳制）。 */
    private var ferment: Float = seed.fermentRatio

    /** 当前石灰比（已钳制）。 */
    private var lime: Float = seed.limeRatio

    /** 当前墨缸浓度（快照回读）。 */
    private var depth: Float = derive(ferment, lime)

    /** 当前是否已开缸（快照回读）。 */
    private var vatOpen: Boolean = false

    /** 上一条原始发酵比；判据⑤幂等比对。 */
    private var rawFerment: Float? = null

    /** 上一条原始石灰比；判据⑤幂等比对。 */
    private var rawLime: Float? = null

    /** 是否已完成过一次 Open；判据⑤重复 Open 幂等比对。 */
    private var openedOnce: Boolean = false

    /** 宿主显式状态：Shallow / Steeping / Deep / Reset。 */
    var stage: IndigoStage = IndigoStage.Shallow
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: IndigoMark = IndigoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkindigo2Stats = Inkindigo2Stats.Empty
        private set

    /** 当前靛青墨快照（不可变，外部只读）。 */
    val state: IndigoState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: IndigoEvent): IndigoState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is IndigoEvent.SetFerment -> onSetFerment(event.f)
            is IndigoEvent.SetLime -> onSetLime(event.l)
            IndigoEvent.Open -> onOpen()
            IndigoEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): IndigoState = IndigoState(
        spec = IndigoSpec(fermentRatio = ferment, limeRatio = lime),
        depth = depth,
        vatOpen = vatOpen,
        stage = stage,
    )

    private fun onSetFerment(f: Float): IndigoState {
        if (!f.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同发酵比幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawFerment != null && rawFerment == f
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = IndigoMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = f < FERMENT_MIN || f > FERMENT_MAX
        ferment = f.coerceIn(FERMENT_MIN, FERMENT_MAX)
        rawFerment = f
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = IndigoMark.CLAMPED
        } else {
            lastMark = IndigoMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onSetLime(l: Float): IndigoState {
        if (!l.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同石灰比幂等，早退不改状态。
        val idempotent = rawLime != null && rawLime == l
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = IndigoMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = l < LIME_MIN || l > LIME_MAX
        lime = l.coerceIn(LIME_MIN, LIME_MAX)
        rawLime = l
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = IndigoMark.CLAMPED
        } else {
            lastMark = IndigoMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onOpen(): IndigoState {
        // 判据⑤：已开过缸再 Open 幂等，状态未改。
        if (openedOnce) {
            stats = stats.bump("idempotentCount")
            lastMark = IndigoMark.IDEMPOTENT
            return snapshot()
        }
        openedOnce = true
        // 判据④：浓度过闸开缸入 Deep，否则落 Steeping。
        if (depth > OPEN_GATE) {
            vatOpen = true
            stage = IndigoStage.Deep
            lastMark = IndigoMark.DEEP
            stats = stats.bump("deepCount")
        } else {
            vatOpen = false
            stage = IndigoStage.Steeping
            lastMark = IndigoMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): IndigoState {
        ferment = seed.fermentRatio
        lime = seed.limeRatio
        depth = derive(ferment, lime)
        vatOpen = false
        rawFerment = null
        rawLime = null
        openedOnce = false
        stage = IndigoStage.Reset
        lastMark = IndigoMark.PLAIN
        return snapshot()
    }

    /** 判据③：depth = min(1, ferment×0.7 + lime×0.28)；派生量只走本处。 */
    private fun recompute() {
        depth = derive(ferment, lime)
    }

    private fun invalid(): IndigoState {
        // 非有限输入进 INVALID 收口，不计 success / rejected。
        lastMark = IndigoMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun derive(ferment: Float, lime: Float): Float =
        min(DEPTH_MAX, ferment * FERMENT_WEIGHT + lime * LIME_WEIGHT)
}
