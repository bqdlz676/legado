package io.legado.app.core.shelf

/**
 * 书架动作封闭集合：视觉侧 / 接入层把手势与系统事件翻译成这些动作，迁移器只认本集合。
 *
 * 对齐 `ReadingHost.HostAction` 体例（`core/src/main/java/io/legado/app/core/host/ReadingHost.kt:33-38`）：
 * 动作携带必要参数，不持有平台类型；视觉侧不得自行改状态，只能发动作。
 */
sealed interface ShelfAction {

    /** 切换排序键；书籍重排，锚点按书 id 映射恢复到新位置。 */
    data class SetOrderKey(val key: ShelfOrderKey) : ShelfAction

    /** 切换分组模式；书籍集合与锚点不变，视图分组由 [ShelfOrderPolicy.group] 派生。 */
    data class SetGroupMode(val mode: ShelfGroupMode) : ShelfAction

    /** 外部请求恢复滚动锚点（配置变更 / 回栈）；越界锚点由迁移器裁剪，空集落 null。 */
    data class RestoreAnchor(val anchor: ShelfAnchor?) : ShelfAction

    /** 删除指定书籍；锚点前移 / 收敛，选中集合同步移除；删空降级空态引导。 */
    data class DeleteBook(val id: String) : ShelfAction

    /**
     * 新数据回流：重算排序、生命周期降级判定、锚点按 id 恢复。
     *
     * @param lifecycle 接入层判定的当前态（内容 / 离线 / 失败等）；空列表一律强制 [ShelfLifecycle.EMPTY]，
     * 口径回源 `InkShelfFragment.kt:180-184`（空列表优先落 EMPTY，先于离线 / 内容判定）。
     */
    data class Refresh(
        val books: List<ShelfBookEntry>,
        val lifecycle: ShelfLifecycle,
    ) : ShelfAction

    /** 切换多选选中态；单击打开不走本动作。书籍不存在时动作被忽略（幂等）。 */
    data class ToggleSelect(val id: String) : ShelfAction

    /** 错误态 / 手动重试：回首帧加载态重新订阅；锚点保留，待回流后再映射。 */
    data object Retry : ShelfAction
}

/**
 * 书架状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 为什么归 core：迁移规则是零 android / 零 ui import 的纯 JVM 规则，与 `ReadingHostReducer`
 * 同类，可在纯 JVM 下单测；视觉侧不许自己改状态，规则全部收口在这里。
 *
 * 〔写法口径·勿回退〕参照 `ReadingHost.kt:68-71`：若后续本 object 改为实现某接口，
 * 实现体内嵌套类型必须写全限定名，裸写 / typealias 绕不过（CI 曾两次实红）。本单不实现接口，
 * 顶层 sealed 类型直接引用，无此坑。
 */
object ShelfReducer {

    fun reduce(state: ShelfState, action: ShelfAction): ShelfState = when (action) {
        is ShelfAction.SetOrderKey -> {
            val sorted = ShelfOrderPolicy.sort(state.books, action.key)
            state.copy(
                orderKey = action.key,
                books = sorted,
                anchor = remapAnchor(state.anchor, state.books, sorted),
            )
        }

        is ShelfAction.SetGroupMode -> state.copy(groupMode = action.mode)

        is ShelfAction.RestoreAnchor -> state.copy(
            anchor = clampAnchor(action.anchor, state.books.size),
        )

        is ShelfAction.DeleteBook -> removeBook(state, action.id)

        is ShelfAction.Refresh -> refresh(state, action.books, action.lifecycle)

        is ShelfAction.ToggleSelect -> toggleSelect(state, action.id)

        ShelfAction.Retry -> state.copy(lifecycle = ShelfLifecycle.INIT_LOADING)
    }

