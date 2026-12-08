package io.legado.app.core.host.readingrefectorium

import kotlin.math.min

/**
 * 阅读修习食堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，长桌钳制、
 * 补给折算与拥塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① longTableCount 钳到 [1, 20]，越界计 clamped。
 * - ② pickupHatchCount 钳到 [1, 10]，越界计 clamped。
 * - ③ supply = min(1, 长桌/20×0.5 + 取书口/10×0.5)，钳到 [0, 1]。
 * - ④ 长桌数 / 取书口数 > 4 时 jammed=true，计 jammed。
 * - ⑤ 同长桌同取书口幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / jammed）/ Empty（未设长桌）/ Failed。
 */
class ReadingrefectoriumHost {

    private companion object {
        /** 长桌数下限（判据①）。 */
        const val TABLE_MIN = 1

        /** 长桌数上限（判据①）。 */
        const val TABLE_MAX = 20

        /** 取书口数下限（判据②）。 */
        const val HATCH_MIN = 1

        /** 取书口数上限（判据②）。 */
        const val HATCH_MAX = 10

        /** 长桌折算分母：满补给对应长桌 20（判据③）。 */
        const val TABLE_BASE = 20f

        /** 取书口折算分母：满补给对应取书口 10（判据③）。 */
        const val HATCH_BASE = 10f

        /** 长桌权重（判据③）。 */
        const val TABLE_WEIGHT = 0.5f

        /** 取书口权重（判据③）。 */
        const val HATCH_WEIGHT = 0.5f

        /** 补给归一上限（判据③）。 */
        const val SUPPLY_MAX = 1f

        /** 拥塞闸门：桌口比严格大于该值判拥塞（判据④）。 */
        const val JAMMED_GATE = 4f
    }

    /** 当前食堂快照（不可变，外部只读）。 */
    var state: RefectoriumState = RefectoriumState(
        spec = RefectoriumSpec(longTableCount = 0, pickupHatchCount = 0),
        supply = 0f,
        jammed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingrefectoriumStage = ReadingrefectoriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingrefectoriumMark = ReadingrefectoriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingrefectoriumStats = ReadingrefectoriumStats.Empty
        private set

    /** 当前长桌数（已钳制）。 */
    private var tables: Int = 0

    /** 当前取书口数（已钳制）。 */
    private var hatches: Int = 0

    /** 是否已设长桌（判据⑥ Empty 口径）。 */
    private var tablesKnown: Boolean = false

    /** 是否已设取书口（拥塞比除法守卫，避免除零）。 */
    private var hatchesKnown: Boolean = false

    /** 当前拥塞标记（快照回读）。 */
    private var jammed: Boolean = false

    /** 当前补给（快照回读）。 */
    private var supply: Float = 0f

    /** 上一条原始长桌数；用于判据⑤幂等比对。 */
    private var rawTables: Int? = null

    /** 上一条原始取书口数；用于判据⑤幂等比对。 */
    private var rawHatches: Int? = null

    /** 降级置位：发生过 clamped / jammed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧拥塞标记：边沿触发计数，false→true 才累计 jammedCount。 */
    private var wasJammed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingrefectoriumEvent): RefectoriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingrefectoriumEvent.SetTables -> onSetTables(event.n)
            is ReadingrefectoriumEvent.SetHatches -> onSetHatches(event.h)
            ReadingrefectoriumEvent.Reset -> onReset()
        }
    }

    private fun onSetTables(n: Int): RefectoriumState {
        if (stage == ReadingrefectoriumStage.Failed) {
            return reject()
        }
        tablesKnown = true

        // 判据⑤：连续同长桌同取书口幂等，早退不改状态，避免重复累加拥塞 / 钳制计数。
        val idempotent = rawTables != null && rawTables == n && rawHatches != null && rawHatches == hatches
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingrefectoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TABLE_MIN || n > TABLE_MAX
        tables = n.coerceIn(TABLE_MIN, TABLE_MAX)
        rawTables = n
        rawHatches = hatches

        recomputeSupply()
        commitJammedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingrefectoriumMark.CLAMPED
            }
            jammed -> {
                degraded = true
                lastMark = ReadingrefectoriumMark.JAMMED
            }
            else -> lastMark = ReadingrefectoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHatches(h: Int): RefectoriumState {
        if (stage == ReadingrefectoriumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设长桌时取书口上报被拒，快照保持 Empty。
        if (!tablesKnown) {
            return reject()
        }

        // 判据⑤：连续同取书口同长桌幂等，早退不改状态。
        val idempotent = rawTables != null && rawHatches != null && rawHatches == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingrefectoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HATCH_MIN || h > HATCH_MAX
        hatches = h.coerceIn(HATCH_MIN, HATCH_MAX)
        rawHatches = h
        hatchesKnown = true

        recomputeSupply()
        commitJammedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingrefectoriumMark.CLAMPED
            }
            jammed -> {
                degraded = true
                lastMark = ReadingrefectoriumMark.JAMMED
            }
            else -> lastMark = ReadingrefectoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RefectoriumState {
        tables = 0
        hatches = 0
        tablesKnown = false
        hatchesKnown = false
        jammed = false
        wasJammed = false
        supply = 0f
        rawTables = null
        rawHatches = null
        degraded = false
        stage = ReadingrefectoriumStage.Empty
        reason = null
        lastMark = ReadingrefectoriumMark.PLAIN
        return publish()
    }

    /** 判据③：补给 = min(1, 长桌/20×0.5 + 取书口/10×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSupply() {
        val tableRatio = tables.toFloat() / TABLE_BASE
        val hatchRatio = hatches.toFloat() / HATCH_BASE
        val raw = tableRatio * TABLE_WEIGHT + hatchRatio * HATCH_WEIGHT
        supply = min(SUPPLY_MAX, raw.coerceIn(0f, SUPPLY_MAX))
        jammed = hatchesKnown && tables.toFloat() / hatches.toFloat() > JAMMED_GATE
    }

    /** 拥塞为桌口合取派生：边沿触发，仅 false→true 累计一次，避免同条记录双计。 */
    private fun commitJammedTransition() {
        if (jammed && !wasJammed) {
            stats = stats.copy(jammedCount = stats.jammedCount + 1)
        }
        wasJammed = jammed
    }

    private fun refreshStage() {
        if (stage == ReadingrefectoriumStage.Failed) {
            return
        }
        stage = when {
            !tablesKnown -> ReadingrefectoriumStage.Empty
            degraded -> ReadingrefectoriumStage.Degraded
            else -> ReadingrefectoriumStage.Ready
        }
    }

    private fun reject(): RefectoriumState {
        lastMark = ReadingrefectoriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingrefectoriumStage.Failed
        lastMark = ReadingrefectoriumMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): RefectoriumState {
        state = RefectoriumState(
            spec = RefectoriumSpec(longTableCount = tables, pickupHatchCount = hatches),
            supply = supply,
            jammed = jammed,
        )
        return state
    }
}
