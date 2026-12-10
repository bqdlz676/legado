package io.legado.app.core.host.depthweight

/**
 * 印色量双权重排序注记——模型层。
 * 职责：钉死两套权重方案、入参盒次与排序结果的形状。
 * 适用条件：盒次按"印色饱和度越高越好、耗硃越少越好"双向打分；不涉及价格与工期。
 */

/** 方案代号：均衡，印色与省硃各占一半。 */
const val SCHEME_BALANCED = "balanced"
/** 方案代号：省硃优先，压低耗硃权重占比、抬高饱和度占比。 */
const val SCHEME_SAVING = "saving"

/** 均衡方案：印色段权重。 */
const val BALANCED_W_SAT = 0.5
/** 均衡方案：耗硃段权重。 */
const val BALANCED_W_COST = 0.5
/** 省硃优先方案：印色段权重。 */
const val SAVING_W_SAT = 0.3
/** 省硃优先方案：耗硃段权重。 */
const val SAVING_W_COST = 0.7

/**
 * 待排序盒次。
 *
 * @property id 盒次编号，台账可回查
 * @property saturation 印色饱和度，合法区间 [0, 1]，越高越鲜亮
 * @property consumption 耗硃量（立方毫米），非负，越低越省硃
 */
data class DepthWeightItem(
    val id: String,
    val saturation: Double,
    val consumption: Double,
)

/**
 * 单条排序得分与贡献分解。
 *
 * @property id 盒次编号
 * @property score 综合得分（0–1），越高越靠前
 * @property satSegment 印色段加权得分 = 权重 × 饱和度归一值
 * @property costSegment 耗硃段加权得分 = 权重 × 省硃归一值
 * @property satShare 印色段占总分比例（0–1），总分非正时记 0
 * @property costShare 耗硃段占总分比例（0–1），总分非正时记 0
 * @property valid 入参是否合法；非法样得分记 0、排末尾
 */
data class DepthWeightEntry(
    val id: String,
    val score: Double,
    val satSegment: Double,
    val costSegment: Double,
    val satShare: Double,
    val costShare: Double,
    val valid: Boolean,
)

/**
 * 一批盒次的排序结果。
 *
 * @property scheme 实际采用的方案代号
 * @property wSat 印色段实际权重
 * @property wCost 耗硃段实际权重
 * @property entries 按得分降序排列的条目（含被截断之外的全量，便于复核分解）
 * @property topK 取前 K 条后的编号序列
 * @property totalItems 入参总条数
 */
data class DepthWeightRankResult(
    val scheme: String,
    val wSat: Double,
    val wCost: Double,
    val entries: List<DepthWeightEntry>,
    val topK: List<String>,
    val totalItems: Int,
)

/**
 * 方案说明条目。
 *
 * @property code 方案代号
 * @property wSat 印色段权重
 * @property wCost 耗硃段权重
 * @property description 方案适用口径，供台账文案直接取用
 */
data class SchemeInfo(
    val code: String,
    val wSat: Double,
    val wCost: Double,
    val description: String,
)

/** 两套方案的说明表，代号与权重在此对齐，判定分支不另抄权重。 */
val SCHEME_INFOS: Map<String, SchemeInfo> = mapOf(
    SCHEME_BALANCED to SchemeInfo(
        code = SCHEME_BALANCED,
        wSat = BALANCED_W_SAT,
        wCost = BALANCED_W_COST,
        description = "均衡口径：印色鲜亮与节省硃料各占一半",
    ),
    SCHEME_SAVING to SchemeInfo(
        code = SCHEME_SAVING,
        wSat = SAVING_W_SAT,
        wCost = SAVING_W_COST,
        description = "省硃优先口径：压低耗硃权重占比，优先选省硃盒次",
    ),
)
