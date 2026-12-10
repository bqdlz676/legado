package io.legado.app.core.robust

/**
 * 超长文本续读锚点（N-008）。
 *
 * 为什么要有它：卡片、气泡、时间轴这些窄容器遇上超长段（古籍长段、党史文献长段）时，
 * 常见的两种烂法是把字截断在半个词上（"赤水河东岸的"被切成"赤水河东岸"＋"的"丢在前一屏后），
 * 以及截断后用户没法接着读。这里只做两件事：**在标点或换行处断**，**给出能回源的锚点**。
 *
 * 适用条件：一句话/一段话必须塞进固定高度的展示位时。
 * 不适用：正文阅读页 —— 那里该分页，不该截断。
 */
object TextOverflow {

    /** 断句用的标点集。刻意不含逗号与顿号：在逗号处断会切碎语意，比在句号处断难读得多。 */
    private val BREAK_CHARS: Set<Char> = setOf(
        '。', '！', '？', '；', '…', '\n', '\r',
        '.', '!', '?', ';',
    )

    /**
     * 续读锚点：两个整数就能回源。
     *
     * @param paragraph 段序号（0 起）
     * @param offsetInParagraph 该段内字符偏移（即「接着读」应从哪个下标开始）
     */
    data class Anchor(val paragraph: Int, val offsetInParagraph: Int)

    /**
     * 截断结果。
     *
     * @param text 实际展示的文本（已含末尾标点，必要时补省略号）
     * @param anchor 续读锚点，null 表示没截断、无需续读
     * @param overflowed 是否发生了截断
     */
    data class Slice(val text: String, val anchor: Anchor?, val overflowed: Boolean)

    /**
     * 截一段出来。
     *
     * 规则（按序）：
     * 1. 长度 ≤ limit 或 limit ≤ 0 → 原样返回，anchor 为 null（未溢出）。limit ≤ 0 时不展示任何字，
     *    但仍然给出 anchor=(paragraph, 0)，避免宿主拿到"空且无锚点"的无解状态。
     * 2. 超长时在 [0, limit] 内找**最后一个**断点字符，切在它后面（含标点本身）。
     * 3. 找不到断点 → 退化为在 limit 处硬切，但绝不在代理对（surrogate pair）中间切，
     *    否则会切出半个汉字/半个 emoji，渲染成方块。
     *
     * @param paragraph 段序号，直接带进锚点
     * @param text 该段原文
     * @param limit 展示位能容纳的最大字符数
     * @param ellipsis 截断时是否补省略号（补的话省略号占一个字符位）
     */
    fun clip(
        paragraph: Int,
        text: String,
        limit: Int,
        ellipsis: Boolean = true,
    ): Slice {
        if (limit <= 0) return Slice("", Anchor(paragraph, 0), overflowed = text.isNotEmpty())
        if (text.length <= limit) return Slice(text, null, overflowed = false)

        var cut = -1
        var i = limit - 1
        while (i >= 1) {
            if (BREAK_CHARS.contains(text[i])) {
                cut = i + 1
                break
            }
            i -= 1
        }
        if (cut <= 0) {
            cut = limit
            // 不在代理对中间切：若切点正好落在低位代理上，退一格保证整字完整
            if (cut < text.length && cut > 0 && Character.isLowSurrogate(text[cut])) {
                cut -= 1
            }
            if (cut <= 0) cut = limit
        }
        val body = text.substring(0, cut)
        val shown = if (ellipsis) body + "…" else body
        return Slice(shown, Anchor(paragraph, cut), overflowed = true)
    }

    /**
     * 多段一起处理：逐段 clip，返回首屏可展示的段与最后一屏的续读锚点。
     * 为什么要这个重载：宿主通常拿到的是段落数组，让每处自己循环一遍必然会写出五种不同的断法。
     */
    fun clipParagraphs(
        paragraphs: List<String>,
        limitPerParagraph: Int,
        maxParagraphs: Int = Int.MAX_VALUE,
        ellipsis: Boolean = true,
    ): Pair<List<Slice>, Anchor?> {
        val out = ArrayList<Slice>(minOf(paragraphs.size, maxParagraphs))
        var pending: Anchor? = null
        for ((index, p) in paragraphs.withIndex()) {
            if (out.size >= maxParagraphs) {
                // 还有段没展示：把下一段起点作为续读锚点，否则用户翻不到后面
                pending = Anchor(index, 0)
                break
            }
            val slice = clip(index, p, limitPerParagraph, ellipsis)
            out.add(slice)
            if (slice.anchor != null) {
                // 本段就溢出了：续读从本段剩余处接着走，后面的段先不展示
                pending = slice.anchor
                break
            }
        }
        return out to pending
    }
}
