package io.legado.app.core.accessibility

/**
 * 焦点顺序与主线可达性契约内核（PRIV-ACCESS-01，纯 JVM，零平台依赖）。
 *
 * 为什么需要它：TalkBack 必须沿 书架 → 阅读 → 听书 主线逐点聚焦；本件产出确定的焦点顺序
 * 与下一焦点，并对主线三步做关键标签 / 焦点齐备性检查。不接读屏、不碰坐标与平台服务。
 *
 * 〔回落口径〕空节点表、未知页面不抛异常；顺序按 (order, id) 稳定排序，同输入两次结果一致。
 */
object FocusOrderContract {

    /** 主线页面：书架 → 阅读 → 听书，顺序即 TalkBack 行进方向。 */
    enum class MainPath(val step: Int) {
        SHELF(0), READING(1), AUDIOBOOK(2);
    }

    /** 一个可聚焦节点（不可变）。 */
    data class FocusNode(
        val id: String,
        val page: MainPath,
        val key: String,
        val order: Int,
        val label: String,
    )

    /** 主线检查结果：就绪 / 缺步两态互斥，禁 null 兜底。 */
    sealed class PathCheck {

        /** 就绪：三页焦点顺序齐备，[byPage] 为按页面分组的有序节点。 */
        data class Ready(val byPage: Map<MainPath, List<FocusNode>>) : PathCheck()

        /** 缺步：[step] 缺失页面，[reason] 说明缺标签还是缺焦点。 */
        data class Missing(val step: MainPath, val reason: String) : PathCheck()
    }

    /** 确定排序：先按 order，再按 id 兜底稳定；空表返回空表。 */
    fun ordered(nodes: List<FocusNode>): List<FocusNode> =
        nodes.sortedWith(compareBy({ it.order }, { it.id }))

    /** 下一焦点：当前节点之后的第一个有序节点；末位 / 空表 / 未知 id 返回 null。 */
    fun nextFocus(nodes: List<FocusNode>, currentId: String): FocusNode? {
        val ordered = ordered(nodes)
        val index = ordered.indexOfFirst { it.id == currentId }
        if (index < 0 || index >= ordered.size - 1) return null
        return ordered[index + 1]
    }

    /**
     * 主线可达性检查：书架 → 阅读 → 听书 每步都要有带关键标签的可聚焦节点。
     * 任一页面空表、或节点标签 / key 空白，返回 [PathCheck.Missing]；三页齐备返回 [PathCheck.Ready]。
     */
    fun checkMainPath(
        shelf: List<FocusNode>,
        reading: List<FocusNode>,
        audiobook: List<FocusNode>,
    ): PathCheck {
        val groups = mapOf(
            MainPath.SHELF to shelf,
            MainPath.READING to reading,
            MainPath.AUDIOBOOK to audiobook,
        )
        for (page in MainPath.entries) {
            val nodes = groups.getValue(page)
            if (nodes.isEmpty()) return PathCheck.Missing(page, "页面无可聚焦节点")
            val blank = nodes.firstOrNull { it.label.isBlank() || it.key.isBlank() }
            if (blank != null) return PathCheck.Missing(page, "节点 ${blank.id} 缺标签或 key")
        }
        return PathCheck.Ready(groups.mapValues { ordered(it.value) })
    }
}
