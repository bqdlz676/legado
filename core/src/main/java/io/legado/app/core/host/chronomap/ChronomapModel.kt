package io.legado.app.core.host.chronomap

/**
 * 时间线映射状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 映射口径：事件落到画布坐标——横向按整数年线性映射，纵向按轨道排布；同一轨道内
 * 横向间距不足最小间隙的事件错到下一轨，并给出轨号。缺年份事件落画布尾部。
 */

/**
 * 一条待布局的时间事件。
 *
 * @property id 事件唯一标识；完全同 id 只保留首条。
 * @property label 事件标题；空标签视为非法，被拒收。
 * @property year 整数年；null 表示年份缺失，落画布尾部。
 */
data class MapEvent(
    val id: String,
    val label: String,
    val year: Int?,
)

/**
 * 一个落位后的坐标点。
 *
 * @property id 事件标识。
 * @property label 事件标题。
 * @property year 原始年份；缺年为 null。
 * @property xPx 横向像素坐标，夹紧在 0..widthPx。
 * @property track 轨号，从 0 起编。
 * @property unknown 年份是否缺失。
 */
data class MapPoint(
    val id: String,
    val label: String,
    val year: Int?,
    val xPx: Int,
    val track: Int,
    val unknown: Boolean,
)

/**
 * 映射结果快照（不可变，外部只读）。
 *
 * @property points 落位坐标点，按排布顺序保留。
 * @property trackCount 使用到的轨道总数。
 * @property widthPx 画布横向像素宽。
 * @property minGapPx 同轨最小横向间隙。
 */
data class MapState(
    val points: List<MapPoint>,
    val trackCount: Int,
    val widthPx: Int,
    val minGapPx: Int,
)

/** 事件封闭集合：映射侧发动作，迁移规则收口在 [ChronomapHost]。 */
sealed interface ChronomapEvent {

    /** 按事件列表与画布参数重算坐标与轨道。 */
    data class Layout(
        val events: List<MapEvent>,
        val widthPx: Int,
        val minGapPx: Int,
    ) : ChronomapEvent

    /** 映射源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : ChronomapEvent

    /** 复位：清空坐标点，回 Empty。 */
    data object Reset : ChronomapEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 几何非法或源缺失；[DEGRADED] 有去重 / 拒收 / 错轨。 */
enum class MapMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有去重、拒收或事件错轨；[Empty] 零有效事件；
 * [Failed] 几何非法或源缺失，携带可读原因。
 */
enum class MapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
