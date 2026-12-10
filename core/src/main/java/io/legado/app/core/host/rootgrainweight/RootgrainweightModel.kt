package io.legado.app.core.host.rootgrainweight

/**
 * 根雕件排序输入：雕面面积与投入工时。
 * 为什么两件都留原始值：排序看归一化后的得分，贡献分解还要回原始量对账，
 * 归一化结果不覆盖原值。
 */
data class RootgrainweightPiece(
    val id: String,
    val areaMm2: Double,
    val workHours: Double
)

/**
 * 两套权重方案。面积与工时各占一档权重，权重和为 1；
 * 均衡档供常规排单，面积优先档供挑大料主件。
 */
enum class RootgrainweightScheme(
    val label: String,
    val areaWeight: Double,
    val hourWeight: Double
) {
    BALANCED("均衡", 0.5, 0.5),
    AREA_FIRST("面积优先", 0.7, 0.3);

    /** 权重和自检：新增方案时必须保证两档相加为 1，否则得分口径漂移。 */
    fun weightSum(): Double = areaWeight + hourWeight
}

/**
 * 得分档位：按总分把件分成主件、辅件、配件。
 * 阈值取三分位附近；档位只用于排单分组，不改变原始得分。
 */
enum class RootgrainweightBand(val label: String, val minScore: Double) {
    A("主件", 0.66),
    B("辅件", 0.33),
    C("配件", 0.0)
}

/**
 * 单件排序结果：归一化分、总分、两段贡献占比、所属档位。
 * 占比是该件总分里面积段与工时段各撑了多少，方便看出排前是靠料大还是靠工深。
 */
data class RootgrainweightRank(
    val id: String,
    val rank: Int,
    val score: Double,
    val normArea: Double,
    val normHours: Double,
    val areaShare: Double,
    val hourShare: Double,
    val areaMm2: Double,
    val workHours: Double,
    val band: String = "",
    val areaPercentile: Double = 0.0,
    val hourPercentile: Double = 0.0
)

/** 批次均衡度：面积与工时两维离散程度对比，供判断这批料是料差大还是工差大。 */
data class RootgrainweightBalance(
    val areaSpread: Double,
    val hourSpread: Double,
    val areaDominated: Boolean
)

/** 批次排序报告；code 非零时 ranks 为空，调用方按码渲染空态。 */
data class RootgrainweightReport(
    val code: Int,
    val scheme: RootgrainweightScheme,
    val total: Int,
    val ranks: List<RootgrainweightRank>
)

/** 错误码：4001 批次空，4002 单件字段非法。 */
object RootgrainweightCode {
    const val OK = 0
    const val ERR_EMPTY = 4001
    const val ERR_PIECE = 4002
}

/** 归一化工具：min-max 压到 0..1；区间为零时全取中位 0.5，不做除零。 */
internal object RootgrainweightNormalizer {

    fun minMax(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: return emptyList()
        val max = values.maxOrNull() ?: return emptyList()
        val range = max - min
        if (range <= 0.0) return values.map { 0.5 }
        return values.map { (it - min) / range }
    }

    /**
     * 百分位位置：值在序列里低于多少比例的件，0..1。
     * 空序列返回 0；并列值取同一百分位，不强行拉开名次。
     */
    fun percentile(value: Double, values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val below = values.count { it < value }
        return below.toDouble() / values.size
    }
}
