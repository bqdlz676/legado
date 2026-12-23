package io.legado.app.core.host.tapgrid

/**
 * 阅读区九宫分区模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明区域枚举、配置、快照与事件封闭集合，不引用其他 host 包。
 * 主题：点击坐标 + 屏宽高 → 九宫格区域与动作裁决；边缘容差（内缩 px）可调。
 * 坐标、尺寸、容差一律 Int；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 九宫格列：0 左列、1 中栏、2 右列。 */
enum class TapgridCol {
    LEFT,
    CENTER,
    RIGHT,
}

/** 九宫格行：0 上行、1 中行、2 下行。 */
enum class TapgridRow {
    TOP,
    MIDDLE,
    BOTTOM,
}

/** 分区裁决出的阅读动作：翻上一页 / 翻下一页 / 呼出菜单 / 展开进度 / 加书签。 */
enum class TapgridAction {
    PREV_PAGE,
    NEXT_PAGE,
    OPEN_MENU,
    SHOW_PROGRESS,
    ADD_BOOKMARK,
}

/** 九宫格九位枚举（列位 + 行位命名）。 */
enum class TapgridZone {
    LEFT_TOP,
    LEFT_MIDDLE,
    LEFT_BOTTOM,
    CENTER_TOP,
    CENTER_MIDDLE,
    CENTER_BOTTOM,
    RIGHT_TOP,
    RIGHT_MIDDLE,
    RIGHT_BOTTOM,
}

/**
 * 分区配置（不可变）。
 *
 * @property edgeInsetPx 边缘容差：贴边该宽度内的落点直接归边缘列 / 行；须 ≥ 0。
 */
data class TapgridConfig(val edgeInsetPx: Int) {

    /** 配置合法性：容差不得为负。 */
    fun isValid(): Boolean = edgeInsetPx >= 0

    companion object {
        /** 非法配置回落默认值：边缘内缩 12 px。 */
        val Default: TapgridConfig = TapgridConfig(12)
    }
}

/** 一次命中裁决的不可变快照（外部只读）。 */
data class TapgridSnapshot(
    val zone: TapgridZone,
    val action: TapgridAction,
    val col: TapgridCol,
    val row: TapgridRow,
    val inside: Boolean,
)

/** 事件封闭集合：壳层把原始点击换算成事件，迁移规则收口在 [TapgridHost]。 */
sealed interface TapgridEvent {

    /** 一次点击：x/y 落点，width/height 可视区尺寸，nowMs 入参代替系统钟。 */
    data class Hit(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val nowMs: Long,
    ) : TapgridEvent

    /** 调整边缘容差；负值落非法态，不抛异常。 */
    data class Configure(val edgeInsetPx: Int) : TapgridEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TapgridEvent
}

/** 最近一条事件处置标记。 */
enum class TapgridMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 落点落在边缘容差带内。 */
    EDGE,

    /** 落点越出可视区。 */
    MISS,

    /** 非法入参：负时刻 / 非正尺寸 / 负容差。 */
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 命中过有效分区；
 * - [Degraded] 出现过越界或贴边损耗；
 * - [Empty] 尚无点击样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class TapgridStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
