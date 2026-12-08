package io.legado.app.core.host.fireroaststep

/**
 * 火候分阶（fireroaststep）数据模型。
 * 把焙茶全程切成摊青、杀青、初焙、复焙、足干五阶，按炉温落阶。
 * 只做工艺注记，不与出汤、茶马包交叉引用。
 */

/**
 * 五阶工艺枚举。
 * @param code 阶序，0 起步，4 收尾足干
 * @param label 工序名
 * @param suggestedMinutes 该阶参考时长(分钟)，仅作排产注记，不强制节奏
 * @param bandText 温度区间描述，供台账展示
 */
enum class FireroaststepStage(
    val code: Int,
    val label: String,
    val suggestedMinutes: Int,
    val bandText: String
) {
    SPREAD(0, "摊青", 120, "≤30℃"),
    FIX(1, "杀青", 8, "30–80℃"),
    FIRST_ROAST(2, "初焙", 25, "80–120℃"),
    SECOND_ROAST(3, "复焙", 20, "120–150℃"),
    DRY(4, "足干", 15, ">150℃");

    companion object {
        /** 按 code 反查枚举；查不到返回 null，由调用方按非法阶处理。 */
        fun byCode(code: Int): FireroaststepStage? = values().firstOrNull { it.code == code }
    }
}

/**
 * 落阶判定结果。
 * stageCode 为 -1 表示判定失败；matchedBoundary 记录所贴近的边界温度，
 * 用于复盘边界归属是否与工艺预期一致。
 *
 * @param suggestedMinutes 该阶参考时长
 * @param gapToNextC 距下一阶上沿边界的温差(℃)；足干阶记到最后一道边界
 */
data class FireroaststepResult(
    val temperatureC: Double,
    val stageCode: Int,
    val stageLabel: String,
    val matchedBoundary: Double,
    val suggestedMinutes: Int,
    val gapToNextC: Double,
    val errorCode: Int,
    val message: String
)

/** 一批落阶记录的汇总：分阶计数、各阶均温、边界命中次数、参考时长合计。 */
data class FireroaststepStatsSummary(
    val total: Int,
    val errorCount: Int,
    val stageCounts: Map<Int, Int>,
    val stageAvgTemp: Map<Int, Double>,
    val boundaryHitCount: Int,
    val totalSuggestedMinutes: Int,
    val coldCount: Int,
    val hotCount: Int
)

/** 火候分阶常量与边界口径。 */
object FireroaststepConst {
    // 四档温度边界(℃)：摊青/杀青、杀青/初焙、初焙/复焙、复焙/足干之间各一道。
    const val BOUNDARY_SPREAD_FIX = 30.0
    const val BOUNDARY_FIX_FIRST = 80.0
    const val BOUNDARY_FIRST_SECOND = 120.0
    const val BOUNDARY_SECOND_DRY = 150.0

    // 合法温度下限：低于绝对零度无物理意义，判非法输入。
    const val TEMP_MIN_C = -273.15

    // 冷阶 / 热阶划分参考：≤80℃ 记冷段，>120℃ 记热段，中间为转换段。
    const val COLD_LIMIT_C = 80.0
    const val HOT_LIMIT_C = 120.0

    // 错误码：0 正常；1 含非有限数；2 温度越界。
    const val OK = 0
    const val ERR_NOT_FINITE = 1
    const val ERR_TEMP_OUT = 2

    // 失败时使用的占位阶码，避免与真实阶序 0..4 混淆。
    const val STAGE_INVALID = -1
}
