package io.legado.app.core.host.titleplate

import io.legado.app.core.host.titleplate.PlateSpec
import io.legado.app.core.host.titleplate.PlateState
import io.legado.app.core.host.titleplate.TitleplateEvent
import io.legado.app.core.host.titleplate.TitleplateMark
import io.legado.app.core.host.titleplate.TitleplateStage
import io.legado.app.core.host.titleplate.TitleplateStats

/**
 * 题牌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，分列与溢出判定
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① title 空白时题牌不可用，计 rejected。
 * - ② charSpacing 钳到 [0, 8] dp，越界计 clamped。
 * - ③ columns = ceil(title.length / 8)（每列最多 8 字），恒在 [1, 8]。
 * - ④ columns > 4 时 overflow=true（版心放不下），计 overflow。
 * - ⑤ SetTitle 后 charSpacing 保留，计 kept。
 * - ⑥ 四态 Ready / Degraded（有 clamped / overflow）/ Empty（无题）/ Failed。
 *
 * 状态口径（D3）：Empty 以「标题是否显式设过」标志判定；仅做过字距钳制的宿主
 * 不得被空态门控压成 Empty，Degraded 优先于空态。
 */
class TitleplateHost {

    private companion object {
        /** 字距下限 dp（判据②）。 */
        const val SPACING_MIN = 0f

        /** 字距上限 dp（判据②）。 */
        const val SPACING_MAX = 8f

        /** 每列最多字数（判据③）。 */
        const val CHARS_PER_COLUMN = 8

        /** 分列下限（判据③）。 */
        const val COLUMNS_MIN = 1

        /** 分列上限（判据③）。 */
        const val COLUMNS_MAX = 8

        /** 溢出阈值：分列超过该数即版心放不下（判据④）。 */
        const val OVERFLOW_COLUMNS = 4

        /** 缺省字距 dp：未显式设字距时的初值。 */
        const val DEFAULT_SPACING = 2f
    }

    /** 当前题牌快照（不可变，外部只读）。 */
    var state: PlateState = PlateState(
        spec = PlateSpec(title = "", charSpacing = DEFAULT_SPACING),
        columns = 0,
        overflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TitleplateStage = TitleplateStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TitleplateMark = TitleplateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TitleplateStats = TitleplateStats.Empty
        private set

    /** 标题是否已显式设置；空态快照派生量按该标志回零。 */
    private var titleSet: Boolean = false

    /** 是否已有被接受处理的动作（标题或字距）；Empty 以显式交互标志判定，不用标题空白隐式判空。 */
    private var interacted: Boolean = false

    /** 当前标题；空串表示无题。 */
    private var title: String = ""

    /** 当前字距 dp。 */
    private var spacing: Float = DEFAULT_SPACING

    /** 当前分列数。 */
    private var columns: Int = 0

    /** 当前是否溢出。 */
    private var overflow: Boolean = false

    /** 降级置位：发生过 clamped / overflow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TitleplateEvent): PlateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TitleplateEvent.SetTitle -> onSetTitle(event.title)
            is TitleplateEvent.SetSpacing -> onSetSpacing(event.spacing)
            is TitleplateEvent.Reset -> onReset()
        }
    }

    private fun onSetTitle(rawTitle: String): PlateState {
        if (stage == TitleplateStage.Failed) {
            return reject()
        }
        if (rawTitle.isBlank()) {
            return reject()
        }

        val kept = title.isNotEmpty()
        title = rawTitle
        titleSet = true
        interacted = true
        recompute()
        if (kept) {
            stats = stats.copy(keptCount = stats.keptCount + 1)
        }
        lastMark = when {
            overflow -> TitleplateMark.OVERFLOW
            kept -> TitleplateMark.KEPT
            else -> TitleplateMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpacing(rawSpacing: Float): PlateState {
        if (stage == TitleplateStage.Failed) {
            return reject()
        }
        // 非有限浮点直接落 Failed，不钳成某个默认值掩盖输入错误。
        if (rawSpacing.isNaN() || rawSpacing.isInfinite()) {
            fail("字距含非有限浮点值：$rawSpacing")
            return state
        }

        val clamped = rawSpacing < SPACING_MIN || rawSpacing > SPACING_MAX
        spacing = rawSpacing.coerceIn(SPACING_MIN, SPACING_MAX)
        interacted = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = TitleplateMark.CLAMPED
        } else {
            lastMark = TitleplateMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 按当前标题重算分列与溢出；字距不参与分列（判据③④）。 */
    private fun recompute() {
        val rawColumns = (title.length + CHARS_PER_COLUMN - 1) / CHARS_PER_COLUMN
        columns = rawColumns.coerceIn(COLUMNS_MIN, COLUMNS_MAX)
        overflow = columns > OVERFLOW_COLUMNS
        if (overflow) {
            degraded = true
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
        }
    }

    private fun onReset(): PlateState {
        title = ""
        spacing = DEFAULT_SPACING
        columns = 0
        overflow = false
        titleSet = false
        interacted = false
        degraded = false
        stage = TitleplateStage.Empty
        reason = null
        lastMark = TitleplateMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == TitleplateStage.Failed) {
            return
        }
        stage = when {
            !interacted -> TitleplateStage.Empty
            degraded -> TitleplateStage.Degraded
            else -> TitleplateStage.Ready
        }
    }

    private fun reject(): PlateState {
        lastMark = TitleplateMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = TitleplateStage.Failed
        lastMark = TitleplateMark.REJECTED
    }

    private fun publish(): PlateState {
        // 空态派生量回零：未设标题时分列/溢出按空快照下发，不用下限默认值重算。
        val spec = PlateSpec(title = title, charSpacing = spacing)
        state = if (titleSet) {
            PlateState(spec = spec, columns = columns, overflow = overflow)
        } else {
            PlateState(spec = spec, columns = 0, overflow = false)
        }
        return state
    }
}
