package io.legado.app.core.host.embosspat

/** 图案行列与间距包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 图案排布输入。
 *
 * @property rows 图案行数 ≥1；小于 1 落 Failed。
 * @property cols 图案列数 ≥1；小于 1 落 Failed。
 * @property gap 单元间距（整数单位）≥0；小于 0 落 Failed，过大按短边一半夹紧并记 Degraded。
 * @property frameWidth 版心宽 ≥1；小于 1 落 Failed。
 * @property frameHeight 版心高 ≥1；小于 1 落 Failed。
 * @property nowMs 事件时间戳（外部传入毫秒数，本包不读系统时钟）。
 */
data class PatternInput(
    val rows: Int,
    val cols: Int,
    val gap: Int,
    val frameWidth: Int,
    val frameHeight: Int,
    val nowMs: Long,
)

/**
 * 图案排布结果（全部整数，禁 null）。
 *
 * @property cellWidth 单元宽；剩余不足时为 0。
 * @property cellHeight 单元高；剩余不足时为 0。
 * @property totalCells 单元总个数 = 行数 × 列数。
 * @property needCrop 是否需按版心裁切。
 * @property cropExcess 超出可容纳量的单元个数。
 * @property density 千分比密度：单元数 × 密度基数 / 版心面积。
 */
data class PatternResult(
    val cellWidth: Int,
    val cellHeight: Int,
    val totalCells: Int,
    val needCrop: Boolean,
    val cropExcess: Int,
    val density: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [EmbosspatHost]。 */
sealed interface PatternEvent {

    /** 给定行列、间距与版心做一次排布；非法入参落 Failed。 */
    data class Define(
        val rows: Int,
        val cols: Int,
        val gap: Int,
        val frameWidth: Int,
        val frameHeight: Int,
        val nowMs: Long,
    ) : PatternEvent

    /** 复位：清空排布结果（累计统计不清零）。 */
    data object Reset : PatternEvent
}

/** 本包内收口标记：FIT 版心内排得下；CROP 需裁切；GAP_CLAMP 间距被夹紧；INVALID 参数非法。 */
enum class PatternMark {
    FIT,
    CROP,
    GAP_CLAMP,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规排布；[Degraded] 发生过间距夹紧；[Empty] 尚未排布；[Failed] 入参非法。
 */
sealed interface PatternStage {

    data object Ready : PatternStage

    data object Degraded : PatternStage

    data object Empty : PatternStage

    data object Failed : PatternStage
}
