package io.legado.app.core.host.joinerystep

/**
 * 榫接阶—分阶判定数据模型。
 * 口径：榫肩余量（工分）从粗到细逐级递减，五阶对应开料/刨光/开榫/拼装/上漆；
 * 四档边界值的归属规则写死在 Host，模型只承载判定结果与工序规格。
 */

/** 分阶输入：当前木料剩余榫肩余量。 */
data class JoineryStepInput(val margin: Double) {
    /** 余量是否有限（非 NaN、非无穷）；供 Host 第一道口筛。 */
    fun isFinite(): Boolean = margin.isFinite()
}

/** 五阶工序名表：下标即阶序，0 为最早工序，4 为最后工序。 */
object JoineryStepCatalog {
    const val STAGE_RAW = 0
    const val STAGE_PLANE = 1
    const val STAGE_TENON = 2
    const val STAGE_ASSEMBLE = 3
    const val STAGE_LACQUER = 4

    val names: List<String> = listOf("开料", "刨光", "开榫", "拼装", "上漆")

    /** 按阶序取名；越序返回未知，避免下标越界抛异常。 */
    fun nameOf(index: Int): String = if (index in names.indices) names[index] else "未知工序"
}

/**
 * 单阶工序规格：阶序、工序名、余量区间与完工要求备注。
 * 区间下闭上开，与 Host 落阶口径一致；备注说明该阶要达到的加工状态。
 */
data class JoineryStageSpec(
    val index: Int,
    val name: String,
    val lowerBound: Double,
    val upperBound: Double,
    val requirement: String
)

/**
 * 分阶结果。
 * 非法时 stageIndex=-1、errorCode 非零；边界归属说明固定写在 boundaryAttribution 字段。
 */
data class JoineryStepResult(
    val ok: Boolean,
    val errorCode: Int,
    val message: String,
    val stageIndex: Int,
    val stageName: String,
    val tierLabel: String,
    val margin: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val boundaryAttribution: String
) {
    companion object {
        /** 错误码 0：余量落阶成功。 */
        const val OK = 0
        /** 错误码 1：余量为 NaN 或无穷大。 */
        const val ERR_NON_FINITE = 1
        /** 错误码 2：余量非正（零或负值），榫肩已无余量可判。 */
        const val ERR_NON_POSITIVE = 2
        /** 错误码 3：余量超上限，属未开料的毛料口径。 */
        const val ERR_OVER_LIMIT = 3

        /** 越界结果统一构造：阶序置 -1，区间置 0.0。 */
        fun invalid(code: Int, message: String, margin: Double): JoineryStepResult =
            JoineryStepResult(
                ok = false,
                errorCode = code,
                message = message,
                stageIndex = -1,
                stageName = "未知工序",
                tierLabel = "越界",
                margin = margin,
                lowerBound = 0.0,
                upperBound = 0.0,
                boundaryAttribution = "不适用"
            )
    }
}

/** 分阶汇总口径：各阶落阶条数、平均余量与合法样本数。 */
data class JoineryStepSummary(
    val sampleCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgMargin: Double,
    val stageCounts: Map<Int, Int>,
    val errorCodeCounts: Map<Int, Int>
)
