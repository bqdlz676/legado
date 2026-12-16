package io.legado.app.core.text.layout.indexrow

/**
 * 章名拆栏结果：前缀栏 / 正文栏 / 完整原文 + 留痕标记。
 *
 * 〔口径〕前缀取章名开头的回次 / 卷次 / 篇次（「第一百二十回」「卷三」等）；无前缀标
 * [noPrefix]；前缀超出 maxPrefixChars 标 [prefixCut]——栏内完整前缀留存、不丢字，
 * 渲染层按上限裁切前缀栏。不变量：[prefix] + [body] 拼回逐字等于 [raw]，前缀后残留的
 * 分隔符留在正文栏头部，保证拼回不缺字。maxPrefixChars ≤0 判 [invalid]，回落默认上限 8。
 *
 * @property raw 章名完整原文。
 * @property prefix 识别出的前缀；无前缀为空串。
 * @property body 正文栏；无前缀时等于 [raw]。
 * @property prefixCut 前缀长度超过上限，渲染层需裁切。
 * @property noPrefix 章名未识别出次序前缀。
 * @property invalid maxPrefixChars ≤0，上限已回落默认值。
 */
data class Split(
    val raw: String,
    val prefix: String,
    val body: String,
    val prefixCut: Boolean,
    val noPrefix: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /** 默认前缀栏字数上限；maxPrefixChars ≤0 时回落此值。 */
        const val DEFAULT_MAX_PREFIX_CHARS: Int = 8

        // 次序前缀：「第X回/章/节/卷/篇/集」「卷X」「篇X」，X 含汉字数词与阿拉伯数字。
        private val PREFIX_RE = Regex(
            "^(第[0-9一二三四五六七八九十百千万零〇两]+[回章节卷篇集]" +
                "|卷[0-9一二三四五六七八九十百千万零〇两]+" +
                "|篇[0-9一二三四五六七八九十百千万零〇两]+)"
        )

        /**
         * 把章名拆成前缀栏与正文栏。
         *
         * @param entry 索引项；取其 title 拆栏。
         * @param maxPrefixChars 前缀栏字数上限；≤0 判 invalid 回落默认 8。
         */
        fun split(entry: Entry, maxPrefixChars: Int = DEFAULT_MAX_PREFIX_CHARS): Split {
            val raw = entry.title
            val invalid = maxPrefixChars <= 0
            val cap = if (invalid) DEFAULT_MAX_PREFIX_CHARS else maxPrefixChars

            val match = PREFIX_RE.find(raw)
            if (match == null) {
                return Split(
                    raw = raw,
                    prefix = "",
                    body = raw,
                    prefixCut = false,
                    noPrefix = true,
                    invalid = invalid,
                )
            }

            val prefix = match.value
            val body = raw.substring(prefix.length)
            return Split(
                raw = raw,
                prefix = prefix,
                body = body,
                prefixCut = prefix.length > cap,
                noPrefix = false,
                invalid = invalid,
            )
        }
    }
}
