package io.legado.app.core.host.walkstaffform

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 杖身形制计算 Host：校验入参 → 换算单位 → 截面几何量 → 欧拉屈曲载荷 → 安全承重 → 摆幅。
 * 所有非法路径都返回带错误码的确定对象，不抛异常；除零在公式层再做一次防御性判断。
 */
object WalkstaffFormHost {

    /** 圆形截面面积 A = π d² / 4，用于求回转半径。 */
    private fun sectionArea(diameterM: Double): Double = PI * diameterM * diameterM / 4.0

    /** 圆形截面惯性矩 I = π d⁴ / 64；直径四次方意味着细径杖抗屈曲能力下降极快，
     *  这也是限值把杖径下卡死在 8 mm 的原因：再细，加工误差会被四次方放大成载荷剧变。 */
    private fun momentOfInertia(diameterM: Double): Double {
        val d2 = diameterM * diameterM
        return PI * d2 * d2 / 64.0
    }

    /** 回转半径 i = √(I/A)：截面形状抗弯曲的等效半径，长细比以它为分母。 */
    private fun radiusOfGyration(diameterM: Double): Double {
        val area = sectionArea(diameterM)
        val inertia = momentOfInertia(diameterM)
        if (area <= 0.0) return 0.0
        return sqrt(inertia / area)
    }

    /** 入参校验：先拦 NaN 与零值，再拦越界；顺序不可换——NaN 参与大小比较会静默失真。
     *  返回 null 表示通过校验，否则返回对应错误码。 */
    private fun validate(input: WalkstaffFormInput): String? {
        val length = input.lengthM
        val diameter = input.diameterM
        val modulus = input.elasticModulusGpa
        if (length.isNaN() || diameter.isNaN() || modulus.isNaN()) {
            return WalkstaffFormCodes.ERR_NAN
        }
        if (length == 0.0) return WalkstaffFormCodes.ERR_ZERO_LENGTH
        if (diameter == 0.0) return WalkstaffFormCodes.ERR_ZERO_DIAMETER
        if (modulus == 0.0) return WalkstaffFormCodes.ERR_ZERO_MODULUS
        val lengthOk = length >= WalkstaffFormLimits.MIN_LENGTH_M &&
            length <= WalkstaffFormLimits.MAX_LENGTH_M
        val diameterOk = diameter >= WalkstaffFormLimits.MIN_DIAMETER_M &&
            diameter <= WalkstaffFormLimits.MAX_DIAMETER_M
        val modulusOk = modulus >= WalkstaffFormLimits.MIN_MODULUS_GPA &&
            modulus <= WalkstaffFormLimits.MAX_MODULUS_GPA
        if (!lengthOk || !diameterOk || !modulusOk) {
            return WalkstaffFormCodes.ERR_OUT_OF_RANGE
        }
        return null
    }

