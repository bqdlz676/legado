package io.legado.app.core.geoevolve.span

/**
 * 地名沿革区间（span）子包纯数据模型：沿革段、合并结果段、封闭回执。
 *
 * 为什么单列模型件：重叠合并 / 开口闭合 / 稳定排序分件后，单测可直接构造模型断言
 * 区间归并与兜底留痕。本包类型 FQN 落在 `core.geoevolve.span` 下，与
 * `core.text.layout.zone.SpanResult`、`core.timeline.lane.LaneEvent` 隔离，互不引用。
 */

/**
 * 一条沿革区间：地名 + 起止公元年；末年可空表示开口区间。
 *
 * @param placeName 沿革地名（标签，并入合并段时保留原登记名）。
 * @param startYear 区间起始年（含）；公元前记负数。
 * @param endYear 区间结束年（含）；null 表示史载末年缺失，按开口区间处理。
 */
data class EvolveSpan(
    val placeName: String,
    val startYear: Int,
    val endYear: Int?,
)

/**
 * 合并后的沿革段：并集起止年 + 归入地名清单 + 来源段条数。
 *
 * @param startYear 并集起始年（含）。
 * @param endYear 并集结束年（含）；null 表示并入段仍有开口，末端未闭合。
 * @param labels 归入本段的原地名清单，按首见顺序保序去重。
 * @param sourceCount 并入的原区间条数；1 表示未与相邻段合并。
 */
data class MergedSpan(
    val startYear: Int,
    val endYear: Int?,
    val labels: List<String>,
    val sourceCount: Int,
)

/**
 * 沿革区间封闭回执：合并成功 / 空表 / 参数非法，三态互斥，禁 null 兜底。
 */
sealed interface EvolveOutcome {

    /**
     * 合并成功：[spans] 为并集后的沿革段清单，按起始年升序稳定排列。
     */
    data class Merged(val spans: List<MergedSpan>) : EvolveOutcome

    /**
     * 空表：入参无任何沿革区间；[reason] 留痕，上层出空态占位而非崩溃。
     */
    data class Empty(val reason: String) : EvolveOutcome

    /**
     * 参数非法：存在区间自身倒置（起始年晚于结束年）；[reason] 留回源短句。
     */
    data class Invalid(val reason: String) : EvolveOutcome
}
