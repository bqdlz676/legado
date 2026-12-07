package io.legado.app.core.host.warfireblank

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 边界输入兜底 Host。
 * 适用条件：六种边界输入全部返回确定对象；禁止 null、禁止抛异常。
 * 职责：按情形归一化（钳制/封顶/零值替换），再给出口径一致的视距兜底值。
 */
object WarfireBlankHost {

    /** 高度封顶：现实墩台不可能超万米，超出按封顶计，避免极巨值压垮后续测算。 */
    private const val HEIGHT_CAP_M = 10_000.0

    /** 燃料封顶：与高度同口径，防止极巨燃料参与根式放大。 */
    private const val FUEL_CAP_KG = 10_000.0

    /** 极微阈值：低于该量级按机器零处理，避免浮点噪声撑出虚假视距。 */
    private const val TINY_EPS = 1.0e-9

    /** 视距系数 3.57：与 beacontowerform 同一几何视距折算口径。 */
    private const val VIEW_COEF = 3.57

    /**
     * 主入口：按 cause 分派六条兜底路径；未登记 cause 走通用归一化。
     * 为什么按 cause 分派：六种边界语义不同（缺省/录错/丢读数/超量程），处置口径必须分开注释。
     */
    fun resolve(input: BlankInput): BlankResult {
        return when (input.cause) {
            "empty" -> resolveEmpty()
            "zeroFuel" -> resolveZeroFuel(input)
            "negativeHeight" -> resolveNegativeHeight(input)
            "allNaN" -> resolveAllNaN()
            "huge" -> resolveHuge(input)
            "tiny" -> resolveTiny(input)
            else -> resolveGeneric(input)
        }
    }

    /** 空墩台：台高燃料皆零，视距归零，标记不安全待补录。 */
    private fun resolveEmpty(): BlankResult {
        val view = viewDistance(0.0, 0.5)
        return BlankResult(
            handled = true,
            statusCode = BlankCode.EMPTY,
            heightM = 0.0,
            fuelKg = 0.0,
            weather = 0.5,
            viewDistanceKm = view,
            safe = false,
            note = "空墩台：按零输入兜底，未抛出异常"
        )
    }

    /** 零燃料：墩台可用但无法举烽；视距仍按台高给出，燃烧相关字段归零。 */
    private fun resolveZeroFuel(input: BlankInput): BlankResult {
        val h = finiteOrZero(input.height)
        val w = clampWeather(input.weather)
        return BlankResult(
            handled = true,
            statusCode = BlankCode.ZERO_FUEL,
            heightM = h,
            fuelKg = 0.0,
            weather = w,
            viewDistanceKm = viewDistance(h, w),
            safe = true,
            note = "零燃料：保留台高视距，燃料按零计"
        )
    }

    /** 负高度：录入错误钳制为零；视距归零，标记已纠正但不安全。 */
    private fun resolveNegativeHeight(input: BlankInput): BlankResult {
        val h = max(finiteOrZero(input.height), 0.0)
        val f = capFuel(finiteOrZero(input.fuel))
        val w = clampWeather(input.weather)
        return BlankResult(
            handled = true,
            statusCode = BlankCode.NEG_HEIGHT,
            heightM = h,
            fuelKg = f,
            weather = w,
            viewDistanceKm = viewDistance(h, w),
            safe = false,
            note = "负高度：已钳制为零并保留燃料读数"
        )
    }

    /** 全 NaN：读数丢失，三项全部替换为零值与中性天气，不参与开方。 */
    private fun resolveAllNaN(): BlankResult {
        return BlankResult(
            handled = true,
            statusCode = BlankCode.ALL_NAN,
            heightM = 0.0,
            fuelKg = 0.0,
            weather = 0.5,
            viewDistanceKm = 0.0,
            safe = false,
            note = "全 NaN：按零值兜底，等待传感重采"
        )
    }

    /** 极巨：高度燃料封顶到量程内；视距按封顶高度给出，标记超量程已裁。 */
    private fun resolveHuge(input: BlankInput): BlankResult {
        val h = min(max(finiteOrZero(input.height), 0.0), HEIGHT_CAP_M)
        val f = min(max(finiteOrZero(input.fuel), 0.0), FUEL_CAP_KG)
        val w = clampWeather(input.weather)
        return BlankResult(
            handled = true,
            statusCode = BlankCode.HUGE,
            heightM = h,
            fuelKg = f,
            weather = w,
            viewDistanceKm = viewDistance(h, w),
            safe = false,
            note = "极巨输入：已封顶到量程上限"
        )
    }

