package io.legado.app.ui.book.read.ink

import io.legado.app.help.HighlightStyle

/**
 * 高亮渲染区间纯 JVM 核心（无 Canvas / Paint 依赖，可离线单测）。
 *
 * 搬迁口径对照旧面：
 *  - 页相交过滤：`range.start < pageEnd && range.end > pageBase`（旧 `ContentTextView.kt:1058`）；
 *  - 区间上字与重叠合并：`HighlightMatcher.resolve`（旧 `HighlightMatcher.kt:21-52`）；
 *  - 同填充几何判定：`HighlightStyle.hasSameFillGeometry`（旧 `HighlightStyle.kt:111-114`）；
 *  - 样式合并：`HighlightStyle.merge`（旧 `HighlightStyle.kt:146-170`）。
 *
 * 本件只产出页内渲染带（偏移区间 + 合并后样式 + 备注）；真正的 Canvas 绘制
 * （填充形 / 下划线 / 波浪 / 删除线 / 框 / 着重号）由 View 层对照旧 `HighlightDraw`
 * 完成，core 不持有 Paint。
 */
object InkHighlightRenderCore {

    /**
     * 一条页内渲染带。
     *
     * @param startOffset 带起点章正文偏移（含）。
     * @param endOffset 带终点章正文偏移（不含）。
     * @param style 重叠合并后的样式。
     * @param note 备注原文（批注气泡通道用；空串 = 无备注）。
     */
    data class InkRenderBand(
        val startOffset: Int,
        val endOffset: Int,
        val style: HighlightStyle,
        val note: String,
    ) {
        /** 是否仅批注气泡（样式为空装饰，旧 `HighlightKind.NOTE_BUBBLE` 口径）。 */
        val isNoteOnly: Boolean get() = style.isEmpty
    }

    /**
     * 取某一页相交的高亮渲染带。
     *
     * @param hits 本章已解析锚点高亮。
     * @param pageStart 页首字正文偏移（含）。
     * @param pageEnd 页尾字正文偏移（不含）。
     */
    fun bandsForPage(
        hits: List<InkHighlightCore.InkHighlightHit>,
        pageStart: Int,
        pageEnd: Int,
    ): List<InkRenderBand> = hits.mapNotNull { hit ->
        val start = maxOf(hit.anchor.start, pageStart)
        val end = minOf(hit.anchor.end, pageEnd)
        if (end <= start) return@mapNotNull null
        InkRenderBand(
            startOffset = start,
            endOffset = end,
            style = hit.highlight.styleObj(),
            note = hit.highlight.note,
        )
    }

    /**
     * 重叠 / 相邻同几何区间合并为连续段。
     *
     * 合并规则（对齐旧匹配层）：
     *  - 区间相交或相接，且填充几何一致（填充色 / 形状 / 横向填充 / PILL 缩放）才并段；
     *  - 并段时样式按 `HighlightStyle.merge` 逐层叠合，备注保留非空者；
     *  - 几何不一致的区间保持独立带，不强行并段。
     */
    fun mergeRuns(bands: List<InkRenderBand>): List<InkRenderBand> {
        val sorted = bands.sortedBy { it.startOffset }
        val merged = mutableListOf<InkRenderBand>()
        for (band in sorted) {
            val last = merged.lastOrNull()
            val canMerge = last != null &&
                band.startOffset <= last.endOffset &&
                last.style.hasSameFillGeometry(band.style)
            if (canMerge && last != null) {
                merged[merged.lastIndex] = last.copy(
                    endOffset = maxOf(last.endOffset, band.endOffset),
                    style = HighlightStyle.merge(last.style, band.style),
                    note = last.note.ifEmpty { band.note },
                )
            } else {
                merged.add(band)
            }
        }
        return merged
    }

    /** 区间相交判定（页过滤 / 命中测试复用）。 */
    fun intersects(startA: Int, endA: Int, startB: Int, endB: Int): Boolean =
        startA < endB && endA > startB
}
