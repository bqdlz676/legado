package io.legado.app.core.shelf.arrange.group

/**
 * 分组归并 · 常量档（纯 JVM，零 Android / ui / 时间 / 随机 / IO 依赖）。
 *
 * 为什么集中在本件：兜底组名、空白折叠口径都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值与文案，不做归并计算、不读配置表。
 */
object ArrangeGroupConstants {

    /**
     * 空白分组名兜底：规范化后仍为空（null 入参按空串处理、纯空白）的组归入此名。
     * 为什么必须兜底：空串 / 纯空白不能作 Map 键，留空名会产无键组壳，归并后无法回取。
     */
    const val FALLBACK_GROUP_NAME: String = "未分组"

    /** 名称内空白折叠后的分隔符：连续空白（含全角空格）压成单个半角空格，避免「武侠 」与「武侠」被当成两组。 */
    const val NAME_SEPARATOR: Char = ' '

    /** 全角空格：规范化时与半角空白一并折叠；中文录入常见全角空格，不折叠会造成同名异键。 */
    const val FULL_WIDTH_SPACE: Char = '　'
}
