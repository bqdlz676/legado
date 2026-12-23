package io.legado.app.core.host.ringlabel

/**
 * 环内标签模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，
 * 不引用其他 host 包（siblingFree）。时间一律以 nowMs: Long 入参，不读系统钟。
 */

/**
 * 标签输入规格。
 *
 * @property percentMilli 进度千分比，合法域 [0, 1000]；-1 表示尚未加载。
 * @property deadlineMs 读完截止时刻（毫秒时间戳，与 nowMs 同口径）。
 * @property ringWidthPx 环宽（整数像素）；决定字号档与剩余时长是否可见。
 */
data class LabelSpec(
    val percentMilli: Int,
    val deadlineMs: Long,
    val ringWidthPx: Int,
)

/**
 * 字号档：环宽越宽，标签越大。
 * [Compact] 窄环；[Regular] 中环；[Spacious] 宽环。
 */
enum class LabelTier {
    Compact,
    Regular,
    Spacious,
}

/**
 * 标签快照：最终百分比文字、剩余时长文字、字号档与剩余时长是否可见。
 *
 * @property percentText 百分比文案，如 "50%"。
 * @property remainText 剩余时长文案，如 "剩 2 分"；剩余时长不可见时为空串。
 * @property tier 字号档。
 * @property remainVisible 剩余时长是否随环宽保留。
 */
data class LabelState(
    val percentText: String,
    val remainText: String,
    val tier: LabelTier,
    val remainVisible: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [RinglabelHost]。 */
sealed interface RinglabelEvent {

    /** 给出进度千分比、截止时刻、环宽与当前时刻；越界进度与环宽夹紧。 */
    data class Evaluate(
        val percentMilli: Int,
        val deadlineMs: Long,
        val ringWidthPx: Int,
        val nowMs: Long,
    ) : RinglabelEvent

    /** 复位：清空标签（累计统计不清零）。 */
    data object Reset : RinglabelEvent

    /** 数据源报缺 / 报错，携带原因；落 Failed。 */
    data class DataMissing(val reason: String) : RinglabelEvent
}

/**
 * 本包内收口标记：
 * [PLAIN] 常规；[CLAMPED] 进度或环宽越界被夹紧；[INVALID] 非法输入被拒；
 * [HIDDEN_REMAIN] 环宽不足，剩余时长被隐藏。
 */
enum class RinglabelMark {
    PLAIN,
    CLAMPED,
    INVALID,
    HIDDEN_REMAIN,
}

/**
 * 宿主显式四态：
 * [Ready] 常规可绘；[Degraded] 输入越界已夹紧；[Empty] 尚未加载；
 * [Failed] 数据源报错，携带原因。
 */
sealed interface RinglabelStage {

    data object Ready : RinglabelStage

    data object Degraded : RinglabelStage

    data object Empty : RinglabelStage

    data object Failed : RinglabelStage
}
