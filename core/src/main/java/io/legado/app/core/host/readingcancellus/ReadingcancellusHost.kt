package io.legado.app.core.host.readingcancellus

import kotlin.math.min

/**
 * 栏格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格数 / 透光率钳制、
 * 清晰度折算与憋闷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cells 钳到 [1, 12]，越界计 clamped。
 * - ② lightPct 钳到 [0, 100]，越界计 clamped。
 * - ③ clarity = min(1, 格数/12×0.4 + 透光/100×0.6)，再钳到 [0, 1]。
 * - ④ clarity < 0.3f 时 stuffy=true，计 stuffy。
 * - ⑤ 同格数同透光幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stuffy）/ Empty（未设格数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingcancellusHost {

    private companion object {

        /** 格数下限（判据①）。 */
        const val CELL_MIN = 1

        /** 格数上限（判据①）。 */
        const val CELL_MAX = 12

        /** 透光率下限（判据②）。 */
        const val LIGHT_MIN = 0

        /** 透光率上限（判据②）。 */
        const val LIGHT_MAX = 100

        /** 憋闷闸门：清晰度严格小于此值才计入憋闷（判据④）。 */
        const val STUFFY_GATE = 0.3f

        /** 格数折合清晰度权重（判据③）。 */
        const val WEIGHT_CELL = 0.4f

        /** 透光率折合清晰度权重（判据③）。 */
        const val WEIGHT_LIGHT = 0.6f
    }

    /** 当前栏格快照（不可变，外部只读）。 */
    var state: CancellusState = CancellusState(
        spec = CancellusSpec(cells = CELL_MIN, lightPct = LIGHT_MIN),
        clarity = 0f,
        stuffy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcancellusStage = ReadingcancellusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcancellusMark = ReadingcancellusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcancellusStats = ReadingcancellusStats.Empty
        private set

    /** 当前格数（已钳制）。 */
    private var cells: Int = CELL_MIN

    /** 当前透光率（已钳制）。 */
    private var light: Int = LIGHT_MIN

    /** 是否已设格数（判据⑥ Empty 口径）。 */
    private var cellsKnown: Boolean = false

    /** 是否已设透光率；憋闷判定需两维齐套（判据④）。 */
    private var lightSet: Boolean = false

    /** 当前憋闷标记（快照回读）。 */
    private var stuffy: Boolean = false

    /** 当前清晰度（快照回读）。 */
    private var clarity: Float = 0f

    /** 上一条原始格数；用于判据⑤幂等比对。 */
    private var rawCells: Int? = null

    /** 上一条原始透光率；用于判据⑤幂等比对。 */
    private var rawLight: Int? = null

    /** 降级置位：发生过 clamped / stuffy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CancellusEvent): CancellusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CancellusEvent.SetCells -> onSetCells(event.n)
            is CancellusEvent.SetLight -> onSetLight(event.pct)
            CancellusEvent.Reset -> onReset()
        }
    }

    private fun onSetCells(n: Int): CancellusState {
        if (stage == ReadingcancellusStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同格数同透光幂等，早退不改状态，避免重复累计憋闷 / 钳制计数。
        val idempotent = rawCells != null && rawCells == n && rawLight != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcancellusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CELL_MIN || n > CELL_MAX
        cells = n.coerceIn(CELL_MIN, CELL_MAX)
        rawCells = n
        cellsKnown = true

        recomputeClarity()
        // 判据④：次维透光未上报时不据默认零值判憋闷；齐套后按 false→true 跃迁落账一次。
        val wasStuffy = stuffy
        val stuffyNow = lightSet && clarity < STUFFY_GATE
        stuffy = stuffyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcancellusMark.CLAMPED
            }
            stuffyNow -> {
                degraded = true
                if (!wasStuffy) {
                    stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                }
                lastMark = ReadingcancellusMark.STUFFY
            }
            else -> lastMark = ReadingcancellusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLight(pct: Int): CancellusState {
        if (stage == ReadingcancellusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格数时透光率上报被拒，快照保持 Empty。
        if (!cellsKnown) {
            return reject()
        }

        // 判据⑤：连续同透光同格数幂等，早退不改状态。
        val idempotent = rawCells != null && rawLight != null && rawLight == pct
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcancellusMark.IDEMPOTENT
            return publish()
        }

        val clamped = pct < LIGHT_MIN || pct > LIGHT_MAX
        light = pct.coerceIn(LIGHT_MIN, LIGHT_MAX)
        lightSet = true
        rawLight = pct

        recomputeClarity()
        val wasStuffy = stuffy
        val stuffyNow = clarity < STUFFY_GATE
        stuffy = stuffyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcancellusMark.CLAMPED
            }
            stuffyNow -> {
                degraded = true
                if (!wasStuffy) {
                    stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                }
                lastMark = ReadingcancellusMark.STUFFY
            }
            else -> lastMark = ReadingcancellusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：clarity = min(1, 格数/12×0.4 + 透光/100×0.6)，再钳到 [0, 1]。 */
    private fun recomputeClarity() {
        val cellPart = cells.toFloat() / CELL_MAX.toFloat() * WEIGHT_CELL
        val lightPart = light.toFloat() / LIGHT_MAX.toFloat() * WEIGHT_LIGHT
        clarity = min(1f, cellPart + lightPart).coerceIn(0f, 1f)
    }

    private fun onReset(): CancellusState {
        cells = CELL_MIN
        light = LIGHT_MIN
        cellsKnown = false
        lightSet = false
        stuffy = false
        clarity = 0f
        rawCells = null
        rawLight = null
        degraded = false
        stage = ReadingcancellusStage.Empty
        reason = null
        lastMark = ReadingcancellusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcancellusStage.Failed) {
            return
        }
        stage = when {
            !cellsKnown -> ReadingcancellusStage.Empty
            degraded -> ReadingcancellusStage.Degraded
            else -> ReadingcancellusStage.Ready
        }
    }

    private fun reject(): CancellusState {
        lastMark = ReadingcancellusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ReadingcancellusStage.Failed
        lastMark = ReadingcancellusMark.INVALID
    }

    private fun publish(): CancellusState {
        state = CancellusState(
            spec = CancellusSpec(cells = cells, lightPct = light),
            clarity = clarity,
            stuffy = stuffy,
        )
        return state
    }
}
