package io.legado.app.core.geoevolve.era

/**
 * 朝代年号沿革（era）子包纯数据模型：年号条目、同元消歧候选、封闭查询结论。
 *
 * 为什么单列模型件：序列展开 / 消歧裁决 / 门面分件后，单测可直接构造模型断言
 * 区间归属与兜底留痕。本包类型 FQN 落在 `core.geoevolve.era` 下，与
 * `core.chronicle.ChronicleTableContract.EraEntry`、`core.timeline.DynastySegment`
 * 隔离，互不引用。
 */

/**
 * 一条年号沿革记录：年号名 + 朝代注记 + 在位年份区间。
 *
 * @param eraName 年号名（消歧键之一，如「太和」）。
 * @param dynasty 朝代 / 政权注记（仅回源展示，不参与区间判定）。
 * @param startYear 元年公元年（含）；公元前记负数。
 * @param endYear 末年公元年（含）；null 表示史载末年缺失，按开口区间处理。
 * @param region 辖区 / 政权地望注记，同元消歧时辅助区分。
 */
data class EraReign(
    val eraName: String,
    val dynasty: String,
    val startYear: Int,
    val endYear: Int?,
    val region: String,
)

/**
 * 同元消歧候选：一条候选年号记录 + 相对置信度。
 *
 * @param reign 候选年号记录快照。
 * @param confidence 置信度，闭区间 [0,1]；越大越可信，排序主键。
 */
data class EraCandidate(
    val reign: EraReign,
    val confidence: Double,
)

/**
 * 年号沿革封闭结论：唯一命中 / 同元多候选 / 查无，三态互斥，禁 null 兜底。
 */
sealed interface EraQuery {

    /**
     * 唯一命中：[reign] 为记录快照，[ranked] 为按置信度降序排列的候选（此处仅一条）。
     */
    data class Found(val reign: EraReign, val ranked: List<EraCandidate>) : EraQuery

    /**
     * 同元歧义：同名年号分属不同朝代 / 政权；[ranked] 为对多候选，
     * 调用方不得擅自择一，须交上层按语境二次消歧。
     */
    data class Ambiguous(val eraName: String, val ranked: List<EraCandidate>) : EraQuery

    /**
     * 查无：表册未收录；[eraName] 原样留痕，上层回退显示原文，不凭空补年号。
     */
    data class Missed(val eraName: String, val trace: String) : EraQuery
}
