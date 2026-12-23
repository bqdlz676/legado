package io.legado.app.core.a11yspeak.announce

/**
 * 标点口头化纯计算件：把读屏不宜沉默跳过的标点换成口播短语。
 *
 * 为什么独立成件：标点读法口径稳定、可单独回源；不接 TTS、不依赖排版层上下文。
 * 未收录的标点原样保留——不臆造读法，交上层句调处理。
 */
object PunctuationVerbalizer {

    /** 开口标点 → 口播短语；收录即命中，命中一处计一处。 */
    private val OPEN_MARKS: Map<Char, String> = mapOf(
        '「' to "开引号",
        '『' to "开引号",
        '“' to "开引号",
        '‘' to "开引号",
        '（' to "左括号",
        '《' to "书名号开始",
    )

    /** 闭口标点 → 口播短语。 */
    private val CLOSE_MARKS: Map<Char, String> = mapOf(
        '」' to "闭引号",
        '』' to "闭引号",
        '”' to "闭引号",
        '’' to "闭引号",
        '）' to "右括号",
        '》' to "书名号结束",
    )

    /** 虚缺 / 停顿类标点 → 口播短语；破折号与省略号成对出现也按字符逐个计数。 */
    private val SPECIAL_MARKS: Map<Char, String> = mapOf(
        '—' to "停顿",
        '…' to "省略号",
        '·' to "间隔号",
    )

    /** 口头化结果（不可变）。 */
    data class Verbalized(
        /** 成文：命中标点已换口播短语，其余字符原样。 */
        val oralText: String,
        /** 被替换的标点处数。 */
        val markCount: Int,
    )

    /**
     * 口头化入口。
     *
     * 口径：句末标点（。！？）不收进表——它们由 TTS 句调处理，不口播；
     * 句内停顿标点（，、；：）保留字符，气口由拼装层统一补，避免双重停顿。
     *
     * @param text 已完成数字转写的文本；`null` 按空串处理。
     */
    fun verbalize(text: String?): Verbalized {
        val source = text.orEmpty()
        val sb = StringBuilder(source.length + 4)
        var count = 0
        source.forEach { ch ->
            val oral = OPEN_MARKS[ch] ?: CLOSE_MARKS[ch] ?: SPECIAL_MARKS[ch]
            if (oral != null) {
                sb.append(oral)
                count += 1
            } else {
                sb.append(ch)
            }
        }
        return Verbalized(oralText = sb.toString(), markCount = count)
    }
}
