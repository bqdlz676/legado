package io.legado.app.base.adapter

/**
 * 多选集合纯状态（不触 Android View、不落库）。
 *
 * 旧实现对照：`TxtTocRuleAdapter` 的 `selected` linkedSetOf + `selectAll` / `clearSelection` /
 * `revertSelection`；桥件只把集合与增减入口上抛，页脚计数同步由宿主接
 * [ComposeRowAdapter.onSelectionChanged]。集合按对象身份判重，与旧 `linkedSetOf<TxtTocRule>()`
 * 口径一致。
 */
class SelectionState<ITEM> {

    private val _selected = linkedSetOf<ITEM>()

    /** 当前选中条目快照（外部不可变）。 */
    val selected: Set<ITEM> get() = _selected.toSet()

    val size: Int get() = _selected.size

    fun isEmpty() = _selected.isEmpty()

    fun isSelected(item: ITEM) = item in _selected

    /** 切换选中态；返回切换后是否处于选中。 */
    fun toggle(item: ITEM): Boolean {
        if (_selected.remove(item)) {
            return false
        }
        _selected.add(item)
        return true
    }

    /** 加入选中（已选中则保持）。 */
    fun select(item: ITEM) {
        _selected.add(item)
    }

    /** 移出选中（未选中则忽略）。 */
    fun deselect(item: ITEM) {
        _selected.remove(item)
    }

    /** 全选：纳入传入的全量条目。 */
    fun selectAll(items: List<ITEM>) {
        _selected.addAll(items)
    }

    /** 清空选择。 */
    fun clear() {
        _selected.clear()
    }

    /** 反选：传入当前全量条目，已选中者移出，未选中者加入。 */
    fun invert(items: List<ITEM>) {
        items.forEach { item ->
            if (!_selected.remove(item)) {
                _selected.add(item)
            }
        }
    }
}
