package io.legado.app.core.host.bookdetail.compose

/**
 * 简介折叠结果（不可变）。
 *
 * @property text 折叠后保留的正文；未折叠时为原文。
 * @property truncated 是否发生截断。
 * @property hint 展开提示文案；未截断时为空串。提示只用中文，不带英文省略号。
 */
data class TruncatedIntro(
    val text: String,
    val truncated: Boolean,
    val hint: String,
)

/**
 * 简介超长折叠：保留前 N 字 + 展开提示。
 *
 * 为什么禁英文省略号：界面走东方美学文案口径，截断处不补「...」或「…」，
 * 是否折叠由 [TruncatedIntro.hint] 的中文提示承担。
 * 适用条件：纯函数，不读钟、不碰 IO、不引随机。
 */
object DetailTruncate {

    /** 展开提示文案（固定中文，不随截断长度变化）。 */
    const val EXPAND_HINT = "展开全文"

    /**
     * 按字数上限折叠简介。
     *
     * 判据：
     * ① [intro] 为 null / 纯空白 → 空正文、未截断、无提示。
     * ② 原文长度 <= [maxChars] → 原样返回，未截断。
     * ③ 原文长度 > [maxChars] → 保留前 [maxChars] 字，标记截断，附 [EXPAND_HINT]。
     * ④ [maxChars] < 1 为非法入参，直接抛 IAE，不留静默退化。
     *
     * @param intro 简介原文，可空。
     * @param maxChars 保留字数下限，必须 >= 1。
     */
    fun truncate(intro: String?, maxChars: Int): TruncatedIntro {
        require(maxChars >= 1) { "maxChars 必须 >= 1" }
        val raw = intro?.trim().orEmpty()
        if (raw.isEmpty()) {
            return TruncatedIntro("", false, "")
        }
        if (raw.length <= maxChars) {
            return TruncatedIntro(raw, false, "")
        }
        return TruncatedIntro(raw.substring(0, maxChars), true, EXPAND_HINT)
    }
}
