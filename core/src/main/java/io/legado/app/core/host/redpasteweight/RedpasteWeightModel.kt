package io.legado.app.core.host.redpasteweight

/**
 * 双权重排序模型：按字面均衡度与工时两条线合成印品次序，只承载条目、方案、结论与事件。
 * 适用条件：篆刻成品比选注记；纯 JVM，不依赖平台时钟、随机数与 IO。
 * 口径立场：均衡度越高越好，工时越短越好，两条线在方案权重下合成总分。
 */

/** 均衡度下限：最不均衡。 */
const val WEIGHT_BALANCE_MIN = 0.0

/** 均衡度上限：字面最匀整。 */
const val WEIGHT_BALANCE_MAX = 1.0

/** 工时下限（小时）：零工时为刚落稿的注记条目。 */
const val WEIGHT_HOURS_MIN = 0.0

/** 工时上限（小时）：超过此线归返工口径，不进入比选排序。 */
const val WEIGHT_HOURS_MAX = 240.0

/** TopK 下限：至少取一名，避免空排序结果。 */
const val WEIGHT_TOPK_MIN = 1

/**
 * 两套权重方案。
 * wBalance 为均衡段权重，wTime 为工时段权重；两权之和恒为 1，便于段占比分解。
 */
enum class WeightScheme(
    val label: String,
    val wBalance: Double,
    val wTime: Double
) {
    BALANCE_FIRST("均衡优先", 0.70, 0.30),
    EFFORT_FIRST("工时优先", 0.30, 0.70)
}

/**
 * 比选条目：id 为印品标识，balance 为字面均衡度 0 至 1，hours 为耗工小时数。
 * 适用条件：条目在宿主侧校验后才进入排序合成。
 */
data class WeightItem(
    val id: String,
    val balance: Double,
    val hours: Double
)

/**
 * 贡献分解：均衡段占比与工时段占比，两段之和为 1。
 * 为什么单列占比：总分之外需要看清每条名次是靠匀整还是靠省工挣来的。
 */
data class Contribution(
    val balanceShare: Double,
    val timeShare: Double
)

/**
 * 排序条目：总分、两段原始贡献、段占比分解与名次。
 * rank 从 1 起计；score 越高越靠前。
 */
data class RankedEntry(
    val id: String,
    val score: Double,
    val balancePart: Double,
    val timePart: Double,
    val contribution: Contribution,
    val rank: Int
)

/**
 * 排序错误码：越界一律返回码，不抛异常。
 * 为什么条目级错误与列表级错误分开：调用方需要定位是整批不可用还是单条需退。
 */
enum class WeightErrorCode {
    ITEM_EMPTY,
    BALANCE_NAN,
    BALANCE_OUT_OF_RANGE,
    HOURS_NAN,
    HOURS_NEGATIVE,
    HOURS_OVERSIZE,
    TOPK_INVALID,
    ID_DUPLICATE
}

/** 结果密封：排序成功带名次表与方案，拒绝带错误码与说明；两态字段都不允许 null 逃逸。 */
sealed class WeightResult {

    /** 排序态：entries 已按总分降序、同票按 id 升序排定，topK 为实际取出名次。 */
    data class Ranked(
        val entries: List<RankedEntry>,
        val scheme: WeightScheme,
        val topK: Int
    ) : WeightResult()

    /** 拒绝态：code 供机器分流，message 供人工排障。 */
    data class Rejected(val code: WeightErrorCode, val message: String) : WeightResult()
}

/** 事件流注记：供宿主侧回溯本次比选的生命周期。 */
sealed class WeightEvent {

    /** 条目批次被送入宿主。 */
    data class BatchSet(val items: List<WeightItem>, val scheme: WeightScheme) : WeightEvent()

    /** 排序请求发出；与 BatchSet 分开记，区分重复比选与首次比选。 */
    object RankRequested : WeightEvent()

    /** 排序结果对外发出；result 为密封态，消费方按密封分支解包。 */
    data class ResultEmitted(val result: WeightResult) : WeightEvent()
}
