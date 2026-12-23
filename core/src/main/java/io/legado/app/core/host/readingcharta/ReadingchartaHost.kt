package io.legado.app.core.host.readingcharta

import io.legado.app.core.host.readingcharta.ChartaSpec
import io.legado.app.core.host.readingcharta.ChartaState
import io.legado.app.core.host.readingcharta.ReadingchartaEvent
import io.legado.app.core.host.readingcharta.ReadingchartaMark
import io.legado.app.core.host.readingcharta.ReadingchartaStage
import io.legado.app.core.host.readingcharta.ReadingchartaStats

/**
 * 纸卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纸张数 / 架宽钳制与
 * 缠结判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sheets 钳到 [1, 40]，越界计 clamped。
 * - ② rackMm 钳到 [300, 1200]，越界计 clamped；未设纸张数时先到的架宽事件被拒。
 * - ③ tidy = 架宽/1200×0.6 + (40 − 纸张数)/39×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ rackMm < 450 时 tangled=true，计 tangled。
 * - ⑤ 同 sheets / rack 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / tangled）/ Empty（未设纸张数）/ Failed。
 */
class ReadingchartaHost {

    private companion object {
        /** 纸张数下限（判据①）。 */
        const val SHEETS_MIN = 1

        /** 纸张数上限（判据①）。 */
        const val SHEETS_MAX = 40

        /** 架宽下限（判据②）。 */
        const val RACK_MIN = 300

        /** 架宽上限（判据②）。 */
        const val RACK_MAX = 1200

        /** 缠结阈值：架宽严格小于此值判 tangled（判据④）。 */
        const val TANGLED_BELOW = 450

        /** 架宽折合整齐度权重（判据③）。 */
        const val WEIGHT_RACK = 0.6f

        /** 纸张数折合整齐度权重（判据③）。 */
        const val WEIGHT_SHEETS = 0.4f
    }

    /** 当前纸卷快照（不可变，外部只读）；未设纸张数时规格为零值。 */
    var state: ChartaState = ChartaState(
        spec = ChartaSpec(sheets = 0, rackMm = 0),
        tidy = 0f,
        tangled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingchartaStage = ReadingchartaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingchartaMark = ReadingchartaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingchartaStats = ReadingchartaStats.Empty
        private set

    /** 当前纸张数；null 表示未设纸张数（Empty）。 */
    private var sheets: Int? = null

    /** 当前架宽（判据②）。 */
    private var rack: Int = 0

    /** 是否已设过纸张数；未设落 Empty（判据⑥）。 */
    private var sheetsSet: Boolean = false

    /** 架宽是否已设过；用于区分首次下发与同值幂等。 */
    private var rackSet: Boolean = false

    /** 降级置位：发生过 clamped / tangled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingchartaEvent): ChartaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingchartaEvent.SetSheets -> onSetSheets(event.n)
            is ReadingchartaEvent.SetRack -> onSetRack(event.mm)
            is ReadingchartaEvent.Reset -> onReset()
        }
    }

    private fun onSetSheets(raw: Int): ChartaState {
        if (stage == ReadingchartaStage.Failed) {
            return reject()
        }
        val stored = sheets
        if (sheetsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SHEETS_MIN || raw > SHEETS_MAX
        sheets = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        sheetsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingchartaMark.CLAMPED else ReadingchartaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRack(raw: Int): ChartaState {
        if (stage == ReadingchartaStage.Failed) {
            return reject()
        }
        if (!sheetsSet) {
            return reject()
        }
        if (rackSet && raw == rack) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < RACK_MIN || raw > RACK_MAX
        rack = raw.coerceIn(RACK_MIN, RACK_MAX)
        rackSet = true
        val tangled = rack < TANGLED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (tangled) {
            degraded = true
            stats = stats.copy(tangledCount = stats.tangledCount + 1)
        }
        lastMark = when {
            tangled -> ReadingchartaMark.TANGLED
            clamped -> ReadingchartaMark.CLAMPED
            else -> ReadingchartaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ChartaState {
        sheets = null
        rack = 0
        sheetsSet = false
        rackSet = false
        degraded = false
        reason = null
        stage = ReadingchartaStage.Empty
        lastMark = ReadingchartaMark.PLAIN
        return publish()
    }

    /** 整齐度：架宽/1200×0.6 + (40 − 纸张数)/39×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun tidyOf(): Float {
        val rackPart = rack / 1200f * WEIGHT_RACK
        val sheetsPart = (40 - (sheets ?: 0)).toFloat() / 39f * WEIGHT_SHEETS
        val raw = minOf(1f, rackPart + sheetsPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 缠结：架宽严格小于 450（判据④）。 */
    private fun tangledOf(): Boolean = rack < TANGLED_BELOW

    private fun refreshStage() {
        if (stage == ReadingchartaStage.Failed) {
            return
        }
        stage = when {
            !sheetsSet -> ReadingchartaStage.Empty
            degraded -> ReadingchartaStage.Degraded
            else -> ReadingchartaStage.Ready
        }
    }

    private fun reject(): ChartaState {
        lastMark = ReadingchartaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ChartaState {
        val spec = ChartaSpec(sheets = sheets ?: 0, rackMm = rack)
        state = ChartaState(spec = spec, tidy = tidyOf(), tangled = tangledOf())
        return state
    }
}
