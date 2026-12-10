package io.legado.app.core.host.dictionarypopup

import io.legado.app.core.host.dictionarypopup.DictMark
import io.legado.app.core.host.dictionarypopup.DictResult
import io.legado.app.core.host.dictionarypopup.DictStage
import io.legado.app.core.host.dictionarypopup.DictionaryEvent
import io.legado.app.core.host.dictionarypopup.DictionaryPopupStats
import io.legado.app.core.host.dictionarypopup.PopupPhase

/**
 * 词典弹窗状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [DictionaryEvent]，依据本包冻结的迁移规则产出下一个相位与显式 [DictStage]。
 * 视觉侧不得就地改状态，只能发事件；规则全部收口在这里。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：同词重复 Query 不重发（计 dedup）；换词进入 LOADING；
 * - 判据 ②：Timeout → FAILED 且保留上次 word；Retry 回到 LOADING 同一词；
 * - 判据 ③：Result 的 word 与当前查询词不一致则丢弃，计 stale；
 * - 判据 ④：definitions 为空视为 NOT_FOUND，不是 FAILED；
 * - 判据 ⑤：Dismiss 回 IDLE 但保留缓存；同词再来一次直接 READY，计 cached；
 * - 判据 ⑥：五相位如上；Degraded = 曾有 stale 丢弃。
 */
class DictionaryPopupHost {

    /** 当前弹窗相位；相位只读透出，视觉侧只消费不就地翻相，迁移只走事件入口。 */
    var phase: PopupPhase = PopupPhase.IDLE
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，不必逐条相位做 when。 */
    var stage: DictStage = DictStage.Empty
        private set

    /** 当前查询词；Timeout / Retry 路径保留不清，失败重试才能回到同一词。 */
    var currentQuery: String? = null
        private set

    /** 当前结果快照；无结果为 null；结果不可变，透出引用后内部缓存不会被外部改乱。 */
    var result: DictResult? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DictMark = DictMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DictionaryPopupStats = DictionaryPopupStats.Empty
        private set

    /** 本地缓存：词形 → 已就绪结果；Dismiss 不清。 */
    private val cache: MutableMap<String, DictResult> = mutableMapOf()

    /** 是否出现过 stale 丢弃；一旦出现持续保持 Degraded。 */
    private var staleSeen: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DictionaryEvent): PopupPhase {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DictionaryEvent.Query -> onQuery(event.word)
            is DictionaryEvent.Result -> onResult(event.res)
            DictionaryEvent.Timeout -> onTimeout()
            DictionaryEvent.Retry -> onRetry()
            DictionaryEvent.Dismiss -> onDismiss()
        }
    }

    private fun onQuery(word: String): PopupPhase {
        val q = word.trim()
        if (q.isEmpty()) {
            lastMark = DictMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            recomputeStage()
            return phase
        }

        // 判据 ⑤：缓存命中直接就绪，计 cached。
        val cached = cache[q]
        if (cached != null) {
            currentQuery = q
            result = cached
            phase = PopupPhase.READY
            lastMark = DictMark.CACHED
            stats = stats.copy(cachedCount = stats.cachedCount + 1)
            recomputeStage()
            return phase
        }

        // 判据 ①：同词正在加载中，重复 Query 不重发，计 dedup。
        if (q == currentQuery && phase == PopupPhase.LOADING) {
            lastMark = DictMark.DEDUP
            stats = stats.copy(dedupCount = stats.dedupCount + 1)
            recomputeStage()
            return phase
        }

        currentQuery = q
        // 判据③：换新词进入在途时清空既有快照；stale 结果不覆写，待新词结果到达再整体替换。
        result = null
        phase = PopupPhase.LOADING
        lastMark = DictMark.PLAIN
        recomputeStage()
        return phase
    }

    private fun onResult(res: DictResult): PopupPhase {
        // 判据 ③：结果词与当前查询词不一致，整条丢弃，相位不变。
        if (res.word != currentQuery) {
            lastMark = DictMark.STALE
            staleSeen = true
            stats = stats.copy(staleCount = stats.staleCount + 1)
            recomputeStage()
            return phase
        }

        result = res
        // 判据 ④：释义为空按未查到处理，不落 FAILED，也不写缓存。
        phase = if (res.definitions.isEmpty()) {
            PopupPhase.NOT_FOUND
        } else {
            cache[res.word] = res
            PopupPhase.READY
        }
        lastMark = DictMark.PLAIN
        recomputeStage()
        return phase
    }

    private fun onTimeout(): PopupPhase {
        if (phase != PopupPhase.LOADING) {
            lastMark = DictMark.INVALID
            recomputeStage()
            return phase
        }
        // 判据 ②：FAILED 保留上次 word，currentQuery 不清。
        phase = PopupPhase.FAILED
        lastMark = DictMark.PLAIN
        recomputeStage()
        return phase
    }

    private fun onRetry(): PopupPhase {
        if (phase != PopupPhase.FAILED || currentQuery == null) {
            lastMark = DictMark.INVALID
            recomputeStage()
            return phase
        }
        // 判据 ②：回到 LOADING，仍是同一词。
        phase = PopupPhase.LOADING
        lastMark = DictMark.PLAIN
        recomputeStage()
        return phase
    }

    private fun onDismiss(): PopupPhase {
        // 判据 ⑤：回 IDLE，缓存与当前结果清空展示，缓存 Map 保留。
        phase = PopupPhase.IDLE
        result = null
        currentQuery = null
        lastMark = DictMark.PLAIN
        recomputeStage()
        return phase
    }

    /** 按相位与 stale 标记落四态；统计累计值不在复位时清零。 */
    private fun recomputeStage() {
        stage = when {
            staleSeen -> DictStage.Degraded
            phase == PopupPhase.IDLE -> DictStage.Empty
            phase == PopupPhase.FAILED -> DictStage.Failed
            else -> DictStage.Ready
        }
    }
}
