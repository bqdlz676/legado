package io.legado.app.core.host.searchsuggest

import io.legado.app.core.host.searchsuggest.SearchSuggestStatsRecorder
import io.legado.app.core.host.searchsuggest.SuggestEvent
import io.legado.app.core.host.searchsuggest.SuggestItem
import io.legado.app.core.host.searchsuggest.SuggestState
import io.legado.app.core.text.order.LabelOrder

/**
 * 建议态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：无关键词与「有结果但含兜底条目」是两种
 * 交互分流（占位提示 vs 正常上屏 + 弱兜底），视觉层必须按态区分。
 */
sealed interface SuggestHostState {

    /** 结果齐备，条目全部命中当前关键词前缀。 */
    data class Ready(
        val snapshot: SuggestState,
    ) : SuggestHostState

    /** 存在非前缀兜底条目；[tailTexts] 给出被置后的条目词面。 */
    data class Degraded(
        val snapshot: SuggestState,
        val tailTexts: List<String>,
    ) : SuggestHostState

    /** 尚未输入关键词；条目为空，链路正常。 */
    data class Empty(
        val snapshot: SuggestState,
    ) : SuggestHostState

    /** 数据缺失：携带可读原因，等待下一次结果回执恢复。 */
    data class Failed(
        val reason: String,
    ) : SuggestHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截。 */
enum class SuggestMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的建议态
 * @param mark 判定标记；INVALID 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class SuggestResult(
    val state: SuggestHostState,
    val mark: SuggestMark,
    val reason: String?,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [SuggestHostState] 一一对应。 */
enum class SuggestStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索建议状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [SuggestEvent.Input] 只改关键词并置 pending=true，不自行生成结果；同词重复输入幂等。
 * - 结果按 weight 降序，同 weight 按 text 字典序（确定性），计 ordered。
 * - 非当前关键词前缀的条目保留但置后，逐条计 deprioritized。
 * - [SuggestEvent.Timeout] 保持 pending=true、条目清空，计 timedOut。
 *
 * 本包事件集合内无失败入口，[SuggestHostState.Failed] 分支为契约对称预留，当前不可达。
 */
class SearchSuggestHost {

    private var currentKeyword: String = ""
    private var items: MutableList<SuggestItem> = mutableListOf()
    private var pending: Boolean = false
    private val tailTexts: MutableList<String> = mutableListOf()
    private var state: SuggestHostState = SuggestHostState.Empty(
        SuggestState("", emptyList(), false),
    )
    private val recorder = SearchSuggestStatsRecorder()

    /** 投递一个建议事件，返回迁移回执。 */
    fun accept(event: SuggestEvent): SuggestResult {
        recorder.recordEvent()
        return when (event) {
            is SuggestEvent.Input -> onInput(event.keyword)
            is SuggestEvent.Result -> onResult(event.items)
            is SuggestEvent.Timeout -> onTimeout()
            is SuggestEvent.Clear -> onClear()
            is SuggestEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): SuggestHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): SuggestStage = when (state) {
        is SuggestHostState.Ready -> SuggestStage.Ready
        is SuggestHostState.Degraded -> SuggestStage.Degraded
        is SuggestHostState.Empty -> SuggestStage.Empty
        is SuggestHostState.Failed -> SuggestStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SearchSuggestStats = recorder.snapshot()

    private fun onInput(raw: String): SuggestResult {
        val kw = raw.trim()
        if (kw == currentKeyword) {
            // 判据⑤：同词重复 Input 幂等，状态不发生迁移。
            return SuggestResult(state, SuggestMark.OK, null)
        }
        currentKeyword = kw
        pending = true
        items.clear()
        tailTexts.clear()
        rebuild()
        return SuggestResult(state, SuggestMark.OK, null)
    }

    private fun onResult(itemsIn: List<SuggestItem>): SuggestResult {
        recorder.recordOrdered()
        // 排序链（判据②，全结果统一序，不在兜底组二次重排）：
        //   ① weight 降序；② 同权重按 text 字典序（复用 [LabelOrder]，UTF-16 码元序兜底）。
        val sorted = itemsIn.sortedWith(
            compareByDescending<SuggestItem> { it.weight }
                .thenComparator { a, b -> LabelOrder.compare(a.text, b.text) },
        )
        val head = mutableListOf<SuggestItem>()
        val tail = mutableListOf<SuggestItem>()
        for (item in sorted) {
            if (item.text.startsWith(currentKeyword)) {
                head.add(item)
            } else {
                tail.add(item)
            }
        }
        // 兜底组沿用全局已排序序列（权重降序 · 同权词面升序），不按词面再做一次整体重排；
        // 否则权重次序会在兜底组内被丢掉。头/尾两组各自保留上一步的确定性次序。
        val tailOrdered = tail
        for (item in tailOrdered) {
            recorder.recordDeprioritized()
        }
        this.items = (head + tailOrdered).toMutableList()
        tailTexts.clear()
        tailTexts.addAll(tailOrdered.map { it.text })
        pending = false
        rebuild()
        return SuggestResult(state, SuggestMark.OK, null)
    }

    private fun onTimeout(): SuggestResult {
        pending = true
        items.clear()
        tailTexts.clear()
        recorder.recordTimedOut()
        rebuild()
        return SuggestResult(state, SuggestMark.OK, null)
    }

    private fun onClear(): SuggestResult {
        currentKeyword = ""
        items.clear()
        pending = false
        tailTexts.clear()
        rebuild()
        return SuggestResult(state, SuggestMark.OK, null)
    }

    private fun onReset(): SuggestResult {
        currentKeyword = ""
        items.clear()
        pending = false
        tailTexts.clear()
        rebuild()
        return SuggestResult(state, SuggestMark.OK, null)
    }

    private fun rebuild() {
        val snapshot = SuggestState(currentKeyword, items.toList(), pending)
        val next = when {
            currentKeyword.isBlank() -> SuggestHostState.Empty(snapshot)
            tailTexts.isNotEmpty() -> SuggestHostState.Degraded(
                snapshot,
                tailTexts.toList(),
            )
            else -> SuggestHostState.Ready(snapshot)
        }
        state = next
    }
}
