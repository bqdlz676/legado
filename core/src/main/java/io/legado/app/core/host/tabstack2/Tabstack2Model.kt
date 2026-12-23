package io.legado.app.core.host.tabstack2

/**
 * 书页侧边页签重叠堆叠纯数据模型（纯 JVM 整数几何，不做渲染、不碰布局框架）。
 *
 * 本包收口：多页签重叠加上当前选中，推出层级顺序 layer、被遮挡页签可见宽度 visibleWidth、
 * 右侧让位量 shiftRight；选中页签压在最上层，其余页签按原相对顺序逐层后压。
 * 不持有平台类型，事件、标记、状态独立声明，不引用其他 host 包。
 */

/** 单个页签的堆叠槽位（不可变，外部只读）。 */
data class StackSlot(
    val index: Int,
    val layer: Int,
    val visibleWidth: Int,
    val shiftRight: Int,
    val selected: Boolean,
)

/**
 * 堆叠输出快照（不可变，外部只读）。
 *
 * @property widths 各页签原始宽度（整数像素）。
 * @property selected 当前选中的页签下标。
 * @property slots 与 widths 同序的槽位列表。
 * @property topIndex 压在最上层的页签下标（即 selected）。
 */
data class Tabstack2State(
    val widths: List<Int>,
    val selected: Int,
    val slots: List<StackSlot>,
    val topIndex: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [Tabstack2Host]。 */
sealed interface Tabstack2Event {

    /** 堆叠就绪：全量下发宽度列表与选中下标；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class Arrange(
        val widths: List<Int>,
        val selected: Int,
        val nowMs: Long,
    ) : Tabstack2Event

    /** 复位：清空槽位，回 Empty。 */
    data object Reset : Tabstack2Event
}

/** 本包内收口标记：常规 / 被遮挡至零宽 / 非法 / 被拒。 */
enum class Tabstack2Mark {

    /** 常规接受并完成堆叠。 */
    PLAIN,

    /** 存在被遮挡到可见宽度为 0 的页签。 */
    HIDDEN,

    /** 宽度或选中下标不可解释，进 Failed。 */
    INVALID,

    /** Failed / 空态下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（存在零宽遮挡）/ Empty（无页签）/ Failed（携带 reason）。 */
sealed interface Tabstack2Stage {

    data object Ready : Tabstack2Stage

    data object Degraded : Tabstack2Stage

    data object Empty : Tabstack2Stage

    data object Failed : Tabstack2Stage
}
