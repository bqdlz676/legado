package io.legado.app.core.headinglevel.toc

import io.legado.app.core.headinglevel.level.HeadingNode

// 目录草稿组装：按可见层级过滤节点，统一走编号剥离，输出顺序与原文一致的草稿列表
object TocDraftBuilder {

    // build：presentLevels 非空时只保留集合内层级；空集表示调用方未限定，为避免空白态全部保留
    fun build(nodes: List<HeadingNode>, presentLevels: Set<Int>): List<TocEntryDraft> {
        val filter = if (presentLevels.isEmpty()) null else presentLevels
        return nodes.mapNotNull { node ->
            // 层级不在可见集合内则丢弃；null 过滤器表示未限定，全部保留
            if (filter != null && node.level !in filter) return@mapNotNull null
            TocEntryDraft(
                title = TocNumberStrip.strip(node.rawTitle),
                level = node.level,
                offset = node.offset
            )
        }
    }
}
