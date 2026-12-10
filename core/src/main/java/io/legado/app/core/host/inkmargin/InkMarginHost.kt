package io.legado.app.core.host.inkmargin

import io.legado.app.core.host.inkmargin.InkMarginEvent
import io.legado.app.core.host.inkmargin.InkMarginState
import io.legado.app.core.host.inkmargin.InkMarginStats
import io.legado.app.core.host.inkmargin.MarginRole
import io.legado.app.core.host.inkmargin.MarginSpec
import io.legado.app.core.host.inkmargin.MarginStage

/**
 * 墨边状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，留白伸缩与校验规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① base 钳到 [8, 48] dp，越界计 clamped。
 * - ② 有批注 top 加宽 12dp、bottom 加宽 8dp；无批注回落 base，切换记 toggled。
 * - ③ top / bottom 最终钳到 [0, 96]，越界计 clamped。
 * - ④ [InkMarginEvent.SetBase] 传入非有限值（NaN / Infinite）被拒计 rejected。
 * - ⑤ 连续两次相同 base 不下发新状态（幂等）计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / toggled）/ Empty（未设 base）/ Failed。
 */
class InkMarginHost {

    private companion object {
        /** base 下限 dp（判据①）。 */
        const val BASE_MIN = 8f

        /** base 上限 dp（判据①）。 */
        const val BASE_MAX = 48f

        /** top / bottom 下限 dp（判据③）。 */
        const val EDGE_MIN = 0f

        /** top / bottom 上限 dp（判据③）。 */
        const val EDGE_MAX = 96f

        /** 有批注时 top 加宽 dp（判据②）。 */
        const val TOP_ADD = 12f

        /** 有批注时 bottom 加宽 dp（判据②）。 */
        const val BOTTOM_ADD = 8f
    }

    /** 当前墨边快照（不可变，外部只读）。 */
    var state: InkMarginState = InkMarginState(
        spec = MarginSpec(base = 0f, top = 0f, bottom = 0f),
        annotated = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: MarginStage = MarginStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarginRole = MarginRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkMarginStats = InkMarginStats.Empty
        private set

    /** 当前 base；null 表示未设置（Empty 判据⑥）。 */
    private var base: Float? = null

    /** 上一条原始 base；判据⑤幂等比对用 raw 入参，不用钳后值。 */
    private var rawBase: Float? = null

    /** 当前批注态。 */
    private var annotated: Boolean = false

    /** 降级置位：发生过 clamped / toggled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkMarginEvent): InkMarginState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkMarginEvent.SetBase -> onSetBase(event.value)
            is InkMarginEvent.SetAnnotated -> onSetAnnotated(event.flag)
            is InkMarginEvent.Reset -> onReset()
        }
    }

    private fun onSetBase(value: Float): InkMarginState {
        if (stage == MarginStage.Failed) {
            return reject()
        }
        // 判据④：非有限值被拒，不产生 NaN 快照。
        if (value.isNaN() || value.isInfinite()) {
            fail("基础墨边非有限值：$value")
            return state
        }
        // 判据⑤：与上一条 raw 入参相同则幂等，不下发新状态；守卫用 raw，不用钳后值。
        if (rawBase != null && value == rawBase) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MarginRole.IDEMPOTENT
            return state
        }
        val baseClamped = value < BASE_MIN || value > BASE_MAX
        val nextBase = value.coerceIn(BASE_MIN, BASE_MAX)
        val margins = marginsFor(nextBase, annotated)
        base = nextBase
        rawBase = value
        if (baseClamped || margins.third) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (baseClamped || margins.third) MarginRole.CLAMPED else MarginRole.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAnnotated(flag: Boolean): InkMarginState {
        if (stage == MarginStage.Failed) {
            return reject()
        }
        val changed = flag != annotated
        annotated = flag
        val current = base
        // 空态（base 未设）下的批注切换不计 toggled，但切换本身置降级锁存，不回退到后续 Ready。
        val settled = current != null
        val edgeClamped = if (!settled) {
            false
        } else {
            marginsFor(current, flag).third
        }
        if (changed) {
            degraded = true
        }
        if (changed && settled) {
            stats = stats.copy(toggledCount = stats.toggledCount + 1)
            lastMark = MarginRole.TOGGLED
            stats = stats.copy(successCount = stats.successCount + 1)
        } else {
            lastMark = MarginRole.PLAIN
        }
        if (edgeClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): InkMarginState {
        base = null
        rawBase = null
        annotated = false
        degraded = false
        stage = MarginStage.Empty
        reason = null
        lastMark = MarginRole.PLAIN
        return publish()
    }

    /**
     * 按 base 与批注态换算 top / bottom，并标注是否被边缘钳制（判据②③）。
     * 返回 Triple：top、bottom、是否越界被钳。
     */
    private fun marginsFor(base: Float, annotated: Boolean): Triple<Float, Float, Boolean> {
        val rawTop = if (annotated) base + TOP_ADD else base
        val rawBottom = if (annotated) base + BOTTOM_ADD else base
        val top = rawTop.coerceIn(EDGE_MIN, EDGE_MAX)
        val bottom = rawBottom.coerceIn(EDGE_MIN, EDGE_MAX)
        val clamped = top != rawTop || bottom != rawBottom
        return Triple(top, bottom, clamped)
    }

    private fun refreshStage() {
        if (stage == MarginStage.Failed) {
            return
        }
        stage = when {
            base == null -> MarginStage.Empty
            degraded -> MarginStage.Degraded
            else -> MarginStage.Ready
        }
    }

    private fun reject(): InkMarginState {
        lastMark = MarginRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = MarginStage.Failed
        lastMark = MarginRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): InkMarginState {
        val current = base
        val spec = if (current == null) {
            MarginSpec(base = 0f, top = 0f, bottom = 0f)
        } else {
            val margins = marginsFor(current, annotated)
            MarginSpec(base = current, top = margins.first, bottom = margins.second)
        }
        state = InkMarginState(spec = spec, annotated = annotated)
        return state
    }
}
