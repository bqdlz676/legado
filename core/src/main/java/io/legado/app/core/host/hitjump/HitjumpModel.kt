package io.legado.app.core.host.hitjump

/**
 * 命中跳转游标模型。纯 JVM 纯数据；本包自声明命中载体、事件与四态枚举，
 * 不引用其余三包。
 *
 * 口径：跳转沿命中清单线性步进；首条反向、末条正向均头尾回绕；
 * 目标命中所属段号与段内偏移随目标一并给出，供阅读层定位。
 */

/** 一条可步进命中：[segmentIndex] 所属段号，[offsetInSegment] 段内偏移。 */
data class JumpHit(
    val segmentIndex: Int,
    val offsetInSegment: Int,
)

/**
 * 跳转快照（不可变，外部只读）。
 *
 * @property targetIndex 当前目标命中在清单中的序号
 * @property segmentIndex 目标命中所属段号；清单为空时为 -1
 * @property offsetInSegment 目标命中在段内的偏移
 * @property wrapped 最近一次步进是否发生头尾回绕
 * @property pendingJump 是否存在尚未到达的跳转
 * @property hitCount 清单命中总条数
 */
data class JumpSnapshot(
    val targetIndex: Int,
    val segmentIndex: Int,
    val offsetInSegment: Int,
    val wrapped: Boolean,
    val pendingJump: Boolean,
    val hitCount: Int,
)

/** 跳转链封闭事件集合：动作收口在 [HitjumpHost]。 */
sealed interface JumpEvent {

    /** 载入命中清单；空清单按是否曾有命中落 Degraded / Empty。 */
    data class SetHits(
        val hits: List<JumpHit>,
    ) : JumpEvent

    /** 下一条；末条正向回绕到首条。 */
    data object Next : JumpEvent

    /** 上一条；首条反向回绕到末条。 */
    data object Prev : JumpEvent

    /** 直接跳到指定序号；越界落 Failed。 */
    data class JumpTo(
        val index: Int,
    ) : JumpEvent

    /** 已到达目标：收口 pendingJump 标志。 */
    data object Arrived : JumpEvent

    /** 清空清单，回到初始空态；累计统计不清零。 */
    data object Reset : JumpEvent
}

/** 事件回执标记：OK 规则通过；INVALID 被规则拦截。 */
enum class JumpMark {

    OK,
    INVALID,
}

/**
 * 宿主显式四态：
 * [Ready] 清单就绪、游标有效；[Degraded] 清单被清空但曾有过命中；
 * [Empty] 从未载入命中；[Failed] 跳转序号越界。
 */
sealed interface JumpHostState {

    /** 清单就绪，游标指向有效命中。 */
    data class Ready(
        val snapshot: JumpSnapshot,
    ) : JumpHostState

    /** 清单已清空，保留上一帧定位信息。 */
    data class Degraded(
        val snapshot: JumpSnapshot,
    ) : JumpHostState

    /** 初始态：从未载入命中。 */
    data class Empty(
        val snapshot: JumpSnapshot,
    ) : JumpHostState

    /** 跳转越界：携带可读原因码，等待下一次合法跳转恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: JumpSnapshot,
    ) : JumpHostState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [JumpHostState] 一一对应。 */
enum class JumpStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