    /** 主入口：一根杖的形制核算。失败路径数值字段一律回 0，避免上游拿到 NaN 继续传播。 */
    fun evaluate(input: WalkstaffFormInput): WalkstaffFormResult {
        val badCode = validate(input)
        if (badCode != null) {
            return WalkstaffFormResult(
                code = badCode,
                criticalBucklingN = 0.0,
                safetyLoadN = 0.0,
                swayPerNewtonMm = 0.0,
                slendernessRatio = 0.0,
                radiusOfGyrationM = 0.0,
                materialMatched = false,
                endConditionLabel = "",
                estimatedOwnWeightN = 0.0,
                message = explain(badCode)
            )
        }
        val lengthM = input.lengthM
        val endCondition = WalkstaffEndCondition.byLabel(input.endConditionLabel)
        val inertia = momentOfInertia(input.diameterM)
        val gyration = radiusOfGyration(input.diameterM)
        // 弹性模量由 GPa 换为 Pa（N/m²），与米制几何量配套后，载荷单位才是牛。
        val modulusPa = input.elasticModulusGpa * WalkstaffFormLimits.GPA_TO_PA

        // 长细比 λ = K L / i：约束越弱（K 越大）、杆越细（i 越小），λ 越大越易屈曲。
        val slenderness = if (gyration > 0.0) {
            endCondition.factorK * lengthM / gyration
        } else {
            0.0
        }
        // 欧拉临界屈曲载荷 Pcr = π² E I / (K L)²；计入端部约束系数 K。
        // 防御性除零：长度已在校验层非零，此处再判一次，防止后续改动绕过校验。
        val effectiveLength = endCondition.factorK * lengthM
        val criticalBucklingN = if (effectiveLength > 0.0) {
            PI.pow(2.0) * modulusPa * inertia / (effectiveLength * effectiveLength)
        } else {
            0.0
        }
        // 安全承重 = 临界载荷 / 安全系数；系数在 Limits 内集中维护，便于按使用场景分级。
        val safetyLoadN = criticalBucklingN / WalkstaffFormLimits.SAFETY_FACTOR
        val sway = swayPerNewtonMm(lengthM, input.diameterM, modulusPa, inertia)
        val material = WalkstaffMaterial.byLabel(input.materialLabel)
        // 材质相符判定：未登记材质记 false；登记后实测模量落在预设 ±20% 离散带内即相符。
        val matched = material != null && modulusWithinTolerance(
            input.elasticModulusGpa, material.modulusGpa
        )
        // 自重估算：质量 = 截面积 × 杆长 × 材质密度，重力 = 质量 × g；
        // 未登记材质无密度可依，自重回 0，不按默认密度臆测。
        val ownWeight = if (material != null) {
            sectionArea(input.diameterM) * lengthM * material.densityKgM3 *
                WalkstaffFormLimits.GRAVITY
        } else {
            0.0
        }
        val slenderNote = if (slenderness >= WalkstaffFormLimits.SLENDER_MIN) {
            "长细比达标，屈曲模型适用。"
        } else {
            "长细比偏低，杆件偏短粗，屈曲结果仅供参考。"
        }
        return WalkstaffFormResult(
            code = WalkstaffFormCodes.OK,
            criticalBucklingN = criticalBucklingN,
            safetyLoadN = safetyLoadN,
            swayPerNewtonMm = sway,
            slendernessRatio = slenderness,
            radiusOfGyrationM = gyration,
            materialMatched = matched,
            endConditionLabel = endCondition.label,
            estimatedOwnWeightN = ownWeight,
            message = "形制核算通过：${slenderNote}安全承重已扣 ${WalkstaffFormLimits.SAFETY_FACTOR} 倍余量。"
        )
    }

    /** 模量离散带判断：相对偏差不超过容差即相符；基准为零（不会发生）时回 false 防除零。 */
    private fun modulusWithinTolerance(actual: Double, preset: Double): Boolean {
        if (preset == 0.0) return false
        val diff = kotlin.math.abs(actual - preset) / preset
        return diff <= WalkstaffFormLimits.MATERIAL_TOLERANCE
    }

    /** 摆幅：端部受 1 N 横向力时的悬臂挠度 δ = L³ / (3 E I)，结果由米折算为毫米。
     *  为什么按“单位力”给摆幅：摆幅随横向外力线性变化，报毫米/牛可让调用方按实际推力
     *  自行换算，本模块不必绑定具体握持情景；I 为零时直接回 0，杜绝除零。 */
    private fun swayPerNewtonMm(
        lengthM: Double,
        diameterM: Double,
        modulusPa: Double,
        inertia: Double
    ): Double {
        if (inertia <= 0.0 || modulusPa <= 0.0 || lengthM <= 0.0) return 0.0
        val meterDeflection = lengthM.pow(3.0) / (3.0 * modulusPa * inertia)
        return meterDeflection * 1000.0
    }

    /** 错误码到工艺注记文案的映射：文案只解释判定理由，不重复数值。 */
    private fun explain(code: String): String = when (code) {
        WalkstaffFormCodes.ERR_NAN -> "存在 NaN 输入，形制数据不完整，需补测杖长、杖径与材质模量。"
        WalkstaffFormCodes.ERR_ZERO_LENGTH -> "杖长为零，无法按压杆模型核算，请复核量具读数。"
        WalkstaffFormCodes.ERR_ZERO_DIAMETER -> "杖径为零，截面惯性矩为零，屈曲与摆幅均无意义。"
        WalkstaffFormCodes.ERR_ZERO_MODULUS -> "弹性模量为零，材质刚度未知，不能作为承重依据。"
        WalkstaffFormCodes.ERR_OUT_OF_RANGE -> "杖长/杖径/模量超出本模型适用区间，需改按其他工艺核算。"
        else -> "未知错误。"
    }
}
