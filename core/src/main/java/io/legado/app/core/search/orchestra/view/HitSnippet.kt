package io.legado.app.core.search.orchestra.view

/**
 * 切出的命中片段（不可变）。
 *
 * @param text 片段原文；空正文返回空串
 * @param hitStart 命中词在片段内的起始下标（0 起始，半开）
 * @param hitEnd 命中词在片段内的结束下标（半开）
 * @param trimmedLeft 左侧是否真切掉了原文前文（贴段首为 false）
 * @param trimmedRight 右侧是否真切掉了原文后文（贴段尾为 false）
 */
data class Snippet(
    val text: String,
    val hitStart: Int,
    val hitEnd: Int,
    val trimmedLeft: Boolean,
    val trimmedRight: Boolean,
)

/**
 * 命中片段生成（纯函数）：以命中词为中心，前后各取 [radius] 字；刀口落在词中间时向外
 * 补到最近标点 / 空白边界，不从词中间截断。
 *
 * 〔口径〕偏移一律字符偏移、半开区间 [start, end)；radius 负值钳为 0；命中下标越界钳进
 * 正文边界；空正文返回空片段。边界字符集含中英文句读、括号、引号、省略号与空白；中文无空格
 * 时以标点为词界，补到最近一个标点为止，不无限向句首拖。
 *
 * 〔边界〕纯函数同参同果；不读时钟 / IO / 随机；不改写入参。
 */
object HitSnippet {

    /** 词界标点与空白；刀口落到这些字符旁视为合法断词点。 */
    private val BOUNDARY: Set<Char> = setOf(
        ' ', '\t', '\n', '\r', ',', '.', '!', '?', ';', ':',
        '(', ')', '[', ']', '{', '}', '<', '>',
        '，', '。', '！', '？', '；', '：', '、', '…', '—', '·',
        '（', '）', '《', '》', '〈', '〉', '“', '”', '‘', '’', '"', '\'',
    )

    /**
     * @param text 章节正文
     * @param hitStart 命中词起始字符下标（0 起始）
     * @param hitLength 命中词长度；≤ 0 按空命中区间处理
     * @param radius 命中词前后各留的字数
     */
    fun cut(text: String, hitStart: Int, hitLength: Int, radius: Int): Snippet {
        if (text.isEmpty()) return Snippet("", 0, 0, false, false)
        val r = radius.coerceAtLeast(0)
        val hit = hitStart.coerceIn(0, text.length)
        val hitLen = hitLength.coerceAtLeast(0)

        var start = (hit - r).coerceAtLeast(0)
        var end = (hit + hitLen + r).coerceAtMost(text.length)

        // 刀口不截断词：相邻一侧仍是实词（非标点 / 空白）时，向外补到最近词界。
        start = expandLeft(text, start)
        end = expandRight(text, end)

        val localHitStart = hit - start
        val localHitEnd = (hit + hitLen).coerceAtMost(text.length) - start
        return Snippet(
            text = text.substring(start, end),
            hitStart = localHitStart,
            hitEnd = localHitEnd,
            trimmedLeft = start > 0,
            trimmedRight = end < text.length,
        )
    }

    /** 向左补到最近词界：起点前一字符非词界就继续左移。 */
    private fun expandLeft(text: String, start: Int): Int {
        var s = start
        while (s > 0 && !BOUNDARY.contains(text[s - 1])) s--
        return s
    }

    /** 向右补到最近词界：终点后一字符非词界就继续右移。 */
    private fun expandRight(text: String, end: Int): Int {
        var e = end
        while (e < text.length && !BOUNDARY.contains(text[e])) e++
        return e
    }
}
