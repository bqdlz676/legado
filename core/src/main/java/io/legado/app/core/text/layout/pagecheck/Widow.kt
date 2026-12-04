package io.legado.app.core.text.layout.pagecheck

/** 孤行 / 劈段标记种类。 */
enum class WidowKind {
    /** 页首单独一行的段落尾：段末行孤零零落在新页顶部。 */
    WIDOW_LINE,

    /** 页尾单独一行的段落首：段首孤零零留在本页底部。 */
    ORPHAN_LINE,

    /** 段落被页界劈开：同一段跨页续排；劈段本身允许，但要计数，供上层决定是否推整段。 */
    SPLIT_PARA,
}

/**
 * 段落视角的行模型：几何归 [LineBox]，本件只认段落归属与首末标记。
 *
 * @property lineIndex 行在页内序号。
 * @property paragraphIndex 段号（章内从 0 起）；劈段标记回贴此号。
 * @property isStart 本行是否一段之首。
 * @property isEnd 本行是否一段之尾。
 */
data class ParaLine(
    val lineIndex: Int,
    val paragraphIndex: Int,
    val isStart: Boolean,
    val isEnd: Boolean,
)

/**
 * 孤行体检命中一条。
 *
 * @property pageIndex 命中页码（章内从 0 起）。
 * @property kind 孤行 / 劈段种类。
 * @property lineIndex 命中行序号。
 * @property paragraphIndex 命中段号；劈段必给，孤行回贴所属段号。
 */
data class WidowMark(
    val pageIndex: Int,
    val kind: WidowKind,
    val lineIndex: Int,
    val paragraphIndex: Int,
)

/**
 * 孤行体检器：逐页查页首段尾、页尾段首，相邻两页交界处查劈段。
 *
 * 口径：一行既是段首又是段尾（单字段落）不判孤行；劈段只在两页交界处记一次，
 * 挂在后一页首行上，段号取续接段。本件只标记不调整分页。
 */
object Widow {

    /** @param pages 每页一段的段落行清单，页码即下标。 */
    fun analyze(pages: List<List<ParaLine>>): List<WidowMark> {
        val marks = ArrayList<WidowMark>()
        pages.forEachIndexed { pageIndex, lines ->
            if (lines.isEmpty()) return@forEachIndexed
            val first = lines.first()
            if (first.isEnd && !first.isStart) {
                marks.add(
                    WidowMark(pageIndex, WidowKind.WIDOW_LINE, first.lineIndex, first.paragraphIndex),
                )
            }
            val last = lines.last()
            if (last.isStart && !last.isEnd) {
                marks.add(
                    WidowMark(pageIndex, WidowKind.ORPHAN_LINE, last.lineIndex, last.paragraphIndex),
                )
            }
        }
        for (page in 0 until pages.size - 1) {
            val tail = pages[page].lastOrNull() ?: continue
            val head = pages[page + 1].firstOrNull() ?: continue
            // 上页段未收尾、下页行非段首、段号相同：同一段被页界劈开。
            if (!tail.isEnd && !head.isStart && tail.paragraphIndex == head.paragraphIndex) {
                marks.add(
                    WidowMark(page + 1, WidowKind.SPLIT_PARA, head.lineIndex, head.paragraphIndex),
                )
            }
        }
        return marks
    }
}
