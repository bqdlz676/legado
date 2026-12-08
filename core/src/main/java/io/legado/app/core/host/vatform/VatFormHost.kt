package io.legado.app.core.host.vatform

import kotlin.math.isFinite

/**
 * 瓮身形制主机：对外唯一切入口，负责入参校验与几何推算的编排。
 *
 * 校验顺序为什么这样排：先拦非有限数（NaN/Inf），否则区间比较会得出错误结论；
 * 再按腹径、口沿径、器高依次校验区间；最后做结构自洽检查（口沿不得鼓出腹径）。
 * 任一环节失败即返回带错误码的空注记，计算字段归零，不抛异常、不留半成品对象。
 */
class VatFormHost {

    /**
     * 由腹径、口沿径、器高推算形制注记。
     *
     * @param bellyDiameter 腹径（mm）
     * @param mouthDiameter 口沿径（mm）
     * @param height 器高（mm）
     * @return 形制模型；失败时 errorCode 非 0，推算字段为 0，绝不返回 null。
     */
    fun form(bellyDiameter: Double, mouthDiameter: Double, height: Double): VatFormModel {
        val nonFinite = !bellyDiameter.isFinite() || !mouthDiameter.isFinite() || !height.isFinite()
        if (nonFinite) {
            return fail(VatFormModel.CODE_NON_FINITE, "含 NaN 或无穷大，无法推算形制")
        }
        if (bellyDiameter < VatFormBounds.BELLY_MIN || bellyDiameter > VatFormBounds.BELLY_MAX) {
            return fail(VatFormModel.CODE_BELLY_OUT, "腹径 ${bellyDiameter} 超出允许区间")
        }
        if (mouthDiameter < VatFormBounds.MOUTH_MIN || mouthDiameter > VatFormBounds.MOUTH_MAX) {
            return fail(VatFormModel.CODE_MOUTH_OUT, "口沿径 ${mouthDiameter} 超出允许区间")
        }
        if (height < VatFormBounds.HEIGHT_MIN || height > VatFormBounds.HEIGHT_MAX) {
            return fail(VatFormModel.CODE_HEIGHT_OUT, "器高 ${height} 超出允许区间")
        }
        if (mouthDiameter > bellyDiameter) {
            return fail(VatFormModel.CODE_MOUTH_OVER_BELLY, "口沿径大于腹径，形制不自洽")
        }

        val bellyRadius = bellyDiameter / 2.0
        val mouthRadius = mouthDiameter / 2.0
        val baseRadius = bellyRadius * VatFormBounds.BASE_RATIO

        val slope = VatFormGeometry.slopeDeg(bellyRadius, mouthRadius, height)

        // 容量取腹截面与口截面之间的鼓腹圆台体积，再乘鼓腹加成系数补偿外鼓弧度。
        val outerVolumeMm3 = VatFormGeometry.frustumVolume(baseRadius, mouthRadius, height)
        val capacityMl = outerVolumeMm3 / VatFormBounds.MM3_PER_ML * VatFormBounds.BELLY_BULGE_FACTOR

        val wetWeightG = estimateWetWeight(baseRadius, mouthRadius, height, outerVolumeMm3)

        return VatFormModel(
            bellyDiameter = bellyDiameter,
            mouthDiameter = mouthDiameter,
            height = height,
            wallSlopeDeg = slope,
            capacityMl = capacityMl,
            wetWeightG = wetWeightG,
            errorCode = VatFormModel.CODE_OK,
            errorMessage = "形制注记完成"
        )
    }

    /**
     * 估算坯体湿重。
     *
     * 思路：壁体积 = 外形体积 - 内腔体积；内腔半径按壁厚内收，内腔高度按壁厚下压。
     * 若壁厚相对器壁过厚导致内半径非正（小器型可能出现），退回经验占比兜底，
     * 保证不出现负体积、不抛异常。最后壁体积（cm³）乘湿泥密度得湿重（g）。
     */
    private fun estimateWetWeight(
        baseRadius: Double,
        mouthRadius: Double,
        height: Double,
        outerVolumeMm3: Double
    ): Double {
        val wall = VatFormBounds.DEFAULT_WALL_MM
        val innerBase = baseRadius - wall
        val innerMouth = mouthRadius - wall
        val innerHeight = height - wall
        if (innerBase <= 0.0 || innerMouth <= 0.0 || innerHeight <= 0.0) {
            val wallVolumeMm3 = outerVolumeMm3 * VatFormBounds.WALL_VOLUME_FALLBACK_RATIO
            return wallVolumeMm3 / VatFormBounds.MM3_PER_CM3 * VatFormBounds.WET_MUD_DENSITY
        }
        val innerVolumeMm3 = VatFormGeometry.frustumVolume(innerBase, innerMouth, innerHeight)
        val wallVolumeMm3 = (outerVolumeMm3 - innerVolumeMm3).coerceAtLeast(0.0)
        val wallVolumeCm3 = wallVolumeMm3 / VatFormBounds.MM3_PER_CM3
        return wallVolumeCm3 * VatFormBounds.WET_MUD_DENSITY
    }

    /**
     * 生成单件形制的人话摘要，用于日志与质检列表。
     * 合法件带容量档级与坡度；失败件只带错误说明，不拼接零值数值。
     */
    fun summaryLine(model: VatFormModel): String {
        if (!model.isValid) return "形制失败：${model.errorMessage}"
        val sizeClass = VatSizeClass.of(model.capacityMl).label
        return "腹径${model.bellyDiameter}mm 口沿${model.mouthDiameter}mm 器高${model.height}mm " +
            "容量${"%.1f".format(model.capacityMl)}mL 湿重${"%.1f".format(model.wetWeightG)}g " +
            "坡度${"%.2f".format(model.wallSlopeDeg)}° 档级$sizeClass"
    }

    /** 构造失败注记：推算字段统一归零，保留原始入参便于追溯。 */
    private fun fail(code: Int, message: String): VatFormModel {
        return VatFormModel(
            bellyDiameter = 0.0,
            mouthDiameter = 0.0,
            height = 0.0,
            wallSlopeDeg = 0.0,
            capacityMl = 0.0,
            wetWeightG = 0.0,
            errorCode = code,
            errorMessage = message
        )
    }
}
