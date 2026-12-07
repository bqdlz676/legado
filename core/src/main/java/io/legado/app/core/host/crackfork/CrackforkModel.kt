package io.legado.app.core.host.crackfork

/**
 * 冰裂纹主裂分叉模型（为什么这样做：把主裂纹长、分叉角、分叉点、分段长与限深标记收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：分叉间距 = 30 + 分叉角 / 6（整数度，先判角合法再入算）；分叉点 = 主裂长 / 间距；
 * 每段长 = 主裂长 /（分叉点 + 1），除数恒正；限深 = 主裂长 > 180 且分叉角 > 100。
 * 全整数运算，不取浮点。
 */

/**
 * 分叉结果快照（不可变，外部只读）。
 *
 * @property mainLen 主裂纹长；@property forkAngle 分叉角（度）。
 * @property spacing 分叉间距；@property forkPoints 分叉点数。
 * @property segmentLen 每段长；@property needDepthLimit 是否需限深。
 */
data class CrackforkResult(
    val mainLen: Int,
    val forkAngle: Int,
    val spacing: Int,
    val forkPoints: Int,
    val segmentLen: Int,
    val needDepthLimit: Boolean,
)

/** 事件封闭集合：携入主裂长、分叉角 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface CrackforkEvent {

    /** 携入主裂长 mainLen、分叉角 forkAngle；nowMs 仅打点不参与分叉判定。 */
    data class ForkSet(val mainLen: Int, val forkAngle: Int, val nowMs: Long) : CrackforkEvent

    /** 复位到未取规格态；累计统计不清零。 */
    data object Reset : CrackforkEvent
}

/** 本包内收口标记：常规 / 角过窄 / 无分叉 / 空态 / 拒入 / 幂等 / 非法 / 复位。 */
enum class CrackforkMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 分叉角过窄（0–9 度），分叉不可辨。 */
    NARROW,

    /** 主裂偏短、间距过大，落不下分叉点。 */
    SPARSE,

    /** 主裂长为 0，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（角窄或无分叉）/ Empty（主裂为 0）/ Failed（非法输入）。 */
enum class CrackforkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
