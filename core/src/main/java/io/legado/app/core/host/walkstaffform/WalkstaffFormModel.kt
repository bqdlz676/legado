package io.legado.app.core.host.walkstaffform

// 杖身形制模型：把一根手杖当作两端约束已知的细长压杆，按欧拉屈曲模型估算临界载荷、
// 安全承重、长细比与单位力摆幅。
// 为什么选欧拉模型：手杖长期受轴向握持压力，失稳形式是横向弯曲屈曲，而不是截面压溃；
// 在径长比足够小（约 1/20 以内）时，欧拉公式对竹木与轻质金属杖的估算误差可接受。
// 适用条件：杖长 0.20–2.00 m，杖径 8–60 mm，弹性模量 1.0–200 GPa；
// 越界或非法入参由 Host 层返回错误码，本模块不抛异常、不产生除零。

/** 形制校验与换算常量集中处，便于后续按材料手册统一调整限值。 */
object WalkstaffFormLimits {
    // 杖长下限（米）：短于 0.20 m 已不是手杖而是握把残件，屈曲模型不再适用。
    const val MIN_LENGTH_M = 0.20
    // 杖长上限（米）：长于 2.00 m 属拐杖/探杆范畴，握持姿态与受力方式改变，不纳入本模型。
    const val MAX_LENGTH_M = 2.00
    // 杖径下限（米）：8 mm 以下细径杖抗屈曲能力对加工误差过于敏感，结果不可靠。
    const val MIN_DIAMETER_M = 0.008
    // 杖径上限（米）：60 mm 以上接近木柱，按压杆屈曲估算偏保守，应另按截面承压核算。
    const val MAX_DIAMETER_M = 0.060
    // 弹性模量下限（GPa）：软木/藤材量级，低于此值视为材质数据缺失。
    const val MIN_MODULUS_GPA = 1.0
    // 弹性模量上限（GPa）：常见金属杖材量级，高于此值多半是单位填错（如把 MPa 当 GPa）。
    const val MAX_MODULUS_GPA = 200.0
    // 安全系数：手杖属随身持握器具，需预留磨损、虫蛀与偶然冲击余量，偏保守取 3.0。
    const val SAFETY_FACTOR = 3.0
    // GPa 换算帕斯卡的系数：代入公式前统一为国际单位，避免量纲混用导致载荷差九个数量级。
    const val GPA_TO_PA = 1.0e9
    // 欧拉模型适用长细比下限：长细比低于此值时杆件偏短粗，失效形式趋近截面压溃，
    // 屈曲结果只作参考；阈值取 40，对应常见竹木压杆的分界量级。
    const val SLENDER_MIN = 40.0
    // 材质模量允许偏差：实测模量落在预设模量 ±20% 内即判材质相符，容忍天然材料离散。
    const val MATERIAL_TOLERANCE = 0.20
    // 重力加速度（m/s²）：估算杖身自重时由质量换算为重力。
    const val GRAVITY = 9.81
}

/** 常用杖材预设：label 供注记落档，modulusGpa 为典型模量，densityKgM3 为估算自重用。 */
enum class WalkstaffMaterial(
    val label: String,
    val modulusGpa: Double,
    val densityKgM3: Double,
    val note: String
) {
    BAMBOO("竹材", 9.0, 600.0, "纤维纵向强度高，抗弯模量中等，常做轻便杖。"),
    HARDWOOD("硬木", 12.0, 700.0, "质地密实握感沉，模量稳定，是手杖主流材。"),
    RATTAN("藤材", 6.0, 500.0, "韧性好模量偏低，适合柔性杖身，承重余量需从严。"),
    ALUMINUM("铝材", 70.0, 2700.0, "刚度高自重轻，属金属杖，屈曲余量最大。");

    companion object {
        /** 按名称查预设；查不到回 null，由 Host 判为未登记材质，不抛异常。 */
        fun byLabel(label: String?): WalkstaffMaterial? =
            values().firstOrNull { it.label == label }
    }
}

/** 端部约束条件：factorK 为压杆计算长度系数，K 越小约束越强、临界载荷越高。 */
enum class WalkstaffEndCondition(
    val label: String,
    val factorK: Double,
    val note: String
) {
    PINNED("两端铰支", 1.0, "杖身两端可小幅转动，最保守的屈曲假定。"),
    FIXED_PINNED("一端固定一端铰支", 0.7, "握柄端固定、杖底端铰接，常见手杖受力形态。"),
    FIXED("两端固定", 0.5, "两端均被约束转动，临界载荷最高，仅在箍装牢固时采用。");

    companion object {
        /** 按名称查约束；查不到回两端铰支，取最保守假定。 */
        fun byLabel(label: String?): WalkstaffEndCondition =
            values().firstOrNull { it.label == label } ?: PINNED
    }
}

/** 形制输入：长度与直径以米计，弹性模量以 GPa 计；材质与约束可空，空值走保守默认。 */
data class WalkstaffFormInput(
    val lengthM: Double,
    val diameterM: Double,
    val elasticModulusGpa: Double,
    val materialLabel: String? = null,
    val endConditionLabel: String? = null
)

/**
 * 形制输出：code 为 "OK" 或错误码；非法入参时数值字段回 0，不携带 NaN/Infinity。
 * slendernessRatio 为长细比，radiusOfGyrationM 为截面回转半径，
 * materialMatched 表示实测模量是否落在预设材质离散带内，endConditionLabel 记录采用的约束。
 */
data class WalkstaffFormResult(
    val code: String,
    val criticalBucklingN: Double,
    val safetyLoadN: Double,
    val swayPerNewtonMm: Double,
    val slendernessRatio: Double,
    val radiusOfGyrationM: Double,
    val materialMatched: Boolean,
    val endConditionLabel: String,
    val estimatedOwnWeightN: Double,
    val message: String
)

/** 错误码表：与 Host 校验分支一一对应，调用方可按码分流而不必解析文案。 */
object WalkstaffFormCodes {
    const val OK = "OK"
    const val ERR_NAN = "ERR_NAN"
    const val ERR_ZERO_LENGTH = "ERR_ZERO_LENGTH"
    const val ERR_ZERO_DIAMETER = "ERR_ZERO_DIAMETER"
    const val ERR_ZERO_MODULUS = "ERR_ZERO_MODULUS"
    const val ERR_OUT_OF_RANGE = "ERR_OUT_OF_RANGE"
}
