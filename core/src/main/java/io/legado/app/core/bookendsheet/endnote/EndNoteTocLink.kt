package io.legado.app.core.bookendsheet.endnote

/** 目录锚点：offset 为锚点在全书中的偏移，用于与注释区条目做就近匹配。 */
data class TocAnchor(
    val index: Int,
    val title: String,
    val offset: Int
)

/** 注释条目与目录锚点的链接结果；anchorIndex 为 -1 表示失配（orphan）。 */
data class LinkedNote(
    val sectionId: String,
    val anchorIndex: Int
)

object EndNoteTocLink {

    // 失配条目使用的锚点占位值：负数不与合法目录下标混淆，便于上层识别 orphan。
    const val ORPHAN_ANCHOR_INDEX = -1

    /**
     * 为每条注释条目匹配最近的目录锚点：取 offset 不大于条目 anchorOffset 的最大锚点。
     * 失配条目不丢弃，anchorIndex 置 -1，并在返回的第二分量中累计 orphan 数。
     */
    fun link(sections: List<EndNoteSection>, anchors: List<TocAnchor>): Pair<List<LinkedNote>, Int> {
        val sortedAnchors = anchors.sortedBy { it.offset } // 升序后便于线性取最近不超限锚点
        var orphan = 0
        val notes = sections.map { section ->
            var best: TocAnchor? = null
            for (anchor in sortedAnchors) {
                if (anchor.offset <= section.anchorOffset) {
                    best = anchor // 升序遍历，最后一个满足条件者即偏移最近的锚点
                } else break
            }
            if (best == null) {
                orphan++
                LinkedNote(section.id, ORPHAN_ANCHOR_INDEX)
            } else {
                LinkedNote(section.id, best.index)
            }
        }
        return notes to orphan
    }
}
