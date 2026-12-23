package io.legado.app.core.host.sandboxturn

/**
 * 沙盘回合阵营对峙状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的事件、标记与状态枚举，不引用包 B（relativitylab）/ 包 C（terraincontour）。
 *
 * 主线：视觉侧把手势翻译成 [SandboxTurnEvent]，迁移规则收口在
 * [io.legado.app.core.host.sandboxturn.SandboxTurnHost]，外部只消费不可变 [TurnState]。
 */

/**
 * 阵营。
 *
 * @property id 阵营唯一标识，结算增量按此键对位。
 * @property name 展示名，不参与判定。
 * @property strength 强度值，恒钳在 [0,100]。
 * @property stance 敌对度：-2 死敌对 .. 0 中立 .. 2 同盟；≤ -1 视为敌对阵营。
 */
data class Faction(
    val id: String,
    val name: String,
    val strength: Int,
    val stance: Int,
)

/**
 * 回合状态快照（不可变）。
 *
 * @property round 已完成结算的回合数；[pending] 为 true 表示回合已推进、尚未结算。
 * @property factions 当前阵营表。
 * @property pending 是否挂起一次待结算回合。
 * @property log 可读事件轨迹（纯字符串，供观测与回放，不参与判定）。
 */
data class TurnState(
    val round: Int,
    val factions: List<Faction>,
    val pending: Boolean,
    val log: List<String>,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [TurnState]。 */
sealed interface SandboxTurnEvent {
    /** 装载初始阵营表；空表进入 Empty 态。 */
    data class Setup(val factions: List<Faction>) : SandboxTurnEvent

    /** 推进回合：只把 [TurnState.pending] 置 true，不直接改任何强度值。 */
    data object Advance : SandboxTurnEvent

    /** 结算本回合阵营强度增量；按判据校验通过后才落账、回合 +1。 */
    data class Resolve(val delta: Map<String, Int>) : SandboxTurnEvent

    /** 回退到上一回合快照；快照栈深上限 3，超限丢最旧。 */
    data object Rollback : SandboxTurnEvent

    /** 重置为空基线，清空快照栈。 */
    data object Reset : SandboxTurnEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class TurnMark {
    /** 常规落账。 */
    PLAIN,

    /** 结算被拒绝（空表 / 敌对失衡 / 未知阵营 / 无快照）。 */
    REJECTED,

    /** 强度越界被钳制到 [0,100]。 */
    CLAMPED,

    /** 快照栈超限，最旧快照被逐出。 */
    EVICTED,

    /** 装载数据本身非法（stance 越界），已回落。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（发生过钳制）/ Empty（无阵营表）/ Failed（不可解释的坏状态）。 */
enum class TurnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
