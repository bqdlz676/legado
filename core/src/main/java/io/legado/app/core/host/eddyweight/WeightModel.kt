package io.legado.app.core.host.eddyweight

/**
 * 参评河段：流量 flow（m³/s）与流域面积 basinArea（km²）。
 *
 * 为什么两个量一起进模型：河段重要度不能只看流量——支流面积大但来水小、
 * 干流面积小但流量集中，单一口径都会失真；双权重让两套依据同时参与排序。
 */
data class Reach(
    val id: String,
    val flow: Double,
    val basinArea: Double
)

/**
 * 权重方案：两套单权口径加一套平衡口径，可切换。
 *
 * FLOW_FIRST 流量优先、AREA_FIRST 面积优先，对应两套可切的单权重；
 * BLEND 为各半平衡口径。权重写死在枚举里，调整配比只需改本表，
 * 不在调用方散落魔法数。
 */
enum class WeightScheme(
    val label: String,
    val flowWeight: Double,
    val areaWeight: Double
) {
    FLOW_FIRST("流量优先", 0.7, 0.3),
    AREA_FIRST("面积优先", 0.3, 0.7),
    BLEND("双权平衡", 0.5, 0.5);

    /** 一句话说明本方案的偏向，供报告留痕，避免事后看不出口径 */
    fun description(): String {
        return when (this) {
            FLOW_FIRST -> "以流量为主、流域面积为辅"
            AREA_FIRST -> "以流域面积为主、流量为辅"
            BLEND -> "流量与流域面积各占一半"
        }
    }
}

/** 河段被剔除的具体原因，逐条记录便于复核，而不是只给一个“非法” */
enum class InvalidReason {
    BLANK_ID,
    NEGATIVE_FLOW,
    NON_FINITE_FLOW,
    NEGATIVE_AREA,
    NON_FINITE_AREA
}

/** 一条无效河段及其原因 */
data class InvalidReach(val id: String, val reason: InvalidReason)

/**
 * 排序后的单条河段结论。
 *
 * normFlow / normArea 是按本组最大值归一到 [0,1] 的原始量；
 * flowContrib / areaContrib 是归一化后按权重展开的贡献分量；
 * flowShare / areaShare 是分量在总分中的占比，总分零时份额记 0，
 * 避免除零。rank 从 1 开始。
 */
data class WeightedReach(
    val id: String,
    val rank: Int,
    val score: Double,
    val normFlow: Double,
    val normArea: Double,
    val flowContrib: Double,
    val areaContrib: Double,
    val flowShare: Double,
    val areaShare: Double
)

/**
 * 河段重要度报告：全量排序、TopK 与无效入参清单。
 *
 * 约定：errorCode=0 成功；无效河段剔除到 invalidReaches，不参与排序；
 * 报告字段恒有确定值，空输入返回空表而非 null。
 */
data class WeightReport(
    val errorCode: Int,
    val errorMessage: String,
    val scheme: WeightScheme,
    val validCount: Int,
    val invalidCount: Int,
    val ranked: List<WeightedReach>,
    val topK: List<WeightedReach>,
    val maxFlow: Double,
    val maxArea: Double,
    val invalidIds: List<String>,
    val invalidReaches: List<InvalidReach>
) {
    companion object {
        const val OK = 0
        /** 入参列表本身为空：不算错误，返回空表，错误码仍为 OK */
        const val ERR_ALL_INVALID = 2
    }
}
