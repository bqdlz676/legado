package io.legado.app.core.host.padlockform

/**
 * 锁具体形配比模型：锁体尺寸、簧片数、匙齿数推互开率、插入深度、破坏力矩估算。
 *
 * 为什么只做器物形制注记：本层不碰开锁机构与真实锁具安全评级，只把可数的形制参数
 * 折算成可比较的相对量级；所有越界输入走归因码，不抛异常。
 */

/** 配比归因：READY 形制齐备；BODY_ZERO 锁体尺寸为零；SPRING_ZERO 簧片为零；TOOTH_ZERO 匙齿为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    BODY_ZERO,
    SPRING_ZERO,
    TOOTH_ZERO,
    INVALID,
}

/**
 * 形制配比结论（禁 null 兜底，缺量级处用 0）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否形制齐备可估算。
 * @property bodyLength 锁体长（入参原值，毫米）。
 * @property bodyWidth 锁体宽（入参原值，毫米）。
 * @property springCount 簧片数（入参原值）。
 * @property toothCount 匙齿数（入参原值）。
 * @property comboCount 齿数组合数，超过 1e6 截断到上限，防幂运算溢出。
 * @property comboCapped 组合数是否触顶截断。
 * @property collisionRate 互开率 = 1 / 组合数；组合数为零时取 0，不做除零。
 * @property insertionDepth 插入深度估算（毫米，整数商）。
 * @property breakTorque 破坏力矩估算（相对单位，整数，触顶截断）。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val bodyLength: Int,
    val bodyWidth: Int,
    val springCount: Int,
    val toothCount: Int,
    val comboCount: Int,
    val comboCapped: Boolean,
    val collisionRate: Double,
    val insertionDepth: Int,
    val breakTorque: Int,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [PadlockformHost]。 */
sealed interface FormEvent {

    /** 按锁体尺寸、簧片数、匙齿数估算；负值落 Failed，零值落 Empty，齐备落 Ready。 */
    data class Inspect(
        val bodyLength: Int,
        val bodyWidth: Int,
        val springCount: Int,
        val toothCount: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；BODY_ZERO 锁体零；SPRING_ZERO 簧片零；TOOTH_ZERO 匙齿零；INVALID 非法。 */
enum class FormMark {
    READY,
    BODY_ZERO,
    SPRING_ZERO,
    TOOTH_ZERO,
    INVALID,
}

/** 宿主显式三态：Ready 齐备；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
