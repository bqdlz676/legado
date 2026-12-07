package io.legado.app.core.host.carpetloomform

import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_NAN
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_NEGATIVE
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_OK
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_OUT_OF_RANGE
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_ZERO
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.CM_PER_M
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_COUNT
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_COVERAGE
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_LENGTH
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_PER_SQM
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_WEIGHT
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.FALLBACK_YIELD
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.MAX_DENSITY_PER_M
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.MAX_PILE_HEIGHT_MM
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.MAX_WIDTH_M
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.PIECE_LENGTH_M
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.PILE_LOOP_FACTOR
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.USABLE_RATIO
import io.legado.app.core.host.carpetloomform.CarpetLoomFormSpec.YARN_LINEAR_WEIGHT_G_PER_M

/**
 * Host：对单条形制样本做换算。
 * 设计取向：先校验再计算；任何越界都返回带错误码的确定结果，调用方无需 try/catch，
 * 也不会拿到 NaN。校验顺序写死，便于测试逐条对照错误码。
 */
class CarpetLoomFormHost {

    /**
     * 入口：分析一条形制输入。
     * errorCode 非 0 时，产量、线长、线重、面积均给兜底常量，不保留非法值。
     */
    fun analyze(input: CarpetLoomFormInput): CarpetLoomFormResult {
        val code = validate(input)
        if (code != ERR_OK) {
            return fallback(code)
        }
        return compute(input)
    }

    /**
     * 校验顺序写死：先 NaN，再负值，再零值，最后量级越界。
     * 先判 NaN 是因为 NaN 参与比较恒为 false，必须最先排除，否则负值/零值判断会被绕过。
     */
    private fun validate(input: CarpetLoomFormInput): Int {
        if (input.widthM.isNaN() || input.pileHeightMm.isNaN() ||
            input.warpDensityPerM.isNaN()
        ) {
            return ERR_NAN
        }
        if (input.widthM < 0.0 || input.pileHeightMm < 0.0 ||
            input.warpDensityPerM < 0.0
        ) {
            return ERR_NEGATIVE
        }
        if (input.widthM == 0.0 || input.warpDensityPerM == 0.0) {
            return ERR_ZERO
        }
        if (input.widthM > MAX_WIDTH_M || input.pileHeightMm > MAX_PILE_HEIGHT_MM ||
            input.warpDensityPerM > MAX_DENSITY_PER_M
        ) {
            return ERR_OUT_OF_RANGE
        }
        return ERR_OK
    }

    /**
     * 有效样本的换算主流程。
     * 各步以乘加为主；唯一的除法（单位面积克重）在产量大于零的前提下进行，
     * 零产量已在校验阶段拦截，因此这里不存在除零风险。
     */
    private fun compute(input: CarpetLoomFormInput): CarpetLoomFormResult {
        // 单幅产量：幅宽乘以固定匹长。匹长固定是为了让不同幅宽的毯可同口径比较。
        val yieldSqm = input.widthM * PIECE_LENGTH_M

        // 经纱根数：经密（根/米）乘以幅宽（米），得到整幅经纱总根数。
        val warpCount = countWarp(input.widthM, input.warpDensityPerM)

        // 经纱总长：每根经纱贯穿一个匹长，根数乘匹长即经纱累计长度。
        val warpLengthM = warpLength(warpCount)

        // 绒头纱长度：绒簇按双股计，簇数取幅面经密口径，绒高只影响厚实度不进线长公式，
        // 这样线长随密度与幅宽线性增长，口径稳定可复算。
        val pileYarnLengthM = pileYarnLength(yieldSqm, input.warpDensityPerM)

        // 用线总长与总重：经纱加绒头纱，乘以单位长度线重（克/米）。
        val totalLengthM = warpLengthM + pileYarnLengthM
        val yarnWeightG = totalLengthM * YARN_LINEAR_WEIGHT_G_PER_M

        // 单位面积用线克重：总重除以产量，供不同幅宽横向比较用料厚薄。
        val yarnPerSqmG = yarnWeightG / yieldSqm

        // 铺设净面积：产量乘以有效利用率，扣除绒边与裁切损耗。
        val coverageAreaSqm = yieldSqm * USABLE_RATIO

        // 经密厘米口径：根/米除以 100，供界面按厘米刻度展示。
        val densityPerCm = input.warpDensityPerM / CM_PER_M

        return CarpetLoomFormResult(
            yieldSqm = yieldSqm,
            warpCount = warpCount,
            yarnWarpLengthM = warpLengthM,
            pileYarnLengthM = pileYarnLengthM,
            yarnTotalLengthM = totalLengthM,
            yarnWeightG = yarnWeightG,
            yarnPerSqmG = yarnPerSqmG,
            coverageAreaSqm = coverageAreaSqm,
            warpDensityPerCm = densityPerCm,
            errorCode = ERR_OK
        )
    }

    /** 经纱根数：幅宽乘经密；抽出为独立函数便于测试与后续按机型替换口径。 */
    private fun countWarp(widthM: Double, densityPerM: Double): Double {
        return widthM * densityPerM
    }

    /** 经纱长度：根数乘匹长；每根经纱贯穿整个匹长。 */
    private fun warpLength(warpCount: Double): Double {
        return warpCount * PIECE_LENGTH_M
    }

    /** 绒头纱长度：幅面面积乘经密再乘双股系数；绒高不进入线长，只决定绒面饱满度。 */
    private fun pileYarnLength(yieldSqm: Double, densityPerM: Double): Double {
        return yieldSqm * densityPerM * PILE_LOOP_FACTOR
    }

    /**
     * 错误码中文说明：供界面按码提示，口径与校验顺序一一对应。
     * 未知码统一归为“未知错误”，保证任何码值都有确定文案。
     */
    fun errorMessage(code: Int): String = when (code) {
        ERR_OK -> "有效"
        ERR_NAN -> "含非数值参数"
        ERR_NEGATIVE -> "存在负值参数"
        ERR_ZERO -> "幅宽或经密为零"
        ERR_OUT_OF_RANGE -> "参数超出可织范围"
        else -> "未知错误"
    }

    /** 越界兜底：所有派生量给零兜底，错误码原样带出，字段类型保持确定。 */
    private fun fallback(code: Int): CarpetLoomFormResult {
        return CarpetLoomFormResult(
            yieldSqm = FALLBACK_YIELD,
            warpCount = FALLBACK_COUNT,
            yarnWarpLengthM = FALLBACK_LENGTH,
            pileYarnLengthM = FALLBACK_LENGTH,
            yarnTotalLengthM = FALLBACK_LENGTH,
            yarnWeightG = FALLBACK_WEIGHT,
            yarnPerSqmG = FALLBACK_PER_SQM,
            coverageAreaSqm = FALLBACK_COVERAGE,
            warpDensityPerCm = FALLBACK_PER_SQM,
            errorCode = code
        )
    }
}
