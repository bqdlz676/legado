package io.legado.app.core.host.embossblank

/** 压花空态包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 空态编码：NONE 无空态；DEPTH_ZERO 深度为 0；PATTERN_EMPTY 图案为空；FRAME_SMALL 版心过小。 */
object BlankKind {
    const val NONE = 0
    const val DEPTH_ZERO = 1
    const val PATTERN_EMPTY = 2
    const val FRAME_SMALL = 3
}

/**
 * 空态判定输入。
 *
 * @property depth 压花深度；小于 0 落 Failed。
 * @property patternRows 图案行数；小于 0 落 Failed。
 * @property patternCols 图案列数；小于 0 落 Failed。
 * @property frameWidth 版心宽；小于 0 落 Failed。
 * @property frameHeight 版心高；小于 0 落 Failed。
 * @property nowMs 事件时间戳（外部传入毫秒数，本包不读系统时钟）。
 */
data class BlankInput(
    val depth: Int,
    val patternRows: Int,
    val patternCols: Int,
    val frameWidth: Int,
    val frameHeight: Int,
    val nowMs: Long,
)

/**
 * 空态判定结果（字符串为文案键与建议，禁 null）。
 *
 * @property kind 空态编码，见 [BlankKind]。
 * @property copyKey 文案键；未判定为空串。
 * @property suggestion 给用户的建议；未判定为空串。
 * @property advisedDepth 建议压花深度；无空态时回显夹紧后的原深度。
 * @property viable 是否可继续压花（仅 NONE 为 true）。
 */
data class BlankResult(
    val kind: Int,
    val copyKey: String,
    val suggestion: String,
    val advisedDepth: Int,
    val viable: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [EmbossblankHost]。 */
sealed interface BlankEvent {

    /** 给定参数判定一次空态；非法入参落 Failed。 */
    data class Define(
        val depth: Int,
        val patternRows: Int,
        val patternCols: Int,
        val frameWidth: Int,
        val frameHeight: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空判定结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：READY 可用；BORDERLINE 版心临界；三类空态标记；INVALID 参数非法。 */
enum class BlankMark {
    READY,
    BORDERLINE,
    BLANK_DEPTH_ZERO,
    BLANK_PATTERN_EMPTY,
    BLANK_FRAME_SMALL,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 可用；[Degraded] 版心临界仍可用；[Empty] 命中空态；[Failed] 入参非法。
 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
