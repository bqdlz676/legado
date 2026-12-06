package io.legado.app.ui2.searchpage.state

/**
 * 单条命中条目：归属书、条目标题、上下文片段、片段内命中区间与所在章节。
 * 纯 Kotlin 数据契约，零 Compose 依赖；区间 [hitStart]..[hitEnd] 按片段字符下标，
 * 渲染前经 [highlightRanges] 夹取到合法范围，非法区间不抛出异常。
 *
 * @property bookId 命中条目所属书籍 id；用于回灌阅读位置与书架归属。
 * @property title 条目标题（书名 / 章节名），非空展示。
 * @property snippet 命中处上下文片段，可能为空串。
 * @property hitStart 片段内命中起点（含），可越界，渲染前夹取。
 * @property hitEnd 片段内命中终点（不含），可越界；小于起点视为反序非法。
 * @property chapter 所在章节名，兜底为空串由渲染层隐去章节位。
 */
data class SearchHitUi(
    val bookId: String,
    val title: String,
    val snippet: String,
    val hitStart: Int,
    val hitEnd: Int,
    val chapter: String,
)

/**
 * 把命中区间换算成片段上合法的 `IntRange` 列表（本件单命中，返回至多一段）。
 * - 越界自动夹取到 `0..snippet.length`；
 * - 起点 > 终点（反序）返回空表；起点 == 终点（空段）返回空表；
 * - 片段为空串时返回空表。
 */
fun highlightRanges(h: SearchHitUi): List<IntRange> {
    val length = h.snippet.length
    if (length == 0) return emptyList()
    val start = h.hitStart.coerceIn(0, length)
    val end = h.hitEnd.coerceIn(0, length)
    if (start > end || start == end) return emptyList()
    return listOf(start until end)
}
