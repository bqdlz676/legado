package io.legado.app.ui.share

/**
 * 分享摘要裁剪纯函数裁决器（ui/share 侧纯 JVM：只做码点切分与状态推进，不引 Android / ui 类型，
 * 不抛检查异常，所有边界进 [ShareExcerptState] 封闭分支）。
 *
 * 〔口径〕字数按 Unicode 码点计；切片按码点推进，代理对整体保留或整体丢弃，绝不切开。
 * 校验顺序固定：省略号合法性 → 空文本 → 上限非正 → 上限短于省略号 → 纯空白回退 →
 * 未超上限完整态 → 超上限截断态。任一前置闸命中即返回，不继续往下裁。
 *
 * 〔阈值〕省略号与占位串集中在本件常量；调用方可传省略号覆盖默认值，字符上限由调用方给入，
 * 本件不内置默认字数上限（分享场景篇幅由接线层按卡片规格定）。
 */
object ShareExcerptFitter {

    /**
     * 默认省略号串（字符串常量，禁写成单字 Char 字面量）。
     *
     * 依据：截断留痕的通用省略号字形 U+2026；调用方可传自定义省略号覆盖。
     */
    const val DEFAULT_ELLIPSIS: String = "…"

    /**
     * 纯空白文本回退占位串（字符串常量）。
     *
     * 依据：空白原文无有效内容，上屏固定占位，不把空格 / 换行冒充摘要；文案归接线层后续按规格调。
     */
    const val FALLBACK_PLACEHOLDER: String = "无分享摘要"

    /**
     * 把一段文本按字符上限裁成分享摘要。
     *
     * 纯函数、确定性：同一入参两次调用结论逐字段一致；不读网络、不读写存储、不改入参。
     *
     * @param text 待裁原文。
     * @param charLimit 摘要码点上限（含省略号所占码点）；≤ 0 落 [ShareExcerptState.Rejected.LimitNonPositive]。
     * @param ellipsis 截断处拼到段尾的省略号串；空 / 纯空白落 [ShareExcerptState.Rejected.InvalidEllipsis]。
     * @return [ShareExcerptState] 四族之一封闭结论，不返回 `null`。
     */
    fun fit(
        text: String,
        charLimit: Int,
        ellipsis: String = DEFAULT_ELLIPSIS,
    ): ShareExcerptState {
        // 闸一：省略号串非法，截断留痕无从附着，先于文本闸拦下。
        if (ellipsis.isBlank()) {
            return ShareExcerptState.Rejected.InvalidEllipsis(
                "省略号串为空或纯空白，无法作为截断留痕",
            )
        }

        // 闸二：空文本，连一个码点都没有，信号整体缺失，不补默认占位之外的内容。
        if (text.isEmpty()) {
            return ShareExcerptState.Rejected.EmptyInput(
                "原文为空串，无内容可裁成摘要",
            )
        }

        // 闸三：上限非正，一条都留不下，拒绝出摘要，不把非法配置混进正常结论。
        if (charLimit <= 0) {
            return ShareExcerptState.Rejected.LimitNonPositive(
                "字符上限 $charLimit 为非正数，拒绝裁剪",
            )
        }

        val ellipsisChars = codePointCount(ellipsis)

        // 闸四：上限短于省略号，保留段预算为负，硬塞会先吃掉原文再压省略号，整体拒绝。
        if (charLimit < ellipsisChars) {
            return ShareExcerptState.Rejected.LimitBelowEllipsis(
                "字符上限 $charLimit 短于省略号长度 $ellipsisChars，拒绝裁剪",
                limit = charLimit,
                ellipsisChars = ellipsisChars,
            )
        }

        // 闸五：纯空白（空格 / 制表 / 换行），无有效内容；按确定序回退固定占位，不拿空白冒充完整态。
        if (text.isBlank()) {
            return ShareExcerptState.PlaceholderFallback(
                placeholder = FALLBACK_PLACEHOLDER,
                originalText = text,
                keptChars = codePointCount(FALLBACK_PLACEHOLDER),
            )
        }

        val codepoints = codePointsOf(text)

        // 未超上限：完整态，原文上屏，不补省略号。
        if (codepoints.size <= charLimit) {
            return ShareExcerptState.Intact(
                excerpt = text,
                originalText = text,
                keptChars = codepoints.size,
            )
        }

        // 超上限：保留段预算 = 上限 − 省略号所占码点；按码点切，代理对整体不被切开。
        val retainedBudget = charLimit - ellipsisChars
        val retainedCount = minOf(retainedBudget, codepoints.size)
        val retained = assemble(codepoints, retainedCount)
        val excerpt = retained + ellipsis

        return ShareExcerptState.Truncated(
            excerpt = excerpt,
            originalText = text,
            keptChars = retainedCount,
            omittedChars = codepoints.size - retainedCount,
            ellipsis = ellipsis,
        )
    }

    // ---- 内部实现 ----

    /** 文本码点数；按 `Character.charCount` 推进，代理对计为一个码点。 */
    private fun codePointCount(text: String): Int {
        var count = 0
        var index = 0
        while (index < text.length) {
            index += Character.charCount(text.codePointAt(index))
            count++
        }
        return count
    }

    /** 文本拆成码点数组；切片与重组都走这份数组，保证代理对不被从中间切开。 */
    private fun codePointsOf(text: String): IntArray {
        val out = ArrayList<Int>(text.length)
        var index = 0
        while (index < text.length) {
            val code = text.codePointAt(index)
            out.add(code)
            index += Character.charCount(code)
        }
        return out.toIntArray()
    }

    /** 取码点数组前 [endExclusive] 个码点重组为串；空预算重组为空串。 */
    private fun assemble(codepoints: IntArray, endExclusive: Int): String {
        val builder = StringBuilder()
        for (index in 0 until endExclusive) {
            builder.appendCodePoint(codepoints[index])
        }
        return builder.toString()
    }
}
