package io.legado.app.core.host.gutterline

/**
 * 行数测算输入模型：版心高、行高、段间距、待排正文行数。
 *
 * nowMs 由外层注入，本包不触碰时钟；段间距与行高均为整数像素。
 */
data class GutterLineModel(
    val areaHeight: Long,
    val lineHeight: Int,
    val paraSpacing: Int,
    val contentLines: Int,
    val nowMs: Long
)

/** 行数测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class GutterLineState {

    /** 行高与间距正常，版心容量按步进取整给出。 */
    data class Ready(val stats: GutterLineStats) : GutterLineState()

    /** 进取后单步即超过版心高，容量收缩为 0 或 1，仍给出余量与溢出判断。 */
    data class Degraded(val stats: GutterLineStats, val reason: String) : GutterLineState()

    /** 行高为零或为负，行距无法成立。 */
    data class Empty(val reason: String) : GutterLineState()

    /** 版心高非正、段间距为负、正文行数为负等非法输入。 */
    data class Failed(val reason: String) : GutterLineState()
}