    /** 数据回流：排序重算、空集降级、锚点按 id 恢复、选中集合同现存书籍求交。 */
    private fun refresh(
        state: ShelfState,
        incoming: List<ShelfBookEntry>,
        lifecycle: ShelfLifecycle,
    ): ShelfState {
        val sorted = ShelfOrderPolicy.sort(incoming, state.orderKey)
        // 空列表优先 EMPTY（回源 InkShelfFragment.kt:181）；非空沿用接入层判定的态。
        val nextLifecycle = if (sorted.isEmpty()) ShelfLifecycle.EMPTY else lifecycle
        val guidance = if (nextLifecycle == ShelfLifecycle.EMPTY) {
            ShelfGuidance.IMPORT_LOCAL
        } else {
            ShelfGuidance.NONE
        }
        val liveIds = sorted.map { it.id }.toSet()
        return state.copy(
            lifecycle = nextLifecycle,
            books = sorted,
            anchor = remapAnchor(state.anchor, state.books, sorted),
            selectedIds = state.selectedIds.intersect(liveIds),
            guidance = guidance,
        )
    }

    /**
     * 删除后重算。
     *
     * 锚点规则（删除索引 [index] 后）：
     * - 锚点为 null：保持 null；
     * - 锚点索引 > index：被删项在锚点之前，锚点前移一位；
     * - 锚点索引 == index：锚点正落在被删项上，保留原索引（指向后一项），再统一夹界；
     * - 锚点索引 < index：不动。
     * 末项被删导致锚点越界时，收敛到新末位；集合删空时锚点落 null。
     */
    private fun removeBook(state: ShelfState, id: String): ShelfState {
        val index = state.books.indexOfFirst { it.id == id }
        if (index < 0) return state // 幂等：重复删不存在的书不崩、状态不变。

        val remaining = state.books.filterNot { it.id == id }
        val anchor = when (val old = state.anchor) {
            null -> null
            else -> {
                val shifted = when {
                    remaining.isEmpty() -> null
                    old.index > index -> ShelfAnchor(old.index - 1, old.offset)
                    else -> old
                }
                clampAnchor(shifted, remaining.size)
            }
        }
        val selected = state.selectedIds - id
        val lifecycle = if (remaining.isEmpty()) ShelfLifecycle.EMPTY else state.lifecycle
        val guidance = if (remaining.isEmpty()) ShelfGuidance.IMPORT_LOCAL else state.guidance
        return state.copy(
            books = remaining,
            anchor = anchor,
            selectedIds = selected,
            lifecycle = lifecycle,
            guidance = guidance,
        )
    }

    /** 多选切换：书不存在则原样返回；存在则在选中集合内加入 / 移除。 */
    private fun toggleSelect(state: ShelfState, id: String): ShelfState {
        if (state.books.none { it.id == id }) return state
        val next = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
        return state.copy(selectedIds = next)
    }

    /**
     * 锚点按 id 映射到新列表位置：旧锚点索引处的书，在新列表里找同 id 的位置；
     * 找不到（书已被删 / 集合整体替换）则旧索引夹界兜底；新集合为空落 null。
     */
    private fun remapAnchor(
        old: ShelfAnchor?,
        oldBooks: List<ShelfBookEntry>,
        newBooks: List<ShelfBookEntry>,
    ): ShelfAnchor? {
        if (old == null) return null
        if (newBooks.isEmpty()) return null
        val oldId = oldBooks.getOrNull(old.index)?.id
        val newIndex = if (oldId != null) newBooks.indexOfFirst { it.id == oldId } else -1
        val finalIndex = if (newIndex >= 0) newIndex else old.index.coerceIn(0, newBooks.size - 1)
        return ShelfAnchor(finalIndex, old.offset)
    }

    /** 锚点夹界：null 或空集合落 null；索引超出 [size) 收敛到末位。 */
    private fun clampAnchor(anchor: ShelfAnchor?, size: Int): ShelfAnchor? {
        if (anchor == null || size == 0) return null
        return anchor.copy(index = anchor.index.coerceIn(0, size - 1))
    }
}
