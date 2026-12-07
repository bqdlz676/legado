package io.legado.app.core.host.brushshaftform

/**
 * 笔杆形制注记模型：由杆长、杆径、笔头长推握位长度、笔头锥度与含墨容量估计，纯 JVM 纯双精度。
 *
 * 为什么用 Double：制笔量度以毫米计，锥度与容量含小数；整数量会丢掉笔锋粗细的区分度，
 * 故入参与产出一律 Double，NaN 与越界在宿主件收口为归因，不在模型内抛异常。
 */

/** 形制归因：READY 正常；SHAFT_ZERO 杆长为零；DIAMETER_ZERO 杆径为零；OUT_OF_RANGE 越界；INVALID 非法入参。 */
enum class FormReason {
    READY,
    SHAFT_ZERO,
    DIAMETER_ZERO,
    OUT_OF_RANGE,
    INVALID,
}

/**
 * 形制结论（全部确定值，禁 null 兜底）。
 *
 * @property reason 形制归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落形制注记。
 * @property shaftLength 入参杆长（毫米，原值回显）。
 * @property shaftDiameter 入参杆径（毫米，原值回显）。
 * @property tipLength 入参笔头长（毫米，原值回显）。
 * @property gripLength 握位长度（毫米）= 杆长 × 握位占比。
 * @property tipTaper 笔头锥度 = 笔头长 / 杆径（杆径为零时记 0，避免除零）。
 * @property inkCapacity 含墨容量估计（立方毫米，按圆台锥体积估）。
 * @property reasonCode 归因码：常规为 0，非法与零值各占一码。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val shaftLength: Double,
    val shaftDiameter: Double,
    val tipLength: Double,
    val gripLength: Double,
    val tipTaper: Double,
    val inkCapacity: Double,
    val reasonCode: Int,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [BrushshaftformHost]。 */
sealed interface FormEvent {

    /** 按杆长、杆径、笔头长注记；负值与 NaN 落 Failed，零值落 Empty，越界落 Degraded。 */
    data class Inspect(
        val shaftLength: Double,
        val shaftDiameter: Double,
        val tipLength: Double,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形制结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；SHAFT_ZERO 杆长为零；DIAMETER_ZERO 杆径为零；OUT_OF_RANGE 越界；INVALID 非法。 */
enum class FormMark {
    READY,
    SHAFT_ZERO,
    DIAMETER_ZERO,
    OUT_OF_RANGE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 越界；Empty 零值；Failed 非法入参。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
