package io.legado.app.ui.main.search

/**
 * 落文 · 搜索高亮切分（纯 JVM，可单测）
 *
 * 切片-13：匹配文字片段用朱砂高亮。本件只把原文切成「命中 / 未命中」片段序列，
 * 着色由 Compose 条目按 [MatchSegment.highlighted] 取 [SearchTokens.TEXT_ACCENT] 完成；
 * 不依赖 Android 字符串工具，CJK 按子串直接匹配，大小写不敏感。
 */
object SearchHighlight {

    /**
     * 高亮匹配允许的 needle 最大字符数（工程守卫值，规格原文未规定具体数值）。
     *
     * 为什么设限：高亮走 [String.indexOf] 子串扫描 + 逐段切分；搜索框若喂入超长
     * needle（粘贴长句 / 异常入参），长串匹配会放大常数开销并产生大量碎段，拖垮结果
     * 列表滚动。守卫方式是「先截断到本上限，再拿截断后的前缀参与匹配」（锚点 U8-5：
     * 先截断再渲染，不越界、不拖垮列表），匹配常数被上限钉死；64 字符覆盖书名、作者
     * 与常见短句检索。
     * 适用条件：仅作用于本函数的高亮切分，不改动搜索排序、历史词与匹配数据源；
     * 它是纯函数层的独立兜底，不依赖上游 ViewModel 一定先截断。将来若要支持长句高亮，
     * 放宽此常量并重跑单测即可。
     *
     * 注：长度按 UTF-16 码元计（与既有 `length` 比较口径一致），BMP 内中日韩字符各占 1。
     */
    const val MAX_HIGHLIGHT_NEEDLE_LENGTH: Int = 64

    /**
     * 把 [text] 按 [query] 切分成高亮片段。
     *
     * 兜底规则（不允许抛异常 / 留空）：
     * - [text] 为空 → 返回空列表；
     * - [query] 归一化后为空，或截断后为空 → 整段普通墨色；
     * - 截断后的 needle 长于原文 / 无命中 → 整段普通墨色；
     * - 多处命中依次切分，相邻同色片段合并，避免碎段。
     */
    fun split(text: String, query: String): List<MatchSegment> {
        if (text.isEmpty()) return emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return listOf(MatchSegment(text, false))

        // U8-5 高亮守卫：先截断到上限，再拿截断后的前缀参与匹配；只有截断后为空才退避
        // 整段普通墨色。匹配串长度被上限钉死，不拿超长整串进子串扫描，避免匹配回溯 /
        // 碎段切分拖垮列表。截断只作用于高亮比对，不改搜索排序与结果数据源。
        val needle = trimmed.take(MAX_HIGHLIGHT_NEEDLE_LENGTH)
        if (needle.isEmpty()) return listOf(MatchSegment(text, false))

        val lowerHay = text.lowercase()
        val lowerNeedle = needle.lowercase()
        if (lowerNeedle.length > lowerHay.length) {
            return listOf(MatchSegment(text, false))
        }

        val raw = mutableListOf<MatchSegment>()
        var cursor = 0
        while (cursor < text.length) {
            val hit = lowerHay.indexOf(lowerNeedle, cursor)
            if (hit < 0) {
                raw += MatchSegment(text.substring(cursor), false)
                break
            }
            if (hit > cursor) {
                raw += MatchSegment(text.substring(cursor, hit), false)
            }
            raw += MatchSegment(
                text.substring(hit, hit + needle.length),
                true,
            )
            cursor = hit + needle.length
        }
        return mergeAdjacent(raw)
    }

    /** 相邻同色片段合并，减少 Compose 逐条拼装的碎片。 */
    private fun mergeAdjacent(segments: List<MatchSegment>): List<MatchSegment> {
        if (segments.size <= 1) return segments
        val out = mutableListOf<MatchSegment>()
        for (seg in segments) {
            val last = out.lastOrNull()
            if (last != null && last.highlighted == seg.highlighted) {
                out[out.lastIndex] = last.copy(text = last.text + seg.text)
            } else {
                out += seg
            }
        }
        return out
    }
}
