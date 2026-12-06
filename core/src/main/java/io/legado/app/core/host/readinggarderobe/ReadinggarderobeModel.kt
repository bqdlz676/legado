package io.legado.app.core.host.readinggarderobe

/**
 * 阅读更衣前室纯数据模型（为什么这样做：把挂位数与除湿率折算成入室从容与是否潮闷的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 更衣前室规格（不可变，外部只读）。
 *
 * @property pegCount 挂位数，钳到 [4, 40]（判据①）。
 * @property dehumidifyRatio 除湿率，钳到 [0, 1]（判据②）。
 */
data class GarderobeSpec(
    val pegCount: Int,
    val dehumidifyRatio: Float,
)

/**
 * 更衣前室状态快照（不可变，外部只读）。
 *
 * @property spec 当前前室规格；未设挂位时挂位恒 0、除湿率 0（判据⑥ Empty 口径）。
 * @property composure 入室从容归一值，钳到 [0, 1]（判据③）。
 * @property muggy 除湿率严格小于 0.3 时判潮闷（判据④）。
 */
data class GarderobeState(
    val spec: GarderobeSpec,
    val composure: Float,
    val muggy: Boolean,
)

/** 事件封闭集合：更衣前室发动作，前室规则收口在 [ReadinggarderobeHost]。 */
sealed interface ReadinggarderobeEvent {

    /** 设挂位数；越界钳到 [4, 40]，连续同挂位同除湿率幂等（判据①⑤）。 */
    data class SetPegs(val n: Int) : ReadinggarderobeEvent

    /** 设除湿率；越界钳到 [0, 1]，连续同除湿率同挂位幂等（判据②⑤）。 */
    data class SetDehumidify(val r: Float) : ReadinggarderobeEvent

    /** 复位到未设挂位态；累计统计不清零。 */
    data object Reset : ReadinggarderobeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 潮闷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggarderobeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 挂位数或除湿率越界被钳回。 */
    CLAMPED,

    /** 除湿率落在潮闷闸门以内，前室判潮闷。 */
    MUGGY,

    /** 连续同挂位同除湿率，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muggy）/ Empty（未设挂位）/ Failed。 */
enum class ReadinggarderobeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
