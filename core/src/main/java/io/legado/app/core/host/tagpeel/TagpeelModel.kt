package io.legado.app.core.host.tagpeel

/**
 * 便签粘力 · 纯整数模型（为什么这样做：把初始粘力与翻动次数折算成残余粘力、脱落判定与更换建议，
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：残余粘力 = 初始粘力 − 翻动次数 × 单次损耗，下限为 0；残余低于脱落阈值即判脱，
 * 低于更换阈值即建议更换；粘力区间 0–1000，翻动次数非负。
 */

/**
 * 粘力结果快照（不可变，外部只读）。
 *
 * @property adhesion 初始粘力（0–1000）；@property flips 翻动次数。
 * @property residual 残余粘力（下限 0）；@property detached 是否已脱。
 * @property replaceRecommended 是否建议更换。
 */
data class PeelResult(
    val adhesion: Int,
    val flips: Int,
    val residual: Int,
    val detached: Boolean,
    val replaceRecommended: Boolean,
)

/** 事件封闭集合：携入粘力与翻动次数 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface PeelEvent {

    /** 携入初始粘力 adhesion 与翻动次数 flips；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class Peel(val adhesion: Int, val flips: Int, val nowMs: Long) : PeelEvent

    /** 复位到无粘力态；累计统计不清零。 */
    data object Reset : PeelEvent
}

/** 本包内收口标记：牢固 / 松动 / 待换 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class PeelMark {

    /** 残余粘力充足，粘贴牢固。 */
    PLAIN,

    /** 残余低于脱落阈值，松动需观察。 */
    LOOSE,

    /** 残余低于更换阈值，建议立即更换。 */
    REPLACE,

    /** 尚无粘力信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（牢固）/ Degraded（松动或待换）/ Empty（粘力为零）/ Failed（非法输入）。 */
enum class PeelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
