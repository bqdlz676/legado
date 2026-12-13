package io.legado.app.base.adapter

/**
 * 单选组纯状态：至多一项选中。
 *
 * 旧实现对照：`TocRegexAdapter` 的 `selectedName` 跨行互斥刷新、`SpeakEngineDialog` 的 `ttsEngine`
 * 跨头部 / 列表联动。选择态由宿主持有，行组件只读 [isSelected]，不自行保存选中项；
 * 桥件不跨行广播，刷新由宿主拿到 [ComposeRowAdapter.onSelect] 后重喂列表或局部刷新。
 */
class SingleSelectState<ITEM> {

    /** 当前选中项；null 表示未选中。 */
    var selected: ITEM? = null
        private set

    fun isSelected(item: ITEM) = selected == item

    /** 选中某项；互斥语义由状态类保证，后选覆盖先选。 */
    fun select(item: ITEM) {
        selected = item
    }

    /** 清除选中。 */
    fun clear() {
        selected = null
    }
}
