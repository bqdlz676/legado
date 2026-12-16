package io.legado.app.core.text.layout.ladder

/**
 * 链条上一档落位：真实标题或链条缺档补入的占位层。
 *
 * 〔占位口径〕占位层只把层级缩进链条补齐，避免目录缩进错层；它不产装饰线、不占题上间距。
 *
 * @property level 本档位。
 * @property filled 占位层：链条缺档补入。
 * @property hasRule 是否产装饰线；占位层恒为 false。
 */
data class PlacedLevel(
    val level: HeadingLevel,
    val filled: Boolean,
    val hasRule: Boolean,
) {

    companion object {

        /** 真实标题档：带装饰线。 */
        fun real(level: HeadingLevel): PlacedLevel =
            PlacedLevel(level, filled = false, hasRule = true)

        /** 占位档：无装饰线。 */
        fun placeholder(level: HeadingLevel): PlacedLevel =
            PlacedLevel(level, filled = true, hasRule = false)
    }
}

/**
 * 跳级解析回执：补位链条、占位数、是否超跨度上限。
 *
 * @property chain 从第一补位档到本标题的落位链条，末位为真实标题。
 * @property filledCount 补入占位层数。
 * @property jumped 跳级跨度超上限；超上限时链条仍补齐，但上层应回提示目录缩进复核。
 */
data class SkipResolution(
    val chain: List<PlacedLevel>,
    val filledCount: Int,
    val jumped: Boolean,
)

/**
 * 跳级补位入口：判有卷直接到节这类缺档，把中间层补成占位；不画装饰、不改标题文本。
 */
object SkipLevel {

    /** 默认可注入跳级跨度上限：相邻档差 1，跨一档差 2 可补，跨两档以上记 jumped。 */
    const val DEFAULT_MAX_SKIP = 2

    /**
     * 判跳级并补中间层。
     *
     * @param actual 本标题落定档。
     * @param expected 链条上一档（上一标题所在档）；actual 更深（depth 更大）视为跳级。
     * @param maxSkip 可注入跨度上限，默认 [DEFAULT_MAX_SKIP]。
     */
    fun resolve(
        actual: HeadingLevel,
        expected: HeadingLevel,
        maxSkip: Int = DEFAULT_MAX_SKIP,
    ): SkipResolution {
        val span = actual.depth - expected.depth
        if (span <= 0) {
            // 标题回浅档（新枝）：不补位、不记跳级。
            return SkipResolution(
                chain = listOf(PlacedLevel.real(actual)),
                filledCount = 0,
                jumped = false,
            )
        }
        val placeholders = (expected.depth + 1 until actual.depth).map { depth ->
            PlacedLevel.placeholder(HeadingLevel.depthOf(depth).level)
        }
        val chain = placeholders + PlacedLevel.real(actual)
        return SkipResolution(
            chain = chain,
            filledCount = placeholders.size,
            jumped = span > maxSkip,
        )
    }
}
