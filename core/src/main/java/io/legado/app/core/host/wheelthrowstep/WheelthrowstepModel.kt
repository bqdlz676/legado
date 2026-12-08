package io.legado.app.core.host.wheelthrowstep

import kotlin.math.isNaN

/**
 * 拉坯分阶注记（wheelthrowstep）。
 * 把一件坯体的壁厚归入揉泥、拉坯、修坯、施釉、装窑五个工序阶，并给出四档壁厚档级。
 * 适用条件：壁厚指器壁最厚处的实测毫米数；未成形泥团不参与壁厚分档，直接归揉泥阶。
 */

/** 工序阶：五阶沿成形顺序排列，order 为工序先后序号，标签用于界面与统计回显。 */
enum class WheelthrowStage(val label: String, val order: Int) {
    /** 揉泥：泥团尚未上轮成形，壁厚无意义。 */
    KNEAD("揉泥", 0),

    /** 拉坯：粗坯壁厚，器形刚立起。 */
    THROW("拉坯", 1),

    /** 修坯：半干坯体削薄，外壁找平。 */
    TRIM("修坯", 2),

    /** 施釉：坯体已修到薄胎，待上釉。 */
    GLAZE("施釉", 3),

    /** 装窑：薄胎精修完毕，可入窑。 */
    LOAD("装窑", 4);

    /** 下一阶：已到装窑时返回 null，表示工序到头；用于工序推进提示。 */
    fun next(): WheelthrowStage? = WheelthrowStage.values().getOrNull(order + 1)

    /** 上一阶：已在揉泥时返回 null。 */
    fun previous(): WheelthrowStage? = WheelthrowStage.values().getOrNull(order - 1)

    /** 是否晚于另一阶：按工序序号比较，与壁厚档位无关。 */
    fun isLaterThan(other: WheelthrowStage): Boolean = order > other.order

    companion object {
        /** 五阶标签按工序顺序排列，供筛选项与图例直接取用。 */
        fun labels(): List<String> = WheelthrowStage.values().map { it.label }
    }
}

/** 壁厚四档：与拉坯之后的四个阶一一对应；揉泥阶不设档。 */
enum class WheelthrowBand(val label: String) {
    /** 厚坯：拉坯阶壁厚。 */
    THICK("厚坯"),

    /** 中坯：修坯阶壁厚。 */
    MEDIUM("中坯"),

    /** 薄坯：施釉阶壁厚。 */
    THIN("薄坯"),

    /** 精坯：装窑阶壁厚。 */
    FINE("精坯")
}

/** 分阶输入规格：壁厚毫米；formed 表示泥团是否已上轮拉出器形。 */
data class WheelthrowstepSpec(
    val wallThicknessMm: Double,
    val formed: Boolean
) {
    /** 壁厚为 NaN 无法参与比较，必须在分阶前拦截。 */
    fun hasNan(): Boolean = wallThicknessMm.isNaN()

    /** 壁厚为正：非正器壁没有物理意义，先于区间检查拦截。 */
    fun wallPositive(): Boolean = wallThicknessMm > 0.0

    /** 壁厚落在可成形区间：上限以上视为测量或录入错误。 */
    fun wallInRange(): Boolean =
        wallThicknessMm > 0.0 && wallThicknessMm <= WheelthrowstepBounds.THICKNESS_MAX_MM
}

/** 错误码：非法壁厚统一枚举表达，宿主层不抛异常。 */
enum class WheelthrowstepErrorCode(val label: String) {
    /** 壁厚为 NaN */
    NAN_THICKNESS("壁厚NaN"),

    /** 壁厚小于等于零，没有物理器壁 */
    NON_POSITIVE_THICKNESS("壁厚非正"),

    /** 壁厚超出可成形上限，测量值或录入有误 */
    THICKNESS_OUT_OF_RANGE("壁厚越界")
}

/** 分阶结果：工序阶、壁厚档与实测壁厚一并保留，便于追溯落阶依据。 */
data class WheelthrowstepResult(
    val stage: WheelthrowStage,
    val band: WheelthrowBand?,
    val wallThicknessMm: Double
) {
    /** 是否带有壁厚档：揉泥阶未成形，档级为空。 */
    fun hasBand(): Boolean = band != null

    /** 工序序号透传：供统计排序与进度条定位，不必再反向查枚举。 */
    val stageOrder: Int
        get() = stage.order
}

/** 宿主状态：Assigned 出落阶结果，Invalid 带错误码，Empty 表示尚未收到规格。 */
sealed class WheelthrowstepState {
    /** 落阶成功。 */
    data class Assigned(
        val spec: WheelthrowstepSpec,
        val result: WheelthrowstepResult
    ) : WheelthrowstepState()

    /** 落阶失败。 */
    data class Invalid(
        val code: WheelthrowstepErrorCode,
        val message: String
    ) : WheelthrowstepState()

    /** 初始空态。 */
    data object Empty : WheelthrowstepState()
}

/** 宿主事件：Classify 触发一次落阶，Reset 回到空态。 */
sealed class WheelthrowstepEvent {
    data class Classify(val spec: WheelthrowstepSpec) : WheelthrowstepEvent()
    data object Reset : WheelthrowstepEvent()
}

/**
 * 壁厚边界常量。
 * 边界归属写死：6.0 归拉坯、3.5 归修坯、2.2 归施釉，区间一律左闭右开。
 * 理由：壁厚测量在边界附近有 ±0.1 毫米误差，归厚侧（更靠前的阶）可避免同一件坯在两阶之间反复跳档；
 * 若两侧各归一半，边界样品会随测量抖动在统计里重复计数。
 */
object WheelthrowstepBounds {
    /** 拉坯/修坯边界（毫米）：等于本值归拉坯。 */
    const val THROW_MIN_MM: Double = 6.0

    /** 修坯/施釉边界（毫米）：等于本值归修坯。 */
    const val TRIM_MIN_MM: Double = 3.5

    /** 施釉/装窑边界（毫米）：等于本值归施釉。 */
    const val GLAZE_MIN_MM: Double = 2.2

    /** 壁厚可成形上限（毫米）：超过视为测量或录入错误。 */
    const val THICKNESS_MAX_MM: Double = 30.0

    /** 拉坯档壁厚区间描述，供界面边界说明直接取用。 */
    fun throwBandText(): String = "[$THROW_MIN_MM, $THICKNESS_MAX_MM] 毫米"

    /** 修坯档壁厚区间描述。 */
    fun trimBandText(): String = "[$TRIM_MIN_MM, $THROW_MIN_MM) 毫米"

    /** 施釉档壁厚区间描述。 */
    fun glazeBandText(): String = "[$GLAZE_MIN_MM, $TRIM_MIN_MM) 毫米"

    /** 精坯档壁厚区间描述：左边界为零，不含零值本身。 */
    fun fineBandText(): String = "(0, $GLAZE_MIN_MM) 毫米"
}
