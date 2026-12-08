package io.legado.app.core.host.shelfcymatium

import kotlin.math.min

/**
 * 反曲线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧背 / 挑檐钳制、
 * 浪形过渡折算与折损判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ogeeHeightMm 钳到 [4, 60]，越界计 clamped。
 * - ② projectionMm 钳到 [2, 40]，越界计 clamped。
 * - ③ wave = min(1, 弧背/60×0.6 + 挑檐/40×0.4)，钳到 [0, 1]。
 * - ④ projectionMm×2 < ogeeHeightMm 时 fractured=true，计 fractured。
 * - ⑤ 同弧背同挑檐幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / fractured）/ Empty（未设弧背）/ Failed。
 */
class ShelfcymatiumHost {

    private companion object {
        /** 弧背高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 4f

        /** 弧背高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 60f

        /** 弧背折算基准：60mm 时弧背项为 1（判据③）。 */
        const val HEIGHT_BASE = 60f

        /** 弧背项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 挑檐量下限（毫米，判据②）。 */
        const val PROJ_MIN = 2f

        /** 挑檐量上限（毫米，判据②）。 */
        const val PROJ_MAX = 40f

        /** 挑檐折算基准：40mm 时挑檐项为 1（判据③）。 */
        const val PROJ_BASE = 40f

        /** 挑檐项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.4f

        /** 浪形过渡下限（判据③）。 */
        const val WAVE_MIN = 0f

        /** 浪形过渡上限（判据③）。 */
        const val WAVE_MAX = 1f

        /** 折损闸门倍数：挑檐量×2 严格小于弧背高才计入折损（判据④）。 */
        const val FRACTURE_PROJ_MULT = 2f
    }

    /** 当前反曲线脚快照（不可变，外部只读）。 */
    var state: CymatiumState = CymatiumState(
        spec = CymatiumSpec(ogeeHeightMm = HEIGHT_MIN, projectionMm = PROJ_MIN),
        wave = 0f,
        fractured = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcymatiumStage = ShelfcymatiumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcymatiumMark = ShelfcymatiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcymatiumStats = ShelfcymatiumStats.Empty
        private set

    /** 当前弧背高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前挑檐量（已钳制）。 */
    private var projection: Float = PROJ_MIN

    /** 是否已设弧背（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设挑檐；未设前不触发折损标记，避免空数据误报。 */
    private var projectionKnown: Boolean = false

    /** 当前折损标记（快照回读）。 */
    private var fractured: Boolean = false

    /** 当前浪形过渡（快照回读）。 */
    private var wave: Float = 0f

    /** 上一条原始弧背高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始挑檐量；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 降级置位：发生过 clamped / fractured 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcymatiumEvent): CymatiumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcymatiumEvent.SetHeight -> onSetHeight(event.v)
            is ShelfcymatiumEvent.SetProjection -> onSetProjection(event.v)
            ShelfcymatiumEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): CymatiumState {
        if (stage == ShelfcymatiumStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("弧背高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同弧背同挑檐幂等，早退不改状态，避免重复累加折损 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == v && rawProjection != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcymatiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeWave()
        // 折损由挑檐与弧背双闸门判定：弧背事件只回读快照标记，不重复累计折损计数，避免同态双计。
        fractured = projectionKnown && projection * FRACTURE_PROJ_MULT < height
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfcymatiumMark.CLAMPED
        } else {
            lastMark = ShelfcymatiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(v: Float): CymatiumState {
        if (stage == ShelfcymatiumStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("挑檐非有限值：$v")
            return state
        }
        // 判据⑥：未设弧背时挑檐上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        projectionKnown = true

        // 判据⑤：连续同挑檐同弧背幂等，早退不改状态。
        val idempotent = rawHeight != null && rawProjection != null && rawProjection == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcymatiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PROJ_MIN || v > PROJ_MAX
        projection = v.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProjection = v

        recomputeWave()
        fractured = projection * FRACTURE_PROJ_MULT < height
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcymatiumMark.CLAMPED
            }
            fractured -> {
                degraded = true
                stats = stats.copy(fracturedCount = stats.fracturedCount + 1)
                lastMark = ShelfcymatiumMark.FRACTURED
            }
            else -> lastMark = ShelfcymatiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：浪形过渡 = min(1, 弧背/60×0.6 + 挑檐/40×0.4)，再钳到 [0, 1]。 */
    private fun recomputeWave() {
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val projPart = projection / PROJ_BASE * PROJ_WEIGHT
        val rawWave = heightPart + projPart
        wave = min(WAVE_MAX, rawWave.coerceIn(WAVE_MIN, WAVE_MAX))
    }

    private fun onReset(): CymatiumState {
        height = HEIGHT_MIN
        projection = PROJ_MIN
        heightKnown = false
        projectionKnown = false
        fractured = false
        wave = 0f
        rawHeight = null
        rawProjection = null
        degraded = false
        stage = ShelfcymatiumStage.Empty
        reason = null
        lastMark = ShelfcymatiumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcymatiumStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfcymatiumStage.Empty
            degraded -> ShelfcymatiumStage.Degraded
            else -> ShelfcymatiumStage.Ready
        }
    }

    private fun reject(): CymatiumState {
        lastMark = ShelfcymatiumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcymatiumStage.Failed
        lastMark = ShelfcymatiumMark.INVALID
    }

    private fun publish(): CymatiumState {
        state = CymatiumState(
            spec = CymatiumSpec(ogeeHeightMm = height, projectionMm = projection),
            wave = wave,
            fractured = fractured,
        )
        return state
    }
}
