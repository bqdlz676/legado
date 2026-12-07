package io.legado.app.core.host.bargeweight

// 一条驳船运力记录：id 为船号，cargo 为载重（吨），voyage 为航程（里）。
// 为什么拆成载重与航程两个量纲：漕运排序既要看得力多少，也要看跑远路的贡献，
// 单看任一量都会偏废；双权重在宿主层按方案合成总分。
data class BargeVessel(
    val id: String,
    val cargo: Double,
    val voyage: Double
)

// 两套可切权重：均衡方案载重航程各半，载重优先方案七成看载货、三成看航程。
// 权重和恒为 1：保证总分落在归一化后的 [0,1] 区间，不同方案之间可比高低。
enum class BargeWeightScheme(val wCargo: Double, val wVoyage: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    CARGO_FIRST(0.7, 0.3, "载重优先");

    companion object {
        // 按名称取方案：调用方传字符串配置时找不到就回退均衡方案，不抛异常。
        fun of(name: String?): BargeWeightScheme {
            return values().firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

// 单船评分分解：总分由载重贡献与航程贡献合成，norm 为 min-max 归一化后的无量纲值。
// 字段保留两项贡献，注记层可拆开画堆叠条，而不是只看到一个黑箱总分。
data class BargeScore(
    val vesselId: String,
    val rank: Int,
    val totalScore: Double,
    val cargoContrib: Double,
    val voyageContrib: Double,
    val cargoNorm: Double,
    val voyageNorm: Double
)

// 失败码枚举写死：空批次、脏值、负值各成一码，便于注记层分流。
// 为什么不用异常：排序链路在批量汇总里运行，一条脏船不应中断整批船队排序。
enum class BargeWeightError {
    E_EMPTY,        // 船队为空，没有可排序对象
    E_NAN,          // 载重或航程含 NaN
    E_NEGATIVE      // 载重或航程为负，运力没有物理意义
}

// 成功结果容器：scores 为全量排序结果，topK 为按方案截出的前列。
data class BargeWeightSuccess(
    val scheme: BargeWeightScheme,
    val scores: List<BargeScore>,
    val topK: List<BargeScore>
)

// 结果密封类：成功与失败穷尽分支，调用方用 when 匹配，杜绝 null 逃逸。
sealed class BargeWeightResult {
    data class Success(val value: BargeWeightSuccess) : BargeWeightResult()
    data class Failure(val code: BargeWeightError, val reason: String) : BargeWeightResult()
}
