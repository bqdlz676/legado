package io.legado.app.core.tocindex.nest

/**
 * 卷-章两级回溯口径策略（不可变纯数据）。
 *
 * 为什么独立成件：合法层级区间、缺卷默认标题、空标题占位文案属可配置规则，集中此处定义，
 * 避免回溯分支里散落魔法数；同一策略贯穿归属、修正、补位全流程，口径一致可复核。
 *
 * @param defaultVolumeTitle 缺卷默认卷标题：章出现在首个卷之前时，统一挂此默认卷
 * @param blankVolumePrefix 空卷标题占位前缀，置于补位序号之前
 * @param blankChapterPrefix 空章标题占位前缀，置于补位序号之前
 */
data class NestPolicy(
    val defaultVolumeTitle: String,
    val blankVolumePrefix: String,
    val blankChapterPrefix: String,
) {
    companion object {
        /** 卷层级号：两级树顶层。依据：与目录顺序一致的 0 起始口径，负层级即倒退非法。 */
        const val LEVEL_VOLUME: Int = 0

        /** 章层级号：卷的直接下级；两级口径下不允许更深层。 */
        const val LEVEL_CHAPTER: Int = 1

        /** 缺卷默认卷固定 id：无对应原始条目，兜底归属用；点击回传据此识别默认卷。 */
        const val DEFAULT_VOLUME_ID: String = "__default_volume__"

        /** 缺卷默认卷标题缺省文案。 */
        const val DEFAULT_VOLUME_TITLE: String = "未分卷"

        /** 缺省空卷标题占位前缀，后缀取「卷」。 */
        const val DEFAULT_BLANK_VOLUME_PREFIX: String = "未命名·第"

        /** 缺省空章标题占位前缀，后缀取「章」。 */
        const val DEFAULT_BLANK_CHAPTER_PREFIX: String = "未命名·第"

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): NestPolicy =
            NestPolicy(
                defaultVolumeTitle = DEFAULT_VOLUME_TITLE,
                blankVolumePrefix = DEFAULT_BLANK_VOLUME_PREFIX,
                blankChapterPrefix = DEFAULT_BLANK_CHAPTER_PREFIX,
            )
    }
}
