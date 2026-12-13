package io.legado.app.base.adapter

import android.content.Context
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.viewbinding.ViewBinding

/**
 * 纯 Compose 行的 RecyclerView 承接件（过渡桥件）。
 *
 * 用途：尚未迁往 LazyColumn 的旧页面，先把 Compose 行挂进真实 RecyclerView；行内容由宿主
 * 以 [content] 传入。item 模型与 Diff 相等性仍走 [diffItemCallback]，与旧通道共用同一套
 * DiffUtil，不另立比较规则。
 *
 * 长按通道：旧 VB 通道的 `registerListener` 可在行 ViewHolder 上挂长按；Compose 通道没有对应
 * 注册口，故这里补一个可选 [onLongClick]，绑定到承载行的 [ComposeViewHolder.itemView]，
 * 返回 true 表示已消费。回调签名与旧 `setOnItemLongClickListener` 口径一致。
 *
 * 四条可选通道（构造不传时适配器行为与首批迁移完全一致，旧路径零改动）：
 * 1. 拖拽重排：[onMove] 上抛换位区间，[onDragStateChanged] 回写拖拽起止；桥件不自己落库，
 *    持久化由宿主接回调完成（旧 `ItemTouchCallback.swap` 的 `movedItems` 落库口径）。
 * 2. 滑动多选：[selectedItems] / [onToggle] / 全选 / 反选 / 清空入口；选择态上行到宿主，
 *    页脚计数同步由宿主接 [onSelectionChanged]。
 * 3. 单选组：[currentSingle] / [onSelect]；跨行互斥态由宿主持有，行组件只读。
 * 4. header 分组行：[rowKind] 把条目分为头行 / 普通行，头行走 [headerContent]，普通行走 [content]。
 *
 * 退役口径：页面迁往 LazyColumn 后本件不再被引用，随旧地基（[DiffRecyclerAdapter] /
 * [ComposeViewHolder]）一并删除，不长期保留双轨。
 */
abstract class ComposeRowAdapter<ITEM>(
    context: Context,
    private val content: @Composable (item: ITEM, position: Int) -> Unit,
    private val onLongClick: ((item: ITEM, position: Int) -> Boolean)? = null,
    // —— 拖拽重排通道 ——
    private val onMove: ((from: Int, to: Int) -> Unit)? = null,
    private val onDragStateChanged: ((dragging: Boolean) -> Unit)? = null,
    // —— 滑动多选通道 ——
    private val onToggle: ((item: ITEM) -> Unit)? = null,
    private val onSelectionChanged: ((selected: Set<ITEM>) -> Unit)? = null,
    // —— 单选组通道 ——
    private val onSelect: ((item: ITEM) -> Unit)? = null,
    // —— header 分组行通道 ——
    private val rowKind: ((item: ITEM) -> RowKind)? = null,
    private val headerContent: (@Composable (item: ITEM, position: Int) -> Unit)? = null,
) : DiffRecyclerAdapter<ITEM, ViewBinding>(context) {

    /** 多选集合纯状态；未接多选通道时为空集，不影响旧行为。 */
    private val selection = SelectionState<ITEM>()

    /** 单选组纯状态；未接单选通道时为 null。 */
    private val singleSelect = SingleSelectState<ITEM>()

    final override fun getItemKind(item: ITEM, position: Int) = ItemKind.COMPOSE

    final override fun composeContent(holder: ComposeViewHolder, item: ITEM) {
        val position = holder.layoutPosition
        val kind = rowKind?.invoke(item) ?: RowKind.ITEM
        holder.itemView.setOnLongClickListener {
            val current = getItem(holder.layoutPosition) ?: return@setOnLongClickListener false
            onLongClick?.invoke(current, holder.layoutPosition) ?: false
        }
        holder.setContent {
            when (kind) {
                RowKind.HEADER -> headerContent?.invoke(item, position) ?: content(item, position)
                RowKind.ITEM -> content(item, position)
            }
        }
    }

    // ===== 拖拽重排通道 =====

    /**
     * 拖拽换位上抛：宿主据此交换源列表顺序并持久化（旧 `ItemTouchCallback.swap` 的
     * `movedItems` 落库回调口径）。桥件不自己落库、不直接改内部列表。
     */
    fun reportMove(from: Int, to: Int) {
        onMove?.invoke(from, to)
    }

    /** 拖拽起止回写（旧 `onDragStarted` / `onClearView` 口径）。 */
    fun reportDragState(dragging: Boolean) {
        onDragStateChanged?.invoke(dragging)
    }

    // ===== 滑动多选通道 =====

    /** 当前选中条目快照。 */
    val selectedItems: Set<ITEM> get() = selection.selected

    fun isSelected(item: ITEM) = selection.isSelected(item)

    /** 切换单项选中；选择态上行，回调宿主同步页脚计数。 */
    fun toggleSelection(item: ITEM) {
        selection.toggle(item)
        onToggle?.invoke(item)
        onSelectionChanged?.invoke(selection.selected)
    }

    /** 全选当前列表条目。 */
    fun selectAll() {
        selection.selectAll(getItems())
        onSelectionChanged?.invoke(selection.selected)
    }

    /** 清空选择。 */
    fun clearSelection() {
        selection.clear()
        onSelectionChanged?.invoke(selection.selected)
    }

    /** 反选当前列表条目。 */
    fun invertSelection() {
        selection.invert(getItems())
        onSelectionChanged?.invoke(selection.selected)
    }

    // ===== 单选组通道 =====

    /** 当前单选选中项；null 表示未选中。 */
    val currentSingle: ITEM? get() = singleSelect.selected

    fun isSingleSelected(item: ITEM) = singleSelect.isSelected(item)

    /** 选中单项；互斥由 [SingleSelectState] 保证，回调宿主刷新跨行态。 */
    fun selectSingle(item: ITEM) {
        singleSelect.select(item)
        onSelect?.invoke(item)
    }

    // 以下旧 ViewBinding 通道在本类永不命中；给空实现占位，避免抽象外溢到宿主。

    final override fun getViewBinding(parent: ViewGroup): ViewBinding =
        throw UnsupportedOperationException("ComposeRowAdapter 仅走 Compose 通道")

    final override fun registerListener(holder: ItemViewHolder, binding: ViewBinding) = Unit

    final override fun convert(
        holder: ItemViewHolder,
        binding: ViewBinding,
        item: ITEM,
        payloads: MutableList<Any>
    ) = Unit
}
