package io.legado.app.core.host.slipcasefit

/**
 * 函套合套输入。
 * bookLength / bookHeight 书籍长高（纯整数长度单位）；
 * cavityLength / cavityHeight 套内腔长高，口径与书籍一致；nowMs 由壳层传入。
 * 为什么全部整数：余量按整数长度比较，避免浮点在毫米级边界误判换套。
 */
data class SlipcasefitInput(
    val bookLength: Int,
    val bookHeight: Int,
    val cavityLength: Int,
    val cavityHeight: Int,
    val nowMs: Long
)

/**
 * 合套结果四态，禁 null。
 * Ready 给出长余、高余与是否需换套；
 * Degraded 某一轴书大于内腔，物理上塞不进；
 * Empty 书籍尺寸为零；Failed 入参非法。
 */
sealed class SlipcasefitResult {
    data class Ready(
        val lengthGap: Int,
        val heightGap: Int,
        val needSwap: Boolean,
        val minGap: Int
    ) : SlipcasefitResult()

    data class Degraded(
        val lengthGap: Int,
        val heightGap: Int,
        val reasonKey: String
    ) : SlipcasefitResult()

    data class Empty(
        val reasonKey: String
    ) : SlipcasefitResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : SlipcasefitResult()
}
