package io.legado.app.ui.share

/**
 * 分享摘要截断封闭状态族（纯 Kotlin 状态机，零平台依赖，不做 IO）。
 *
 * 为什么归 ui/share：摘要裁剪是分享面板上屏前的纯文本规则，不碰网络、不读写存储、
 * 不持有 `Paint` / 时钟 / 全局状态；与 core 侧 `ShareCodec`（分享定位点编解码）分工：
 * 本件裁「展示给人看的一段摘要」，`ShareCodec` 编「可回读的定位串」，二者互不改造。
 *
 * 〔口径〕
 * - 字数按 Unicode 码点（code point）计：一个全角汉字、一个 emoji 代理对都算一字；
 *   切片按码点推进，绝不把一个代理对从中间切开。
 * - 截断处由调用方传入省略号串；本件只在截断态把省略号拼到保留段尾，省略号字形不在本件内定死。
 * - 任何不合规输入一律落 [Rejected] 封闭分支；空白文本走 [PlaceholderFallback] 确定序，
 *   不返回 `null`、不静默降级、不拿空白串冒充完整摘要。
 */
sealed interface ShareExcerptState {

    /**
     * 完整态：原文码点数未超上限，原样上屏，不补省略号。
     *
     * @param excerpt 上屏摘要，恒等于 [originalText]。
     * @param originalText 入参原文，未被改写。
     * @param keptChars 保留码点数，恒等于原文码点数。
     */
    data class Intact(
        val excerpt: String,
        val originalText: String,
        val keptChars: Int,
    ) : ShareExcerptState

    /**
     * 截断态：原文超上限，按码点裁出保留段，段尾拼调用方传入的省略号串。
     *
     * @param excerpt 上屏摘要 = 保留段 + 省略号串。
     * @param originalText 入参原文，未被改写，供回源核对。
     * @param keptChars 保留段码点数（不含省略号）。
     * @param omittedChars 被截掉的码点数。
     * @param ellipsis 实际拼到段尾的省略号串（回带调用方原值，留痕用）。
     */
    data class Truncated(
        val excerpt: String,
        val originalText: String,
        val keptChars: Int,
        val omittedChars: Int,
        val ellipsis: String,
    ) : ShareExcerptState

    /**
     * 空白回退态：原文非空但全为空白（空格 / 制表 / 换行等），无有效内容可裁；
     * 按确定序回退到固定占位串，不把空白原文上屏。
     *
     * @param placeholder 上屏占位串。
     * @param originalText 入参原文，未被改写。
     * @param keptChars 占位串码点数。
     */
    data class PlaceholderFallback(
        val placeholder: String,
        val originalText: String,
        val keptChars: Int,
    ) : ShareExcerptState

    /**
     * 拒绝族：入参不合规，不产摘要；每条分支带可读 [reason]，不抛异常、不返回 `null`。
     */
    sealed class Rejected : ShareExcerptState {

        /** 拒绝原因：指明命中哪道闸、实际值与期望值，供展示与回源核对。 */
        abstract val reason: String

        /** 空文本：入参长度为 0，无任何内容可裁。 */
        data class EmptyInput(override val reason: String) : Rejected()

        /** 上限为非正数：字符上限 ≤ 0，一条都留不下，拒绝出摘要。 */
        data class LimitNonPositive(override val reason: String) : Rejected()

        /** 上限短于省略号：上限码点数小于省略号码点数，保留段预算为负，拒绝硬塞省略号。 */
        data class LimitBelowEllipsis(
            override val reason: String,
            val limit: Int,
            val ellipsisChars: Int,
        ) : Rejected()

        /** 省略号串非法：空串或纯空白，无法作为截断留痕，拒绝出摘要。 */
        data class InvalidEllipsis(override val reason: String) : Rejected()
    }
}
