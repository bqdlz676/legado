package io.legado.app.core.text.layout.toc

/**
 * 目录条目：卷 / 章 / 节三级之外的级别在构造侧钳到 1..3，并保留越界痕迹供统计与排障。
 *
 * 为什么前缀与标题分离：缩进对齐、引导点宽度分别测算时，前缀（「第一回」「卷上」）
 * 与标题正文是两段可独立量宽的文本；合在一起会让续行对齐点算不清。
 *
 * @property rawLevel 原始级别：1 卷、2 章、3 节；越界值（0、4、负数）不丢弃，钳制后仍可回溯。
 * @property title 标题正文。
 * @property pageOrdinal 条目指向的页码序号；本层不解释其口径（书内序 / 页号由上层定）。
 * @property lead 可选前缀；null 或纯空白按无前缀处理。
 */
data class TocEntry(
    val rawLevel: Int,
    val title: String,
    val pageOrdinal: Int,
    val lead: String? = null,
) {
    /** 归一化级别：1..3；越界钳到最近端点。 */
    val level: Int get() = rawLevel.coerceIn(MIN_LEVEL, MAX_LEVEL)

    /** 原始级别是否越过 1..3：钳制条目不混进正常三级统计。 */
    val clamped: Boolean get() = rawLevel != level

    /** 有效前缀：lead 为 null 或纯空白时视为无前缀，避免空占位参与宽度测算。 */
    val effectiveLead: String? get() = lead?.takeUnless { it.isBlank() }

    companion object {
        /** 级别下限：卷级。 */
        const val MIN_LEVEL = 1

        /** 级别上限：节级；更深层级别并入此档，不另设第四级缩进。 */
        const val MAX_LEVEL = 3
    }
}
