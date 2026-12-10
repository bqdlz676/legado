package io.legado.app.core.host.readingpergula2

import io.legado.app.core.host.readingpergula2.Readingpergula2Event
import io.legado.app.core.host.readingpergula2.Readingpergula2Mark
import io.legado.app.core.host.readingpergula2.Readingpergula2Stage
import io.legado.app.core.host.readingpergula2.Readingpergula2Stats
import io.legado.app.core.host.readingpergula2.Pergula2Spec
import io.legado.app.core.host.readingpergula2.Pergula2State

/**
 * 凉棚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间数 / 帆布钳制与
 * 下坠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bays 钳到 [1, 8]，越界计 clamped。
 * - ② canvasPct 钳到 [0, 100]，越界计 clamped。
 * - ③ shade = min(1, 帆布/100×0.7 + 间数/8×0.3)，再钳到 [0,1]。
 * - ④ bays > 6 时 sagging=true，计 sagging。
 * - ⑤ 同间数同覆盖率幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/sagging）/ Empty（未设间数）/ Failed。
 */
class Readingpergula2Host {

    private companion object {
        /** 间数下限（判据①）。 */
        const val BAY_MIN = 1

        /** 间数上限（判据①）。 */
        const val BAY_MAX = 8

        /** 覆盖率下限（判据②）。 */
        const val CANVAS_MIN = 0

        /** 覆盖率上限（判据②）。 */
        const val CANVAS_MAX = 100

        /** 下坠阈值：间数严格大于此值判 sagging（判据④）。 */
        const val SAGGING_ABOVE = 6

        /** 帆布折合遮阴度权重（判据③）。 */
        const val WEIGHT_CANVAS = 0.7f

        /** 间数折合遮阴度权重（判据③）。 */
        const val WEIGHT_BAY = 0.3f

        /** 覆盖率折算满额（判据③）。 */
        const val CANVAS_DENOM = 100f

        /** 间数折算满额（判据③）。 */
        const val BAY_DENOM = 8f
    }

    /** 当前凉棚快照（不可变，外部只读）；未设间数时规格为零值。 */
    var state: Pergula2State = Pergula2State(
        spec = Pergula2Spec(bays = 0, canvasPct = 0),
        shade = 0f,
        sagging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingpergula2Stage = Readingpergula2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingpergula2Mark = Readingpergula2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingpergula2Stats = Readingpergula2Stats.Empty
        private set

    /** 当前间数；null 表示未设间数（Empty）。 */
    private var bays: Int? = null

    /** 当前帆布覆盖率（判据②）。 */
    private var canvas: Int = 0

    /** 是否已设过间数；未设落 Empty（判据⑥）。 */
    private var baysSet: Boolean = false

    /** 覆盖率是否已设过；用于区分首次下发与同值幂等。 */
    private var canvasSet: Boolean = false

    /** 降级置位：发生过 clamped / sagging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingpergula2Event): Pergula2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingpergula2Event.SetBays -> onSetBays(event.n)
            is Readingpergula2Event.SetCanvas -> onSetCanvas(event.pct)
            is Readingpergula2Event.Reset -> onReset()
        }
    }

    private fun onSetBays(raw: Int): Pergula2State {
        if (stage == Readingpergula2Stage.Failed) {
            return reject()
        }
        val stored = bays
        if (baysSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpergula2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BAY_MIN || raw > BAY_MAX
        bays = raw.coerceIn(BAY_MIN, BAY_MAX)
        baysSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (saggingOf()) {
            degraded = true
            stats = stats.copy(saggingCount = stats.saggingCount + 1)
        }
        lastMark = when {
            saggingOf() -> Readingpergula2Mark.SAGGING
            clamped -> Readingpergula2Mark.CLAMPED
            else -> Readingpergula2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCanvas(raw: Int): Pergula2State {
        if (stage == Readingpergula2Stage.Failed) {
            return reject()
        }
        if (!baysSet) {
            return reject()
        }
        if (canvasSet && raw == canvas) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpergula2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CANVAS_MIN || raw > CANVAS_MAX
        canvas = raw.coerceIn(CANVAS_MIN, CANVAS_MAX)
        canvasSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 下坠标记归属间数维度：帆布合规事件只回写自身处置，不覆盖上一条间数的 SAGGING 留痕；
        // 下坠状态仍由 state.sagging 与 degraded 粘性保持。
        lastMark = when {
            clamped -> Readingpergula2Mark.CLAMPED
            else -> Readingpergula2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Pergula2State {
        bays = null
        canvas = 0
        baysSet = false
        canvasSet = false
        degraded = false
        reason = null
        stage = Readingpergula2Stage.Empty
        lastMark = Readingpergula2Mark.PLAIN
        return publish()
    }

    /** 遮阴度：帆布/100×0.7 + 间数/8×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun shadeOf(): Float {
        if (!baysSet) {
            return 0f
        }
        val canvasPart = canvas.toFloat() / CANVAS_DENOM * WEIGHT_CANVAS
        val bayPart = (bays ?: 0).toFloat() / BAY_DENOM * WEIGHT_BAY
        val raw = minOf(1f, canvasPart + bayPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 下坠：间数严格大于 6（判据④）。 */
    private fun saggingOf(): Boolean = (bays ?: -1) > SAGGING_ABOVE

    private fun refreshStage() {
        if (stage == Readingpergula2Stage.Failed) {
            return
        }
        stage = when {
            !baysSet -> Readingpergula2Stage.Empty
            degraded -> Readingpergula2Stage.Degraded
            else -> Readingpergula2Stage.Ready
        }
    }

    private fun reject(): Pergula2State {
        lastMark = Readingpergula2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingpergula2Stage.Failed
        lastMark = Readingpergula2Mark.INVALID
    }

    private fun publish(): Pergula2State {
        val spec = Pergula2Spec(bays = bays ?: 0, canvasPct = canvas)
        state = Pergula2State(spec = spec, shade = shadeOf(), sagging = saggingOf())
        return state
    }
}
