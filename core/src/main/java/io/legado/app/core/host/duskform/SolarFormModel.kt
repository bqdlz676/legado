package io.legado.app.core.host.duskform

/**
 * 形态分析常量集中处；阈值与容差只在此处调整，Host 与 Stats 共用同一口径。
 */
object SolarFormConst {
    // 一日分钟总数，时间轴上界；分钟合法区间 0..1439。
    const val DAY_MINUTES = 1440

    // 民用蒙影阈值（角度）：高度角不低于该值即视为晨昏分界之内。
    const val TWILIGHT_DEGREE = -6.0

    // 浮点比较容差；等值判定与趋势判定均按该容差吸收舍入误差。
    const val TOLERANCE = 1e-9
}

/**
 * 一日太阳高度角采样点。
 * minute 为自 0 点起算的分钟数，合法区间 0..1439；altitude 为高度角（角度），
 * 允许携带 NaN，是否参与计算由 Host 判定，Model 不做抛异常处理。
 */
data class SolarSample(val minute: Int, val altitude: Double)

/**
 * 形态分析错误码。
 * 用枚举而非异常返回越界与空态，调用方按码分流，保证主流程不被抛异常打断。
 */
enum class SolarFormCode {
    OK,                  // 有效样本完成全部计算
    EMPTY,               // 采样列表为空，无任何可算对象
    ALL_NAN,             // 样本高度角全部为 NaN，无法参与数值计算
    MINUTE_OUT_OF_RANGE, // 分钟数落在 0..1439 之外，时间轴非法
    DUPLICATE_MINUTE     // 同一分钟出现多条采样，时间轴不唯一
}

/**
 * 一日内高度角走势；以首末有效样本对比判定，单点记 UNKNOWN。
 */
enum class SolarTrend {
    RISING,  // 末样本高于首样本（超容差）
    FALLING, // 末样本低于首样本（超容差）
    FLAT,    // 首末样本在容差内相等
    UNKNOWN  // 有效样本不足，无法判走势
}

/**
 * 晨昏与昼段边界分钟数；任一侧无样本达到阈值时记 -1。
 */
data class SolarFormBoundary(
    val dawnTwilight: Int,
    val dayStart: Int,
    val dayEnd: Int,
    val duskTwilight: Int
)

/**
 * 形态分析结果：昼长、最大高度角时刻、晨昏分界。
 * 所有字段非空；无法计算的数值用约定默认值（Int 为 -1 或 0，Double 为 NaN），不返回 null。
 */
data class SolarFormResult(
    val errorCode: SolarFormCode,
    val dayLengthMinutes: Int,
    val maxAltitude: Double,
    val maxMinute: Int,
    val dawnBoundary: Int,
    val duskBoundary: Int,
    val validSampleCount: Int,
    val message: String
)

/**
 * 形态详细结果：在基础结果上补充边界、走势、高于地平线样本数与蒙影总时长。
 * 供上层做时段画像；字段口径与 SolarFormResult 保持一致。
 */
data class SolarFormDetail(
    val code: SolarFormCode,
    val boundary: SolarFormBoundary,
    val dayLengthMinutes: Int,
    val maxAltitude: Double,
    val maxMinute: Int,
    val trend: SolarTrend,
    val aboveHorizonCount: Int,
    val twilightMinutes: Int,
    val validSampleCount: Int,
    val message: String
)
