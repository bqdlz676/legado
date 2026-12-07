package io.legado.app.core.host.lacquerfilmweight

/**
 * 双权重排序注记模型。
 * 口径：按遮覆面积与工时双权重给伞品打分排序，输出 TopK 与逐条贡献分解
 * （面积段占比、工时段占比）。两套权重方案可切：均衡 / 面积优先。
 * 纯 JVM，越界以错误码返回确定对象，不抛异常。
 */

/** 错误码表：0 成功，其余标记空表、非数值、负值。 */
object WeightErrorCode {
    const val OK = 0
    const val EMPTY_ITEMS = 1
    const val NAN_INPUT = 2
    const val NEGATIVE_INPUT = 3
}

/**
 * 权重方案。
 * 均衡：面积与工时各半，适合综合比选；面积优先：面积占七成、工时占三成，
 * 适合先看遮覆量再压工时。两套权重和均为 1，便于贡献占比归一。
 */
enum class WeightScheme(
    val label: String,
    val areaWeight: Double,
    val hourWeight: Double,
    val description: String,
) {
    BALANCED("均衡", 0.5, 0.5, "面积与工时各半，综合比选"),
    AREA_FIRST("面积优先", 0.7, 0.3, "面积占七成，先看遮覆量再压工时"),
}

/** 待排序伞品：编号、遮覆面积（平方米）、工时（小时）。 */
data class WeightItem(
    val id: String,
    val area: Double,
    val hours: Double,
)

/**
 * 单条打分结果。
 * areaScore/hourScore 为归一化后的单项得分（0–1）；composite 为加权总分；
 * areaRatio/hourRatio 为该条总分里面积段与工时段的贡献占比，二者和为 1。
 */
data class WeightScore(
    val rank: Int,
    val id: String,
    val area: Double,
    val hours: Double,
    val areaScore: Double,
    val hourScore: Double,
    val composite: Double,
    val areaRatio: Double,
    val hourRatio: Double,
    val schemeLabel: String,
)

/**
 * 贡献分解明细：归一化单项与加权后各段绝对分分列，便于复盘总分来自哪一段。
 * areaSegment/hourSegment 为加权后的段内得分，二者之和等于 composite。
 */
data class WeightBreakdown(
    val id: String,
    val areaNorm: Double,
    val hourNorm: Double,
    val areaSegment: Double,
    val hourSegment: Double,
    val composite: Double,
)

/** 排序结果：全量打分明细 + TopK 切片；空表时返回确定空列表，禁止 null。 */
data class WeightResult(
    val code: Int,
    val schemeLabel: String,
    val scores: List<WeightScore>,
    val topK: List<WeightScore>,
    val message: String,
) {
    val ok: Boolean
        get() = code == WeightErrorCode.OK
}

/** 榜单视图条目：只保留榜单卡片需要的排名、编号、总分与面积段占比。 */
data class WeightTopView(
    val rank: Int,
    val id: String,
    val composite: Double,
    val areaRatio: Double,
)

/** 排序统计快照条目。 */
data class WeightSample(
    val ranked: Int,
    val bestComposite: Double,
    val scheme: WeightScheme,
    val ok: Boolean,
)

/** 打分口径说明。 */
object WeightBasis {
    /** 总分为 0 时两段占比的兜底取值，两段各半。 */
    const val RATIO_FALLBACK = 0.5

    const val NORM_NOTE = "面积按组内最大值归一；工时越短越好，工时得分 = 1 - 工时/最大值"
    const val RATIO_NOTE = "贡献占比 = 单项加权分 / 总分；总分为 0 时各记 0.5 兜底"
    const val SEGMENT_NOTE = "段内绝对分 = 权重 * 归一化得分；两段绝对分之和为总分"
}
