package io.legado.app.core.host.paperfibreweight

/**
 * 纸样双权重排序模型：按吸墨量与纤维强度两套权重打分排序，输出 TopK 与贡献分解。
 * 权重方案在本层枚举写死，Host 只做归一化、打分与截断，不另造权重口径。
 */

/** 纸样：编号、吸墨需求、纤维强度；两项均按 0 到 100 的相对量纲录入。 */
data class PaperfibreSample(
    val sampleId: String,
    val inkDemand: Double,
    val fibreStrength: Double
)

/** 权重方案：两套可切换；inkWeight 与 fibreWeight 之和恒为 1，保证分数量纲一致。 */
enum class WeightScheme(val label: String, val inkWeight: Double, val fibreWeight: Double) {
    /** 均衡方案：吸墨与纤维各占一半，适合通用试笔纸样。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 重墨方案：吸墨占七成、纤维占三成，适合大字浓墨场景挑纸。 */
    INK_FIRST("重墨", 0.7, 0.3);

    /** 权重和校验：新增方案时必须凑成 1，否则分数口径会漂移。 */
    fun weightSum(): Double = inkWeight + fibreWeight
}

/** 归一化参考上界：两项指标都按 100 折算到 0..1，跨方案可比。 */
object PaperfibreRef {
    const val REF_CAP = 100.0
    const val MIN_VALUE = 0.0
    const val MAX_VALUE = 100.0

    /** 同分次排序键：编号字典序升序，保证同分时名次确定、可复现。 */
    const val TIE_BREAK_ASC = true

    /** 合格分数线：低于该分的纸样不进推荐榜，阈值供 Host 过滤取用。 */
    const val PASS_SCORE = 0.3
}

/** 单条排序条目：总分、墨量贡献、纤维贡献、墨量占比与名次；贡献分解保留到条目层。 */
data class RankedEntry(
    val sampleId: String,
    val score: Double,
    val inkPart: Double,
    val fibrePart: Double,
    val inkShare: Double,
    val rank: Int
) {
    /** 纤维占比：与墨量占比互补，直接由分量反推，避免上层再算一次除式。 */
    val fibreShare: Double
        get() = if (inkShare >= 1.0) 0.0 else 1.0 - inkShare
}

/** 排序结果：全量条目、TopK 条目、所用方案文案与错误码；空输入也返回确定对象。 */
data class PaperfibreRankResult(
    val entries: List<RankedEntry>,
    val topK: List<RankedEntry>,
    val schemeLabel: String,
    val errorCode: Int,
    val message: String
)

/** 错误码定标：0 正常；4 非有限；5 指标越界；6 纸样编号为空。 */
object PaperfibreCode {
    const val OK = 0
    const val ERR_NONFINITE = 4
    const val ERR_RANGE = 5
    const val ERR_EMPTY_ID = 6
}
