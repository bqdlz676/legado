package io.legado.app.core.a2.inlinefmt2

/**
 * 标记字形登记件：成对内联标记的符号、种类与宽度。
 *
 * @param symbol 标记字形（开合同形）
 * @param kind 对应节点种类
 * @param width 字形字符宽度
 */
data class Marker2(
    val symbol: String,
    val kind: InlineKind2,
    val width: Int,
)

/**
 * 内联标记辅助件：在指定下标探测标记命中。
 *
 * 长符号优先：`**` 先于 `*` 判定，避免粗体首星被斜体截走；纯字符匹配，无正则。
 */
object InlineMarker2 {

    /** 粗体 `**`。 */
    val BOLD: Marker2 = Marker2("**", InlineKind2.BOLD, 2)

    /** 删除线 `~~`。 */
    val DEL: Marker2 = Marker2("~~", InlineKind2.DEL, 2)

    /** 行内码 `` ` ``。 */
    val CODE: Marker2 = Marker2("`", InlineKind2.CODE, 1)

    /** 斜体 `*`。 */
    val ITALIC: Marker2 = Marker2("*", InlineKind2.ITALIC, 1)

    /** 探测表：长符号排在前，命中即返。 */
    val ALL: List<Marker2> = listOf(BOLD, DEL, CODE, ITALIC)

    /**
     * 若 [text] 在 [pos] 处命中任一标记，返回该标记；否则返回 null。
     */
    fun matchAt(text: String, pos: Int): Marker2? {
        for (marker in ALL) {
            if (pos + marker.width <= text.length &&
                text.regionMatches(pos, marker.symbol, 0, marker.width)
            ) {
                return marker
            }
        }
        return null
    }
}
