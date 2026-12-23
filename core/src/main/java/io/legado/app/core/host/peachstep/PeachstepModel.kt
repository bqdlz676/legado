package io.legado.app.core.host.peachstep

/**
 * 桃纹压印排布间距模型：桃数与本宽推每桃间距、末桃余宽与是否需减桃，纯 JVM 纯整数。
 *
 * 为什么用整数间距：排布只关心整格余量，除法取整后余宽 = 本宽 - 间距 * 桃数，可逐格核对。
 */

/** 排布归因：READY 间距充裕；COUNT_ZERO 桃数为零；CROWDED 间距过密；INVALID 入参非法。 */
enum class StepReason {
    READY,
    COUNT_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排布桃纹。
 * @property peachCount 桃数（入参原值）。
 * @property boardWidth 本宽（入参原值）。
 * @property spacing 每桃间距 = 本宽 / 桃数（整数商）。
 * @property trailing 末桃余宽 = 本宽 - 间距 * 桃数。
 * @property crowded 是否需减桃（间距 < 6）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val peachCount: Int,
    val boardWidth: Int,
    val spacing: Int,
    val trailing: Int,
    val crowded: Boolean,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [PeachstepHost]。 */
sealed interface StepEvent {

    /** 按桃数、本宽排布；负值落 Failed，桃数为零落 Empty，过密落 Degraded。 */
    data class Inspect(
        val peachCount: Int,
        val boardWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；COUNT_ZERO 桃数为零；CROWDED 过密；INVALID 非法。 */
enum class StepMark {
    READY,
    COUNT_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 桃数为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
