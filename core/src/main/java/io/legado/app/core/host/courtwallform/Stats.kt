package io.legado.app.core.host.courtwallform

/**
 * 形制派生统计层。
 * 所有比率类指标在分母为 0 时一律回 0，禁止除零；错误结果（ok=false）也能安全派生，
 * 只是指标回到安全默认值。适用条件：只消费 Host 的输出对象，不重新校验入参。
 */
class CourtwallFormStats {

    /** 方形形制派生指标。 */
    data class FormStats(
        /** 面积利用率：净面积占外轮廓面积比例，越高说明墙身越省地。 */
        val areaUtilization: Double,
        /** 墙身占地：外轮廓扣掉内部净空间的投影面积。 */
        val wallFootprint: Double,
        /** 墙厚相对墙长的比例，反映墙身是否臃肿。 */
        val thicknessRatio: Double,
        /** 角楼覆盖角占周向比例。 */
        val coverageRatio: Double,
        /** 楼均覆盖角：每座生效角楼平均扼守的视野角。 */
        val meanAnglePerTower: Double,
        /** 外墙周长（方形口径 4L）。 */
        val perimeter: Double,
        /** 规模档位。 */
        val sizeBand: SizeBand,
    )

    /** 矩形形制派生指标。 */
    data class RectFormStats(
        val areaUtilization: Double,
        val wallFootprint: Double,
        val thicknessRatio: Double,
        val coverageRatio: Double,
        val meanAnglePerTower: Double,
        val perimeter: Double,
        /** 长短边比：长边/短边，越接近 1 越方正。 */
        val aspectRatio: Double,
        val sizeBand: SizeBand,
    )

    /** 派生方形指标。 */
    fun deriveSquare(output: FormOutput, input: FormInput): FormStats {
        // 面积利用率：净面积/外面积；外面积为 0（错误结果）时记 0，不做除法。
        val areaUtilization = if (output.outerArea > 0.0) {
            output.netArea / output.outerArea
        } else {
            0.0
        }
        // 墙身占地：外轮廓减净空间，错误结果下两者皆 0，差值自然为 0。
        val wallFootprint = output.outerArea - output.netArea
        // 墙厚相对墙长：墙长为 0 时记 0，避免除零。
        val thicknessRatio = if (input.length > 0.0) input.thickness / input.length else 0.0
        // 覆盖角占周向比例：角度/360，常量见 FormSpec。
        val coverageRatio = output.towerCoverageAngle / FormSpec.FULL_CIRCLE_DEG
        // 楼均覆盖角：未配楼记 0，避免除零。
        val meanAnglePerTower = if (output.towersUsed > 0) {
            output.towerCoverageAngle / output.towersUsed
        } else {
            0.0
        }
        val perimeter = 4.0 * input.length
        val sizeBand = bandOf(output.outerArea)
        return FormStats(
            areaUtilization = areaUtilization,
            wallFootprint = wallFootprint,
            thicknessRatio = thicknessRatio,
            coverageRatio = coverageRatio,
            meanAnglePerTower = meanAnglePerTower,
            perimeter = perimeter,
            sizeBand = sizeBand,
        )
    }

    /** 派生矩形指标。 */
    fun deriveRect(output: RectFormOutput, input: RectFormInput): RectFormStats {
        val areaUtilization = if (output.outerArea > 0.0) {
            output.netArea / output.outerArea
        } else {
            0.0
        }
        val wallFootprint = output.outerArea - output.netArea
        val thicknessRatio = if (input.length > 0.0) input.thickness / input.length else 0.0
        val coverageRatio = output.towerCoverageAngle / FormSpec.FULL_CIRCLE_DEG
        val meanAnglePerTower = if (output.towersUsed > 0) {
            output.towerCoverageAngle / output.towersUsed
        } else {
            0.0
        }
        // 长短边比：短边为 0 时记 0，避免除零；正常矩形短边恒正。
        val aspectRatio = if (input.width > 0.0) input.length / input.width else 0.0
        val sizeBand = bandOf(output.outerArea)
        return RectFormStats(
            areaUtilization = areaUtilization,
            wallFootprint = wallFootprint,
            thicknessRatio = thicknessRatio,
            coverageRatio = coverageRatio,
            meanAnglePerTower = meanAnglePerTower,
            perimeter = output.perimeter,
            aspectRatio = aspectRatio,
            sizeBand = sizeBand,
        )
    }

    /**
     * 规模落档：阈值写死在 when 分支里。
     * 为什么按面积而不是按边长：围屋的容纳能力由内部面积决定，边长相同的厚墙与薄墙差别很大。
     * 面积为负或零归 NONE，错误结果也能落档。
     */
    private fun bandOf(area: Double): SizeBand = when {
        area <= 0.0 -> SizeBand.NONE
        area < 100.0 -> SizeBand.SMALL
        area < 600.0 -> SizeBand.MEDIUM
        area < 1500.0 -> SizeBand.LARGE
        else -> SizeBand.HUGE
    }

    /** 方形与矩形并排比较：返回两者外面积之差（方形减矩形），供选型参考。 */
    fun compareArea(square: FormOutput, rect: RectFormOutput): Double =
        square.outerArea - rect.outerArea

    /** 墙身密度：墙身体积除以占地投影，单位体积摊到每平方米墙身占地；分母 0 回 0。 */
    fun wallDensity(output: FormOutput): Double =
        if (output.wallFootprintSafe() > 0.0) {
            output.wallVolume / output.wallFootprintSafe()
        } else {
            0.0
        }

    /** 覆盖角是否达到周向闭合：四座转角楼配齐即视为周向无死角。 */
    fun isCoverageClosed(output: FormOutput): Boolean =
        output.towerCoverageAngle >= FormSpec.FULL_CIRCLE_DEG
}

/** 扩展小工具：方形输出的墙身占地，避免 Stats 重复减一次。 */
private fun FormOutput.wallFootprintSafe(): Double = outerArea - netArea
