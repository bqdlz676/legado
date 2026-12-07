package io.legado.app.core.host.steamventweight

// 双权重包口径：按蒸汽通量与耗篾量两套指标对笼品排序，
// 输出 TopK 与逐条贡献分解（蒸汽段占比、耗篾段占比），两套权重方案可切。

/** 排序校验常量；K 上限防止一次拉出过长榜单。 */
object WeightBounds {
    // 候选最少件数：少于一件无可排序对象。
    const val MIN_CANDIDATES: Int = 1
    // TopK 上限：超出按全量返回，避免榜单失控。
    const val MAX_TOP_K: Int = 50
}

/** 权重方案：蒸汽段与耗篾段权重之和恒为 1，便于占比归一。 */
enum class WeightScheme(
    val steamWeight: Double,
    val bambooWeight: Double,
    val label: String,
) {
    // 均衡方案：两段各半，通量与省篾同等看待。
    BALANCED(0.5, 0.5, "均衡"),
    // 省篾优先方案：压低蒸汽段权重、抬高耗篾段权重，选材向省料倾斜。
    BAMBOO_SAVING(0.3, 0.7, "省篾优先"),
    ;

    /** 方案名回显：供统计与结果展示逐字使用。 */
    fun display(): String = label
}

/** 笼品候选项：编号、蒸汽通量、耗篾量；两项指标均为非负 Double。 */
data class VentItem(
    val id: String,
    val steamFlux: Double,
    val bambooCost: Double,
)

/** 逐条贡献分解：分段得分与占比一并落档，便于复核排序来源。 */
data class ItemBreakdown(
    val itemId: String,
    val rank: Int,
    val score: Double,
    val steamSegment: Double,
    val bambooSegment: Double,
    val steamShare: Double,
    val bambooShare: Double,
)

/** 排序错误码：区分空候选、非数值、负通量、负耗篾与 K 非法五类。 */
enum class WeightErrorCode(val code: String, val label: String) {
    EMPTY_CANDIDATES("W-EMPTY", "候选为空"),
    ITEM_NAN("W-NAN", "指标非数值"),
    FLUX_NEGATIVE("W-FLUX-NEG", "蒸汽通量为负"),
    BAMBOO_NEGATIVE("W-BAMBOO-NEG", "耗篾量为负"),
    K_INVALID("W-K", "TopK 非法"),
    ;
}

/** 排序结果密封类：Ranked 装有序分解表，Invalid 装错误码与原因。 */
sealed class RankResult {
    /** 已排序：分解表按名次排列，记录所用方案与请求 K。 */
    data class Ranked(
        val ordered: List<ItemBreakdown>,
        val scheme: WeightScheme,
        val requestedTopK: Int,
        val returnedCount: Int,
    ) : RankResult()

    /** 非法排序：错误码 + 说明，便于上层定位是哪一项入参越界。 */
    data class Invalid(
        val errorCode: WeightErrorCode,
        val reason: String,
    ) : RankResult()
}

/** 榜单摘要：首名编号、方案名、条目数与均分，供上层一句话回显榜单口径。 */
data class RankSummary(
    val topItemId: String?,
    val schemeLabel: String,
    val itemCount: Int,
    val avgScore: Double,
) {
    /** 空摘要：无首名、计数全零，作为未出榜时的占位对象。 */
    companion object {
        val Empty: RankSummary = RankSummary(null, "", 0, 0.0)
    }
}

/** 宿主状态密封类：Idle 初始，Ranked 承载最近榜单，Failed 仅记错误码。 */
sealed class RankState {
    /** 初始空态：尚未收到排序请求。 */
    data object Idle : RankState()

    /** 已出榜单：保存最近一次排序结果。 */
    data class Ranked(val result: RankResult.Ranked) : RankState()

    /** 失败态：入参非法被拦截，只保留错误码与原因。 */
    data class Failed(val errorCode: WeightErrorCode, val reason: String) : RankState()
}

/** 宿主事件密封类：排序请求带候选、方案与 TopK；Reset 回到 Idle。 */
sealed class RankHostEvent {
    /** 请求排序；nowMs 由调用方注入，宿主件不自取系统钟。 */
    data class RankRequested(
        val items: List<VentItem>,
        val scheme: WeightScheme,
        val topK: Int,
        val nowMs: Long,
    ) : RankHostEvent()

    /** 复位事件：清空最近榜单，回到 Idle。 */
    data object Reset : RankHostEvent()
}
