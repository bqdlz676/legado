package io.legado.app.core.host.shedform

/**
 * 仓廒形制测算模型：只承载数据结构、口径常量与粮种预设，不含计算行为。
 * 为什么这样拆：Host 负责校验与几何换算，Stats 负责跨样本汇总，
 * 三层分开后，每个数字都能被测试逐字段对照，口径不与平台逻辑混杂。
 * 适用条件：长、宽为仓内净尺寸（米），锥角为粮堆自然休止角（度）。
 */

/** 错误码：越界或非法入参一律经此返回，Host 层不抛异常、不改抛。 */
enum class FormErrorCode {
    OK, // 测算成功，measure 可取用
    EMPTY_LENGTH, // 长为 0 或缺失，无法成面
    EMPTY_WIDTH, // 宽为 0 或缺失，无法成面
    NEGATIVE_DIM, // 长或宽为负，几何上不成立
    BAD_ANGLE, // 锥角不在 (0, 90) 度开区间
    NOT_FINITE, // 出现 NaN 或无穷大，先于其他校验拦截
    OUT_OF_RANGE // 尺寸超过安全上限，避免乘法与正切发散
}

/** 粮种预设：不同粮粒容重不同，储量换算必须按粮种取对应容重。 */
enum class GrainType(val densityKgPerM3: Double) {
    WHEAT(750.0), // 小麦容重中值
    RICE(580.0), // 稻谷容重偏低
    MAIZE(720.0), // 玉米容重接近小麦
    SOYBEAN(720.0) // 大豆容重与玉米相近
}

/** 粮种默认容重：取小麦 750 千克每立方米；换粮种时由入参覆盖。 */
const val DEFAULT_DENSITY = 750.0

/** 留缝系数：粮粒间隙、扬尘与平仓余量，按 0.92 折算有效储量。 */
const val DEFAULT_SAFETY = 0.92

/** 尺寸安全上限（米）：超过即判 OUT_OF_RANGE，防止天文数字压垮后续换算。 */
const val MAX_DIMENSION = 1.0e6

/** 锥角安全上限（度）：逼近 90° 时正切发散，故在 90° 之外单独设限。 */
const val MAX_ANGLE = 89.999

/** 密度不确定性带宽：默认按容重上下浮动一成给出储量区间。 */
const val DEFAULT_DENSITY_SPREAD = 0.10

/** 输入：仓廒长、宽（米）与休止角（度），粮种、容重与留缝系数给默认值。 */
data class FormInput(
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val grainType: GrainType = GrainType.WHEAT,
    val bulkDensityKgPerM3: Double = Double.NaN,
    val safetyFactor: Double = DEFAULT_SAFETY
)

/** 测算结果：从底面积到有效储量的全链路字段，便于逐段复核与对账。 */
data class FormMeasure(
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val floorAreaM2: Double,
    val coneRadiusM: Double,
    val pileHeightM: Double,
    val columnVolumeM3: Double,
    val coneVolumeM3: Double,
    val totalVolumeM3: Double,
    val effectiveReserveKg: Double,
    val effectiveReserveTonnes: Double,
    val reservePerAreaKgM2: Double,
    val coneVolumeShare: Double,
    val densityKgPerM3: Double,
    val safetyFactor: Double
)

/** 两仓对比结果：容积、储量、面积差额与方向，供排序与调拨参考。 */
data class FormComparison(
    val leftLabel: String,
    val rightLabel: String,
    val areaDiffM2: Double,
    val volumeDiffM3: Double,
    val reserveDiffKg: Double,
    val leftReserveHigher: Boolean,
    val rightReserveHigher: Boolean,
    val tie: Boolean
)

/** 储量区间：按容重浮动带宽给出低高两头的有效储量估计。 */
data class FormDensityBand(
    val densityLowKgPerM3: Double,
    val densityHighKgPerM3: Double,
    val reserveLowKg: Double,
    val reserveHighKg: Double
)

/** 对外结果：错误码 + 文案 + 测算对象；非法时 measure 为 null，调用方先判码再取。 */
data class FormResult(
    val code: FormErrorCode,
    val message: String,
    val measure: FormMeasure?
)
