package io.legado.app.core.text.layout.xref

/**
 * 锚索引：按 (chapterIndex, charOffset) 排序去重，供跳转与回源按坐标直取。
 *
 * 〔去重口径〕同位置多条只留一条：excerpt 最长者信息最全，优先保留；长度持平留先到者，
 * 被挤掉的条数计入 [dupDropped]。为什么不按 stableKey 去重：同一引文被多处引用时
 * 坐标相同、片段详略不一，留最长片段最利于后续消歧。
 *
 * @property anchors 去重排序后的锚；空输入时为空表。
 * @property dupDropped 同位置被挤掉的锚条数。
 * @property empty 输入为空表；空表不抛、不臆造占位锚。
 */
class AnchorIndex private constructor(
    val anchors: List<XrefAnchor>,
    val dupDropped: Int,
    val empty: Boolean,
) {

    companion object {

        /** 建索引：分组去重后按 (章序, 字偏移) 升序排；排序稳定，同位置保留最长 excerpt。 */
        fun index(anchors: List<XrefAnchor>): AnchorIndex {
            if (anchors.isEmpty()) return AnchorIndex(emptyList(), dupDropped = 0, empty = true)

            val byPosition = LinkedHashMap<Pair<Int, Int>, XrefAnchor>()
            var dropped = 0
            for (anchor in anchors) {
                val key = anchor.chapterIndex to anchor.charOffset
                val kept = byPosition[key]
                if (kept == null) {
                    byPosition[key] = anchor
                } else {
                    dropped += 1
                    if (anchor.excerpt.length > kept.excerpt.length) byPosition[key] = anchor
                }
            }

            val sorted = byPosition.values.sortedWith(
                compareBy({ it.chapterIndex }, { it.charOffset }),
            )
            return AnchorIndex(sorted, dupDropped = dropped, empty = false)
        }
    }
}
