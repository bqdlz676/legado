package io.legado.app.core.host.inkpatina

import io.legado.app.core.host.inkpatina.InkpatinaEvent
import io.legado.app.core.host.inkpatina.InkpatinaMark
import io.legado.app.core.host.inkpatina.InkpatinaStage
import io.legado.app.core.host.inkpatina.InkpatinaStats
import io.legado.app.core.host.inkpatina.PatinaSpec
import io.legado.app.core.host.inkpatina.PatinaState
import kotlin.math.min

/**
 * 墨锈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，年数 / 氧化度钳制、
 * 包浆折算与蚀穿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① agingYears 钳到 [0, 200]，越界计 clamped。
 * - ② oxidizeRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ patinaDepth = min(1, years/200 × 0.7 + oxidizeRatio × 0.3)，钳到 [0, 1]。
 * - ④ oxidizeRatio > 0.9 且 agingYears > 150 时 eroded=true，计 eroded。
 * - ⑤ 同年数同氧化度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / eroded）/ Empty（未设年数）/ Failed。
 */
class InkpatinaHost {

    private companion object {
        /** 陈化年数下限（判据①）。 */
        const val YEARS_MIN = 0

        /** 陈化年数上限（判据①）。 */
        const val YEARS_MAX = 200

        /** 氧化度下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 氧化度上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 年数满档基准：200 年时年数比为 1（判据③）。 */
        const val YEARS_BASE = 200f

        /** 年数项权重（判据③）。 */
        const val YEARS_WEIGHT = 0.7f

        /** 氧化度项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.3f

        /** 包浆厚度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 包浆厚度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 蚀穿氧化度闸门：氧化度严格大于 0.9（判据④）。 */
        const val ERODE_RATIO_GATE = 0.9f

        /** 蚀穿年数闸门：年数严格大于 150（判据④）。 */
        const val ERODE_YEARS_GATE = 150
    }

    /** 当前墨锈快照（不可变，外部只读）。 */
    var state: PatinaState = PatinaState(
        spec = PatinaSpec(agingYears = YEARS_MIN, oxidizeRatio = RATIO_MIN),
        patinaDepth = DEPTH_MIN,
        eroded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpatinaStage = InkpatinaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpatinaMark = InkpatinaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpatinaStats = InkpatinaStats.Empty
        private set

    /** 当前陈化年数（已钳制）。 */
    private var years: Int = YEARS_MIN

    /** 当前氧化度（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 是否已设陈化年数（判据⑥ Empty 口径）。 */
    private var yearsKnown: Boolean = false

    /** 是否已设氧化度；氧化度未上报前默认 0 不参与蚀穿判定，避免空数据误报。 */
    private var ratioKnown: Boolean = false

    /** 当前蚀穿标记（快照回读）。 */
    private var eroded: Boolean = false

    /** 当前包浆厚度（快照回读）。 */
    private var depth: Float = DEPTH_MIN

    /** 上一条原始年数；用于判据⑤幂等比对。 */
    private var rawYears: Int? = null

    /** 上一条原始氧化度；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / eroded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpatinaEvent): PatinaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpatinaEvent.SetYears -> onSetYears(event.y)
            is InkpatinaEvent.SetOxidize -> onSetOxidize(event.r)
            InkpatinaEvent.Reset -> onReset()
        }
    }

    private fun onSetYears(y: Int): PatinaState {
        if (stage == InkpatinaStage.Failed) {
            return reject()
        }
        yearsKnown = true

        // 判据⑤：连续同年数同氧化度幂等，早退不改状态，避免重复累加蚀穿 / 钳制计数。
        val idempotent = rawYears != null && rawYears == y && rawRatio != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpatinaMark.IDEMPOTENT
            return publish()
        }

        val clamped = y < YEARS_MIN || y > YEARS_MAX
        years = y.coerceIn(YEARS_MIN, YEARS_MAX)
        rawYears = y

        recomputeDepth()
        refreshEroded()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpatinaMark.CLAMPED
            }
            eroded -> lastMark = InkpatinaMark.ERODED
            else -> lastMark = InkpatinaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOxidize(r: Float): PatinaState {
        if (stage == InkpatinaStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("氧化度非有限值：$r")
            return state
        }
        // 判据⑥：未设陈化年数时氧化度上报被拒，快照保持 Empty。
        if (!yearsKnown) {
            return reject()
        }
        ratioKnown = true

        // 判据⑤：连续同氧化度同年数幂等，早退不改状态。
        val idempotent = rawYears != null && rawRatio != null && rawRatio == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpatinaMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = r

        recomputeDepth()
        refreshEroded()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkpatinaMark.CLAMPED
        } else {
            lastMark = InkpatinaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：包浆厚度 = min(1, years/200×0.7 + 氧化度×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val yearsPart = years.toFloat() / YEARS_BASE * YEARS_WEIGHT
        val ratioPart = ratio * RATIO_WEIGHT
        val rawDepth = yearsPart + ratioPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    /** 判据④：氧化度 > 0.9 且年数 > 150 判蚀穿；氧化度未上报前不判，仅在 false→true 跃迁时落账。 */
    private fun refreshEroded() {
        val nextEroded = ratioKnown && ratio > ERODE_RATIO_GATE && years > ERODE_YEARS_GATE
        if (nextEroded && !eroded) {
            degraded = true
            stats = stats.copy(erodedCount = stats.erodedCount + 1)
        }
        eroded = nextEroded
    }

    private fun onReset(): PatinaState {
        years = YEARS_MIN
        ratio = RATIO_MIN
        yearsKnown = false
        ratioKnown = false
        eroded = false
        depth = DEPTH_MIN
        rawYears = null
        rawRatio = null
        degraded = false
        stage = InkpatinaStage.Empty
        reason = null
        lastMark = InkpatinaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpatinaStage.Failed) {
            return
        }
        stage = when {
            !yearsKnown -> InkpatinaStage.Empty
            degraded -> InkpatinaStage.Degraded
            else -> InkpatinaStage.Ready
        }
    }

    private fun reject(): PatinaState {
        lastMark = InkpatinaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkpatinaStage.Failed
        lastMark = InkpatinaMark.INVALID
    }

    private fun publish(): PatinaState {
        state = PatinaState(
            spec = PatinaSpec(agingYears = years, oxidizeRatio = ratio),
            patinaDepth = depth,
            eroded = eroded,
        )
        return state
    }
}
