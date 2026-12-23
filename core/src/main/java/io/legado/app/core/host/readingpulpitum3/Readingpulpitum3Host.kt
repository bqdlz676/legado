package io.legado.app.core.host.readingpulpitum3

import io.legado.app.core.host.readingpulpitum3.Pulpitum3Spec
import io.legado.app.core.host.readingpulpitum3.Pulpitum3State
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Event
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Mark
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Stage
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Stats

/**
 * 台前壁（pulpitum）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 板数 / 壁高钳制与过矮判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① panels 钳到 [2, 10]，越界计 clamped。
 * - ② heightMm 钳到 [600, 3000]，越界计 clamped。
 * - ③ backdrop = min(1, 板数/10×0.4 + 壁高/3000×0.6)，再钳到 [0,1]。
 * - ④ heightMm < 1000mm 时 dwarfed=true，计 dwarfed（1000 不判）。
 * - ⑤ 同板数 / 同壁高重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / dwarfed）/ Empty（未设板数）/ Failed。
 */
class Readingpulpitum3Host {

    private companion object {
        /** 板数下限（判据①）。 */
        const val PANELS_MIN = 2

        /** 板数上限（判据①）。 */
        const val PANELS_MAX = 10

        /** 板数归一基准：10 板时板数项为 1（判据③）。 */
        const val PANELS_BASE = 10f

        /** 板数项权重（判据③）。 */
        const val PANELS_WEIGHT = 0.4f

        /** 壁高下限（判据②）。 */
        const val HEIGHT_MIN = 600

        /** 壁高上限（判据②）。 */
        const val HEIGHT_MAX = 3000

        /** 壁高归一基准：3000mm 时壁高项为 1（判据③）。 */
        const val HEIGHT_BASE = 3000f

        /** 壁高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 过矮闸门：壁高严格小于此值判 dwarfed（判据④）。 */
        const val DWARFED_BELOW = 1000

        /** 背景感下限（判据③）。 */
        const val BACKDROP_MIN = 0f

        /** 背景感上限（判据③）。 */
        const val BACKDROP_MAX = 1f
    }

    /** 当前台前壁快照（不可变，外部只读）；未设板数时规格为零值。 */
    var state: Pulpitum3State = Pulpitum3State(
        spec = Pulpitum3Spec(panels = PANELS_MIN, heightMm = HEIGHT_MIN),
        backdrop = 0f,
        dwarfed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingpulpitum3Stage = Readingpulpitum3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingpulpitum3Mark = Readingpulpitum3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingpulpitum3Stats = Readingpulpitum3Stats.Empty
        private set

    /** 当前板数（已钳制）。 */
    private var panels: Int = PANELS_MIN

    /** 当前壁高毫米数（已钳制）。 */
    private var height: Int = HEIGHT_MIN

    /** 是否已设板数（判据⑥ Empty 口径）。 */
    private var panelsKnown: Boolean = false

    /** 是否已设壁高；未设前不触发过矮回读，避免空数据误报。 */
    private var heightKnown: Boolean = false

    /** 当前过矮标记（快照回读）。 */
    private var dwarfed: Boolean = false

    /** 当前背景感（快照回读）。 */
    private var backdrop: Float = 0f

    /** 上一条原始板数；用于判据⑤幂等比对。 */
    private var rawPanels: Int? = null

    /** 上一条原始壁高；用于判据⑤幂等比对。 */
    private var rawHeight: Int? = null

    /** 降级置位：发生过 clamped / dwarfed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingpulpitum3Event): Pulpitum3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingpulpitum3Event.SetPanels -> onSetPanels(event.n)
            is Readingpulpitum3Event.SetHeight -> onSetHeight(event.mm)
            Readingpulpitum3Event.Reset -> onReset()
        }
    }

    private fun onSetPanels(n: Int): Pulpitum3State {
        if (stage == Readingpulpitum3Stage.Failed) {
            return reject()
        }

        // 判据⑤：板数已设且未变才幂等，早退不改状态，避免重复累加钳制 / 过矮计数。
        val idempotent = panelsKnown && rawPanels != null && rawPanels == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpulpitum3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = n < PANELS_MIN || n > PANELS_MAX
        panels = n.coerceIn(PANELS_MIN, PANELS_MAX)
        rawPanels = n
        panelsKnown = true

        recomputeBackdrop()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = Readingpulpitum3Mark.CLAMPED
        } else {
            lastMark = Readingpulpitum3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(mm: Int): Pulpitum3State {
        if (stage == Readingpulpitum3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设板数时壁高上报被拒，快照保持 Empty（壁高先于板数判 rejected）。
        if (!panelsKnown) {
            return reject()
        }

        val idempotent = heightKnown && rawHeight != null && rawHeight == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingpulpitum3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = mm < HEIGHT_MIN || mm > HEIGHT_MAX
        height = mm.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = mm
        heightKnown = true

        recomputeBackdrop()
        dwarfed = height < DWARFED_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingpulpitum3Mark.CLAMPED
            }
            dwarfed -> {
                degraded = true
                stats = stats.copy(dwarfedCount = stats.dwarfedCount + 1)
                lastMark = Readingpulpitum3Mark.DWARFED
            }
            else -> lastMark = Readingpulpitum3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：背景感 = min(1, 板数/10×0.4 + 壁高/3000×0.6)，再钳到 [0, 1]。 */
    private fun recomputeBackdrop() {
        val panelsPart = panels.toFloat() / PANELS_BASE * PANELS_WEIGHT
        val heightPart = height.toFloat() / HEIGHT_BASE * HEIGHT_WEIGHT
        val rawBackdrop = panelsPart + heightPart
        backdrop = minOf(BACKDROP_MAX, rawBackdrop.coerceIn(BACKDROP_MIN, BACKDROP_MAX))
    }

    private fun onReset(): Pulpitum3State {
        panels = PANELS_MIN
        height = HEIGHT_MIN
        panelsKnown = false
        heightKnown = false
        dwarfed = false
        backdrop = 0f
        rawPanels = null
        rawHeight = null
        degraded = false
        stage = Readingpulpitum3Stage.Empty
        reason = null
        lastMark = Readingpulpitum3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingpulpitum3Stage.Failed) {
            return
        }
        stage = when {
            !panelsKnown -> Readingpulpitum3Stage.Empty
            degraded -> Readingpulpitum3Stage.Degraded
            else -> Readingpulpitum3Stage.Ready
        }
    }

    private fun reject(): Pulpitum3State {
        lastMark = Readingpulpitum3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无 NaN/Inf 路径；fail 为 INVALID 契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Readingpulpitum3Stage.Failed
        lastMark = Readingpulpitum3Mark.INVALID
    }

    private fun publish(): Pulpitum3State {
        state = Pulpitum3State(
            spec = Pulpitum3Spec(panels = panels, heightMm = height),
            backdrop = backdrop,
            dwarfed = dwarfed,
        )
        return state
    }
}
