package io.legado.app.core.host.cloudblank

/**
 * 云纹压印·空态归类输入模型：云头数、涡卷半径、本宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；三项均为整数量级。
 */
data class CloudBlankModel(
    val headCount: Int,
    val radius: Int,
    val boardWidth: Int,
    val nowMs: Long
)

/** 空态归类四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class CloudBlankState {

    /** 三项参数齐备且半径未逾本宽，可入版排版。 */
    data class Ready(val stats: CloudBlankStats) : CloudBlankState()

    /** 参数齐备但半径超出本宽，仍给文案键并提示收小半径。 */
    data class Degraded(val stats: CloudBlankStats, val reason: String) : CloudBlankState()

    /** 云头为零 / 半径为零 / 本宽非法三类空态，各带文案键与建议。 */
    data class Empty(val stats: CloudBlankStats) : CloudBlankState()

    /** 任一输入为负等非法情形。 */
    data class Failed(val reason: String) : CloudBlankState()
}
