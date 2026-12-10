package io.legado.app.core.host.reliefdepthweight

/**
 * 双权重排序包（reliefdepthweight）数据模型。
 *
 * 口径：按剔料量与工时双权重给雕件打分排序，输出 TopK 与逐条贡献分解
 * （剔料段占比、工时段占比）；两套权重方案可切——均衡 / 剔料优先。
 */

// 错误码：批量入参非法回 Invalid，不抛异常。
const val RELIEFDEPTH_WEIGHT_OK = 0
const val RELIEFDEPTH_WEIGHT_ERR_NAN = 1
const val RELIEFDEPTH_WEIGHT_ERR_NEGATIVE = 2
const val RELIEFDEPTH_WEIGHT_ERR_BLANK_ID = 3
const val RELIEFDEPTH_WEIGHT_ERR_INFINITE = 4

/** 空列表兜底时的 TopK 默认值：取全部，不截断。 */
const val WEIGHT_DEFAULT_TOP_K = Int.MAX_VALUE

/** 单件雕件：编号、剔料量（cm³）、工时（小时）。 */
data class ReliefdepthWeightPiece(
    val id: String,
    val carvingVolume: Double,
    val laborHours: Double
)

/**
 * 权重方案：剔料权重 + 工时权重，两套权重和为 1。
 * BALANCED 两维各半；VOLUME_FIRST 剔料占七成、工时占三成，
 * 用于优先保剔料量的排产口径。
 */
enum class ReliefdepthWeightScheme(
    val label: String,
    val volumeWeight: Double,
    val laborWeight: Double
) {
    /** 均衡：剔料与工时等权。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 剔料优先：剔料权重高于工时。 */
    VOLUME_FIRST("剔料优先", 0.7, 0.3);

    companion object {
        /** 按名称反查方案；未命中返回 null，供外部配置回填。 */
        fun byLabel(label: String): ReliefdepthWeightScheme? =
            values().firstOrNull { it.label == label }
    }
}

/**
 * 打分结果：总分、剔料段得分、工时段得分，以及两段在总分中的占比。
 * 占比在总分为 0 时记 0，避免除零。
 */
data class ReliefdepthWeightScore(
    val pieceId: String,
    val totalScore: Double,
    val volumePart: Double,
    val laborPart: Double,
    val volumeShare: Double,
    val laborShare: Double
)

/**
 * 归一化极值记录：保留剔料量与工时两维的最小/最大值。
 * 当某一维 max==min 时区分度为零，Host 取中性值 0.5；
 * 该记录供界面解释"为何某件在该维不占优"。
 */
data class ReliefdepthWeightNormalization(
    val volumeMin: Double,
    val volumeMax: Double,
    val laborMin: Double,
    val laborMax: Double
)

/** 状态密封体：Ranked 为排序完成；Invalid 为批量入参非法。 */
sealed class ReliefdepthWeightState {

    /** 排序完成态：全量打分明细 + TopK 明细 + 所用方案。 */
    data class Ranked(
        val scores: List<ReliefdepthWeightScore>,
        val topK: List<ReliefdepthWeightScore>,
        val scheme: ReliefdepthWeightScheme
    ) : ReliefdepthWeightState()

    /** 非法批量态：错误码 + 中文原因。 */
    data class Invalid(val errorCode: Int, val reason: String) : ReliefdepthWeightState()
}

/** 事件：按方案与 TopK 排序 / 复位。 */
sealed class ReliefdepthWeightEvent {

    /** 提交一批雕件，按指定方案打分并截取 TopK。 */
    data class Rank(
        val pieces: List<ReliefdepthWeightPiece>,
        val scheme: ReliefdepthWeightScheme,
        val topK: Int
    ) : ReliefdepthWeightEvent()

    /** 清空最近排序结果。 */
    data object Reset : ReliefdepthWeightEvent()
}
