package io.legado.app.core.host.wickweight

/**
 * 两套权重方案：照度优先与损耗优先，权重比写死，可在 Host 入口切换。
 * 为什么权重做成枚举而不是入参双浮点：方案口径要可回源对账，外部乱传浮点会造出第三套不可追溯的权重。
 */
enum class WeightScheme(
    val illumWeight: Double,
    val lossWeight: Double,
    val label: String
) {
    /** 照度优先：七成看照度，三成压损耗，适合要亮度的主灯位。 */
    ILLUM_FIRST(0.7, 0.3, "照度优先"),

    /** 损耗优先：三成看照度，七成压损耗，适合要省电的辅助灯位。 */
    LOSS_FIRST(0.3, 0.7, "损耗优先");

    companion object {
        /** 按标签找方案；找不到回落到照度优先，保证调用方永远拿到确定方案。 */
        fun fromLabel(label: String): WeightScheme =
            entries.firstOrNull { it.label == label } ?: ILLUM_FIRST
    }
}

/** 排序输入载体：Host 入参用裸数据，不对外暴露内部排序条目类型。 */
data class WickWeightInput(
    val lampId: String,
    val illum: Double,
    val loss: Double
) {

    /** 单条输入是否可参与排序：非负且有限，供入口逐条预检。 */
    val isValidInput: Boolean
        get() = illum.isFinite() && loss.isFinite() && illum >= 0.0 && loss >= 0.0
}

/** 单个灯位排序条目：原始照度/损耗 + 归一化贡献分解 + 综合分与名次。 */
data class WickWeightItem(
    val lampId: String,
    val illum: Double,
    val loss: Double,
    val illumPart: Double,
    val lossPart: Double,
    val score: Double,
    val rank: Int
) {

    /** 贡献分解之和：综合分应等于两项按方案权重加权后的结果，供测试回源核对。 */
    fun weightedScore(illumWeight: Double, lossWeight: Double): Double =
        illumWeight * illumPart + lossWeight * lossPart

    /** 是否榜首：名次为 1，供高亮首选灯位复用。 */
    val isTopRank: Boolean
        get() = rank == 1

    /** 照度贡献是否占优：照度部分不低于损耗收益，供权重来源提示复用。 */
    val illumDominant: Boolean
        get() = illumPart >= lossPart
}

/** 排序结果：全量条目 + TopK 切片 + 所用方案 + 错误码。 */
data class WickWeightResult(
    val items: List<WickWeightItem>,
    val topK: List<WickWeightItem>,
    val scheme: WeightScheme,
    val errorCode: Int,
    val errorMessage: String
) {

    /** 成功判读：errorCode 为 0 才算合法排序结果。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 榜首条目；空结果返回 null 由调用方判空，不内部抛异常。 */
    val firstOrNull: WickWeightItem?
        get() = topK.firstOrNull()

    /** TopK 灯位 id 列表：供上层直接渲染首选清单，不暴露条目内部结构。 */
    val topLampIds: List<String>
        get() = topK.map { it.lampId }

    /** 全量条目数：与 items.size 同源，供统计对照。 */
    val itemCount: Int
        get() = items.size

    /** 合法可排序条目数：非法快照为 0，供空态对照断言。 */
    val validItemCount: Int
        get() = if (isValid) items.size else 0

    /** 损耗视角榜首：按损耗收益取首条，供双视角对照展示，不改主排序。 */
    val bestByLoss: WickWeightItem?
        get() = items.maxByOrNull { it.lossPart }

    companion object {
        /** 照度或损耗含 NaN/Inf，归一化区间会被污染。 */
        const val ERR_NAN = 1

        /** 照度/损耗为负，物理口径不允许。 */
        const val ERR_NEGATIVE = 2

        /** 灯位列表为空，无对象可排序。 */
        const val ERR_EMPTY = 3

        /** 非法快照工厂：条目与 TopK 均为空表，方案原样保留供统计归类。 */
        fun invalid(scheme: WeightScheme, code: Int, message: String): WickWeightResult =
            WickWeightResult(
                items = emptyList(),
                topK = emptyList(),
                scheme = scheme,
                errorCode = code,
                errorMessage = message
            )
    }
}
