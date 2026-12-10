package io.legado.app.core.host.moldbreakblank

/**
 * 六种兜底注记：空篆模、零槽宽、负纹路总长、全 NaN、极巨、极微。
 * 每种输入都返回确定对象，禁止 null、禁止抛异常；坏值经钳位或替换后给出安全数值。
 */

/** 兜底类别：与六个工厂方法一一对应，便于统计层按类归集。 */
enum class BlankKind(val label: String) {
    EMPTY_MOLD("空篆模"),
    ZERO_GROOVE("零槽宽"),
    NEGATIVE_LENGTH("负纹路总长"),
    ALL_NAN("参数全 NaN"),
    OVER_LIMIT("极巨超上限"),
    UNDER_LIMIT("极微低于下限")
}

/** 量程常量：与形制包口径一致，兜底钳位不得超出该量程。 */
object BlankConst {
    const val DIAMETER_MIN = 10.0
    const val DIAMETER_MAX = 120.0
    const val LENGTH_MIN = 1.0
    const val LENGTH_MAX = 600.0
    const val WIDTH_MIN = 0.5
    const val WIDTH_MAX = 6.0
    // 全 NaN 替换用默认样例：常规 30 mm 径、120 mm 槽线、1.5 mm 槽宽。
    const val DEFAULT_DIAMETER = 30.0
    const val DEFAULT_LENGTH = 120.0
    const val DEFAULT_WIDTH = 1.5
    // 极巨样例：远超上限，用于验证钳位到 MAX 而非直接放行。
    const val GIANT_DIAMETER = 9999.0
    const val GIANT_LENGTH = 99999.0
    const val GIANT_WIDTH = 99.0
    // 极微样例：负值低于下限，用于验证钳位到 MIN。
    const val TINY_DIAMETER = -5.0
    const val TINY_LENGTH = -3.0
    const val TINY_WIDTH = -0.2
    // 工艺换算常量：与形制包同口径，兜底包独立持有一份以保持模块自洽。
    const val POWDER_DENSITY = 0.00082
    const val BURN_SPEED = 0.9
    const val PRESS_SEGMENT = 25.0
}

/** 缺陷严重度：空态是合法空态不修回；可修回指钳位到量程；安全兜底指替换默认样例。 */
enum class DefectSeverity(val label: String) {
    EMPTY_STATE("空态"),
    RECOVERABLE("可修回"),
    SAFE_FALLBACK("安全兜底")
}

/** 兜底结果：几何量已钳位或替换，换算量为非负确定值；recovered 表示坏值是否被修回。 */
data class BlankResult(
    val kind: BlankKind,
    val diameterMm: Double,
    val lineLengthMm: Double,
    val grooveWidthMm: Double,
    val powderGrams: Double,
    val burnMinutes: Double,
    val pressTimes: Int,
    val recovered: Boolean,
    val message: String
)

/** 兜底换算纯函数：全部先判分母与非正，保证零槽宽、负长等极端输入不产生除零或负值。 */
object BlankMath {

    // 钳位到 [min, max]：非有限值先回落默认值再钳位，NaN 比较恒假会漏放。
    fun clamp(v: Double, min: Double, max: Double, fallback: Double): Double {
        val base = if (v.isFinite()) v else fallback
        return Math.max(min, Math.min(max, base))
    }

    // 槽深：0.6 倍槽宽限幅 0.8–2.0；槽宽已钳位为正，此处仍判一次兜底。
    fun depth(width: Double): Double {
        if (width <= 0.0) return 0.0
        val raw = 0.6 * width
        return Math.max(0.8, Math.min(2.0, raw))
    }

    // 粉量：体积非正返回零；密度为工艺常量且为正，双保险判一次。
    fun powder(length: Double, width: Double, depth: Double): Double {
        val volume = length * width * depth
        if (volume <= 0.0 || BlankConst.POWDER_DENSITY <= 0.0) return 0.0
        return volume * BlankConst.POWDER_DENSITY
    }

    // 燃时：长度非正或速率非正返回零，杜绝除零。
    fun minutes(length: Double): Double {
        if (length <= 0.0 || BlankConst.BURN_SPEED <= 0.0) return 0.0
        return length / BlankConst.BURN_SPEED
    }

    // 压次数：长度非正记零次，否则按段向上取整。
    fun presses(length: Double): Int {
        if (length <= 0.0) return 0
        return kotlin.math.ceil(length / BlankConst.PRESS_SEGMENT).toInt()
    }
}
