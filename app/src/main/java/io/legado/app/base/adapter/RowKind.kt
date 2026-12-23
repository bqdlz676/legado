package io.legado.app.base.adapter

/**
 * 混排行形态：分组头行 / 普通条目行。
 *
 * 旧实现对照：`ReaderMenuConfigDialog` 的 `tvSection` 分组标题、`SpeakEngineDialog` 的头部视图、
 * `TextSelectMenuConfigDialog` 的分隔标题行；旧地基把 header 与 item 分成不同 ViewType，
 * 桥件在同一 Compose 列表内按 [RowKind] 路由到不同组合槽。
 */
enum class RowKind {
    /** 分组头行：渲染 [ComposeRowAdapter.headerContent]。 */
    HEADER,

    /** 普通条目行：渲染 [ComposeRowAdapter.content]。 */
    ITEM,
}

/**
 * 混排记录：分类结果与行模型绑定为不可变条目，便于纯 JVM 侧校验 header / item 混排顺序。
 */
data class RowEntry<out ITEM>(
    val kind: RowKind,
    val item: ITEM,
)

/**
 * 拖拽换位的纯顺序计划。
 *
 * 旧实现对照：`ItemTouchCallback.onMove` 按 from→to 逐对相邻交换（from<to 时 `swap(i, i+1)`，
 * from>to 时 `swap(i, i-1)`）。桥件不落库、不自行改列表，只把交换区间上抛宿主；
 * 这里把相邻交换序列抽成纯函数，供宿主侧与单测复用同一套换位语义。
 */
object DragPlan {

    /**
     * 生成 from 移动到 to 所需的相邻交换对序列。
     *
     * @param from 起始下标
     * @param to 目标下标
     * @return 相邻交换对；from == to 返回空序列。
     */
    fun adjacentSwaps(from: Int, to: Int): List<Pair<Int, Int>> {
        if (from == to) return emptyList()
        return if (from < to) {
            (from until to).map { it to it + 1 }
        } else {
            (from downTo to + 1).map { it to it - 1 }
        }
    }
}
