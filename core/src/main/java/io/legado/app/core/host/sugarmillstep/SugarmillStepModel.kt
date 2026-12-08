package io.legado.app.core.host.sugarmillstep

/**
 * 熬煮分阶模型：按锤度（Brix）把糖膏判入五道熬煮阶之一。
 *
 * 为什么按阶建模：古法熬糖看泡相与挂线，火候分段记档，
 * 每阶对应一套搅勺火候与加料时机，判阶结果要可被工序直接引用。
 * 适用条件：只承载锤度与落阶结论，判定动作在 Host 内完成。
 */
data class SugarmillStepModel(
    val brix: Double,
    val stageCode: Int,
    val stageName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val note: String,
    val errorCode: Int,
    val errorMsg: String
) {

    /** 落阶是否有效：错误码为零且阶号在 1–5 之间。 */
    val isValid: Boolean
        get() = errorCode == CODE_OK && stageCode in STAGE_CLEAR..STAGE_READY

    companion object {
        /** 一阶·清汁：加热去泡前的薄汁段。 */
        const val STAGE_CLEAR = 1

        /** 二阶·开泡：大泡涌起，汁面开始翻滚。 */
        const val STAGE_FOAM = 2

        /** 三阶·密泡：泡转细密，汁渐浓稠。 */
        const val STAGE_DENSE = 3

        /** 四阶·砂粒：起砂返砂，膏面现砂粒感。 */
        const val STAGE_GRAIN = 4

        /** 五阶·起锅：挂线成糖，准备起锅。 */
        const val STAGE_READY = 5

        /** 有效码：错误码为零表示落阶有效。 */
        const val CODE_OK = 0

        /** 锤度非有限：NaN 或无穷，无法判阶。 */
        const val CODE_NON_FINITE = 201

        /** 锤度为负：物理上不存在负糖度。 */
        const val CODE_NEGATIVE = 202

        /** 锤度超 100：Brix 以纯水为零、纯糖为一百，超出即口径崩坏。 */
        const val CODE_OVER_LIMIT = 203

        /** 边界一：清汁 / 开泡分界。 */
        const val BOUND_ONE = 16.0

        /** 边界二：开泡 / 密泡分界。 */
        const val BOUND_TWO = 24.0

        /** 边界三：密泡 / 砂粒分界。 */
        const val BOUND_THREE = 32.0

        /** 边界四：砂粒 / 起锅分界。 */
        const val BOUND_FOUR = 62.0

        /** 锤度上限：Brix 以纯水为零、纯糖为一百，超出即口径崩坏。 */
        const val SUGAR_MAX = 100.0

        /** 非法锤度兜底模型：阶号归零，结论字段写错误注记，返回对象永不 null。 */
        fun invalid(errorCode: Int, errorMsg: String, brix: Double): SugarmillStepModel =
            SugarmillStepModel(
                brix = brix,
                stageCode = 0,
                stageName = "未定阶",
                lowerBound = 0.0,
                upperBound = 0.0,
                note = "",
                errorCode = errorCode,
                errorMsg = errorMsg
            )
    }
}
