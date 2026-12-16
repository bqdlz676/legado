package io.legado.app.core.text.layout.glyph

/**
 * 缺字与回退统计：不可显规模、回退接住规模、兜底替换规模、高频缺字 Top N。
 *
 * @property unrenderableCount 无处可显的出现次数（按码点累计，非去重字数）。
 * @property fallbackSuccessCount 回退链接住的组数（系统/内置/映射三档合计）。
 * @property substitutedCount 实际落兜底替换的组数。
 * @property topUnrenderable 按出现次数降序、同次数按首次偏移升序的前 N 个不可显字符。
 */
data class GlyphStats(
    val unrenderableCount: Int,
    val fallbackSuccessCount: Int,
    val substitutedCount: Int,
    val topUnrenderable: List<UnrenderableEntry>,
) {

    companion object {

        /**
         * 由扫描结果、回退成组、兜底替换三趟结果汇总；不复制明细清单，只取 Top N。
         *
         * @param scan 文本扫描结果。
         * @param groups 回退链成组结果。
         * @param substitutions 兜底替换留痕。
         * @param topN 高频缺字保留条数；负数按 0 处理。
         */
        fun of(
            scan: CharScanResult,
            groups: List<FallbackGroup>,
            substitutions: List<Substitution>,
            topN: Int = 10,
        ): GlyphStats {
            val top = scan.unrenderables
                .sortedWith(
                    compareByDescending<UnrenderableEntry> { it.count }
                        .thenBy { it.firstOffset },
                )
                .take(topN.coerceAtLeast(0))
            return GlyphStats(
                unrenderableCount = scan.unrenderableCount,
                fallbackSuccessCount = groups.count { it.renderable },
                substitutedCount = substitutions.size,
                topUnrenderable = top,
            )
        }
    }
}
