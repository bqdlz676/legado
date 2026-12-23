package io.legado.app.core.host.glyphscale

/**
 * 字号缩放链模型（纯 JVM 整数半角单位，不碰系统字体 API）。
 *
 * 解决什么：从基准字号出发，按 0.5 磅为一级逐级下探，直到整行宽度落入预算；
 * 回执给出实际字号、缩放级数与当前半角单位数。基准字号越界先钳位并标记 clipped；
 * 缩到最小字号仍溢出判 Failed。本件只做比例缩放裁决，不加载字体、不读网络与时钟。
 *
 * 口径（对齐派单判据）：
 * - 字号以半角单位存储：半角数 = 字号 × 2；每下探一级半角数减 1（即 0.5 磅）（判据①）；
 * - 当前级整行宽 = 各字基准推进宽 × 半角数 / 基准半角数（整数向下取整）（判据②）；
 * - 基准字号钳位到 [SIZE_MIN, SIZE_MAX]，越界记 clipped（判据③）；
 * - 缩到半角下限仍宽于预算判 overflow=true 并进 Failed（判据④）；
 * - 基准字号 / 预算非正，或推进宽为负，判 Failed（判据⑤）；
 * - 四态收口：Ready 基准即容纳 / Degraded 下探过或钳位过 / Empty 无推进宽 / Failed 脏数据或溢出（判据⑥）。
 */

/** 一次缩放查询：基准字号、宽度预算与各字基准推进宽（整数）。 */
data class ScaleQuery(
    val baseSize: Int,
    val budget: Int,
    val advances: List<Int>,
    val nowMs: Long,
)

/** 单次缩放回执：actualSize 为取整磅值，level 为下探级数，halfUnits 为当前半角单位数。 */
data class ScaleResult(
    val actualSize: Int,
    val level: Int,
    val halfUnits: Int,
    val totalWidth: Int,
    val clipped: Boolean,
    val overflow: Boolean,
)

/** 宿主快照（不可变，外部只读）。 */
data class ScaleState(
    val result: ScaleResult?,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚无任何一次缩放查询。 */
        val Empty: ScaleState = ScaleState(null, 0L)
    }
}

/** 事件封闭集合：缩放 / 复位，输入收口在 GlyphscaleHost。 */
sealed interface GlyphscaleEvent {

    /** 按基准字号与预算推算可容纳的缩放级。 */
    data class Scale(val query: ScaleQuery) : GlyphscaleEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : GlyphscaleEvent
}

/** 处置标记：PLAIN 基准即容纳；SCALED 下探过；CLAMPED 基准字号被钳位；FAILED 脏数据或溢出。 */
enum class GlyphscaleMark {
    PLAIN,
    SCALED,
    CLAMPED,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GlyphscaleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 基准字号可读边界（磅）。 */
const val SIZE_MIN: Int = 8
const val SIZE_MAX: Int = 96

/** 半角单位下限：对应 0.5 磅，再小不可读。 */
const val HALF_MIN: Int = 1
