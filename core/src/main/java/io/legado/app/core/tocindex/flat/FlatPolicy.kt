package io.legado.app.core.tocindex.flat

/**
 * 线性索引展平口径策略（不可变纯数据）。
 *
 * 为什么独立成件：缩进步长、空标题占位文案属可配置规则，集中此处定义，避免展平分支里
 * 散落魔法数；同一策略贯穿锚点预算、折叠区间、补位全流程，口径一致可复核。
 *
 * @param blankVolumePrefix 空卷标题占位前缀，置于补位序号之前
 * @param blankChapterPrefix 空章标题占位前缀，置于补位序号之前
 */
data class FlatPolicy(
    val blankVolumePrefix: String,
    val blankChapterPrefix: String,
) {
    companion object {
        /** 卷层级号：两级树顶层。依据：与目录顺序一致的 0 起始口径。 */
        const val LEVEL_VOLUME: Int = 0

        /** 章层级号：卷的直接下级。 */
        const val LEVEL_CHAPTER: Int = 1

        /** 缩进单位步长：每深一层缩进累加一个单位；接线层按自身像素 / dp 口径乘成实际缩进。 */
        const val INDENT_STEP: Int = 1

        /** 缺省空卷标题占位前缀，后缀取「卷」。 */
        const val DEFAULT_BLANK_VOLUME_PREFIX: String = "未命名·第"

        /** 缺省空章标题占位前缀，后缀取「章」。 */
        const val DEFAULT_BLANK_CHAPTER_PREFIX: String = "未命名·第"

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): FlatPolicy =
            FlatPolicy(
                blankVolumePrefix = DEFAULT_BLANK_VOLUME_PREFIX,
                blankChapterPrefix = DEFAULT_BLANK_CHAPTER_PREFIX,
            )
    }
}
