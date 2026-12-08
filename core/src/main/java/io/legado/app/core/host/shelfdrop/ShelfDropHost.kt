package io.legado.app.core.host.shelfdrop

import io.legado.app.core.host.shelfdrop.DropEvent
import io.legado.app.core.host.shelfdrop.DropItem
import io.legado.app.core.host.shelfdrop.DropState
import io.legado.app.core.host.shelfdrop.ShelfDropStatsRecorder

/** 零条目打开时的可读原因码。 */
const val REASON_NO_ITEMS: String = "NO_ITEMS"

/**
 * 浮层态显式三态：Ready / Empty / Failed。
 *
 * Empty 由零条目 Open 触发（expanded 必为 false）；Failed 由 DataMissing 触发。
 */
sealed interface DropHostState {

    /** 常规态：展开与否、条目、勾选、锚点都在 [state] 快照内。 */
    data class Ready(
        val state: DropState,
    ) : DropHostState

    /** 零条目：携带原因码 [REASON_NO_ITEMS]。 */
    data class Empty(
        val reason: String,
    ) : DropHostState

    /** 数据缺失：携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : DropHostState
}

/** 回执标记：OK 通过；REJECTED 触达多选上限；INVALID 命中禁用 / 不存在条目。 */
enum class DropMark {

    OK,
    REJECTED,
    INVALID,
}

/**
 * 浮层状态机回执。
 *
 * @param state 迁移后的浮层态
 * @param mark 判定标记
 * @param reason 拦截原因；正常通过为 null
 */
data class DropResult(
    val state: DropHostState,
    val mark: DropMark,
    val reason: String?,
)

/**
 * 书架下拉浮层状态机（纯 JVM，无渲染）。
 * 为什么这样做：展开态、勾选集合与锚点收口在本类统一迁移，视觉层只发事件不就地改集合，
 * 避免多选上限与可选项过滤在壳层各算一套；不依赖系统时钟，锚点纵坐标由入参透传。
 *
 * 迁移口径：
 * - Close 只清展开态，勾选保留；再次 Open 恢复上次勾选与新锚点。
 * - 多选上限 [maxSelection]：超限拒绝本次勾选，原集合不变，不回滚成空。
 * - 全选只收可选项；禁选项点击不动作。
 * - Failed 态为终端语义：除 DataReady 等价事件外一律驳回不动。
 */
class ShelfDropHost {

    /** 多选上限：批量操作防误选，超出的勾选请求整条拒绝。 */
    private val maxSelection: Int = 8

    private var items: List<DropItem> = emptyList()
    private var selected: Set<String> = emptySet()
    private var anchorY: Int = 0
    private var expanded: Boolean = false
    private var state: DropHostState = DropHostState.Ready(
        DropState(expanded = false, items = emptyList(), selected = emptySet(), anchorY = 0),
    )
    private val recorder = ShelfDropStatsRecorder()

    /** 投递一个浮层事件，返回迁移回执。 */
    fun accept(event: DropEvent): DropResult {
        recorder.recordEvent()
        return when (event) {
            is DropEvent.Open -> onOpen(event.anchorY, event.items)
            is DropEvent.Close -> onClose()
            is DropEvent.ToggleItem -> onToggleItem(event.id)
            is DropEvent.SelectSingle -> onSelectSingle(event.id)
            is DropEvent.SelectAll -> onSelectAll()
            is DropEvent.Clear -> onClear()
            is DropEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfDropStats = recorder.snapshot()

    private fun onOpen(anchorY: Int, items: List<DropItem>): DropResult {
        if (items.isEmpty()) {
            expanded = false
            this.items = emptyList()
            state = DropHostState.Empty(REASON_NO_ITEMS)
            return DropResult(state, DropMark.OK, REASON_NO_ITEMS)
        }
        this.items = items
        this.anchorY = anchorY
        expanded = true
        // 新条目集合里已不存在的旧勾选自然失效；仍存在的勾选原样恢复。
        selected = selected.intersect(items.map { it.id }.toSet())
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onClose(): DropResult {
        expanded = false
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onToggleItem(id: String): DropResult {
        failedGuard()?.let { return it }
        val item = items.find { it.id == id }
        if (item == null || !item.enabled) {
            recorder.recordInvalid()
            state = DropHostState.Ready(currentState())
            return DropResult(state, DropMark.INVALID, "条目 $id 不存在或已禁用")
        }
        if (id in selected) {
            selected = selected - id
            state = DropHostState.Ready(currentState())
            return DropResult(state, DropMark.OK, null)
        }
        if (selected.size >= maxSelection) {
            recorder.recordRejected()
            state = DropHostState.Ready(currentState())
            return DropResult(
                state,
                DropMark.REJECTED,
                "多选上限 $maxSelection，本次勾选被拒绝",
            )
        }
        selected = selected + id
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onSelectSingle(id: String): DropResult {
        failedGuard()?.let { return it }
        val item = items.find { it.id == id }
        if (item == null || !item.enabled) {
            recorder.recordInvalid()
            state = DropHostState.Ready(currentState())
            return DropResult(state, DropMark.INVALID, "条目 $id 不存在或已禁用")
        }
        selected = setOf(id)
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onSelectAll(): DropResult {
        failedGuard()?.let { return it }
        selected = items.filter { it.enabled }.map { it.id }.toSet()
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onClear(): DropResult {
        failedGuard()?.let { return it }
        selected = emptySet()
        state = DropHostState.Ready(currentState())
        return DropResult(state, DropMark.OK, null)
    }

    private fun onDataMissing(reason: String): DropResult {
        state = DropHostState.Failed(reason)
        return DropResult(state, DropMark.OK, reason)
    }

    private fun failedGuard(): DropResult? {
        if (state !is DropHostState.Failed) return null
        recorder.recordInvalid()
        return DropResult(state, DropMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun currentState(): DropState =
        DropState(expanded = expanded, items = items, selected = selected, anchorY = anchorY)
}
