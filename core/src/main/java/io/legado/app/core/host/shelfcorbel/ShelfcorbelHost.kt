package io.legado.app.core.host.shelfcorbel

import io.legado.app.core.host.shelfcorbel.CorbelSpec
import io.legado.app.core.host.shelfcorbel.CorbelState
import io.legado.app.core.host.shelfcorbel.ShelfcorbelEvent
import io.legado.app.core.host.shelfcorbel.ShelfcorbelMark
import io.legado.app.core.host.shelfcorbel.ShelfcorbelStage
import io.legado.app.core.host.shelfcorbel.ShelfcorbelStats

/**
 * 挑檐石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，出挑 / 承重钳制、
 * 托举力折算与开裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① projectionMm 钳到 [20, 600]，越界计 clamped。
 * - ② loadKg 钳到 [0, 800]，越界计 clamped。
 * - ③ bearing = (1 - (出挑/600×0.4 + 承重/800×0.6)).coerceIn(0, 1)，不额外乘权重。
 * - ④ loadKg > 600 时 cracked=true，计 cracked。
 * - ⑤ 同出挑同承重幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cracked）/ Empty（未设出挑）/ Failed。
 */
class ShelfcorbelHost {

    private companion object {
        /** 出挑深度下限（毫米，判据①）。 */
        const val PROJ_MIN = 20f

        /** 出挑深度上限（毫米，判据①）。 */
        const val PROJ_MAX = 600f

        /** 承重下限（千克，判据②）。 */
        const val LOAD_MIN = 0f

        /** 承重上限（千克，判据②）。 */
        const val LOAD_MAX = 800f

        /** 出挑满档基准：600mm 时出挑项为 1（判据③）。 */
        const val PROJ_FULL = 600f

        /** 承重满档基准：800kg 时承重项为 1（判据③）。 */
        const val LOAD_FULL = 800f

        /** 出挑项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.4f

        /** 承重项权重（判据③）。 */
        const val LOAD_WEIGHT = 0.6f

        /** 托举力下限（判据③）。 */
        const val BEARING_MIN = 0f

        /** 托举力上限（判据③）。 */
        const val BEARING_MAX = 1f

        /** 开裂承重闸门：承重严格大于 600kg 才计入（判据④）。 */
        const val CRACKED_LOAD_GATE = 600f
    }

    /** 当前挑檐石快照（不可变，外部只读）。 */
    var state: CorbelState = CorbelState(
        spec = CorbelSpec(projectionMm = PROJ_MIN, loadKg = LOAD_MIN),
        bearing = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcorbelStage = ShelfcorbelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcorbelMark = ShelfcorbelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcorbelStats = ShelfcorbelStats.Empty
        private set

    /** 当前出挑深度（已钳制）。 */
    private var proj: Float = PROJ_MIN

    /** 当前承重（已钳制）。 */
    private var load: Float = LOAD_MIN

    /** 是否已设出挑（判据⑥ Empty 口径）。 */
    private var projKnown: Boolean = false

    /** 是否已设承重；未设前不触发开裂标记，避免空数据误报。 */
    private var loadKnown: Boolean = false

    /** 当前开裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 当前托举力（快照回读）。 */
    private var bearing: Float = 0f

    /** 上一条原始出挑深度；用于判据⑤幂等比对。 */
    private var rawProj: Float? = null

    /** 上一条原始承重；用于判据⑤幂等比对。 */
    private var rawLoad: Float? = null

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcorbelEvent): CorbelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcorbelEvent.SetProjection -> onSetProjection(event.v)
            is ShelfcorbelEvent.SetLoad -> onSetLoad(event.v)
            ShelfcorbelEvent.Reset -> onReset()
        }
    }

    private fun onSetProjection(v: Float): CorbelState {
        if (stage == ShelfcorbelStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("出挑深度非有限值：$v")
            return state
        }
        projKnown = true

        // 判据⑤：连续同出挑同承重幂等，早退不改状态，避免重复累加开裂 / 钳制计数。
        val idempotent = rawProj != null && rawProj == v && rawLoad != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcorbelMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PROJ_MIN || v > PROJ_MAX
        proj = v.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProj = v

        recomputeBearing()
        // 开裂由承重闸门共同判定：出挑事件只回读快照标记，不重复累计开裂计数，避免同态双计。
        cracked = loadKnown && load > CRACKED_LOAD_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfcorbelMark.CLAMPED
        } else {
            lastMark = ShelfcorbelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLoad(v: Float): CorbelState {
        if (stage == ShelfcorbelStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("承重非有限值：$v")
            return state
        }
        // 判据⑥：未设出挑时承重上报被拒，快照保持 Empty。
        if (!projKnown) {
            return reject()
        }
        loadKnown = true

        // 判据⑤：连续同承重同出挑幂等，早退不改状态。
        val idempotent = rawProj != null && rawLoad != null && rawLoad == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcorbelMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < LOAD_MIN || v > LOAD_MAX
        load = v.coerceIn(LOAD_MIN, LOAD_MAX)
        rawLoad = v

        recomputeBearing()
        cracked = load > CRACKED_LOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcorbelMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelfcorbelMark.CRACKED
            }
            else -> lastMark = ShelfcorbelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：bearing = (1 - (出挑/600×0.4 + 承重/800×0.6))，再钳到 [0, 1]。 */
    private fun recomputeBearing() {
        val projPart = proj / PROJ_FULL * PROJ_WEIGHT
        val loadPart = load / LOAD_FULL * LOAD_WEIGHT
        bearing = (1f - (projPart + loadPart)).coerceIn(BEARING_MIN, BEARING_MAX)
    }

    private fun onReset(): CorbelState {
        proj = PROJ_MIN
        load = LOAD_MIN
        projKnown = false
        loadKnown = false
        cracked = false
        bearing = 0f
        rawProj = null
        rawLoad = null
        degraded = false
        stage = ShelfcorbelStage.Empty
        reason = null
        lastMark = ShelfcorbelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcorbelStage.Failed) {
            return
        }
        stage = when {
            !projKnown -> ShelfcorbelStage.Empty
            degraded -> ShelfcorbelStage.Degraded
            else -> ShelfcorbelStage.Ready
        }
    }

    private fun reject(): CorbelState {
        lastMark = ShelfcorbelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcorbelStage.Failed
        lastMark = ShelfcorbelMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CorbelState {
        state = CorbelState(
            spec = CorbelSpec(projectionMm = proj, loadKg = load),
            bearing = bearing,
            cracked = cracked,
        )
        return state
    }
}
