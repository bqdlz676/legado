package io.legado.app.core.host.dictetymon

import io.legado.app.core.host.dictetymon.DictetymonStats
import io.legado.app.core.host.dictetymon.EtymonEvent
import io.legado.app.core.host.dictetymon.EtymonMark
import io.legado.app.core.host.dictetymon.EtymonStage
import io.legado.app.core.host.dictetymon.EtymonState
import io.legado.app.core.host.dictetymon.EtymonStep

/**
 * 词源链状态机迁移器（纯 JVM，可单测）：事件进、不可变快照出；归一规则全部收口在本类，不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：词条空白 → 整链不可用，快照清空落 Empty；此后 [EtymonEvent.ToggleCollapse] 一律被拒计 rejected；
 * - 判据②：释义空白的节点过滤计 dropped；
 * - 判据③：代际标签不在白名单内回落「引申」计 invalid；
 * - 判据④：词条非空但归一后无节点 → Empty；有节点 → Ready，本批曾有 dropped/invalid 则 Degraded；
 * - 判据⑤：[EtymonEvent.ToggleCollapse] 在有效链上幂等翻转计 toggled；
 * - 判据⑥：四态 Ready / Degraded / Empty / Failed；本包事件集合内无失败入口，Failed 为契约对称预留。
 */
class DictetymonHost {

    /** 当前词源链快照（不可变，外部只读）。 */
    var state: EtymonState = EtymonState(word = "", steps = emptyList(), collapsed = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，Failed 为契约对称预留。 */
    var stage: EtymonStage = EtymonStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null；原因只读透出，供界面提示而非再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: EtymonMark = EtymonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DictetymonStats = DictetymonStats.Empty
        private set

    /** 是否曾载入有效词条：空态靠这个标志判，不能看 state.word。 */
    private var hasWord: Boolean = false

    /** 累计是否出现过丢弃 / 非法节点：Degraded 判定取累计口径，复位时一并清。 */
    private var anyDropped: Boolean = false
    private var anyInvalid: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EtymonEvent): EtymonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EtymonEvent.Load -> onLoad(event.word, event.steps)
            EtymonEvent.ToggleCollapse -> onToggle()
            EtymonEvent.Reset -> onReset()
        }
    }

    private fun onLoad(rawWord: String, rawSteps: List<EtymonStep>): EtymonState {
        val word = rawWord.trim()
        if (word.isEmpty()) {
            // 判据①：词条空白整链不可用；清空快照，折叠切换在此后被拒。
            hasWord = false
            anyDropped = false
            anyInvalid = false
            state = EtymonState(word = "", steps = emptyList(), collapsed = false)
            stage = EtymonStage.Empty
            reason = null
            lastMark = EtymonMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }

        var dropped = 0
        var invalid = 0
        val normalized = rawSteps.mapNotNull { raw ->
            val gloss = raw.gloss.trim()
            if (gloss.isEmpty()) {
                // 判据②：空白释义节点不进链，计 dropped。
                dropped += 1
                return@mapNotNull null
            }
            val rawEra = raw.era.trim()
            val era = if (rawEra in VALID_ERAS) rawEra else FALLBACK_ERA
            if (era != rawEra) {
                // 判据③：非法代际回落兜底代际，计 invalid。
                invalid += 1
            }
            EtymonStep(era = era, gloss = gloss)
        }

        anyDropped = anyDropped || dropped > 0
        anyInvalid = anyInvalid || invalid > 0
        if (dropped > 0) {
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }

        // 同一词条再次载入时保留既有折叠态；空链载入不沿用上次折叠。
        val collapsed = state.collapsed && hasWord
        state = EtymonState(word = word, steps = normalized, collapsed = collapsed)
        hasWord = true
        reason = null
        lastMark = when {
            invalid > 0 -> EtymonMark.INVALID
            dropped > 0 -> EtymonMark.DROPPED
            else -> EtymonMark.PLAIN
        }
        stage = when {
            normalized.isEmpty() -> EtymonStage.Empty
            anyDropped || anyInvalid -> EtymonStage.Degraded
            else -> EtymonStage.Ready
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onToggle(): EtymonState {
        if (!hasWord || stage == EtymonStage.Failed) {
            // 判据①：无词条时整链不可用，折叠切换被拒计 rejected。
            lastMark = EtymonMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        // 判据⑤：有效链上幂等翻转；重复切换只是再翻回去，状态可逆。
        state = state.copy(collapsed = !state.collapsed)
        lastMark = EtymonMark.TOGGLED
        stats = stats.copy(
            toggledCount = stats.toggledCount + 1,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onReset(): EtymonState {
        hasWord = false
        anyDropped = false
        anyInvalid = false
        state = EtymonState(word = "", steps = emptyList(), collapsed = false)
        stage = EtymonStage.Empty
        reason = null
        lastMark = EtymonMark.PLAIN
        return state
    }

    companion object {
        /** 合法代际白名单；不在表内的标签一律回落 [FALLBACK_ERA]。 */
        private val VALID_ERAS = setOf("本义", "引申", "假借", "通假")

        /** 非法代际标签的兜底代际。 */
        private const val FALLBACK_ERA = "引申"
    }
}
