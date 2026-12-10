package io.legado.app.core.host.netmeshstep

/**
 * 结网分阶模块的数据契约。
 * 五阶工艺顺序：络线 → 起头 → 结目 → 上纲 → 装坠；按网目尺寸落阶，
 * 四档边界切出五段区间，区间归属在本契约内写死，测试与宿主共用同一口径。
 */

/** 分阶输入规格：只取网目尺寸（毫米），落阶判定不依赖网身长宽。 */
data class StepSpec(
    val meshMm: Double
)

/** 五阶工艺枚举：index 即工序先后顺序，lower/upper 为该档目径区间，左闭右开。 */
enum class StepStage(
    val index: Int,
    val label: String,
    val lowerMm: Double,
    val upperMm: Double
) {
    /** 阶 0：络线，极细目，先理线备料。 */
    SPOOL(0, "络线", Double.NEGATIVE_INFINITY, 2.0),

    /** 阶 1：起头，细目，起网头排目。 */
    START(1, "起头", 2.0, 8.0),

    /** 阶 2：结目，中目，逐目打结成型。 */
    KNOT(2, "结目", 8.0, 20.0),

    /** 阶 3：上纲，粗目，目片穿上纲绳。 */
    HEADROPE(3, "上纲", 20.0, 40.0),

    /** 阶 4：装坠，极粗目，纲下装坠子。 */
    SINKER(4, "装坠", 40.0, Double.POSITIVE_INFINITY)
}

/** 判码：非法目径走码值，不抛异常；有限性先于边界判断。 */
sealed class StepErrorCode {
    /** 目径为 NaN 或无穷大，区间比较无意义。 */
    object MeshNotFinite : StepErrorCode()

    /** 目径非正：目径必须大于零才能落阶。 */
    object MeshNonPositive : StepErrorCode()

    /** 目径超上限：超出结网工艺注记口径。 */
    object MeshOverLimit : StepErrorCode()

    /** 目径低于下限：细目工艺无法保证。 */
    object MeshBelowLimit : StepErrorCode()
}

/** 落阶画像：记录命中的阶、区间边界与是否正压在边界值上。 */
data class StageProfile(
    val stage: StepStage,
    val meshMm: Double,
    val lowerBoundMm: Double,
    val upperBoundMm: Double,
    /** 是否恰好等于某档下界：边界值归属在此显式标注，便于验收核对。 */
    val onLowerBoundary: Boolean
)

/** 宿主状态机：待处理 / 落阶就绪 / 判码失败，三态互斥。 */
sealed class StepState {
    /** 尚未输入规格的初始态。 */
    object Idle : StepState()

    /** 落阶成功，携带阶与画像。 */
    data class Assigned(val profile: StageProfile) : StepState()

    /** 判码失败，携带错误码与可读原因。 */
    data class Failed(val code: StepErrorCode, val reason: String) : StepState()
}

/** 分阶口径常量：上下限与四档边界集中在此，改口径只动这一处。 */
object StepLimits {
    /** 目径下限：低于此值判细目越界。 */
    const val MIN_MESH_MM: Double = 0.1

    /** 目径上限：高于此值判粗目越界。 */
    const val MAX_MESH_MM: Double = 500.0

    /** 边界一：2.0，恰等于此值归入起头阶（左闭）。 */
    const val BOUNDARY_1: Double = 2.0

    /** 边界二：8.0，恰等于此值归入结目阶（左闭）。 */
    const val BOUNDARY_2: Double = 8.0

    /** 边界三：20.0，恰等于此值归入上纲阶（左闭）。 */
    const val BOUNDARY_3: Double = 20.0

    /** 边界四：40.0，恰等于此值归入装坠阶（左闭）。 */
    const val BOUNDARY_4: Double = 40.0
}
