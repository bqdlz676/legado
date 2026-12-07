package io.legado.app.core.host.charcoalkilnform

/**
 * 窑体形制推算宿主：把窑径、窑高、装柴量换算成容积、封土量与出炭量。
 * 设计口径：任何越界输入都返回带错误码的确定结果，不抛异常、不除零。
 */
class FormHost {

    /**
     * 主入口：推算一窑的体形制数据。
     * 适用条件：窑膛按直筒圆柱近似；柴种为普通阔叶干柴，成炭率取常量中值。
     */
    fun evaluate(input: FormInput): FormResult {
        // 先拦截 NaN：NaN 参与比较会全部失假，必须在边界判定之前单独排除。
        if (isNan(input.diameterM) || isNan(input.heightM) || isNan(input.woodLoadKg)) {
            return fallback(FormCode.ERR_NAN, "关键参数为 NaN，无法推算")
        }

        // 窑径单独校验：口径决定炉膛断面，径不成立则容积与封土都无从算起。
        val diameterStatus = checkDiameter(input.diameterM)
        if (diameterStatus != FormCode.OK) {
            return fallback(diameterStatus, "窑径越界：${input.diameterM} 米")
        }

        // 窑高单独校验：高度决定炉膛纵深，与径分别给码，便于定位是哪一维越界。
        val heightStatus = checkHeight(input.heightM)
        if (heightStatus != FormCode.OK) {
            return fallback(heightStatus, "窑高越界：${input.heightM} 米")
        }

        // 装柴量先查正负：负柴重在工艺上不成立，先于承载量检查。
        val woodStatus = checkWood(input.woodLoadKg)
        if (woodStatus != FormCode.OK) {
            return fallback(woodStatus, "装柴量非法：${input.woodLoadKg} 千克")
        }

        // 容积先算出来，后面用它判定装柴是否超出窑容承载。
        val volume = kilnVolume(input.diameterM, input.heightM)
        val capacityKg = volume * FormConstant.STACK_DENSITY

        // 装填比超过 1 说明柴捆塞不进炉膛，按超载返回错误码；不静默截断入参。
        if (input.woodLoadKg > capacityKg) {
            return FormResult(
                status = FormCode.ERR_OVERLOAD,
                volumeM3 = volume,
                sealingEarthKg = 0.0,
                charcoalKg = 0.0,
                fillRatio = safeRatio(input.woodLoadKg, capacityKg),
                valid = false,
                message = "装柴量超出窑容承载 ${capacityKg} 千克",
            )
        }

        val earth = sealingEarth(input.diameterM, input.heightM)
        val charcoal = charcoalOutput(input.woodLoadKg)
        val fillRatio = safeRatio(input.woodLoadKg, capacityKg)

        return FormResult(
            status = FormCode.OK,
            volumeM3 = volume,
            sealingEarthKg = earth,
            charcoalKg = charcoal,
            fillRatio = fillRatio,
            valid = true,
            message = "推算完成：容积 %.2f 立方米".format(volume),
        )
    }

    /** 窑径校验：非正、越上下限均给同一错误码；NaN 已在主入口先行拦截。 */
    private fun checkDiameter(diameterM: Double): Int {
        if (diameterM < FormConstant.DIAMETER_MIN || diameterM > FormConstant.DIAMETER_MAX) {
            return FormCode.ERR_DIAMETER
        }
        return FormCode.OK
    }

    /** 窑高校验：口径同上，独立成码便于在注记里区分竖向越界。 */
    private fun checkHeight(heightM: Double): Int {
        if (heightM < FormConstant.HEIGHT_MIN || heightM > FormConstant.HEIGHT_MAX) {
            return FormCode.ERR_HEIGHT
        }
        return FormCode.OK
    }

    /** 装柴量校验：只查非负与上限，超载由主入口结合窑容另判。 */
    private fun checkWood(woodLoadKg: Double): Int {
        if (woodLoadKg < FormConstant.WOOD_MIN || woodLoadKg > FormConstant.WOOD_MAX) {
            return FormCode.ERR_WOOD
        }
        return FormCode.OK
    }

