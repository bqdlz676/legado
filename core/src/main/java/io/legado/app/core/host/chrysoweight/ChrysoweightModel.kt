package io.legado.app.core.host.chrysoweight

/**
 * 菊瓣压深配重模型：压深与纸厚推凸高、是否压穿与建议压深，纯 JVM 纯整数。
 *
 * 为什么阈值走纸厚 3/5：压深超过纸厚五分之三即有压穿风险，阈值用整数商落档。
 */

/** 配重归因：READY 压深安全；PIERCED 压穿风险；THICKNESS_ZERO 纸厚为零；INVALID 入参非法。 */
enum class PressReason {
    READY,
    PIERCED,
    THICKNESS_ZERO,
    INVALID,
}

/**
 * 压深配重结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配重归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可安全压印。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 凸高 = 纸厚 − 压深（压深超纸厚时兜底为 0）。
 * @property pierced 压深是否超过纸厚 3/5、判压穿。
 * @property suggestedDepth 建议压深 = 纸厚 × 3 / 5（整数商）。
 */
data class PressResolution(
    val reason: PressReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val pierced: Boolean,
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层发动作，配重规则收口在 [ChrysoweightHost]。 */
sealed interface PressEvent {

    /** 按压深、纸厚配重；负值落 Failed，纸厚为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : PressEvent

    /** 复位：清空配重结论（累计统计不清零）。 */
    data object Reset : PressEvent
}

/** 收口标记：READY 安全；PIERCED 压穿；THICKNESS_ZERO 纸厚为零；INVALID 入参非法。 */
enum class PressMark {
    READY,
    PIERCED,
    THICKNESS_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 安全；Degraded 压穿；Empty 纸厚为零；Failed 入参非法。 */
sealed interface PressStage {

    data object Ready : PressStage

    data object Degraded : PressStage

    data object Empty : PressStage

    data object Failed : PressStage
}
