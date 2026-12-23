package io.legado.app.core.host.shelfsocle

import io.legado.app.core.host.shelfsocle.ShelfsocleEvent
import io.legado.app.core.host.shelfsocle.ShelfsocleMark
import io.legado.app.core.host.shelfsocle.ShelfsocleStage
import io.legado.app.core.host.shelfsocle.ShelfsocleStats
import io.legado.app.core.host.shelfsocle.SocleSpec
import io.legado.app.core.host.shelfsocle.SocleState
import kotlin.math.min

/**
 * 书架底座线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，线脚高 / 凸出量钳制、
 * 稳重视感折算与绊脚判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mouldingHeightMm 钳到 [0, 180]，越界计 clamped。
 * - ② projectionMm 钳到 [0, 60]，越界计 clamped。
 * - ③ presence = min(1, 线脚高/180 × 0.7 + 凸出量/60 × 0.3)，钳到 [0, 1]。
 * - ④ projectionMm > 40 时 tripHazard=true，计 tripHazard（false→true 跳变计一次，持续绊脚不重复计数）。
 * - ⑤ 同高同凸出幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tripHazard）/ Empty（未设线脚高）/ Failed。
 */
class ShelfsocleHost {

    private companion object {
        /** 线脚高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 0f

        /** 线脚高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 180f

        /** 凸出量下限（毫米，判据②）。 */
        const val PROJ_MIN = 0f

        /** 凸出量上限（毫米，判据②）。 */
        const val PROJ_MAX = 60f

        /** 线脚高满档基准（毫米，判据③）。 */
        const val HEIGHT_BASE = 180f

        /** 凸出量满档基准（毫米，判据③）。 */
        const val PROJ_BASE = 60f

        /** 线脚高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.7f

        /** 凸出量项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.3f

        /** 重视感下限（判据③）。 */
        const val PRES_MIN = 0f

        /** 重视感上限（判据③）。 */
        const val PRES_MAX = 1f

        /** 绊脚闸门（判据④）：凸出量严格大于 40mm 才绊脚，等号不判。 */
        const val TRIP_GATE = 40f
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: SocleState = SocleState(
        spec = SocleSpec(mouldingHeightMm = HEIGHT_MIN, projectionMm = PROJ_MIN),
        presence = 0f,
        tripHazard = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsocleStage = ShelfsocleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsocleMark = ShelfsocleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsocleStats = ShelfsocleStats.Empty
        private set

    /** 线脚高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightKnown: Boolean = false

    /** 当前线脚高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前凸出量（钳制后）。 */
    private var projection: Float = PROJ_MIN

    /** 上一条原始线脚高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始凸出量；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 上一轮绊脚标记；false→true 跳变才计 tripHazard，避免持续绊脚重复计数。 */
    private var tripLatched: Boolean = false

    /** 降级置位：发生过 clamped / tripHazard 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsocleEvent): SocleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsocleEvent.SetHeight -> onSetHeight(event.h)
            is ShelfsocleEvent.SetProjection -> onSetProjection(event.p)
            ShelfsocleEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): SocleState {
        if (stage == ShelfsocleStage.Failed) {
            return reject()
        }
        if (!h.isFinite()) {
            fail("线脚高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同凸出幂等，早退不改状态，避免重复累加绊脚 / 钳制计数。
        val idempotent = rawHeight != null && rawProjection != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsocleMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h
        applyChange(clamped)
        return publish()
    }

    private fun onSetProjection(p: Float): SocleState {
        if (stage == ShelfsocleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设线脚高时凸出量动作被拒，快照保持空态。
        if (!heightKnown) {
            return reject()
        }
        if (!p.isFinite()) {
            fail("凸出量非有限值：$p")
            return state
        }

        // 判据⑤：连续同凸出同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawProjection != null && rawProjection == p
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsocleMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PROJ_MIN || p > PROJ_MAX
        projection = p.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProjection = p
        applyChange(clamped)
        return publish()
    }

    /** 成功路径收口：钳制计数、绊脚跳变计数、标记与态刷新统一在此落账。 */
    private fun applyChange(clamped: Boolean) {
        val hazardNow = tripHazardNow()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hazardNow && !tripLatched) {
            degraded = true
            stats = stats.copy(tripHazardCount = stats.tripHazardCount + 1)
        }
        tripLatched = hazardNow
        lastMark = when {
            clamped -> ShelfsocleMark.CLAMPED
            hazardNow -> ShelfsocleMark.TRIPHAZARD
            else -> ShelfsocleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    /** 判据③：重视感 = min(1, 高度项×0.7 + 凸出项×0.3)，再钳到 [0, 1]。 */
    private fun computePresence(): Float {
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val projPart = projection / PROJ_BASE * PROJ_WEIGHT
        val raw = heightPart + projPart
        return min(PRES_MAX, raw.coerceIn(PRES_MIN, PRES_MAX))
    }

    /** 判据④：凸出量严格大于闸门即绊脚。 */
    private fun tripHazardNow(): Boolean = projection > TRIP_GATE

    private fun onReset(): SocleState {
        height = HEIGHT_MIN
        projection = PROJ_MIN
        heightKnown = false
        rawHeight = null
        rawProjection = null
        tripLatched = false
        degraded = false
        stage = ShelfsocleStage.Empty
        reason = null
        lastMark = ShelfsocleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfsocleStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfsocleStage.Empty
            degraded -> ShelfsocleStage.Degraded
            else -> ShelfsocleStage.Ready
        }
    }

    private fun reject(): SocleState {
        lastMark = ShelfsocleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfsocleStage.Failed
        lastMark = ShelfsocleMark.INVALID
    }

    private fun publish(): SocleState {
        state = SocleState(
            spec = SocleSpec(mouldingHeightMm = height, projectionMm = projection),
            presence = computePresence(),
            tripHazard = tripHazardNow(),
        )
        return state
    }
}
