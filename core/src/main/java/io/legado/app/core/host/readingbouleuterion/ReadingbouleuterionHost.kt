package io.legado.app.core.host.readingbouleuterion

import io.legado.app.core.host.readingbouleuterion.BouleuterionSpec
import io.legado.app.core.host.readingbouleuterion.BouleuterionState
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionEvent
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionMark
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionStage
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionStats
import kotlin.math.min

/**
 * 阅读议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数 / 讲台钳制、
 * 声场辐射折算与视线遮挡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatRings 钳到 [2, 16]，越界计 clamped。
 * - ② daisHeightMm 钳到 [200, 2000]，越界计 clamped。
 * - ③ projection = min(1, 圈数/16×0.6 + 讲台/2000×0.4)，钳到 [0, 1]。
 * - ④ daisHeightMm > 1200 时 sightBlocked=true，计 sightBlocked。
 * - ⑤ 同圈数同讲台幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sightBlocked）/ Empty（未设圈数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingbouleuterionHost {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val RING_MIN = 2

        /** 圈数上限（判据①）。 */
        const val RING_MAX = 16

        /** 圈数折算基准：16 圈时圈数项为 1（判据③）。 */
        const val RING_BASE = 16f

        /** 圈数项权重（判据③）。 */
        const val RING_WEIGHT = 0.6f

        /** 讲台下限（毫米，判据②）。 */
        const val DAIS_MIN = 200

        /** 讲台上限（毫米，判据②）。 */
        const val DAIS_MAX = 2000

        /** 讲台折算基准：2000mm 时讲台项为 1（判据③）。 */
        const val DAIS_BASE = 2000f

        /** 讲台项权重（判据③）。 */
        const val DAIS_WEIGHT = 0.4f

        /** 声场辐射下限（判据③）。 */
        const val PROJ_MIN = 0f

        /** 声场辐射上限（判据③）。 */
        const val PROJ_MAX = 1f

        /** 视线遮挡闸门：讲台高严格大于 1200mm 才计入遮挡（判据④）。 */
        const val SIGHT_GATE = 1200
    }

    /** 当前厅座快照（不可变，外部只读）。 */
    var state: BouleuterionState = BouleuterionState(
        spec = BouleuterionSpec(seatRings = RING_MIN, daisHeightMm = DAIS_MIN),
        projection = 0f,
        sightBlocked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbouleuterionStage = ReadingbouleuterionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbouleuterionMark = ReadingbouleuterionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbouleuterionStats = ReadingbouleuterionStats.Empty
        private set

    /** 当前圈数（已钳制）。 */
    private var rings: Int = RING_MIN

    /** 当前讲台（已钳制）。 */
    private var dais: Int = DAIS_MIN

    /** 是否已设圈数（判据⑥ Empty 口径）。 */
    private var ringsKnown: Boolean = false

    /** 当前遮挡标记（快照回读）。 */
    private var sightBlocked: Boolean = false

    /** 当前声场辐射（快照回读）。 */
    private var projection: Float = 0f

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var rawRings: Int? = null

    /** 上一条原始讲台；用于判据⑤幂等比对。 */
    private var rawDais: Int? = null

    /** 降级置位：发生过 clamped / sightBlocked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbouleuterionEvent): BouleuterionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbouleuterionEvent.SetRings -> onSetRings(event.n)
            is ReadingbouleuterionEvent.SetDais -> onSetDais(event.v)
            ReadingbouleuterionEvent.Reset -> onReset()
        }
    }

    private fun onSetRings(n: Int): BouleuterionState {
        if (stage == ReadingbouleuterionStage.Failed) {
            return reject()
        }
        ringsKnown = true

        // 判据⑤：连续同圈数同讲台幂等，早退不改状态，避免重复累加遮挡 / 钳制计数。
        val idempotent = rawRings != null && rawRings == n && rawDais != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbouleuterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RING_MIN || n > RING_MAX
        rings = n.coerceIn(RING_MIN, RING_MAX)
        rawRings = n

        recomputeProjection()
        // 遮挡由讲台闸门判定：圈数事件只回读快照标记，不重复累计遮挡计数，避免同态双计。
        sightBlocked = dais > SIGHT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbouleuterionMark.CLAMPED
            }
            sightBlocked -> {
                degraded = true
                stats = stats.copy(sightBlockedCount = stats.sightBlockedCount + 1)
                lastMark = ReadingbouleuterionMark.SIGHTBLOCKED
            }
            else -> lastMark = ReadingbouleuterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDais(v: Int): BouleuterionState {
        if (stage == ReadingbouleuterionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设圈数时讲台上报被拒，快照保持 Empty。
        if (!ringsKnown) {
            return reject()
        }

        // 判据⑤：连续同讲台同圈数幂等，早退不改状态。
        val idempotent = rawRings != null && rawDais != null && rawDais == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbouleuterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DAIS_MIN || v > DAIS_MAX
        dais = v.coerceIn(DAIS_MIN, DAIS_MAX)
        rawDais = v

        recomputeProjection()
        sightBlocked = dais > SIGHT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbouleuterionMark.CLAMPED
            }
            sightBlocked -> {
                degraded = true
                stats = stats.copy(sightBlockedCount = stats.sightBlockedCount + 1)
                lastMark = ReadingbouleuterionMark.SIGHTBLOCKED
            }
            else -> lastMark = ReadingbouleuterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：声场辐射 = min(1, 圈数/16×0.6 + 讲台/2000×0.4)，再钳到 [0, 1]。 */
    private fun recomputeProjection() {
        val ringPart = rings.toFloat() / RING_BASE * RING_WEIGHT
        val daisPart = dais.toFloat() / DAIS_BASE * DAIS_WEIGHT
        val rawProjection = ringPart + daisPart
        projection = min(PROJ_MAX, rawProjection.coerceIn(PROJ_MIN, PROJ_MAX))
    }

    private fun onReset(): BouleuterionState {
        rings = RING_MIN
        dais = DAIS_MIN
        ringsKnown = false
        sightBlocked = false
        projection = 0f
        rawRings = null
        rawDais = null
        degraded = false
        stage = ReadingbouleuterionStage.Empty
        reason = null
        lastMark = ReadingbouleuterionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbouleuterionStage.Failed) {
            return
        }
        stage = when {
            !ringsKnown -> ReadingbouleuterionStage.Empty
            degraded -> ReadingbouleuterionStage.Degraded
            else -> ReadingbouleuterionStage.Ready
        }
    }

    private fun reject(): BouleuterionState {
        lastMark = ReadingbouleuterionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ReadingbouleuterionStage.Failed
        lastMark = ReadingbouleuterionMark.INVALID
    }

    private fun publish(): BouleuterionState {
        state = BouleuterionState(
            spec = BouleuterionSpec(seatRings = rings, daisHeightMm = dais),
            projection = projection,
            sightBlocked = sightBlocked,
        )
        return state
    }
}
