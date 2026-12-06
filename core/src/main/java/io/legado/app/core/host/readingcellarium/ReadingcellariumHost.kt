package io.legado.app.core.host.readingcellarium

import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读酒窖藏书状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架数钳制、
 * 陈年安定感折算与霉湿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rackCount 钳到 [2, 60]，越界计 clamped。
 * - ② cellarTempC 钳到 [2, 24]，越界计 clamped。
 * - ③ calm = min(1, 架数/60×0.4 + (1 − |窖温−12|/24)×0.6)，钳到 [0, 1]。
 * - ④ cellarTempC > 20 时 musty=true，计 musty。
 * - ⑤ 同架数同窖温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / musty）/ Empty（未设架数）/ Failed。
 */
class ReadingcellariumHost {

    private companion object {
        /** 架数下限（判据①）。 */
        const val RACK_MIN = 2

        /** 架数上限（判据①）。 */
        const val RACK_MAX = 60

        /** 架数折算基准：满安定感对应 60 架（判据③）。 */
        const val RACK_BASE = 60f

        /** 窖温下限（℃，判据②）。 */
        const val TEMP_MIN = 2f

        /** 窖温上限（℃，判据②）。 */
        const val TEMP_MAX = 24f

        /** 窖温理想值：偏离该值越远温度项越低（判据③）。 */
        const val TEMP_IDEAL = 12f

        /** 窖温折算跨度：偏离 24℃ 时温度项归 0（判据③）。 */
        const val TEMP_SPAN = 24f

        /** 架数项权重（判据③）。 */
        const val RACK_WEIGHT = 0.4f

        /** 温度项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.6f

        /** 陈年安定感归一上限（判据③）。 */
        const val CALM_MAX = 1f

        /** 霉湿闸门：窖温严格大于该值才计入（判据④）。 */
        const val MUSTY_GATE = 20f
    }

    /** 当前酒窖快照（不可变，外部只读）。 */
    var state: CellariumState = CellariumState(
        spec = CellariumSpec(rackCount = 0, cellarTempC = 0f),
        calm = 0f,
        musty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcellariumStage = ReadingcellariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcellariumMark = ReadingcellariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcellariumStats = ReadingcellariumStats.Empty
        private set

    /** 当前架数（已钳制）。 */
    private var racks: Int = 0

    /** 当前窖温（已钳制）。 */
    private var tempC: Float = 0f

    /** 是否已设架数（判据⑥ Empty 口径）。 */
    private var racksKnown: Boolean = false

    /** 是否已设窖温；未设前不触发霉湿标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前霉湿标记（快照回读）。 */
    private var musty: Boolean = false

    /** 当前陈年安定感（快照回读）。 */
    private var calm: Float = 0f

    /** 上一条原始架数；用于判据⑤幂等比对。 */
    private var rawRacks: Int? = null

    /** 上一条原始窖温；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 降级置位：发生过 clamped / musty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcellariumEvent): CellariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcellariumEvent.SetRacks -> onSetRacks(event.n)
            is ReadingcellariumEvent.SetTemp -> onSetTemp(event.t)
            ReadingcellariumEvent.Reset -> onReset()
        }
    }

    private fun onSetRacks(n: Int): CellariumState {
        if (stage == ReadingcellariumStage.Failed) {
            return reject()
        }
        racksKnown = true

        // 判据⑤：连续同架数同窖温幂等，早退不改状态，避免重复累加霉湿 / 钳制计数。
        val idempotent = rawRacks != null && rawRacks == n && rawTemp != null && rawTemp == tempC
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcellariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RACK_MIN || n > RACK_MAX
        racks = n.coerceIn(RACK_MIN, RACK_MAX)
        rawRacks = n
        rawTemp = tempC

        recomputeCalm()
        // 霉湿由温度闸门判定：架数事件只回读快照标记，不重复累计霉湿计数，避免同态双计。
        musty = tempKnown && tempC > MUSTY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcellariumMark.CLAMPED
        } else {
            lastMark = ReadingcellariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): CellariumState {
        if (stage == ReadingcellariumStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("窖温非有限值：$t")
            return state
        }
        // 判据⑥：未设架数时窖温上报被拒，快照保持 Empty。
        if (!racksKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同窖温同架数幂等，早退不改状态。
        val idempotent = rawRacks != null && rawTemp != null && rawTemp == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcellariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        tempC = t.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = t

        recomputeCalm()
        musty = tempC > MUSTY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcellariumMark.CLAMPED
            }
            musty -> {
                degraded = true
                stats = stats.copy(mustyCount = stats.mustyCount + 1)
                lastMark = ReadingcellariumMark.MUSTY
            }
            else -> lastMark = ReadingcellariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：陈年安定感 = min(1, 架数/60×0.4 + (1 − |窖温−12|/24)×0.6)，再钳到 [0, 1]。 */
    private fun recomputeCalm() {
        val rackPart = racks.toFloat() / RACK_BASE * RACK_WEIGHT
        val tempPart = (1f - abs(tempC - TEMP_IDEAL) / TEMP_SPAN) * TEMP_WEIGHT
        val rawCalm = rackPart + tempPart
        calm = min(CALM_MAX, rawCalm.coerceIn(0f, CALM_MAX))
    }

    private fun onReset(): CellariumState {
        racks = 0
        tempC = 0f
        racksKnown = false
        tempKnown = false
        musty = false
        calm = 0f
        rawRacks = null
        rawTemp = null
        degraded = false
        stage = ReadingcellariumStage.Empty
        reason = null
        lastMark = ReadingcellariumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcellariumStage.Failed) {
            return
        }
        stage = when {
            !racksKnown -> ReadingcellariumStage.Empty
            degraded -> ReadingcellariumStage.Degraded
            else -> ReadingcellariumStage.Ready
        }
    }

    private fun reject(): CellariumState {
        lastMark = ReadingcellariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcellariumStage.Failed
        lastMark = ReadingcellariumMark.INVALID
    }

    private fun publish(): CellariumState {
        state = CellariumState(
            spec = CellariumSpec(rackCount = racks, cellarTempC = tempC),
            calm = calm,
            musty = musty,
        )
        return state
    }
}
