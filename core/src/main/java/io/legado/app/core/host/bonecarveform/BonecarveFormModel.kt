package io.legado.app.core.host.bonecarveform

/**
 * 骨雕坯料形制模型。
 * 口径：只做骨角雕工艺注记，长/宽/壁厚单位统一按毫米，单位换算由调用方负责。
 */

/** 坯料形制输入：三件尺寸缺一不可，非法值不拦截在构造期，由 Host 统一判错兜底。 */
data class BonecarveFormInput(
    val length: Double,
    val width: Double,
    val wallThickness: Double
)

/**
 * 错误码枚举。
 * 为什么用枚举而不是布尔：流水线里要区分“空态”和“真非法”，错误标签需可回源到具体字段。
 */
enum class BonecarveFormCode(val code: Int, val label: String) {
    OK(0, "形制可用"),
    INVALID_LENGTH(1, "坯长非法"),
    INVALID_WIDTH(2, "坯宽非法"),
    INVALID_WALL(3, "壁厚非法"),
    NON_POSITIVE(4, "尺寸非正"),
    NOT_FINITE(5, "含非有限值"),
    OVER_LIMIT(6, "超坯料上限")
}

/**
 * 形制上下限常量集中处。
 * 为什么单列对象而不是散在 Host：Stats 与测试回查同一阈值，改口径只改这一处。
 */
object BonecarveFormLimits {
    /** 单维度下限（毫米）：低于此值连握持余量都不够。 */
    const val MIN_DIM: Double = 1.0
    /** 单维度上限（毫米）：骨角原料天然尺寸有限，超此值视为录入错误。 */
    const val MAX_DIM: Double = 1000.0
    /** 壁厚与坯宽的最大配比：超过说明壁厚得不像板料，Host 据此给告警标签。 */
    const val WALL_WIDTH_RATIO_MAX: Double = 0.4
}

/**
 * 刻面面积拆解。
 * 正反主刻面与四周侧沿分开记账：台账要看出刻工主要落在板面还是边沿断面。
 */
data class BonecarveAreaBreakdown(
    val frontBackArea: Double,
    val edgeRimArea: Double,
    val totalArea: Double
) {
    /** 侧沿面积占总刻面的比例；总面积极小回零，避免除零。 */
    val edgeShare: Double
        get() = if (totalArea <= 0.0) 0.0 else edgeRimArea / totalArea
}

/**
 * 形制计算结果。
 * 所有派生量缺省回零，禁止返回 null；调用方先看 [isValid] 再取用面积与成器率。
 */
data class BonecarveFormResult(
    val status: BonecarveFormCode,
    val faceArea: Double,
    val removableVolume: Double,
    val yieldRate: Double,
    val message: String
) {
    /** 仅当形制校验通过时为真，派生量才可用于排序或台账。 */
    val isValid: Boolean get() = status == BonecarveFormCode.OK

    /** 成器率规范化到 0..1，防止上游浮点抖动把比例挤出区间。 */
    val yieldRateClamped: Double
        get() = when {
            yieldRate < 0.0 -> 0.0
            yieldRate > 1.0 -> 1.0
            else -> yieldRate
        }

    /** 去料率 = 1 − 成器率，与成器率互补；非法件随成器率一并回零。 */
    val wasteRate: Double get() = 1.0 - yieldRateClamped
}

/** 形制统计快照：供 Stats 汇总跨多条坯料记录使用，字段全部可空安全回零。 */
data class BonecarveFormSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val totalArea: Double,
    val totalRemovable: Double,
    val avgYield: Double,
    val minYield: Double,
    val maxYield: Double,
    val avgWallRatio: Double
)

/** 成器率分桶标签：低/中/高三档，桶界与 Stats 中的归档口径一致。 */
enum class BonecarveYieldBucket(val label: String, val lower: Double, val upper: Double) {
    LOW("低", 0.0, 0.3),
    MID("中", 0.3, 0.6),
    HIGH("高", 0.6, 1.0)
}