    /** 极微：低于阈值按零处理；视为退化可用，视距归零。 */
    private fun resolveTiny(input: BlankInput): BlankResult {
        val h = if (input.height < TINY_EPS) 0.0 else finiteOrZero(input.height)
        val f = if (input.fuel < TINY_EPS) 0.0 else finiteOrZero(input.fuel)
        val w = clampWeather(input.weather)
        return BlankResult(
            handled = true,
            statusCode = BlankCode.TINY,
            heightM = h,
            fuelKg = f,
            weather = w,
            viewDistanceKm = viewDistance(h, w),
            safe = true,
            note = "极微输入：按机器零处理"
        )
    }

    /** 通用归一化：未登记情形也走同一套钳制，保证任何入参都有确定出口。 */
    private fun resolveGeneric(input: BlankInput): BlankResult {
        val h = min(max(finiteOrZero(input.height), 0.0), HEIGHT_CAP_M)
        val f = min(max(finiteOrZero(input.fuel), 0.0), FUEL_CAP_KG)
        val w = clampWeather(input.weather)
        return BlankResult(
            handled = true,
            statusCode = 0,
            heightM = h,
            fuelKg = f,
            weather = w,
            viewDistanceKm = viewDistance(h, w),
            safe = h > 0.0 && f > 0.0,
            note = "通用归一化：钳制到量程内"
        )
    }

    /** NaN 与无穷替换为零；有限值原样返回。 */
    private fun finiteOrZero(value: Double): Double = if (value.isFinite()) value else 0.0

    /** 天气系数钳到 0~1；NaN 取中性 0.5。 */
    private fun clampWeather(weather: Double): Double {
        if (weather.isNaN()) return 0.5
        return max(0.0, min(1.0, weather))
    }

    /** 燃料封顶；负值先归零再封顶。 */
    private fun capFuel(fuel: Double): Double = min(max(fuel, 0.0), FUEL_CAP_KG)

    /** 视距兜底公式：几何视距乘天气折减；输入已归一化，结果必为有限值。 */
    private fun viewDistance(height: Double, weather: Double): Double {
        val geometric = VIEW_COEF * sqrt(max(height, 0.0))
        val factor = 0.55 + 0.45 * weather
        return geometric * factor
    }

    /**
     * 健全度检查：数值无 NaN/无穷、未超量程、可上屏（安全且视距有限）。
     * displayable 比 safe 多一层有限性校验，避免把兜底零值误当正常数据展示。
     */
    fun check(result: BlankResult): BlankCheck {
        val allFinite = result.heightM.isFinite() && result.fuelKg.isFinite() &&
            result.weather.isFinite() && result.viewDistanceKm.isFinite()
        val withinRange = result.heightM in 0.0..HEIGHT_CAP_M &&
            result.fuelKg in 0.0..FUEL_CAP_KG
        val displayable = allFinite && withinRange && result.safe
        return BlankCheck(allFinite, withinRange, displayable)
    }

    /** cause 到状态码的对照表；未登记 cause 返回 0，分派与测试共用此口径。 */
    fun expectedCode(cause: String): Int = when (cause) {
        BlankCause.EMPTY -> BlankCode.EMPTY
        BlankCause.ZERO_FUEL -> BlankCode.ZERO_FUEL
        BlankCause.NEG_HEIGHT -> BlankCode.NEG_HEIGHT
        BlankCause.ALL_NAN -> BlankCode.ALL_NAN
        BlankCause.HUGE -> BlankCode.HUGE
        BlankCause.TINY -> BlankCode.TINY
        else -> 0
    }

    /** 六种标准边界输入清单：供验收批量遍历，保证六种口径都被走到。 */
    fun allCases(): List<BlankInput> = listOf(
        BlankInput.empty(),
        BlankInput.zeroFuel(),
        BlankInput.negativeHeight(),
        BlankInput.allNaN(),
        BlankInput.huge(),
        BlankInput.tiny()
    )

    /** 是否极微：非 NaN 且落在 0~阈值内；NaN 不归极微，走全 NaN 路径。 */
    internal fun isTiny(value: Double): Boolean =
        value.isFinite() && value >= 0.0 && value <= TINY_EPS

    /** 是否极巨：非 NaN 且超量程封顶线。 */
    internal fun isHuge(value: Double, cap: Double): Boolean =
        value.isFinite() && value > cap
}
