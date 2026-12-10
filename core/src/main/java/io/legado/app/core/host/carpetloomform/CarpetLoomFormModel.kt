package io.legado.app.core.host.carpetloomform

/**
 * carpetloomform 包：毯机形制换算。
 * 输入机幅宽、绒高、经线密度，推算单幅产量、用线量与铺设面积。
 * 本包只做纯函数计算，不触碰平台 API；越界输入一律返回错误码，不抛异常，
 * 错误结果里的指标给确定兜底常量，不保留 NaN 或无穷大。
 */

/**
 * 形制输入。
 * widthM：机幅宽，单位米，指织机可织的横向有效幅面。
 * pileHeightMm：绒高，单位毫米，决定绒头纱长度与绒面厚实度。
 * warpDensityPerM：经线密度，单位根/米，即每米幅宽内排列的经纱根数。
 * 三项都必须是有限实数；合法取值范围见 [CarpetLoomFormHost] 的校验常量。
 */
data class CarpetLoomFormInput(
    val widthM: Double,
    val pileHeightMm: Double,
    val warpDensityPerM: Double
)

/**
 * 形制换算结果。
 * yieldSqm：单幅产量，平方米，一幅按标准匹长织出的毯面面积。
 * warpCount：整幅经纱总根数，根/米密度乘幅宽得到。
 * yarnWarpLengthM：经纱总长度，米，全部经纱贯穿匹长后的累计长度。
 * pileYarnLengthM：绒头纱长度，米，绒簇双股折算后的绒面用线长度。
 * yarnTotalLengthM：用线总长，米，经纱与绒头纱长度之和。
 * yarnWeightG：用线总重，克，总长按平均线密度折算后的耗线重量。
 * yarnPerSqmG：单位面积用线克重，克/平米，便于不同幅宽之间横向比较用料。
 * coverageAreaSqm：可铺设面积，平方米，产量扣除绒边与裁损耗后的净可用面积。
 * warpDensityPerCm：经密的厘米口径，根/厘米，供界面按厘米刻度展示。
 * errorCode：0 表示有效；其余取值见 [CarpetLoomFormCode]。
 */
data class CarpetLoomFormResult(
    val yieldSqm: Double,
    val warpCount: Double,
    val yarnWarpLengthM: Double,
    val pileYarnLengthM: Double,
    val yarnTotalLengthM: Double,
    val yarnWeightG: Double,
    val yarnPerSqmG: Double,
    val coverageAreaSqm: Double,
    val warpDensityPerCm: Double,
    val errorCode: Int
)

/**
 * 批量汇总结果：把多条形制样本聚合成均值、总量与极值，供渲染层一次性取用。
 * validCount / errorCount：有效与越界条数，错误条不计入均值与极值。
 * validRatio：有效占比，0..1，便于上游判断这批采样的可信度。
 */
data class CarpetLoomFormBatch(
    val sampleCount: Int,
    val validCount: Int,
    val errorCount: Int,
    val meanYieldSqm: Double,
    val totalYieldSqm: Double,
    val totalYarnWeightG: Double,
    val meanYarnPerSqmG: Double,
    val meanWarpCount: Double,
    val meanTotalLengthM: Double,
    val meanPileYarnLengthM: Double,
    val warpShareRatio: Double,
    val meanCoverageAreaSqm: Double,
    val maxYieldSqm: Double,
    val minYieldSqm: Double,
    val maxYarnWeightG: Double,
    val minYarnWeightG: Double,
    val validRatio: Double
)

/** 错误码常量集中在此，Host 与测试按同一口径判定，避免魔法数字散落各处。 */
object CarpetLoomFormCode {
    /** 有效。 */
    const val OK = 0
    /** 任一输入为 NaN，无法参与四则运算。 */
    const val ERR_NAN = 1
    /** 任一输入为负值，毯机尺寸不可能为负。 */
    const val ERR_NEGATIVE = 2
    /** 幅宽或经密为零，幅面不成立，经纱根数也会退化为零。 */
    const val ERR_ZERO = 3
    /** 量级超出可织范围，视为采样失真。 */
    const val ERR_OUT_OF_RANGE = 4
}

/**
 * 工艺常量集中存放，便于后续按机型调参。
 * 数值口径写死在 Model 层，Host 与 Stats 共用同一套基准，避免各处自造系数。
 */
object CarpetLoomFormSpec {
    /** 标准匹长：一幅毯固定织 3.0 米，同口径比价时幅长不随幅宽变化。 */
    const val PIECE_LENGTH_M = 3.0

    /** 纱线平均线密度：2.5 克/米，经纱与绒头纱统一按此折算用线重量。 */
    const val YARN_LINEAR_WEIGHT_G_PER_M = 2.5

    /** 绒头纱系数：每簇绒头按双股计，折算绒头纱长度时乘以 2。 */
    const val PILE_LOOP_FACTOR = 2.0

    /** 有效利用率：扣除绒边、裁损耗后净铺面积为产量的 0.92。 */
    const val USABLE_RATIO = 0.92

    /** 幅宽上限：米，超过视为机型不成立。 */
    const val MAX_WIDTH_M = 10.0

    /** 绒高上限：毫米，超过视为绒簇无法固结。 */
    const val MAX_PILE_HEIGHT_MM = 50.0

    /** 经密上限：根/米，超过视为纱线无法排布。 */
    const val MAX_DENSITY_PER_M = 2000.0

    /** 米到厘米换算系数：经密厘米口径 = 根/米 ÷ 100。 */
    const val CM_PER_M = 100.0

    /** 错误兜底产量：平方米，越界时给确定常量而非 NaN。 */
    const val FALLBACK_YIELD = 0.0

    /** 错误兜底线长：米。 */
    const val FALLBACK_LENGTH = 0.0

    /** 错误兜底线重：克。 */
    const val FALLBACK_WEIGHT = 0.0

    /** 错误兜底铺设面积：平方米。 */
    const val FALLBACK_COVERAGE = 0.0

    /** 错误兜底根数：根。 */
    const val FALLBACK_COUNT = 0.0

    /** 错误兜底单位面积克重：克/平米。 */
    const val FALLBACK_PER_SQM = 0.0
}
