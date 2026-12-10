package io.legado.app.core.host.compassdialform

/**
 * 盘面形制模型：输入盘径、圈数、刻度数，推算每刻弧长、字圈环宽与盘面面积。
 *
 * 口径（航海罗盘工艺注记）：
 * - 盘面按正圆处理，周长 = π × 直径；每刻弧长 = 周长 / 刻度数；
 * - 字圈环宽 = 半径 / 圈数，即把半径方向均分为若干字圈带；
 * - 盘面面积 = π × 半径²。
 * 越界一律收口为错误码对象，不抛异常；除零已由入参正数校验先行拦截。
 */

/** 形制入参：
 *  @param diameterMm 盘径，单位毫米，必须为有限正值；
 *  @param ringCount 字圈圈数，必须为正整数；
 *  @param tickCount 刻度数，必须为正整数。
 */
data class CompassDialFormSpec(
    val diameterMm: Double,
    val ringCount: Int,
    val tickCount: Int
) {
    /** 结构合理性：圈数与刻度数是否为正整数；盘径另行由 Host 校验。
     *  适用条件：调用方在进入 Host 之前做轻量预检，不替代 Host 的完整校验。 */
    fun isPlausibleStructure(): Boolean = ringCount > 0 && tickCount > 0
}

/** 形制推算结果量：
 *  @param radiusMm 半径 = 盘径 / 2；
 *  @param circumferenceMm 周长 = π × 盘径；
 *  @param arcPerTickMm 每刻弧长 = 周长 / 刻度数；
 *  @param ringWidthMm 字圈环宽 = 半径 / 圈数；
 *  @param dialAreaMm2 盘面面积 = π × 半径²。
 */
data class CompassDialFormMeasure(
    val radiusMm: Double,
    val circumferenceMm: Double,
    val arcPerTickMm: Double,
    val ringWidthMm: Double,
    val dialAreaMm2: Double
) {
    /** 字圈宽窄比：环宽 / 半径，比值越小字圈排布越密；空量回落 0.0。
     *  适用条件：半径已为正；注记层用它比较不同盘面的字圈疏密。 */
    fun ringWidthRatio(): Double {
        if (radiusMm <= 0.0) return 0.0
        return ringWidthMm / radiusMm
    }

    companion object {
        /** 空量：错误回落时使用，字段全部归零，杜绝半初始化对象。 */
        val Empty: CompassDialFormMeasure = CompassDialFormMeasure(0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

/** 错误码：0 为推算成功，其余为入参越界。 */
enum class CompassDialFormCode(val code: Int, val reason: String) {
    /** 推算成功。 */
    OK(0, "形制推算成功"),

    /** 盘径为 NaN，无法参与几何计算。 */
    ERR_DIAMETER_NAN(1, "盘径为 NaN"),

    /** 盘径为无穷大，超出工艺可刻范围。 */
    ERR_DIAMETER_INF(2, "盘径为无穷大"),

    /** 盘径非正或低于可加工下限：零/负构不成圆面，极微件交兜底包处置。 */
    ERR_DIAMETER_NONPOS(3, "盘径未达可加工下限（零/负/极微件）"),

    /** 盘径超出最大可加工上限。 */
    ERR_DIAMETER_TOO_LARGE(4, "盘径超出上限"),

    /** 圈数非正：无法均分半径方向。 */
    ERR_RING_INVALID(5, "圈数必须为正整数"),

    /** 圈数超过字圈排布上限。 */
    ERR_RING_TOO_MANY(6, "圈数超出上限"),

    /** 刻度数非正：除零保护的首要拦截项。 */
    ERR_TICK_INVALID(7, "刻度数必须为正整数"),

    /** 刻度数超过刻线密度上限。 */
    ERR_TICK_TOO_MANY(8, "刻度数超出上限"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(9, "内部兜底，不应到达");

    companion object {
        /** 按码反查枚举；未知名回落内部兜底。 */
        fun fromCode(code: Int): CompassDialFormCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 形制结果：
 *  @param ok 是否推算成功；
 *  @param code 错误码；
 *  @param message 人读说明；
 *  @param spec 原始入参；
 *  @param measure 推算量，失败时为 [CompassDialFormMeasure.Empty]。
 */
data class CompassDialFormResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val spec: CompassDialFormSpec,
    val measure: CompassDialFormMeasure
) {
    companion object {
        /** 错误工厂：量回落空量，榜单与注记层都不会拿到 null。 */
        fun error(
            code: CompassDialFormCode,
            spec: CompassDialFormSpec
        ): CompassDialFormResult {
            return CompassDialFormResult(
                ok = false,
                code = code.code,
                message = code.reason,
                spec = spec,
                measure = CompassDialFormMeasure.Empty
            )
        }

        /** 成功工厂：填入推算量。 */
        fun success(
            spec: CompassDialFormSpec,
            measure: CompassDialFormMeasure
        ): CompassDialFormResult {
            return CompassDialFormResult(
                ok = true,
                code = CompassDialFormCode.OK.code,
                message = CompassDialFormCode.OK.reason,
                spec = spec,
                measure = measure
            )
        }
    }

    /** 是否拿到有效推算量。 */
    fun isMeasured(): Boolean = ok

    /** 盘面面积；失败回落 0.0。 */
    fun area(): Double = measure.dialAreaMm2

    /** 每刻弧长；失败回落 0.0。 */
    fun arcPerTick(): Double = measure.arcPerTickMm
}

/** 形制常量：工艺上下限与几何系数写死在此处，避免散落硬编码。 */
object CompassDialFormConstants {
    /** 盘径下限（毫米）：低于此值视为极微件，交兜底包处理。 */
    const val MIN_DIAMETER_MM: Double = 1.0e-6

    /** 盘径上限（毫米）：超过此值视为极巨件，交兜底包处理。 */
    const val MAX_DIAMETER_MM: Double = 10000.0

    /** 圈数上限：字圈过窄则刻字不可辨。 */
    const val MAX_RING_COUNT: Int = 24

    /** 刻度数上限：刻线过密则线糊成圈。 */
    const val MAX_TICK_COUNT: Int = 720
}
