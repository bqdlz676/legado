package io.legado.app.core.host.shelfgorge2

import io.legado.app.core.host.shelfgorge2.Gorge2Spec
import io.legado.app.core.host.shelfgorge2.Gorge2State
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Event
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Mark
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Stage
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Stats

/**
 * 凹槽刻痕状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，槽宽 / 槽深钳制、
 * 刻痕感折算与过浅判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grooveMm 钳到 [3, 40]，越界计 clamped。
 * - ② depthMm 钳到 [2, 30]，越界计 clamped。
 * - ③ incision = 槽宽/40×0.5 + 槽深/30×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ depthMm < 8 时 shallow=true，计 shallow（8 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / shallow）/ Empty（未设槽宽）/ Failed；未设槽宽时槽深动作被拒。
 */
class ShelfGorge2Host {

    private companion object {
        /** 槽宽下限 mm（判据①）。 */
        const val GROOVE_MIN = 3

        /** 槽宽上限 mm（判据①）。 */
        const val GROOVE_MAX = 40

        /** 槽深下限 mm（判据②）。 */
        const val DEPTH_MIN = 2

        /** 槽深上限 mm（判据②）。 */
        const val DEPTH_MAX = 30

        /** 过浅闸门：槽深严格小于此值判 shallow（判据④）。 */
        const val SHALLOW_BELOW = 8

        /** 槽宽折合刻痕感权重（判据③）。 */
        const val WEIGHT_GROOVE = 0.5f

        /** 槽深折合刻痕感权重（判据③）。 */
        const val WEIGHT_DEPTH = 0.5f

        /** 槽宽归一分母 mm（判据③）。 */
        const val GROOVE_NORM = 40f

        /** 槽深归一分母 mm（判据③）。 */
        const val DEPTH_NORM = 30f

        /** 刻痕感归一上限（判据③）。 */
        const val INCISION_MAX = 1f
    }

    /** 当前凹槽快照（不可变，外部只读）；未设槽宽时规格为零值。 */
    var state: Gorge2State = Gorge2State(
        spec = Gorge2Spec(grooveMm = 0, depthMm = 0),
        incision = 0f,
        shallow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfgorge2Stage = Shelfgorge2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfgorge2Mark = Shelfgorge2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfgorge2Stats = Shelfgorge2Stats.Empty
        private set

    /** 当前归一后的槽宽（mm）。 */
    private var groove: Int = 0

    /** 槽宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var grooveSet: Boolean = false

    /** 当前归一后的槽深（mm）。 */
    private var depth: Int = 0

    /** 槽深是否已设置；未设置前不触发刻痕感折算与过浅判定（边界守卫）。 */
    private var depthSet: Boolean = false

    /** 当前刻痕感折算值。 */
    private var incision: Float = 0f

    /** 当前是否过浅。 */
    private var shallow: Boolean = false

    /** 降级置位：发生过 clamped / shallow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfgorge2Event): Gorge2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfgorge2Event.SetGroove -> onSetGroove(event.mm)
            is Shelfgorge2Event.SetDepth -> onSetDepth(event.mm)
            Shelfgorge2Event.Reset -> onReset()
        }
    }

    private fun onSetGroove(mm: Int): Gorge2State {
        if (stage == Shelfgorge2Stage.Failed) {
            return reject()
        }
        val clamped = mm < GROOVE_MIN || mm > GROOVE_MAX
        val grooveClamped = mm.coerceIn(GROOVE_MIN, GROOVE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (grooveSet && groove == grooveClamped && depth == this.depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfgorge2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        groove = grooveClamped
        grooveSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (shallow) {
            degraded = true
            stats = stats.copy(shallowCount = stats.shallowCount + 1)
        }
        lastMark = when {
            shallow -> Shelfgorge2Mark.SHALLOW
            clamped -> Shelfgorge2Mark.CLAMPED
            else -> Shelfgorge2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): Gorge2State {
        if (stage == Shelfgorge2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设槽宽时槽深动作被拒，快照保持空态。
        if (!grooveSet) {
            return reject()
        }
        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        val depthClamped = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && depth == depthClamped && groove == this.groove) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfgorge2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        depth = depthClamped
        depthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (shallow) {
            degraded = true
            stats = stats.copy(shallowCount = stats.shallowCount + 1)
        }
        lastMark = when {
            shallow -> Shelfgorge2Mark.SHALLOW
            clamped -> Shelfgorge2Mark.CLAMPED
            else -> Shelfgorge2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 刻痕感 = min(1, 槽宽/40×0.5 + 槽深/30×0.5)；过浅 = 槽深 < 8（判据③④）。 */
    private fun recompute() {
        if (!grooveSet) {
            incision = 0f
            shallow = false
            return
        }
        // W586 教训：第二字段未设前不回读过浅判定，避免拿默认值误判。
        if (!depthSet) {
            incision = 0f
            shallow = false
            return
        }
        val groovePart = groove.toFloat() / GROOVE_NORM * WEIGHT_GROOVE
        val depthPart = depth.toFloat() / DEPTH_NORM * WEIGHT_DEPTH
        val raw = groovePart + depthPart
        incision = minOf(INCISION_MAX, raw).coerceIn(0f, INCISION_MAX)
        shallow = depth < SHALLOW_BELOW
    }

    private fun onReset(): Gorge2State {
        groove = 0
        grooveSet = false
        depth = 0
        depthSet = false
        incision = 0f
        shallow = false
        degraded = false
        stage = Shelfgorge2Stage.Empty
        reason = null
        lastMark = Shelfgorge2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfgorge2Stage.Failed) {
            return
        }
        stage = when {
            !grooveSet -> Shelfgorge2Stage.Empty
            degraded -> Shelfgorge2Stage.Degraded
            else -> Shelfgorge2Stage.Ready
        }
    }

    private fun reject(): Gorge2State {
        lastMark = Shelfgorge2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Gorge2State {
        state = Gorge2State(
            spec = Gorge2Spec(grooveMm = groove, depthMm = depth),
            incision = incision,
            shallow = shallow,
        )
        return state
    }
}
