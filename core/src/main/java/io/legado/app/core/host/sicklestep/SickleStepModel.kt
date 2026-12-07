package io.legado.app.core.host.sicklestep

/**
 * 耕作强度五阶模型：强度指数 intensity 取 0–100，落为浅耙 / 中耕 / 深翻 / 重犁 / 破土。
 * 阶边界与等值归属在此写死，全仓共用同一口径，避免各处自行切档。
 */

/** 落阶错误码：0 为落阶成功；非 0 表示指数失实，不参与阶内统计。 */
object SickleStepError {

    /** 指数合法，已落入五阶之一。 */
    const val OK = 0

    /** 指数非有限值（NaN / 无穷）。 */
    const val ERR_NAN = 1

    /** 指数小于 0，耕作强度不可为负。 */
    const val ERR_LOW = 2

    /** 指数大于 100，超出强度量程上限。 */
    const val ERR_HIGH = 3
}

/**
 * 耕作五阶枚举。区间约定为左闭右开：[lower, upper)；
 * 唯破土上端 100 闭区间——100 整归破土，不向阶外落空。
 * 等值归属写死：20 归中耕、40 归深翻、60 归重犁、80 归破土。
 */
enum class SickleStepLevel(
    val stepIndex: Int,
    val label: String,
    val lower: Double,
    val upper: Double,
    val effort: Double
) {

    /** 一阶：浅耙，0 ≤ x < 20，表土疏理，畜力付出最低。 */
    SHALLOW_RAKE(0, "浅耙", 0.0, 20.0, 1.0),

    /** 二阶：中耕，20 ≤ x < 40，表土破板结。 */
    MID_HOE(1, "中耕", 20.0, 40.0, 1.4),

    /** 三阶：深翻，40 ≤ x < 60，翻松耕作层。 */
    DEEP_TURN(2, "深翻", 40.0, 60.0, 1.9),

    /** 四阶：重犁，60 ≤ x < 80，深耕重压。 */
    HEAVY_PLOW(3, "重犁", 60.0, 80.0, 2.5),

    /** 五阶：破土，80 ≤ x ≤ 100，硬土开荒，上端闭区间，付出最高。 */
    BREAK_SOIL(4, "破土", 80.0, 100.0, 3.2);

    /** 该阶是否接纳给定指数；破土单独闭上端。 */
    fun accepts(intensity: Double): Boolean {
        return if (this == BREAK_SOIL) {
            intensity >= lower && intensity <= upper
        } else {
            intensity >= lower && intensity < upper
        }
    }
}

/** 落阶结果：阶别、原始指数、阶名注记与错误码。 */
data class SickleStepResult(
    val level: SickleStepLevel?,
    val intensity: Double,
    val label: String,
    val errorCode: Int
) {

    /** 是否落阶成功。 */
    fun isOk(): Boolean = errorCode == SickleStepError.OK
}

/** 一批落阶记录的汇总口径。 */
data class SickleStepSummary(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val meanIntensity: Double,
    val countsByLevel: Map<SickleStepLevel, Int>,
    val strongestLevel: SickleStepLevel?
)

/** 阶界常量：与枚举区间一一对应，供边界判定与刻度绘制复用。 */
object SickleStepBoundary {

    /** 量程下限。 */
    const val MIN = 0.0

    /** 量程上限。 */
    const val MAX = 100.0

    /** 浅耙 / 中耕界。 */
    const val B1 = 20.0

    /** 中耕 / 深翻界。 */
    const val B2 = 40.0

    /** 深翻 / 重犁界。 */
    const val B3 = 60.0

    /** 重犁 / 破土界。 */
    const val B4 = 80.0
}

/** 阶别劳力注记：阶别、付出系数与一句农事提示。 */
data class SickleStepEffort(
    val level: SickleStepLevel,
    val effort: Double,
    val hint: String
)
