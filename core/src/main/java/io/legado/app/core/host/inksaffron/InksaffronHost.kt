package io.legado.app.core.host.inksaffron

import io.legado.app.core.host.inksaffron.SaffronSpec
import io.legado.app.core.host.inksaffron.SaffronState
import io.legado.app.core.host.inksaffron.InksaffronEvent
import io.legado.app.core.host.inksaffron.InksaffronMark
import io.legado.app.core.host.inksaffron.InksaffronStage
import io.legado.app.core.host.inksaffron.InksaffronStats
import kotlin.math.min

/**
 * 番红花状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，占比 / 温度钳制、
 * 金黄折算与褐变判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① threadRatio 钳到 [0, 1]，越界计 clamped。
 * - ② steepTempC 钳到 [30, 100]，越界计 clamped。
 * - ③ golden = min(1, 花丝×0.7 + (100-温)/70×0.3)，钳到 [0, 1]。
 * - ④ steepTempC > 85 时 browned=true，计 browned。
 * - ⑤ 同占比同温度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / browned）/ Empty（未设花丝）/ Failed。
 */
class InksaffronHost {

    private companion object {
        /** 花丝占比下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 花丝占比上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 占比项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.7f

        /** 温度下限（摄氏度，判据②）。 */
        const val TEMP_MIN = 30

        /** 温度上限（摄氏度，判据②）。 */
        const val TEMP_MAX = 100

        /** 温度折算满温（判据③）。 */
        const val TEMP_FULL = 100f

        /** 温度折算跨度：100 到 30 差 70（判据③）。 */
        const val TEMP_SPAN = 70f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.3f

        /** 金黄归一下限（判据③）。 */
        const val GOLDEN_MIN = 0f

        /** 金黄归一上限（判据③）。 */
        const val GOLDEN_MAX = 1f

        /** 褐变闸门：温度严格大于 85 摄氏度才判褐变（判据④）。 */
        const val BROWN_GATE = 85
    }

    /** 当前番红花快照（不可变，外部只读）。 */
    var state: SaffronState = SaffronState(
        spec = SaffronSpec(threadRatio = RATIO_MIN, steepTempC = TEMP_MIN),
        golden = 0f,
        browned = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksaffronStage = InksaffronStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksaffronMark = InksaffronMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksaffronStats = InksaffronStats.Empty
        private set

    /** 当前花丝占比（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前浸提温度（已钳制，摄氏度）。 */
    private var temp: Int = TEMP_MIN

    /** 是否已设花丝（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 是否已设温度；未设前不触发褐变标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前褐变标记（快照回读）。 */
    private var browned: Boolean = false

    /** 当前金黄明度（快照回读）。 */
    private var golden: Float = 0f

    /** 上一条原始占比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始温度；用于判据⑤幂等比对。 */
    private var rawTemp: Int? = null

    /** 降级置位：发生过 clamped / browned 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksaffronEvent): SaffronState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksaffronEvent.SetRatio -> onSetRatio(event.v)
            is InksaffronEvent.SetTemp -> onSetTemp(event.n)
            InksaffronEvent.Reset -> onReset()
        }
    }

    private fun onSetRatio(v: Float): SaffronState {
        if (stage == InksaffronStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("花丝占比非有限值：$v")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同占比同温度幂等，早退不改状态，避免重复累加褐变 / 钳制计数。
        val idempotent = rawRatio != null && rawRatio == v && rawTemp != null && rawTemp == temp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksaffronMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        rawTemp = temp

        recomputeGolden()
        // 褐变由温度闸门判定；占比事件只回读快照标记，不重复累计褐变计数，避免同态双计。
        browned = tempKnown && temp > BROWN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksaffronMark.CLAMPED
            }
            browned -> {
                degraded = true
                stats = stats.copy(brownedCount = stats.brownedCount + 1)
                lastMark = InksaffronMark.BROWNED
            }
            else -> lastMark = InksaffronMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(n: Int): SaffronState {
        if (stage == InksaffronStage.Failed) {
            return reject()
        }
        // 判据⑥：未设花丝时温度上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温度同占比幂等，早退不改状态。
        val idempotent = rawTemp != null && rawTemp == n && rawRatio != null && rawRatio == ratio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksaffronMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TEMP_MIN || n > TEMP_MAX
        temp = n.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = n

        recomputeGolden()
        browned = temp > BROWN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InksaffronMark.CLAMPED
        } else if (browned) {
            degraded = true
            stats = stats.copy(brownedCount = stats.brownedCount + 1)
            lastMark = InksaffronMark.BROWNED
        } else {
            lastMark = InksaffronMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：金黄 = min(1, 花丝×0.7 + (100-温)/70×0.3)，再钳到 [0, 1]。 */
    private fun recomputeGolden() {
        val ratioPart = ratio * RATIO_WEIGHT
        val tempPart = (TEMP_FULL - temp.toFloat()) / TEMP_SPAN * TEMP_WEIGHT
        val rawGolden = ratioPart + tempPart
        golden = min(GOLDEN_MAX, rawGolden.coerceIn(GOLDEN_MIN, GOLDEN_MAX))
    }

    private fun onReset(): SaffronState {
        ratio = RATIO_MIN
        temp = TEMP_MIN
        ratioKnown = false
        tempKnown = false
        browned = false
        golden = 0f
        rawRatio = null
        rawTemp = null
        degraded = false
        stage = InksaffronStage.Empty
        reason = null
        lastMark = InksaffronMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksaffronStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InksaffronStage.Empty
            degraded -> InksaffronStage.Degraded
            else -> InksaffronStage.Ready
        }
    }

    private fun reject(): SaffronState {
        lastMark = InksaffronMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksaffronStage.Failed
        lastMark = InksaffronMark.INVALID
    }

    private fun publish(): SaffronState {
        state = SaffronState(
            spec = SaffronSpec(threadRatio = ratio, steepTempC = temp),
            golden = golden,
            browned = browned,
        )
        return state
    }
}
