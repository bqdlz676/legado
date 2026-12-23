package io.legado.app.core.host.shelfslat

/**
 * 书架条栅纯数据模型（为什么这样做：把条距与背板明暗的归一结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单根条栅规格（不可变，外部只读）。
 *
 * @property index 条栅序号，从 0 起。
 * @property spacingDp 相邻木条间距 dp，按书数密度由基础条距折减（判据③）。
 */
data class SlatSpec(
    val index: Int,
    val spacingDp: Float,
)

/**
 * 条栅状态快照（不可变，外部只读）。
 *
 * @property specs 归一与裁剪之后的条栅序列；无书时为空（判据①⑥）。
 * @property dim 背板明暗，钳到 [0, 0.4]：0 最亮、0.4 最暗（判据④）。
 */
data class ShelfslatState(
    val specs: List<SlatSpec>,
    val dim: Float,
)

/** 事件封闭集合：书架侧发动作，密度折减与裁剪规则收口在 [ShelfslatHost]。 */
sealed interface ShelfslatEvent {

    /** 载入书架书数；count ≤ 0 不放条栅计 rejected（判据①）。 */
    data class DataReady(val count: Int) : ShelfslatEvent

    /** 设基础条距；越界钳到 [8, 48] dp 计 clamped（判据②）。 */
    data class SetSpacing(val dp: Float) : ShelfslatEvent

    /** 复位到无书态；累计统计不清零。 */
    data object Reset : ShelfslatEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超上限裁剪 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfslatMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 条距或明暗越界被钳回。 */
    CLAMPED,

    /** 条数超 32，只保留前 32 条。 */
    TRIMMED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / trimmed）/ Empty（无书）/ Failed。 */
enum class ShelfslatStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
