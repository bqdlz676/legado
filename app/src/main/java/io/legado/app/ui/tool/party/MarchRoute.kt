package io.legado.app.ui.tool.party

/**
 * D19 · 长征路线 17 段（清单 D19 ③：金色贴地箭头 + 每段里程 / 天数 / 海拔；
 * 点箭头竹简卡显示原始电文公版）。
 *
 * 推演边界（F-25 / 拍板口径）：反事实推演仅四渡赤水一例（第 7 段），其余 16 段只展示、
 * 不反事实；A* + 规则意图 + 兰彻斯特结算复用 U12 通用推演内核，本层不另建党史专用结算。
 */
object MarchRoute {

    /** 长征段总数：segIndex 1..17 连续无缺。 */
    const val SEGMENT_COUNT = 17

    /** 唯一允许进入反事实推演的段序：四渡赤水。 */
    const val COUNTERFACTUAL_SEG_INDEX = 7

    data class Bundle(
        val segments: List<MarchSegment>,
        val rejected: Int,
    )

    fun parse(rawSegments: List<Any?>): Bundle {
        val segments = mutableListOf<MarchSegment>()
        var rejected = 0
        rawSegments.forEach { raw ->
            val seg = MarchSegment.fromMap(raw as? Map<String, Any?> ?: return@forEach)
            if (seg == null) rejected++ else segments.add(seg)
        }
        return Bundle(segments, rejected)
    }

    /** 段序体检：缺失序号 / 重复序号 / 是否 1..17 连续。 */
    data class IndexReport(
        val missing: List<Int>,
        val duplicates: List<Int>,
        val contiguous: Boolean,
    )

    fun validateIndices(segments: List<MarchSegment>): IndexReport {
        val counts = segments.groupingBy { it.segIndex }.eachCount()
        val duplicates = counts.filter { it.value > 1 }.keys.sorted()
        val present = counts.keys
        val missing = (1..SEGMENT_COUNT).filter { it !in present }
        return IndexReport(
            missing = missing,
            duplicates = duplicates,
            contiguous = missing.isEmpty() && duplicates.isEmpty(),
        )
    }

    /** 反事实白名单：仅四渡赤水段可挂推演结论；其余段调用侧不得发起反事实结算。 */
    fun isCounterfactual(segIndex: Int): Boolean = segIndex == COUNTERFACTUAL_SEG_INDEX
}
