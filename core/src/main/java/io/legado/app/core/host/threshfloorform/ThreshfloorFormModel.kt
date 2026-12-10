package io.legado.app.core.host.threshfloorform

/**
 * 场圃摊晒阶数据模型。
 * 口径：输入场院面积、摊晒厚度、表层风速，推出干燥速率、可摊谷量与损失率；
 * 越界与缺失一律走错误码兜底，不在模型层抛异常。
 */

/** 输入量纲约定：面积平方米，厚度毫米，风速米每秒；模型不做单位换算，只做口径校验。 */
data class YardInput(
    val areaM2: Double,
    val thicknessMm: Double,
    val windMs: Double
)

/** 计算结果：干燥速率为含水率每小时下降百分点，可摊谷量为吨，损失率为百分数。 */
data class YardResult(
    val dryingRatePerHour: Double,
    val spreadableGrainTon: Double,
    val lossRatePct: Double,
    val errorCode: Int,
    val reason: String
)

/** 错误码位掩码：一位一种问题，便于多项越界叠加，Host 与 Stats 按位判断。 */
object FormError {
    /** 面积缺失或越界：面积必须落在 [0, 上限] 内且非 NaN。 */
    const val ERR_AREA = 1

    /** 厚度缺失或越界：厚度必须落在 [0, 上限] 内且非 NaN。 */
    const val ERR_THICK = 2

    /** 风速缺失或越界：风速必须落在 [0, 上限] 内且非 NaN。 */
    const val ERR_WIND = 4

    /** 至少一个入参为 NaN/Inf，无法参与浮点运算，按兜底值截断后仍记此位。 */
    const val ERR_NAN = 8
}

/** 场院与谷物物理常量集中放置；调参只改本对象，不散落 Host 与 Stats。 */
object YardLimits {
    /** 单场院可摊面积上限：超过则视为连片多场，本模型按一场截断，避免可摊量虚高。 */
    const val AREA_MAX_M2 = 10000.0

    /** 摊晒厚度上限：过厚会闷籽，超出部分在计算时截断到该值并记厚度错误位。 */
    const val THICK_MAX_MM = 300.0

    /** 实用风速上限：强风扬尘不止，超过该值按上限截断并记风速错误位。 */
    const val WIND_MAX_MS = 25.0

    /** 谷物容重参考值：千克每立方米，用于由铺层体积折算可摊谷量。 */
    const val BULK_DENSITY_KG_PER_M3 = 780.0

    /** 厚度参考基准：常规薄摊厚度 30 毫米，干燥速率相对它取反比。 */
    const val REF_THICKNESS_MM = 30.0

    /** 微风参考值：3 米每秒以下视为自然通风，干燥增益封顶。 */
    const val REF_WIND_MS = 3.0

    /** 基准干燥速率：无风薄摊时每小时含水率下降的百分点。 */
    const val BASE_RATE_PER_HOUR = 1.2

    /** 扬尘起风线：风速超过 8 米每秒后表层细粒开始被吹走，损失率抬头。 */
    const val WIND_DUST_MS = 8.0

    /** 厚度闷籽线：厚度超过 60 毫米后内层含水散发不畅，闷损抬头。 */
    const val THICK_MUSTY_MM = 60.0

    /** 风速增益系数：超参考风速部分乘此增益计入干燥速率。 */
    const val WIND_GAIN_FACTOR = 0.8

    /** 厚度因子下限：反比折算后钳到该值。 */
    const val THICK_FACTOR_MIN = 0.2

    /** 厚度因子上限：反比折算后钳到该值。 */
    const val THICK_FACTOR_MAX = 3.0

    /** 毫米折算米：铺层厚度毫米换米的换算系数。 */
    const val MM_PER_M = 1000.0

    /** 千克折算吨：可摊谷量千克换吨的换算系数。 */
    const val KG_PER_TON = 1000.0

    /** 损失率百分制上限：两段损失相加钳到此值。 */
    const val LOSS_PCT_MAX = 100.0

    /** 扬尘线性系数：超起风线后每米每秒风速带走的扬尘折算系数。 */
    const val WIND_DUST_FACTOR = 0.35

    /** 闷籽线性系数：超闷籽线后每毫米厚度折算的闷损系数。 */
    const val THICK_MUSTY_FACTOR = 0.02
}

/** 汇总口径：一次摊晒批次的均值、总量与极值，供 Host 外层榜单使用。 */
data class YardSummary(
    val count: Int,
    val validCount: Int,
    val avgDryingRate: Double,
    val avgLossRate: Double,
    val totalSpreadableTon: Double,
    val maxSpreadableTon: Double,
    val minSpreadableTon: Double
)

/** 单字段校验状态：记录原值、截断值与是否合法，供界面逐字段标红，不做整批一票否决。 */
data class FieldState(
    val field: String,
    val valid: Boolean,
    val raw: Double,
    val clamped: Double
)

/** 批次诊断：错误位、字段状态与折算结果打包，外层一次取全，不必反查 Host 内部。 */
data class FormDiagnostics(
    val input: YardInput,
    val result: YardResult,
    val fields: List<FieldState>
)

/** 干燥时长估算：降到目标含水率所需小时数，以及是否在可接受窗口内完成。 */
data class DryEstimate(
    val hoursNeeded: Double,
    val feasible: Boolean
)

/** 干燥目标常量：入库安全含水率与最长可接受摊晒窗口，集中放置便于按粮种调整。 */
object DryTargets {
    /** 目标含水率百分数：常规谷物入库安全线，高于此值仍需继续摊晒。 */
    const val TARGET_MOISTURE_PCT = 13.0

    /** 最长摊晒窗口：超过该小时数仍未降到目标，记为不可行，提示翻堆或换场。 */
    const val MAX_DRY_HOURS = 48.0
}
