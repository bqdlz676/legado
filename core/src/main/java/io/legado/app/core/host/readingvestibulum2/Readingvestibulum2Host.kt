package io.legado.app.core.host.readingvestibulum2

import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Event
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Mark
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Stage
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Stats
import io.legado.app.core.host.readingvestibulum2.Vestibulum2Spec
import io.legado.app.core.host.readingvestibulum2.Vestibulum2State

/**
 * 前庭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深 / 门宽钳制与
 * 狭窄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [600, 4000]，越界计 clamped。
 * - ② openingMm 钳到 [400, 2400]，越界计 clamped。
 * - ③ threshold = 进深/4000×0.5 + 门宽/2400×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ openingMm < 700 时 narrow=true，计 narrow（700 不判）。
 * - ⑤ 同进深 / 同门宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / narrow）/ Empty（未设进深）/ Failed。
 */
class Readingvestibulum2Host {

    private companion object {
        /** 进深下限（判据①）。 */
        const val DEPTH_MIN = 600

        /** 进深上限（判据①）。 */
        const val DEPTH_MAX = 4000

        /** 门宽下限（判据②）。 */
        const val OPENING_MIN = 400

        /** 门宽上限（判据②）。 */
        const val OPENING_MAX = 2400

        /** 狭窄阈值：门宽严格小于此值判 narrow（判据④）。 */
        const val NARROW_BELOW = 700

        /** 进深折合过渡感权重（判据③）。 */
        const val WEIGHT_DEPTH = 0.5f

        /** 门宽折合过渡感权重（判据③）。 */
        const val WEIGHT_OPENING = 0.5f
    }

    /** 当前前庭快照（不可变，外部只读）；未设进深时规格为零值。 */
    var state: Vestibulum2State = Vestibulum2State(
        spec = Vestibulum2Spec(depthMm = 0, openingMm = 0),
        threshold = 0f,
        narrow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingvestibulum2Stage = Readingvestibulum2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingvestibulum2Mark = Readingvestibulum2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingvestibulum2Stats = Readingvestibulum2Stats.Empty
        private set

    /** 当前进深；null 表示未设进深（Empty）。 */
    private var depth: Int? = null

    /** 当前门宽（判据②）。 */
    private var opening: Int = 0

    /** 是否已设过进深；未设落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 门宽是否已设过；用于区分首次下发与同值幂等。 */
    private var openingSet: Boolean = false

    /** 狭窄判定是否已有门宽 setter 成功回读；首字段未配给时默认值不参与从属判定。 */
    private var narrowSet: Boolean = false

    /** 降级置位：发生过 clamped / narrow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingvestibulum2Event): Vestibulum2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingvestibulum2Event.SetDepth -> onSetDepth(event.mm)
            is Readingvestibulum2Event.SetOpening -> onSetOpening(event.mm)
            is Readingvestibulum2Event.Reset -> onReset()
        }
    }

    private fun onSetDepth(raw: Int): Vestibulum2State {
        if (stage == Readingvestibulum2Stage.Failed) {
            return reject()
        }
        val stored = depth
        if (depthSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingvestibulum2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DEPTH_MIN || raw > DEPTH_MAX
        depth = raw.coerceIn(DEPTH_MIN, DEPTH_MAX)
        depthSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingvestibulum2Mark.CLAMPED else Readingvestibulum2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOpening(raw: Int): Vestibulum2State {
        if (stage == Readingvestibulum2Stage.Failed) {
            return reject()
        }
        if (!depthSet) {
            return reject()
        }
        if (openingSet && raw == opening) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingvestibulum2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < OPENING_MIN || raw > OPENING_MAX
        opening = raw.coerceIn(OPENING_MIN, OPENING_MAX)
        openingSet = true
        narrowSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val narrow = narrowOf()
        if (narrow) {
            degraded = true
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            narrow -> Readingvestibulum2Mark.NARROW
            clamped -> Readingvestibulum2Mark.CLAMPED
            else -> Readingvestibulum2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Vestibulum2State {
        depth = null
        opening = 0
        depthSet = false
        openingSet = false
        narrowSet = false
        degraded = false
        reason = null
        stage = Readingvestibulum2Stage.Empty
        lastMark = Readingvestibulum2Mark.PLAIN
        return publish()
    }

    /** 过渡感：进深/4000×0.5 + 门宽/2400×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun thresholdOf(): Float {
        val depthPart = (depth ?: 0).toFloat() / 4000f * WEIGHT_DEPTH
        val openingPart = opening.toFloat() / 2400f * WEIGHT_OPENING
        val raw = minOf(1f, depthPart + openingPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 狭窄：门宽严格小于 700（判据④）；仅门宽 setter 成功后回读。 */
    private fun narrowOf(): Boolean = narrowSet && opening < NARROW_BELOW

    private fun refreshStage() {
        if (stage == Readingvestibulum2Stage.Failed) {
            return
        }
        stage = when {
            !depthSet -> Readingvestibulum2Stage.Empty
            degraded -> Readingvestibulum2Stage.Degraded
            else -> Readingvestibulum2Stage.Ready
        }
    }

    private fun reject(): Vestibulum2State {
        lastMark = Readingvestibulum2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /**
     * 非法输入落 Failed。本包入参为 Int，无 NaN / Inf 可能，此方法为 INVALID 契约对齐保留，
     * 运行期不可达；后续若新增浮点入参，需先接此校验并补对应测试。
     */
    @Suppress("unused")
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingvestibulum2Stage.Failed
        lastMark = Readingvestibulum2Mark.INVALID
    }

    private fun publish(): Vestibulum2State {
        val spec = Vestibulum2Spec(depthMm = depth ?: 0, openingMm = opening)
        state = Vestibulum2State(spec = spec, threshold = thresholdOf(), narrow = narrowOf())
        return state
    }
}
