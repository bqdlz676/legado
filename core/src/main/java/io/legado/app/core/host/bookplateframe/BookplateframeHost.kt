package io.legado.app.core.host.bookplateframe

import io.legado.app.core.host.bookplateframe.BookplateframeEvent
import io.legado.app.core.host.bookplateframe.BookplateframeMark
import io.legado.app.core.host.bookplateframe.BookplateframeStage
import io.legado.app.core.host.bookplateframe.BookplateframeStats
import io.legado.app.core.host.bookplateframe.FrameSpec
import io.legado.app.core.host.bookplateframe.FrameState
import kotlin.math.min

/**
 * 书票框状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [BookplateframeEvent]，依据本包冻结的迁移规则产出下一个 [FrameState] 与显式
 * [BookplateframeStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：宽高 ≤0 时 valid=false、aspect 恒 0，此后改内边距被拒；
 * - 判据②：innerPadMm 钳到 [2, min(宽,高)/4]，越界计 clamped；
 * - 判据③：aspect = 宽/高，钳到 [0.25, 4]，越界计 clamped；
 * - 判据④：长宽比 <0.5 或 >2 时 valid=false，计 extreme；
 * - 判据⑤：尺寸变化后 innerPad 按新上限重新钳，计 reclamped；
 * - 判据⑥：Ready 常规；Degraded 有 clamped / extreme / reclamped；Empty 未设尺寸；Failed 保留位。
 */
class BookplateframeHost {

    /** 当前书票框快照（不可变，外部只读）。 */
    var state: FrameState = FrameState(spec = FrameSpec(0f, 0f, 0f), aspect = 0f, valid = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookplateframeStage = BookplateframeStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookplateframeMark = BookplateframeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookplateframeStats = BookplateframeStats.Empty
        private set

    /** 是否出现过 clamped / extreme / reclamped；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: BookplateframeEvent): FrameState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookplateframeEvent.SetSize -> onSetSize(event.widthMm, event.heightMm)
            is BookplateframeEvent.SetPad -> onSetPad(event.padMm)
            is BookplateframeEvent.Reset -> onReset()
        }
    }

    private fun onSetSize(rawWidth: Float, rawHeight: Float): FrameState {
        // 非有限尺寸拒入，快照保持不动。
        val finite = !rawWidth.isNaN() && !rawWidth.isInfinite() &&
            !rawHeight.isNaN() && !rawHeight.isInfinite()
        if (!finite) {
            lastMark = BookplateframeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }

        // 判据①：宽高 ≤0 判非法，aspect 恒 0。
        if (rawWidth <= 0f || rawHeight <= 0f) {
            state = FrameState(spec = FrameSpec(0f, 0f, 0f), aspect = 0f, valid = false)
            lastMark = BookplateframeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }

        // 判据③：长宽比钳到 [0.25, 4]。
        val rawAspect = rawWidth / rawHeight
        val aspect = rawAspect.coerceIn(ASPECT_MIN, ASPECT_MAX)
        val aspectClamped = rawAspect < ASPECT_MIN || rawAspect > ASPECT_MAX

        // 判据④：极端长宽比判否。
        val extreme = aspect < ASPECT_SOFT_MIN || aspect > ASPECT_SOFT_MAX
        val valid = !extreme

        // 判据⑤：既有内边距按新画幅上限重新钳；首次设尺寸时落到内边距下界。
        val minDim = min(rawWidth, rawHeight)
        val upper = (minDim / 4f).coerceAtLeast(PAD_MIN)
        val prevPad = state.spec.innerPadMm
        val reclamped = prevPad > 0f && (prevPad < PAD_MIN || prevPad > upper)
        val newPad = if (prevPad <= 0f) PAD_MIN else prevPad.coerceIn(PAD_MIN, upper)

        state = FrameState(spec = FrameSpec(rawWidth, rawHeight, newPad), aspect = aspect, valid = valid)
        lastMark = when {
            extreme -> BookplateframeMark.EXTREME
            reclamped -> BookplateframeMark.RECLAMPED
            aspectClamped -> BookplateframeMark.CLAMPED
            else -> BookplateframeMark.PLAIN
        }
        degradedSeen = degradedSeen || aspectClamped || extreme || reclamped
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (aspectClamped) 1 else 0,
            extremeCount = stats.extremeCount + if (extreme) 1 else 0,
            reclampedCount = stats.reclampedCount + if (reclamped) 1 else 0,
        )
        refreshStage()
        return state
    }

    private fun onSetPad(rawPad: Float): FrameState {
        // 判据①：画幅未设或非法时，改内边距一律被拒。
        if (!state.valid || state.spec.widthMm <= 0f) {
            lastMark = BookplateframeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 判据③：内边距非有限值拒入；coerceIn 救不回 NaN/Inf，须先判有限性。
        if (!rawPad.isNaN() && !rawPad.isInfinite()) {
            // 有限值才进入夹紧流程。
        } else {
            lastMark = BookplateframeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }

        // 判据②：内边距钳到 [2, min(宽,高)/4]。
        val minDim = min(state.spec.widthMm, state.spec.heightMm)
        val upper = (minDim / 4f).coerceAtLeast(PAD_MIN)
        val newPad = rawPad.coerceIn(PAD_MIN, upper)
        val clamped = rawPad < PAD_MIN || rawPad > upper

        state = state.copy(spec = state.spec.copy(innerPadMm = newPad))
        lastMark = if (clamped) BookplateframeMark.CLAMPED else BookplateframeMark.PLAIN
        degradedSeen = degradedSeen || clamped
        stats = stats.copy(clampedCount = stats.clampedCount + if (clamped) 1 else 0)
        refreshStage()
        return state
    }

    private fun onReset(): FrameState {
        state = FrameState(spec = FrameSpec(0f, 0f, 0f), aspect = 0f, valid = false)
        lastMark = BookplateframeMark.PLAIN
        refreshStage()
        return state
    }

    /** 按画幅有效态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> BookplateframeStage.Degraded
            !state.valid -> BookplateframeStage.Empty
            else -> BookplateframeStage.Ready
        }
    }

    companion object {
        /** 判据②：内边距下界（毫米）。 */
        const val PAD_MIN: Float = 2f

        /** 判据③：长宽比钳制区间。 */
        const val ASPECT_MIN: Float = 0.25f
        const val ASPECT_MAX: Float = 4f

        /** 判据④：极端长宽比软区间，落在此区间外即判否。 */
        const val ASPECT_SOFT_MIN: Float = 0.5f
        const val ASPECT_SOFT_MAX: Float = 2f
    }
}
