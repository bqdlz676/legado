package io.legado.app.core.host.gutterblank

/**
 * 空态判定输入模型：画布宽高、字号、行高。
 *
 * nowMs 由外层注入，本包不读取时钟；判定只做整数比较与取整建议。
 */
data class GutterBlankModel(
    val canvasWidth: Long,
    val canvasHeight: Long,
    val fontSize: Int,
    val lineHeight: Int,
    val nowMs: Long
)

/** 空态判定四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class GutterBlankState {

    /** 输入齐备且不触发任何空态。 */
    data class Ready(val stats: GutterBlankStats) : GutterBlankState()

    /** 预留：当前判定口径下不产生降级结果，分支保留给后续边界扩展。 */
    data class Degraded(val stats: GutterBlankStats, val reason: String) : GutterBlankState()

    /** 命中三类空态之一：字号为零、行高小于字号、画布过小。 */
    data class Empty(val stats: GutterBlankStats, val reason: String) : GutterBlankState()

    /** 几何参数非法：宽高非正、字号或行高为负。 */
    data class Failed(val reason: String) : GutterBlankState()
}
