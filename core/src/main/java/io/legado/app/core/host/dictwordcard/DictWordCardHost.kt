package io.legado.app.core.host.dictwordcard

import io.legado.app.core.host.dictwordcard.DictWordCardEvent
import io.legado.app.core.host.dictwordcard.DictWordCardMark
import io.legado.app.core.host.dictwordcard.DictWordCardStage
import io.legado.app.core.host.dictwordcard.DictWordCardStats
import io.legado.app.core.host.dictwordcard.WordCard
import io.legado.app.core.host.dictwordcard.WordCardState
import io.legado.app.core.host.dictwordcard.WordSense

/**
 * 词条卡片状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 音标为 null 时展示侧回落空串、不占位斜杠，载入计 nullPhonetic；
 * - 义项按词性字母序稳定排序，同词性保持原序，顺序改变计 ordered；
 * - ToggleStar 在无卡片时被拒计 rejected；ToggleExpand 在义项 ≤2 时无效计 noop；
 * - 释义空白的义项入表即过滤，计 dropped；三态 Ready / Degraded（有 dropped / nullPhonetic）/ Empty。
 */
class DictWordCardHost {

    /** 当前卡片快照（不可变，外部只读）。 */
    var state: WordCardState = WordCardState(card = null, expanded = false, star = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，不必逐条标记做 when。 */
    var stage: DictWordCardStage = DictWordCardStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DictWordCardMark = DictWordCardMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）；提示码只透出展示，不回写状态判定。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DictWordCardStats = DictWordCardStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DictWordCardEvent): WordCardState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val out = when (event) {
            is DictWordCardEvent.Load -> onLoad(event.card)
            DictWordCardEvent.ToggleExpand -> onToggleExpand()
            DictWordCardEvent.ToggleStar -> onToggleStar()
            DictWordCardEvent.Clear -> onClear()
            DictWordCardEvent.Reset -> onReset()
        }
        deriveStage()
        return out
    }

    private fun onLoad(card: WordCard): WordCardState {
        val dropped = card.senses.count { it.meaning.isBlank() }
        val kept = card.senses.filter { it.meaning.isNotBlank() }
        val sorted = kept.sortedBy { it.pos }
        val reordered = kept != sorted
        val nullPhonetic = card.phonetic == null
        val normalized = card.copy(senses = sorted)
        state = WordCardState(card = normalized, expanded = false, star = false)
        when {
            dropped > 0 -> lastMark = DictWordCardMark.DROPPED
            nullPhonetic -> lastMark = DictWordCardMark.NULL_PHONETIC
            reordered -> lastMark = DictWordCardMark.ORDERED
            else -> lastMark = DictWordCardMark.PLAIN
        }
        lastHint = null
        stats = stats.copy(
            droppedCount = stats.droppedCount + dropped,
            nullPhoneticCount = stats.nullPhoneticCount + if (nullPhonetic) 1 else 0,
            orderedCount = stats.orderedCount + if (reordered) 1 else 0,
        )
        return state
    }

    private fun onToggleStar(): WordCardState {
        if (state.card == null) {
            reject()
            return state
        }
        state = state.copy(star = !state.star)
        lastMark = DictWordCardMark.PLAIN
        lastHint = null
        return state
    }

    private fun onToggleExpand(): WordCardState {
        val card = state.card
        if (card == null) {
            reject()
            return state
        }
        if (card.senses.size <= EXPAND_THRESHOLD) {
            lastMark = DictWordCardMark.NOOP
            lastHint = null
            stats = stats.copy(noopCount = stats.noopCount + 1)
            return state
        }
        state = state.copy(expanded = !state.expanded)
        lastMark = DictWordCardMark.PLAIN
        lastHint = null
        return state
    }

    private fun onClear(): WordCardState {
        state = WordCardState(card = null, expanded = false, star = false)
        lastMark = DictWordCardMark.PLAIN
        lastHint = null
        return state
    }

    private fun onReset(): WordCardState {
        state = WordCardState(card = null, expanded = false, star = false)
        reason = null
        lastMark = DictWordCardMark.PLAIN
        lastHint = null
        return state
    }

    /** 音标展示文本：null 回落空串，不输出占位斜杠。 */
    fun phoneticDisplay(): String = state.card?.phonetic ?: ""

    private fun reject() {
        lastMark = DictWordCardMark.REJECTED
        lastHint = null
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun deriveStage() {
        stage = when {
            reason != null -> DictWordCardStage.Failed
            state.card == null -> DictWordCardStage.Empty
            stats.droppedCount > 0 || stats.nullPhoneticCount > 0 -> DictWordCardStage.Degraded
            else -> DictWordCardStage.Ready
        }
    }

    companion object {
        /** 义项条数 ≤ 该阈值时本就全显示，展开切换记 noop。 */
        const val EXPAND_THRESHOLD: Int = 2
    }
}
