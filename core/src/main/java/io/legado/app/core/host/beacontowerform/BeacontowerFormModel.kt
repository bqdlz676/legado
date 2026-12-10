package io.legado.app.core.host.beacontowerform

/**
 * 墩台可视测算输入。
 * 口径：height 墩台高（米），fuel 燃料量（千克），weather 天气系数（0~1，1 为晴朗无风）。
 * 为什么用不可变数据类：Host 测算与 Stats 汇总都按同一字段口径取值，散参容易传错位。
 */
data class BeaconFormInput(
    val height: Double,
    val fuel: Double,
    val weather: Double
)

/**
 * 测算结果。
 * 为什么失败也返回完整对象：本模块口径是越界返回错误码、不抛异常，调用方拿不到 null，
 * 失败时其余字段以 0.0 兜底，message 说明原因。
 */
data class BeaconFormResult(
    val status: Int,
    val viewDistanceKm: Double,
    val burnMinutes: Double,
    val plumeHeightM: Double,
    val message: String
)

/**
 * 错误码集中定义在 Model 层。
 * 为什么不放 Host：Stats 按错误码做分布统计，两边必须共用同一套数字，各写一份会漂移。
 */
object BeaconFormCode {
    /** 测算成功 */
    const val OK = 0

    /** 墩台高度非法：负值 */
    const val BAD_HEIGHT = 1

    /** 燃料量非法：负值 */
    const val BAD_FUEL = 2

    /** 天气系数越界：不在 0~1 闭区间 */
    const val BAD_WEATHER = 3

    /** 任一参数为 NaN，无法参与比较与开方 */
    const val HAS_NAN = 4
}

/**
 * 批量汇总结果。
 * errorBreakdown 以错误码为键、出现次数为值；成功条目不计入该表。
 */
data class BeaconFormSummary(
    val total: Int,
    val success: Int,
    val failed: Int,
    val meanViewKm: Double,
    val longestViewKm: Double,
    val totalBurnMinutes: Double,
    val meanPlumeM: Double,
    val errorBreakdown: Map<Int, Int>
)

/**
 * 视距等级：按成功测算的视距公里数分档，供展示层着色与分档统计。
 * minKm 为该档下界，落档时从高到低匹配，命中即止。
 */
enum class ViewGrade(val label: String, val minKm: Double) {
    NEAR("近烽", 0.0),
    MID("中烽", 3.0),
    FAR("远烽", 8.0),
    EXTREME("极远烽", 15.0);

    companion object {
        /** 按视距落档；负值与空值场景按近烽兜底，保证返回确定枚举。 */
        fun of(km: Double): ViewGrade = values().lastOrNull { km >= it.minKm } ?: NEAR
    }
}

/**
 * 测算分解：保留中间因子，便于复盘视距、时长、烟柱各自由哪一项拉动。
 * 失败条目各因子以 0.0 兜底，不随主结果抛空。
 */
data class FormBreakdown(
    val geometricKm: Double,
    val weatherFactor: Double,
    val burnDamp: Double,
    val plumeDriftM: Double
)

/** 详细结果：单点结果 + 分解因子 + 视距等级，上层卡片可一次性取全。 */
data class FormDetail(
    val result: BeaconFormResult,
    val breakdown: FormBreakdown,
    val grade: String
)

/** 辅助阈值集中处：等级边界与极小值判断口径只在此一处调整，避免散落常量。 */
object FormThreshold {
    /** 近烽上界（不含）：小于 3 km 记近烽。 */
    const val NEAR_KM = 3.0

    /** 中烽上界（不含）：3~8 km 记中烽。 */
    const val MID_KM = 8.0

    /** 远烽上界（不含）：8~15 km 记远烽，以上记极远烽。 */
    const val FAR_KM = 15.0

    /** 极小值阈值：低于该量级按机器零处理。 */
    const val TINY_EPS = 1.0e-9
}

/** 输入校验结果：issues 逐条列出口径问题，issues 为空即校验通过。 */
data class FormInputCheck(val valid: Boolean, val issues: List<String>)
