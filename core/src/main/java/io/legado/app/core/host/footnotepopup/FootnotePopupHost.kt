package io.legado.app.core.host.footnotepopup

import io.legado.app.core.host.footnotepopup.Footnote
import io.legado.app.core.host.footnotepopup.FootnotePopupStats
import io.legado.app.core.host.footnotepopup.PopupEvent
import io.legado.app.core.host.footnotepopup.PopupMark
import io.legado.app.core.host.footnotepopup.PopupStage
import io.legado.app.core.host.footnotepopup.PopupState

/**
 * 脚注弹窗状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [PopupEvent]，依据本包冻结的迁移规则产出下一个 [PopupState] 与显式
 * [PopupStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，不持有平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：Open 不存在的 id 被拒计 rejected，不改 openedId；
 * - 判据 ②：anchorY 钳到 [0, ANCHOR_MAX]，越界计 clamped；
 * - 判据 ③：Close 只清 openedId 与 anchorY，缓存保留；再次 Open 同 id 直接命中计 hit；
 * - 判据 ④：同 id 重复 DataReady 后写覆盖计 overwrite；
 * - 判据 ⑤：text 为空的脚注仍可打开，phase 标 EMPTY_NOTE 计 emptyNote；
 * - 判据 ⑥：Ready / Degraded(有 clamped) / Empty(无数据) / Failed。
 */
class FootnotePopupHost {

    /** 当前弹窗快照（不可变，外部只读）。 */
    val state: PopupState
        get() = PopupState(
            footnotes = footnotes,
            openedId = openedId,
            anchorY = anchorY,
            phase = currentPhase(),
        )

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PopupStage = PopupStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PopupMark = PopupMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FootnotePopupStats = FootnotePopupStats.Empty
        private set

    /** 脚注缓存：id -> 脚注。 */
    private var footnotes: Map<String, Footnote> = emptyMap()

    /** 当前打开的脚注 id；未打开为 null。 */
    private var openedId: String? = null

    /** 最近一次打开过的脚注 id；Close 后保留，供再次 Open 命中缓存（判据③）。 */
    private var lastOpenedId: String? = null

    /** 锚点纵向坐标（像素）。 */
    private var anchorY: Int = 0

    /** 是否已有过脚注数据。 */
    private var hasData: Boolean = false

    /** 是否曾出现锚点越界钳制；一旦出现持续保持 Degraded。 */
    private var hasClamped: Boolean = false

    /** 数据缺失失败位；复位或新数据就绪时清除。 */
    private var failed: Boolean = false

    /** 事件入口：就绪、开闭、缺失事件计入事件总数；复位事件在此收口，视觉侧不得就地改状态。 */
    fun dispatch(event: PopupEvent): PopupState {
        when (event) {
            PopupEvent.Reset -> Unit
            else -> stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is PopupEvent.DataReady -> onDataReady(event.list)
            is PopupEvent.Open -> onOpen(event.id, event.anchorY)
            PopupEvent.Close -> onClose()
            is PopupEvent.DataMissing -> onDataMissing(event.reason)
            PopupEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(list: List<Footnote>): PopupState {
        // 判据 ④：同 id 重复就绪，后写覆盖，逐条计 overwrite。
        val overwritten = list.count { footnotes.containsKey(it.id) }
        if (overwritten > 0) {
            stats = stats.copy(overwriteCount = stats.overwriteCount + overwritten)
        }
        footnotes = list.associateBy { it.id }
        hasData = list.isNotEmpty()
        failed = false
        lastMark = PopupMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onOpen(id: String, anchorY: Int): PopupState {
        val note = footnotes[id]
            ?: run {
                // 判据 ①：不存在的 id 被拒，openedId / anchorY 不动。
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                lastMark = PopupMark.REJECTED
                recomputeStage()
                return state
            }
        val clamped = anchorY < ANCHOR_MIN || anchorY > ANCHOR_MAX
        if (clamped) {
            hasClamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val hit = lastOpenedId == id
        if (hit) {
            stats = stats.copy(hitCount = stats.hitCount + 1)
        }
        val emptyNote = note.text.isEmpty()
        if (emptyNote) {
            stats = stats.copy(emptyNoteCount = stats.emptyNoteCount + 1)
        }
        openedId = id
        lastOpenedId = id
        this.anchorY = anchorY.coerceIn(ANCHOR_MIN, ANCHOR_MAX)
        lastMark = when {
            clamped -> PopupMark.CLAMPED
            hit -> PopupMark.HIT
            emptyNote -> PopupMark.EMPTY_NOTE
            else -> PopupMark.PLAIN
        }
        recomputeStage()
        return state
    }

    private fun onClose(): PopupState {
        // 判据 ③：只清打开位与锚点，缓存保留。
        openedId = null
        anchorY = 0
        lastMark = PopupMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onDataMissing(reason: String): PopupState {
        failed = true
        lastMark = PopupMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onReset(): PopupState {
        footnotes = emptyMap()
        openedId = null
        anchorY = 0
        hasData = false
        failed = false
        lastOpenedId = null
        lastMark = PopupMark.PLAIN
        recomputeStage()
        return state
    }

    /** 判据 ⑤：按数据 / 打开位 / 正文空否推导相位字符串。 */
    private fun currentPhase(): String {
        if (!hasData) return "EMPTY"
        val current = openedId ?: return "CLOSED"
        val note = footnotes[current] ?: return "EMPTY_NOTE"
        return if (note.text.isEmpty()) "EMPTY_NOTE" else "OPEN"
    }

    /** 判据 ⑥：Failed 优先，其次 Empty，再 Degraded，其余 Ready。 */
    private fun recomputeStage() {
        stage = when {
            failed -> PopupStage.Failed
            !hasData -> PopupStage.Empty
            hasClamped -> PopupStage.Degraded
            else -> PopupStage.Ready
        }
    }

    companion object {
        /** 判据 ②：锚点纵向坐标下限（像素）。 */
        const val ANCHOR_MIN: Int = 0

        /** 判据 ②：锚点纵向坐标上限（像素）。 */
        const val ANCHOR_MAX: Int = 10000
    }
}
