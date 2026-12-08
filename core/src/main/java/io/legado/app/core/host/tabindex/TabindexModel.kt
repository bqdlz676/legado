package io.legado.app.core.host.tabindex

/**
 * 书页侧边页签纵向排布纯数据模型（纯 JVM 整数几何，不做渲染、不碰布局框架）。
 *
 * 本包收口：页签数量与可用页高推出每个页签的纵向位置 top、相邻间距 gap、单签高度 height；
 * 当按可用高度摊出的单签高度低于最小高度 36 时进入压缩，压缩后仍放不下则记溢出。
 * 不持有平台类型，事件、标记、状态独立声明，不引用其他 host 包。
 */

/** 单个页签的几何槽位（不可变，外部只读）。 */
data class TabSlot(
    val index: Int,
    val top: Int,
    val height: Int,
    val gap: Int,
)

/**
 * 排布输出快照（不可变，外部只读）。
 *
 * @property count 页签数量，合法域 [0, 1000]。
 * @property pageHeight 可用纵向页高（整数像素），合法域 [1, 100000]。
 * @property slots 自上而下的槽位列表，空列表对应 count = 0。
 * @property compressed 是否需要压缩到最小高度。
 * @property overflow 压缩到最小高度后仍超出页高。
 */
data class TabindexState(
    val count: Int,
    val pageHeight: Int,
    val slots: List<TabSlot>,
    val compressed: Boolean,
    val overflow: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TabindexHost]。 */
sealed interface TabindexEvent {

    /** 排布就绪：全量下发数量与页高；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class Layout(
        val count: Int,
        val pageHeight: Int,
        val nowMs: Long,
    ) : TabindexEvent

    /** 复位：清空槽位，回 Empty。 */
    data object Reset : TabindexEvent
}

/** 本包内收口标记：常规 / 压缩 / 溢出 / 非法 / 被拒。 */
enum class TabindexMark {

    /** 常规接受并完成排布。 */
    PLAIN,

    /** 单签高度被压到最小高度。 */
    COMPRESSED,

    /** 压到最小高度仍超出页高。 */
    OVERFLOW,

    /** 数量或页高不可解释，进 Failed。 */
    INVALID,

    /** Failed / 空态下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（压缩或溢出）/ Empty（无页签）/ Failed（携带 reason）。 */
sealed interface TabindexStage {

    data object Ready : TabindexStage

    data object Degraded : TabindexStage

    data object Empty : TabindexStage

    data object Failed : TabindexStage
}
