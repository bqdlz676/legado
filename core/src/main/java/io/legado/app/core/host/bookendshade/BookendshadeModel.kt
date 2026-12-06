package io.legado.app.core.host.bookendshade

/**
 * 书挡阴影纯数据模型（为什么这样做：把两端暗角阴影的位置与强度收口成不可变快照；
 * 适用条件：纯 JVM 调度层，供书架两端书与书之间的暗角装饰复用，三包互不 import）。
 */

/**
 * 单条端侧阴影（不可变，外部只读）。
 *
 * @property index 所属书本在书架序列中的序号（判据④升序排序）。
 * @property intensity 阴影强度，钳到 [0, 0.35]（判据③）。
 */
data class ShadeSpec(
    val index: Int,
    val intensity: Float,
)

/**
 * 书挡阴影状态快照（不可变，外部只读）。
 *
 * @property shades 参与阴影的书本条目序列；强度为 0 的条目不进入列表。
 * @property totalBooks 当前书架书本总数；0 表示无书（Empty 判据⑥）。
 */
data class ShadeState(
    val shades: List<ShadeSpec>,
    val totalBooks: Int,
)

/** 事件封闭集合：书架侧发动作，衰减与限额规则收口在 [BookendshadeHost]。 */
sealed interface BookendshadeEvent {

    /** 载入书本总数；按到端点距离线性衰减强度，超 40 本只给端点各 3 本放阴影（判据①②⑤）。 */
    data class DataReady(val count: Int) : BookendshadeEvent

    /** 复位到无书态；累计统计不清零。 */
    data object Reset : BookendshadeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超量限额 / 无书拒入。 */
enum class ShadeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 强度越界被钳回 [0, 0.35]。 */
    CLAMPED,

    /** 书本超 40，只给端点各 3 本放阴影。 */
    LIMITED,

    /** count ≤ 0 被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / limited）/ Empty（无书）/ Failed。 */
enum class ShadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