    /**
     * 装窑容积：直筒圆柱 V = π·(d/2)²·h。
     * 为什么用圆柱近似：民间平地炭窑断面近圆，直筒段占膛体主体；曲面收口另计误差。
     * 除零防护：d、h 已在主入口校验为正，此处再以平方项兜底，避免任何调用路径上出现零半径。
     */
    private fun kilnVolume(diameterM: Double, heightM: Double): Double {
        val radius = diameterM / 2.0
        if (radius <= 0.0 || heightM <= 0.0) {
            return 0.0
        }
        return Math.PI * radius * radius * heightM
    }

    /**
     * 封土用量：侧封土按侧面积乘厚度，顶盖按窑口圆面积乘厚度，合并后乘夯土密度。
     * 适用条件：封土贴着窑壁与窑顶包裹；封底底盘另计，不在本注记范围。
     */
    private fun sealingEarth(diameterM: Double, heightM: Double): Double {
        val sideArea = Math.PI * diameterM * heightM
        val topArea = Math.PI / 4.0 * diameterM * diameterM
        val earthVolume = (sideArea + topArea) * FormConstant.EARTH_THICKNESS
        return earthVolume * FormConstant.EARTH_DENSITY
    }

    /** 单窑出炭量：装柴量乘干柴成炭率；湿柴与腐柴不在本口径内，需先折算干柴重。 */
    private fun charcoalOutput(woodLoadKg: Double): Double {
        return woodLoadKg * FormConstant.CARBON_RATE
    }

    /** 安全比值：分母非正返回 0，杜绝除零产生 Inf 或 NaN 进入结果。 */
    private fun safeRatio(numerator: Double, denominator: Double): Double {
        if (denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }

    /** NaN 判定：直接用 != 自身识别，不引入平台数学类依赖。 */
    private fun isNan(value: Double): Boolean {
        return value != value
    }

    /**
     * 窑容可承载柴量（千克）：容积乘架空堆放密度。
     * 适用条件：只做容量预估，不校验径高是否越界；越界时返回 0 由调用方判码。
     */
    fun capacityOf(diameterM: Double, heightM: Double): Double {
        if (diameterM <= 0.0 || heightM <= 0.0) return 0.0
        return kilnVolume(diameterM, heightM) * FormConstant.STACK_DENSITY
    }

    /**
     * 单项复检：只返回状态码，供上层在不构造结果对象时快速分流。
     * 校验顺序与主入口一致：NaN → 径 → 高 → 柴 → 超载。
     */
    fun inspect(input: FormInput): Int {
        if (isNan(input.diameterM) || isNan(input.heightM) || isNan(input.woodLoadKg)) {
            return FormCode.ERR_NAN
        }
        if (checkDiameter(input.diameterM) != FormCode.OK) return FormCode.ERR_DIAMETER
        if (checkHeight(input.heightM) != FormCode.OK) return FormCode.ERR_HEIGHT
        if (checkWood(input.woodLoadKg) != FormCode.OK) return FormCode.ERR_WOOD
        val capacity = capacityOf(input.diameterM, input.heightM)
        if (input.woodLoadKg > capacity) return FormCode.ERR_OVERLOAD
        return FormCode.OK
    }

    /** 出炭率折算入口：按常量成炭率把柴重折成炭重，湿柴需先折干柴再用。 */
    fun rateOf(woodLoadKg: Double): Double {
        if (woodLoadKg < 0.0) return 0.0
        return woodLoadKg * FormConstant.CARBON_RATE
    }

    /** 越界兜底：数值项给钳制后的零值，状态与说明留痕，保证返回对象字段齐全。 */
    private fun fallback(status: Int, message: String): FormResult {
        return FormResult(
            status = status,
            volumeM3 = 0.0,
            sealingEarthKg = 0.0,
            charcoalKg = 0.0,
            fillRatio = 0.0,
            valid = false,
            message = message,
        )
    }
}
