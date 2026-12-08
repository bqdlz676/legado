package io.legado.app.core.host.shelfsima

import io.legado.app.core.host.shelfsima.ShelfsimaEvent
import io.legado.app.core.host.shelfsima.ShelfsimaMark
import io.legado.app.core.host.shelfsima.ShelfsimaStage
import io.legado.app.core.host.shelfsima.ShelfsimaStats
import io.legado.app.core.host.shelfsima.SimaSpec
import io.legado.app.core.host.shelfsima.SimaState

/**
 * 反曲线脚状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，冠部收束 / 崩边公式与钳制回落规则收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① concaveDepthMm 钳到 [3, 45]，越界计 clamped。
 * - ② transitionMm 钳到 [2, 30]，越界计 clamped。
 * - ③ crowning = min(1, 弧深/45×0.6 + 过渡/30×0.4)，钳到 [0,1]。
 * - ④ concaveDepthMm > transitionMm×3 时 chipped = true，计 chipped。
 * - ⑤ 同一 (concaveDepthMm, transitionMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / chipped）/ Empty（未设弧深）/ Failed。
 */
class ShelfsimaHost {

    private companion object {
        /** 弧深下限 mm（判据①）。 */
        const val DEPTH_MIN = 3f

        /** 弧深上限 mm（判据①）。 */
        const val DEPTH_MAX = 45f

        /** 过渡厚度下限 mm（判据②）。 */
        const val TRANSITION_MIN = 2f

        /** 过渡厚度上限 mm（判据②）。 */
        const val TRANSITION_MAX = 30f

        /** 收束度归一上限（判据③）。 */
        const val CROWN_MAX = 1f

        /** 崩边倍率：弧深 > 过渡厚度×该倍率即崩边（判据④）。 */
        const val CHIPPED_RATIO = 3f

        /** 弧深项权重（收束度折算）。 */
        const val WEIGHT_DEPTH = 0.6f

        /** 过渡项权重（收束度折算）。 */
        const val WEIGHT_TRANSITION = 0.4f
    }

    /** 当前角线快照（不可变，外部只读）。 */
    var state: SimaState = SimaState(
        spec = SimaSpec(concaveDepthMm = 0f, transitionMm = 0f),
        crowning = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsimaStage = ShelfsimaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsimaMark = ShelfsimaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsimaStats = ShelfsimaStats.Empty
        private set

    /** 弧深是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 当前归一后的弧深（mm）。 */
    private var depth: Float = 0f

    /** 当前归一后的过渡厚度（mm）。 */
    private var transition: Float = 0f

    /** 过渡厚度是否已设置；未设置前不触发崩边判定（边界守卫）。 */
    private var transitionSet: Boolean = false

    /** 当前冠部收束度。 */
    private var crowning: Float = 0f

    /** 当前是否崩边。 */
    private var chipped: Boolean = false

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsimaEvent): SimaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsimaEvent.SetDepth -> onSetDepth(event.v)
            is ShelfsimaEvent.SetTransition -> onSetTransition(event.v)
            ShelfsimaEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(v: Float): SimaState {
        if (stage == ShelfsimaStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("弧深含非有限浮点：$v")
            return state
        }
        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        val depthClamped = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (depthSet && depth == depthClamped && transition == this.transition) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsimaMark.IDEMPOTENT
            return publish()
        }

        depth = depthClamped
        depthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            clamped -> ShelfsimaMark.CLAMPED
            chipped -> ShelfsimaMark.CHIPPED
            else -> ShelfsimaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTransition(v: Float): SimaState {
        if (stage == ShelfsimaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("过渡厚度含非有限浮点：$v")
            return state
        }
        // 判据⑥：未设弧深时过渡厚度动作被拒，快照保持空态。
        if (!depthSet) {
            return reject()
        }

        val clamped = v < TRANSITION_MIN || v > TRANSITION_MAX
        val transitionClamped = v.coerceIn(TRANSITION_MIN, TRANSITION_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && transition == transitionClamped && depth == this.depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsimaMark.IDEMPOTENT
            return publish()
        }

        transition = transitionClamped
        transitionSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            clamped -> ShelfsimaMark.CLAMPED
            chipped -> ShelfsimaMark.CHIPPED
            else -> ShelfsimaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 收束度 = 弧深/45×0.6 + 过渡/30×0.4，钳到 [0,1]；崩边 = 弧深 > 过渡×3（判据③④）。 */
    private fun recompute() {
        val transitionTerm = if (transitionSet) transition / TRANSITION_MAX * WEIGHT_TRANSITION else 0f
        val raw = depth / DEPTH_MAX * WEIGHT_DEPTH + transitionTerm
        crowning = raw.coerceIn(0f, CROWN_MAX)
        chipped = transitionSet && depth > transition * CHIPPED_RATIO
    }

    private fun onReset(): SimaState {
        depthSet = false
        depth = 0f
        transition = 0f
        transitionSet = false
        crowning = 0f
        chipped = false
        degraded = false
        stage = ShelfsimaStage.Empty
        reason = null
        lastMark = ShelfsimaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfsimaStage.Failed) {
            return
        }
        stage = when {
            !depthSet -> ShelfsimaStage.Empty
            degraded -> ShelfsimaStage.Degraded
            else -> ShelfsimaStage.Ready
        }
    }

    private fun reject(): SimaState {
        lastMark = ShelfsimaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfsimaStage.Failed
        lastMark = ShelfsimaMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): SimaState {
        state = SimaState(
            spec = SimaSpec(concaveDepthMm = depth, transitionMm = transition),
            crowning = crowning,
            chipped = chipped,
        )
        return state
    }
}
