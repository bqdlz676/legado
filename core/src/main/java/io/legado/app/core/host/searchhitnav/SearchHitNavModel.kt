package io.legado.app.core.host.searchhitnav

/**
 * 命中跳转状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的定位载体、事件、标记与三态枚举，不引用另外两个搜索包。
 */

/**
 * 命中定位游标：[groupIndex] 分组序号，[hitIndex] 组内命中序号。
 */
data class Cursor(
    val groupIndex: Int,
    val hitIndex: Int,
)

/**
 * 跳转快照（不可变，外部只读）。
 *
 * @property cursor 当前命中游标；无命中为 null。
 * @property pendingJump 是否存在尚未到达的跳转（Next / Prev / JumpTo 后置 true，Arrived 后 false）。
 * @property wrapped 最近一次步进是否发生过头尾回绕；Arrived 后复位。
 */
data class NavState(
    val cursor: Cursor?,
    val pendingJump: Boolean,
    val wrapped: Boolean,
)

/** 单条命中的定位载体（本包自声明，不依赖结果包类型）。 */
data class NavHit(
    val chapterIndex: Int,
    val offset: Int,
)

/** 一组命中：[bookId] 书籍标识，[hits] 组内命中清单。 */
data class NavGroup(
    val bookId: String,
    val hits: List<NavHit>,
)

/** 跳转链封闭事件集合：视觉侧发动作，收口规则落在 [SearchHitNavHost]。 */
sealed interface NavEvent {

    /** 数据源给出分组命中清单；Host 拍平成可步进序列。 */
    data class SetHits(val groups: List<NavGroup>) : NavEvent

    /** 上一条；首条反向回绕到末条。 */
    data object Prev : NavEvent

    /** 下一条；末条正向回绕到首条。 */
    data object Next : NavEvent

    /** 直接跳到指定分组 / 组内序号；越界不动作。 */
    data class JumpTo(val groupIndex: Int, val hitIndex: Int) : NavEvent

    /** 已到达目标：收口 pendingJump 与 wrapped 标志。 */
    data object Arrived : NavEvent

    /** 清空命中序列，回到初始空态。 */
    data object Reset : NavEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规步进 / 跳转；[REJECTED] 零命中步进被拒；[INVALID] JumpTo 越界不动作；
 * [WRAPPED] 本次步进发生头尾回绕。
 */
enum class NavMark {
    PLAIN,
    REJECTED,
    INVALID,
    WRAPPED,
}

/** 宿主三态：[Ready] 有命中；[Degraded] 命中列表为空但曾有过；[Empty] 从未有命中。 */
enum class NavStage {
    Ready,
    Degraded,
    Empty,
}
