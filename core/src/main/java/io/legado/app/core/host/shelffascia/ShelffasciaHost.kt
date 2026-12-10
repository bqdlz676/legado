package io.legado.app.core.host.shelffascia

import io.legado.app.core.host.shelffascia.FasciaSpec
import io.legado.app.core.host.shelffascia.FasciaState
import io.legado.app.core.host.shelffascia.ShelffasciaEvent
import io.legado.app.core.host.shelffascia.ShelffasciaMark
import io.legado.app.core.host.shelffascia.ShelffasciaStage
import io.legado.app.core.host.shelffascia.ShelffasciaStats
import kotlin.math.min

/**
 * 束带线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带高 / 出挑钳制、
 * 拉伸感折算与收头断裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandHeightMm 钳到 [6, 120]，越界计 clamped。
 * - ② projectionMm 钳到 [2, 50]，越界计 clamped。
 * - ③ stretch = min(1, 带高/120×0.7 + 出挑/50×0.3)，钳到 [0, 1]。
 * - ④ projectionMm > bandHeightMm 时 cutShort=true，计 cutShort。
 * - ⑤ 同带高同出挑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cutShort）/ Empty（未设带高）/ Failed。
 */
class ShelffasciaHost {

    private companion object {
        /** 带高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 6f

        /** 带高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 120f

        /** 带高折算基准：120mm 时带高项为 1（判据③）。 */
        const val HEIGHT_BASE = 120f

        /** 带高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.7f

        /** 出挑下限（毫米，判据②）。 */
        const val PROJ_MIN = 2f

        /** 出挑上限（毫米，判据②）。 */
        const val PROJ_MAX = 50f

        /** 出挑折算基准：50mm 时出挑项为 1（判据③）。 */
        const val PROJ_BASE = 50f

        /** 出挑项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.3f

        /** 拉伸感下限（判据③）。 */
        const val STRETCH_MIN = 0f

        /** 拉伸感上限（判据③）。 */
        const val STRETCH_MAX = 1f
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: FasciaState = FasciaState(
        spec = FasciaSpec(bandHeightMm = HEIGHT_MIN, projectionMm = PROJ_MIN),
        stretch = 0f,
        cutShort = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelffasciaStage = ShelffasciaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelffasciaMark = ShelffasciaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelffasciaStats = ShelffasciaStats.Empty
        private set

    /** 当前带高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前出挑（已钳制）。 */
    private var projection: Float = PROJ_MIN

    /** 是否已设带高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前收头断裂标记（快照回读）。 */
    private var cutShort: Boolean = false

    /** 当前拉伸感（快照回读）。 */
    private var stretch: Float = 0f

    /** 上一条原始带高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始出挑；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 降级置位：发生过 clamped / cutShort 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelffasciaEvent): FasciaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelffasciaEvent.SetHeight -> onSetHeight(event.v)
            is ShelffasciaEvent.SetProjection -> onSetProjection(event.v)
            ShelffasciaEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): FasciaState {
        if (stage == ShelffasciaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("带高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同带高同出挑幂等，早退不改状态，避免重复累加断裂 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == v && rawProjection != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffasciaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeStretch()
        settleCutShort()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffasciaMark.CLAMPED
            }
            cutShort -> {
                lastMark = ShelffasciaMark.CUTSHORT
            }
            else -> lastMark = ShelffasciaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(v: Float): FasciaState {
        if (stage == ShelffasciaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设带高时出挑上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("出挑非有限值：$v")
            return state
        }

        // 判据⑤：连续同出挑同带高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawProjection != null && rawProjection == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffasciaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PROJ_MIN || v > PROJ_MAX
        projection = v.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProjection = v

        recomputeStretch()
        settleCutShort()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelffasciaMark.CLAMPED
            }
            cutShort -> {
                lastMark = ShelffasciaMark.CUTSHORT
            }
            else -> lastMark = ShelffasciaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 收头断裂 = 出挑 > 带高；两字段合取关系，边沿触发，仅 false→true 跃迁累计，两侧入口共用。 */
    private fun settleCutShort(): Boolean {
        val next = projection > height
        if (next && !cutShort) {
            degraded = true
            stats = stats.copy(cutShortCount = stats.cutShortCount + 1)
        }
        cutShort = next
        return next
    }

    /** 判据③：拉伸感 = min(1, 带高/120×0.7 + 出挑/50×0.3)，再钳到 [0, 1]。 */
    private fun recomputeStretch() {
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val projPart = projection / PROJ_BASE * PROJ_WEIGHT
        val rawStretch = heightPart + projPart
        stretch = min(STRETCH_MAX, rawStretch.coerceIn(STRETCH_MIN, STRETCH_MAX))
    }

    private fun onReset(): FasciaState {
        height = HEIGHT_MIN
        projection = PROJ_MIN
        heightKnown = false
        cutShort = false
        stretch = 0f
        rawHeight = null
        rawProjection = null
        degraded = false
        stage = ShelffasciaStage.Empty
        reason = null
        lastMark = ShelffasciaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelffasciaStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelffasciaStage.Empty
            degraded -> ShelffasciaStage.Degraded
            else -> ShelffasciaStage.Ready
        }
    }

    private fun reject(): FasciaState {
        lastMark = ShelffasciaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelffasciaStage.Failed
        lastMark = ShelffasciaMark.INVALID
    }

    private fun publish(): FasciaState {
        state = FasciaState(
            spec = FasciaSpec(bandHeightMm = height, projectionMm = projection),
            stretch = stretch,
            cutShort = cutShort,
        )
        return state
    }
}
