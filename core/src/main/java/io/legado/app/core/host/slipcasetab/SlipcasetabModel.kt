package io.legado.app.core.host.slipcasetab

/**
 * 扣手位输入。
 * tabTop 扣手上沿距套口的纵向坐标；tabHeight 扣手纵向高度；
 * caseHeight 套内腔总高；fingerWidth 预留指宽，全部纯整数长度单位；nowMs 由壳层传入。
 * 为什么全部整数：居中偏差按整数坐标比较，避免浮点在中线两侧来回跳。
 */
data class SlipcasetabInput(
    val tabTop: Int,
    val tabHeight: Int,
    val caseHeight: Int,
    val fingerWidth: Int,
    val nowMs: Long
)

/**
 * 扣手位结果四态，禁 null。
 * Ready 给出扣手中心 y、是否居中、指宽是否够；
 * Degraded 扣手越出套身上下沿；
 * Empty 套高为零；Failed 入参非法。
 */
sealed class SlipcasetabResult {
    data class Ready(
        val centerY: Int,
        val centered: Boolean,
        val enoughFinger: Boolean,
        val needWiden: Boolean
    ) : SlipcasetabResult()

    data class Degraded(
        val centerY: Int,
        val reasonKey: String
    ) : SlipcasetabResult()

    data class Empty(
        val reasonKey: String
    ) : SlipcasetabResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : SlipcasetabResult()
}
