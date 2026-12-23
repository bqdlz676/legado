package io.legado.app.core.annotate.ranges.palette

/**
 * 深浅套配：同一语义 token 在亮色 / 暗色主题下的两个 token 名。
 *
 * 为什么成对定义：深浅主题各有一套色阶，套配关系集中在此，避免挑选时临时拼名导致
 * 深浅错位；两个名字都是语义 token，不是 ARGB 值。
 *
 * @param light 亮色主题 token 名
 * @param dark 暗色主题 token 名
 */
data class ShadePair(
    val light: String,
    val dark: String,
)

/**
 * 类型 → 色阶条目映射中的单条规格：类型键、基础 token 名、深浅套配。
 *
 * @param kind 高亮类型键（[HighlightKind] 常量或自定义键）
 * @param tokenName 基础语义色 token 名（非颜色值）
 * @param shades 亮色 / 暗色 token 名套配
 */
data class KindTokenSpec(
    val kind: String,
    val tokenName: String,
    val shades: ShadePair,
)

/**
 * 色阶方案（不可变纯数据）：已知类型映射表 + 兜底条目。
 *
 * 为什么独立成件：方案可被上层覆写（如自定义主题包），但兜底条目必须保留，
 * 未知类型永远有确定落点；映射表按类型键索引，查找 O(1)。
 *
 * @param entries 类型键 → 条目规格
 * @param fallback 未知 / 空类型的兜底条目
 */
data class PaletteScheme(
    val entries: Map<String, KindTokenSpec>,
    val fallback: KindTokenSpec,
) {
    /** 取类型条目；未知类型返回 null，由调用方落兜底。 */
    fun specOf(kind: String): KindTokenSpec? = entries[kind]

    companion object {
        /**
         * 内置缺省方案：类型键 → 语义 token 名；token 名约定 `annotate.<kind>` 口径，
         * 深浅名在 [ShadePair] 中成对给出。
         */
        fun defaultScheme(): PaletteScheme {
            val specs = listOf(
                KindTokenSpec(
                    HighlightKind.MARK, "annotate.mark",
                    ShadePair("annotate.mark.light", "annotate.mark.dark"),
                ),
                KindTokenSpec(
                    HighlightKind.UNDERLINE, "annotate.underline",
                    ShadePair("annotate.underline.light", "annotate.underline.dark"),
                ),
                KindTokenSpec(
                    HighlightKind.PENCIL, "annotate.pencil",
                    ShadePair("annotate.pencil.light", "annotate.pencil.dark"),
                ),
                KindTokenSpec(
                    HighlightKind.QUESTION, "annotate.question",
                    ShadePair("annotate.question.light", "annotate.question.dark"),
                ),
                KindTokenSpec(
                    HighlightKind.TODO, "annotate.todo",
                    ShadePair("annotate.todo.light", "annotate.todo.dark"),
                ),
                KindTokenSpec(
                    HighlightKind.NOTE, "annotate.note",
                    ShadePair("annotate.note.light", "annotate.note.dark"),
                ),
            )
            val fallback = KindTokenSpec(
                HighlightKind.FALLBACK,
                "annotate.fallback",
                ShadePair("annotate.fallback.light", "annotate.fallback.dark"),
            )
            return PaletteScheme(entries = specs.associateBy { it.kind }, fallback = fallback)
        }
    }
}
