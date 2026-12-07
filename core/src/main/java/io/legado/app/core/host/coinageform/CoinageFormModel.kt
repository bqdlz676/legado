package io.legado.app.core.host.coinageform

/**
 * 钱形几何包：输入钱径/穿径/厚度，推算有效面积、周长与单枚重量估算。
 * 单位约定：线性尺寸一律毫米，重量克；密度按材料枚举给出，避免调用方塞裸常数。
 * 适用条件：平板圆钱近似模型，未计郭缘隆起、磨耗与铸造偏平；异形钱需另走专用模型。
 */

/** 铸币材料密度表（g/cm³）：古钱以青铜为主，铁/铅/银为换铸材质，密度不同重量不可互代。 */
enum class CoinageMaterial(
    val densityGPerCm3: Double,
    val label: String,
) {
    BRONZE(8.96, "青铜"),
    IRON(7.87, "铁"),
    LEAD(11.34, "铅"),
    SILVER(10.49, "银");
}

/** 廓型分级：按厚度与钱径之比判厚型/常规/薄型，供馆藏归类与重量复核。 */
enum class CoinageFormProfile(val label: String, val upperRatio: Double) {
    THICK("厚型", 0.12),
    REGULAR("常规", 0.07),
    THIN("薄型", 0.0);
}

/** 几何估算入参规格：厚度与直径同单位；材料缺省青铜，适配常规出土铜钱估算。 */
data class CoinageFormSpec(
    val diameterMm: Double,
    val holeMm: Double,
    val thicknessMm: Double,
    val material: CoinageMaterial = CoinageMaterial.BRONZE,
)

/** 越界错误码：全部走码值回执，Host 层不抛异常，便于上层按码分流展示与对账。 */
enum class CoinageFormError(val code: String, val reason: String) {
    OK("F00", "估算成立"),
    E_DIM_NON_FINITE("F01", "尺寸含 NaN 或无穷大"),
    E_DIAMETER_NON_POSITIVE("F02", "钱径必须大于零"),
    E_HOLE_NEGATIVE("F03", "穿径不得为负"),
    E_HOLE_GE_DIAMETER("F04", "穿径不得大于等于钱径"),
    E_THICKNESS_NON_POSITIVE("F05", "厚度必须大于零"),
}

/** 估算结果：失败时数值字段兜底为 0.0，错误码随行，保证调用方取到确定对象。 */
data class CoinageFormResult(
    val diameterMm: Double,
    val holeMm: Double,
    val thicknessMm: Double,
    val material: CoinageMaterial,
    val solidAreaMm2: Double,
    val holeAreaMm2: Double,
    val areaMm2: Double,
    val areaCm2: Double,
    val outerPerimeterMm: Double,
    val innerPerimeterMm: Double,
    val volumeMm3: Double,
    val weightG: Double,
    val holeRatio: Double,
    val thicknessRatio: Double,
    val profile: CoinageFormProfile,
    val error: CoinageFormError,
)

/** 两枚钱的重量对照：差值正为本枚更重，负为更轻，供串钞排序与合范比对。 */
data class CoinageFormComparison(
    val baseWeightG: Double,
    val otherWeightG: Double,
    val deltaG: Double,
    val heavier: Boolean,
)

/** 宿主状态机：Idle 待估；Ready 持最近一次成功结果；Failed 持错误码与原始入参。 */
sealed class CoinageFormState {
    data object Idle : CoinageFormState()
    data class Ready(val result: CoinageFormResult) : CoinageFormState()
    data class Failed(
        val error: CoinageFormError,
        val diameterMm: Double,
        val holeMm: Double,
        val thicknessMm: Double,
    ) : CoinageFormState()
}

/** 宿主动作：Measure 发起一次几何估算；Reset 清空状态回到 Idle。 */
sealed class CoinageFormAction {
    data class Measure(
        val diameterMm: Double,
        val holeMm: Double,
        val thicknessMm: Double,
    ) : CoinageFormAction()
    data object Reset : CoinageFormAction()
}

/** 校验边界与换算常量：集中在本对象一处，后续改口径只动这里，避免散落 Host。 */
object CoinageFormRules {
    const val MIN_DIAMETER_MM: Double = 0.0
    const val MIN_HOLE_MM: Double = 0.0
    const val MIN_THICKNESS_MM: Double = 0.0
    const val CM3_PER_MM3: Double = 0.001
    const val CM2_PER_MM2: Double = 0.01
    const val MINT_TOLERANCE: Double = 0.08
}
