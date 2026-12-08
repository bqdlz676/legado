package io.legado.app.core.host.inkscarlet

import kotlin.math.min

/**
 * 猩红状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，银朱 / 胶水钳制、饱和度折算与偏暗判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① vermilionParts 钳到 [0, 15]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed。
 * - ③ chroma = min(1, 银朱/15×0.8 + (1−胶水)×0.2)，钳到 [0,1]。
 * - ④ binderRatio > 0.75 时 darkened = true，计 darkened。
 * - ⑤ 同一 (银朱, 胶水) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / darkened）/ Empty（未设银朱）/ Failed。
 */
class InkscarletHost {

    private companion object {
        /** 银朱份数下限（判据①）。 */
        const val VERMILION_MIN = 0

        /** 银朱份数上限（判据①）。 */
        const val VERMILION_MAX = 15

        /** 银朱份数折算分母（判据③）。 */
        const val VERMILION_DIVISOR = 15f

        /** 胶水比例下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶水比例上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 偏暗闸门：胶水严格大于此值判偏暗（判据④）。 */
        const val DARKEN_ABOVE = 0.75f

        /** 银朱折合饱和度权重（判据③）。 */
        const val VERMILION_WEIGHT = 0.8f

        /** 胶水折合饱和度权重（判据③）。 */
        const val BINDER_WEIGHT = 0.2f

        /** 饱和度归一上限（判据③）。 */
        const val CHROMA_MAX = 1f
    }

    /** 当前猩红快照（不可变，外部只读）。 */
    var state: ScarletState = ScarletState(
        spec = ScarletSpec(vermilionParts = 0, binderRatio = 0f),
        chroma = 0f,
        darkened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkscarletStage = InkscarletStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkscarletMark = InkscarletMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkscarletStats = InkscarletStats.Empty
        private set

    /** 银朱是否已设置；未设置落 Empty（判据⑥）。 */
    private var vermilionSet: Boolean = false

    /** 当前归一后的银朱份数。 */
    private var vermilion: Int = 0

    /** 当前归一后的胶水比例。 */
    private var binder: Float = 0f

    /** 胶水是否已设置；未设置前不触发饱和度折算（边界守卫）。 */
    private var binderSet: Boolean = false

    /** 当前正红饱和度。 */
    private var chroma: Float = 0f

    /** 当前是否偏暗。 */
    private var darkened: Boolean = false

    /** 降级置位：发生过 clamped / darkened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkscarletEvent): ScarletState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkscarletEvent.SetVermilion -> onSetVermilion(event.n)
            is InkscarletEvent.SetBinder -> onSetBinder(event.v)
            InkscarletEvent.Reset -> onReset()
        }
    }

    private fun onSetVermilion(n: Int): ScarletState {
        if (stage == InkscarletStage.Failed) {
            return reject()
        }
        val clamped = n < VERMILION_MIN || n > VERMILION_MAX
        val vermilionClamped = n.coerceIn(VERMILION_MIN, VERMILION_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (vermilionSet && vermilion == vermilionClamped && binder == this.binder) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkscarletMark.IDEMPOTENT
            return publish()
        }
        vermilion = vermilionClamped
        vermilionSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (darkened) {
            degraded = true
            stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
        }
        lastMark = when {
            darkened -> InkscarletMark.DARKENED
            clamped -> InkscarletMark.CLAMPED
            else -> InkscarletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(v: Float): ScarletState {
        if (stage == InkscarletStage.Failed) {
            return reject()
        }
        // 判据⑥：未设银朱时胶水动作被拒，快照保持空态。
        if (!vermilionSet) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("胶水比例含非有限浮点值：$v")
            return state
        }
        val clamped = v < BINDER_MIN || v > BINDER_MAX
        val binderClamped = v.coerceIn(BINDER_MIN, BINDER_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (binderSet && binder == binderClamped && vermilion == this.vermilion) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkscarletMark.IDEMPOTENT
            return publish()
        }
        binder = binderClamped
        binderSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (darkened) {
            degraded = true
            stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
        }
        lastMark = when {
            darkened -> InkscarletMark.DARKENED
            clamped -> InkscarletMark.CLAMPED
            else -> InkscarletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 饱和度 = min(1, 银朱/15×0.8 + (1−胶水)×0.2)；偏暗 = 胶水 > 0.75（判据③④）。 */
    private fun recompute() {
        if (!vermilionSet || !binderSet) {
            chroma = 0f
            darkened = false
            return
        }
        val vermilionPart = vermilion / VERMILION_DIVISOR * VERMILION_WEIGHT
        val binderPart = (1f - binder) * BINDER_WEIGHT
        val raw = vermilionPart + binderPart
        chroma = min(1f, raw).coerceIn(0f, CHROMA_MAX)
        darkened = binder > DARKEN_ABOVE
    }

    private fun onReset(): ScarletState {
        vermilionSet = false
        vermilion = 0
        binder = 0f
        binderSet = false
        chroma = 0f
        darkened = false
        degraded = false
        stage = InkscarletStage.Empty
        reason = null
        lastMark = InkscarletMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkscarletStage.Failed) {
            return
        }
        stage = when {
            !vermilionSet -> InkscarletStage.Empty
            degraded -> InkscarletStage.Degraded
            else -> InkscarletStage.Ready
        }
    }

    private fun reject(): ScarletState {
        lastMark = InkscarletMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkscarletStage.Failed
        lastMark = InkscarletMark.INVALID
    }

    private fun publish(): ScarletState {
        state = ScarletState(
            spec = ScarletSpec(vermilionParts = vermilion, binderRatio = binder),
            chroma = chroma,
            darkened = darkened,
        )
        return state
    }
}
