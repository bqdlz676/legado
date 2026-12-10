package io.legado.app.core.host.holdwaterweight

/**
 * 双权重方案。
 * 为什么权重写进枚举：方案切换是排序入口的一等选择，枚举自带权重与文案，
 * 新增方案只加一项，Host 不写 if-else 分支表。
 */
enum class WeightScheme(
    /** 盛水段权重：越大越看重盛水比。 */
    val waterWeight: Double,
    /** 省木段权重：越大越看重耗木节省。 */
    val woodWeight: Double,
    val label: String,
) {
    /** 均衡方案：盛水与省木各占一半，适合常规选桶。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 省木优先方案：压低盛水权重、抬高省木权重，适合木料紧张时排序。 */
    SAVE_WOOD(0.3, 0.7, "省木优先"),
}

/** 待排序桶条目：name 为桶名，capacityRatio 为盛水比（0..1），woodUse 为耗木量（越大越费木）。 */
data class BucketScoreItem(
    val name: String,
    val capacityRatio: Double,
    val woodUse: Double,
)

/**
 * 单桶排序结果。
 * waterScore/woodScore 为归一化后的两段得分；waterPartShare/woodPartShare 为
 * 两段在总分中的贡献占比，便于验收逐条分解“这一桶为什么排这个位置”。
 */
data class ScoredBucket(
    val name: String,
    val score: Double,
    val waterScore: Double,
    val woodScore: Double,
    val waterPartShare: Double,
    val woodPartShare: Double,
    val rank: Int,
)

/** 排序总结果：含全量得分条目、所用方案、截取的 TopK、错误码与说明。 */
data class WeightResult(
    val ranked: List<ScoredBucket>,
    val scheme: WeightScheme,
    val topK: Int,
    val errorCode: Int,
    val message: String,
)

/** 双权重错误码表，集中登记便于测试逐条对照。 */
object WeightCode {
    /** 排序成功。 */
    const val OK = 0

    /** 入参清单为空：返回空结果对象，不抛异常。 */
    const val ERR_EMPTY_LIST = 301

    /** 桶名为空：该条目仍保留但落提示码，避免排序键缺失导致并列混乱。预留，尚未接线：当前主源与测试均未使用本错误码。 */
    const val ERR_BLANK_NAME = 302
}
