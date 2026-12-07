package io.legado.app.core.host.knotweedform

/**
 * 蓼穗纹穗形模型：穗长与粒数推每粒间距、穗宽与过密判定，纯 JVM 纯整数。
 *
 * 为什么间距按粒数减一除：粒与粒之间的空档比粒数少一；除法前先判粒数为一，避免除零。
 */

/** 穗形归因：READY 排布舒展；SINGLE 单粒无可比间距；DENSE 过密；NO_GRAIN 无粒；NO_LENGTH 无穗长；INVALID 入参非法。 */
enum class FormReason {
    READY,
    SINGLE,
    DENSE,
    NO_GRAIN,
    NO_LENGTH,
    INVALID,
}

/**
 * 穗形结论（全部整数，禁 null 兜底）。
 *
 * @property reason 穗形归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出蓼穗纹。
 * @property spikeLength 穗长（入参原值）。
 * @property grainCount 粒数（入参原值）。
 * @property spacing 每粒间距（整数商）。
 * @property spikeWidth 穗宽 = 粒数 * 间距（整数积）。
 * @property dense 是否过密（间距 < 2）。
 * @property capturedAt 事件时间戳，由调用方入参透传，不读系统钟。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val spikeLength: Int,
    val grainCount: Int,
    val spacing: Int,
    val spikeWidth: Int,
    val dense: Boolean,
    val capturedAt: Long,
)

/** 事件封闭集合：壳层发动作，穗形规则收口在 [KnotweedformHost]。 */
sealed interface FormEvent {

    /** 按穗长、粒数收口；负值落 Failed，粒数为零落 Empty，单粒或过密落 Degraded。 */
    data class Inspect(
        val spikeLength: Int,
        val grainCount: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空穗形结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 舒展；SINGLE 单粒；DENSE 过密；EMPTY 空态；INVALID 入参非法。 */
enum class FormMark {
    READY,
    SINGLE,
    DENSE,
    EMPTY,
    INVALID,
}

/** 宿主显式四态：Ready 舒展；Degraded 单粒或过密；Empty 无粒或无穗长；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
