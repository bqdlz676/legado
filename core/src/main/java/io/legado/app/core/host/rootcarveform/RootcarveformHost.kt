package io.legado.app.core.host.rootcarveform

/**
 * 根材形制 Host：把量测输入折算成雕面面积、可去料量、保留曲面率，并补等级、分段与风险标记。
 * 设计约束：越界只回错误码，不抛异常；所有除法分母在调用前已校验为正，禁除零。
 *
 * 收口取舍：径 / 长 / 瘤三段校验顺序固定，批量复算错误码才稳定可对账；越界只回错误码不抛异常，单根脏数据不炸整批；等级从大档往小档反向比，大件门槛先卡，避免小件被中件门槛误抬；风险标记只做提示不改折算数值，工序加细由下游按标记决定。
 */
class RootcarveformHost {

    /**
     * 单根分析。校验顺序先径后长再瘤：径是成面前提，长是成面尺度，瘤是折损修正；
     * 顺序固定下来，批量复算时错误码才稳定可对账。
     */
    fun analyze(input: RootcarveformInput): RootcarveformResult {
        if (!RootcarveformValidator.diameterOk(input.rootDiameterMm)) {
            return fail(RootcarveformCode.ERR_DIAMETER, "根径非正或非有限", input.knotCount)
        }
        if (!RootcarveformValidator.lengthOk(input.rootLengthMm)) {
            return fail(RootcarveformCode.ERR_LENGTH, "根长非正或非有限", input.knotCount)
        }
        if (!RootcarveformValidator.knotOk(input.knotCount)) {
            return fail(RootcarveformCode.ERR_KNOT, "节瘤数为负或超上限", input.knotCount)
        }

        val area = RootcarveformGeometry.carvableArea(
            input.rootDiameterMm,
            input.rootLengthMm,
            input.knotCount
        )
        val volume = RootcarveformGeometry.removableVolume(
            input.rootDiameterMm,
            input.rootLengthMm,
            input.knotCount
        )
        val curve = RootcarveformGeometry.curvatureRetention(
            input.rootDiameterMm,
            input.rootLengthMm,
            input.knotCount
        )
        val utilization = RootcarveformGeometry.utilization(
            area,
            input.rootDiameterMm,
            input.rootLengthMm
        )
        val peel = RootcarveformGeometry.peelThickness(input.rootDiameterMm)
        val segments = RootcarveformGeometry.splitSegments(
            input.rootLengthMm,
            input.knotCount
        )
        val endFace = RootcarveformGeometry.endFaceArea(input.rootDiameterMm)
        val eccentricity = RootcarveformGeometry.eccentricity(
            input.rootDiameterMm,
            input.rootLengthMm,
            input.knotCount
        )
        val rootlets = RootcarveformGeometry.rootletEstimate(
            input.rootLengthMm,
            input.rootDiameterMm,
            input.knotCount
        )
        val grade = gradeOf(area).label
        val flags = riskFlags(input.rootDiameterMm, input.rootLengthMm, input.knotCount)

        return RootcarveformResult(
            code = RootcarveformCode.OK,
            message = "形制折算完成",
            carvableAreaMm2 = area,
            removableVolumeMm3 = volume,
            curvatureRetention = curve,
            knotCount = input.knotCount,
            grade = grade,
            utilization = utilization,
            peelThicknessMm = peel,
            endFaceAreaMm2 = endFace,
            eccentricity = eccentricity,
            rootletEstimate = rootlets,
            segments = segments,
            riskFlags = flags
        )
    }

    /** 批量分析：逐根独立折算，单根失败只记错误码，不中断其余根材。 */
    fun analyzeAll(inputs: List<RootcarveformInput>): List<RootcarveformResult> =
        inputs.map { analyze(it) }

    /**
     * 材积归档：从大档往小档比，命中最低门槛即归该档。
     * 为什么反向比：大件门槛最高，先卡大件，落选再落中件，避免小件被中件门槛误抬。
     */
    fun gradeOf(areaMm2: Double): RootcarveformGrade = when {
        areaMm2 >= RootcarveformGrade.LARGE.minAreaMm2 -> RootcarveformGrade.LARGE
        areaMm2 >= RootcarveformGrade.MIDDLE.minAreaMm2 -> RootcarveformGrade.MIDDLE
        else -> RootcarveformGrade.SMALL
    }

    /**
     * 风险标记集合：瘤密提示清瘤，细长提示留弧，短粗提示根兜可重雕。
     * 标记只做提示，不改折算数值；下游按标记决定是否加细凿工序。
     */
    fun riskFlags(d: Double, l: Double, knots: Int): List<String> {
        val flags = mutableListOf<String>()
        if (knots >= RootcarveformConst.KNOT_DENSE) {
            flags.add("瘤密：细凿前先清瘤盘")
        }
        if (l / d >= RootcarveformConst.SLENDER_RATIO) {
            flags.add("偏细长：曲面利用受限，宜修直取面")
        }
        if (d >= l) {
            flags.add("短粗根：根兜体量足，可重雕主件")
        }
        return flags
    }

    /** 错误结果工厂：数值字段归零，扩展字段给空集合，message 带原因。 */
    private fun fail(code: Int, message: String, knots: Int): RootcarveformResult =
        RootcarveformResult(
            code = code,
            message = message,
            carvableAreaMm2 = 0.0,
            removableVolumeMm3 = 0.0,
            curvatureRetention = 0.0,
            knotCount = knots
        )

    /**
     * 复核入口：同一输入再算一遍，结果必须逐字段相等。
     * 为什么留这个口子：形制折算被 Stats 与排序两处复用，幂等性要能被直接验。
     */
    fun recheck(input: RootcarveformInput): RootcarveformResult = analyze(input)
}
