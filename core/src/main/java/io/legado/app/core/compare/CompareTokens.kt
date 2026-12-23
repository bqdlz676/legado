package io.legado.app.core.compare

/**
 * 对照双列阅读 · 视觉与兜底文案 token（纯数值，零平台依赖）。
 *
 * 为什么归 core：高亮色 / 透明度 / 两侧正文字色是规格锁定的决策常量，选择器、状态机、
 * 测试都要回源断言；把裸色值留在 Compose 件里会被各处内联复制，改色就要翻遍视觉层。
 * 本件只出 Long 色值与 Float 透明度，Compose 接线层再包成 `Color`，core 不引 Compose。
 *
 * 颜色口径（规格 S2.1 对照阅读）：
 *  - 左列原书正文 = 墨色；
 *  - 右列对照书正文 = 石青；
 *  - 异文高亮 = 朱砂 `#C23B2E` 底色 8% 透明度，只压在右列异文那片文字上。
 */
object CompareTokens {

    /**
     * 左列原书正文墨色（8 位 ARGB Long，0xFF 起头）。
     * 回源锚点：与 app 模块 `ComponentPalette.TEXT_PRIMARY` 同值；core 不反向依赖 ui，此处仅作文档回源。
     */
    const val SOURCE_INK_COLOR: Long = 0xFF1A1410L

    /**
     * 右列对照书正文石青色（低饱和墨调矿物青，不与朱砂 / 暖金抢视觉）。
     * 回源锚点：与 app 模块 `ComponentPalette.STONE_BLUE` 同值；core 不反向依赖 ui，此处仅作文档回源。
     */
    const val COMPARE_STONE_BLUE_COLOR: Long = 0xFF3A6B66L

    /**
     * 异文高亮朱砂 `#C23B2E`（8 位 ARGB Long）。依据：规格 :69 朱砂底色。
     * 回源锚点：与 app 模块 `ComponentPalette.TEXT_ACCENT` 同值；core 不反向依赖 ui，此处仅作文档回源。
     */
    const val DIVERGENCE_HIGHLIGHT_COLOR: Long = 0xFFC23B2EL

    /** 异文高亮底色透明度：8%（0.08）。依据：规格 :69「朱砂底色 8% 透明度」。 */
    const val DIVERGENCE_HIGHLIGHT_ALPHA: Float = 0.08f

    /** 无对照资产 / 无同章对齐时的兜底文案：本章无可对照。 */
    const val NO_COMPARE_COPY: String = "本章无可对照"

    /** 章节正文为空 / 解析失败时的兜底文案：本章暂无正文可对照。 */
    const val EMPTY_CHAPTER_COPY: String = "本章暂无正文可对照"

    /** 对照选择器标题（顶部横条槽位文案）。 */
    const val SELECTOR_TITLE: String = "对照书目"
}
