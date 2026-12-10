package io.legado.app.core.host.rinseweight

/**
 * 洗次双权重排序注记：按容水比与耗釉双权重对洗次打分排序，给出 TopK 与逐条贡献分解。
 * 两套权重方案可切：均衡（容水 / 耗釉各半）与省釉优先（压低耗釉权重、抬高容水权重）。
 * 本包只做笔洗烧制工艺注记，不外接制笔、砚墨、陶碗、陶瓮四包。
 */

/** 权重方案枚举。 */
enum class WeightScheme {
    /** 均衡方案：容水段与耗釉段各占一半权重。 */
    BALANCED,

    /** 省釉优先方案：更看重省釉，耗釉段权重高于容水段。 */
    GLAZE_SAVING
}

/** 排序错误码；非法输入返回错误码确定对象，不抛异常。 */
enum class WeightErrorCode {
    /** 排序结果可采用。 */
    OK,

    /** 入参记录列表为空，无对象可排。 */
    EMPTY_INPUT,

    /** 全部记录在两个维度上都取等值，归一化分母为零，回退中性分值。 */
    ALL_EQUAL,

    /** 过滤后没有任何合法记录（NaN / 负耗釉等）。 */
    INVALID_RECORD,

    /** TopK 取值为负，截断交由宿主钳制并上报。 */
    INVALID_K
}

/**
 * 单条待排序洗次记录。
 * @param id 洗次标识，用于排序平局打破与结果回查
 * @param waterRatio 容水比 0–1：越大表示蓄水利用率越高
 * @param glazeUse 耗釉量（相对量，非负）：越大越费釉
 */
data class RinseRecord(
    val id: String,
    val waterRatio: Double,
    val glazeUse: Double
)

/**
 * 单条排序结果。
 * @param id 洗次标识
 * @param rank 名次，1 起编
 * @param score 综合得分，越高越靠前
 * @param waterSegment 容水段加权得分 = 容水权重 × 归一化容水比
 * @param glazeSegment 耗釉段加权得分 = 耗釉权重 × (1 − 归一化耗釉)
 * @param waterShare 容水段占比：容水段 / 两段之和，0–1
 * @param glazeShare 耗釉段占比：耗釉段 / 两段之和，0–1
 * @param waterRaw 原始容水比留痕
 * @param glazeRaw 原始耗釉量留痕
 */
data class RinseRankedEntry(
    val id: String,
    val rank: Int,
    val score: Double,
    val waterSegment: Double,
    val glazeSegment: Double,
    val waterShare: Double,
    val glazeShare: Double,
    val waterRaw: Double,
    val glazeRaw: Double
)

/**
 * 排序批次结果。
 * @param entries TopK 条目，已按得分降序
 * @param scheme 本次采用的权重方案
 * @param requestedK 调用方请求的 TopK
 * @param errorCode 错误码；非 OK 时 entries 为空列表占位
 * @param note 中文判语，说明方案取向与回退原因
 */
data class RinseRankResult(
    val entries: List<RinseRankedEntry>,
    val scheme: WeightScheme,
    val requestedK: Int,
    val errorCode: WeightErrorCode,
    val note: String
)

/** 归一化与分占比的中性回退值：等值序列或零分段时取此值，避免除零出 NaN。 */
const val NEUTRAL_FALLBACK = 0.5

/** 权重系数表：两套方案的容水 / 耗釉权重在此集中登记，Host 与 Stats 共用。 */
object WeightCoefficients {
    /** 均衡方案：两段各半。 */
    val BALANCED_WATER = 0.5
    val BALANCED_GLAZE = 0.5

    /** 省釉优先方案：耗釉段权重 0.7，容水段 0.3，倾向省釉洗次。 */
    val SAVING_WATER = 0.3
    val SAVING_GLAZE = 0.7

    /** 按方案取权重对；新增方案只改本表，不改排序主流程。 */
    fun of(scheme: WeightScheme): Pair<Double, Double> = when (scheme) {
        WeightScheme.BALANCED -> BALANCED_WATER to BALANCED_GLAZE
        WeightScheme.GLAZE_SAVING -> SAVING_WATER to SAVING_GLAZE
    }
}
