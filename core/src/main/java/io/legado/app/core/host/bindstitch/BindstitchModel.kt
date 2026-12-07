package io.legado.app.core.host.bindstitch

/**
 * 书脊针孔排布输入。
 * spineHeight 书脊高（纯整数长度单位）；stitchPitch 针距，相邻两孔中心的纵向间距。
 * 为什么只收这两个量：孔位是沿脊高等距铺开的栅格，孔数与余量都由这两个整数推出。
 */
data class BindstitchInput(
    val spineHeight: Int,
    val stitchPitch: Int
)

/**
 * 针孔排布结果四态，禁 null。
 * Ready 给出孔数、每孔纵向位置、末孔余量与是否需补一针；
 * Degraded 脊高不足一个针距，只能落单孔；Empty 脊高为零；Failed 入参非法。
 */
sealed class BindstitchResult {
    data class Ready(
        val holeCount: Int,
        val holeY: List<Int>,
        val tailRemainder: Int,
        val needExtraStitch: Boolean
    ) : BindstitchResult()

    data class Degraded(
        val holeCount: Int,
        val soleY: Int,
        val reasonKey: String
    ) : BindstitchResult()

    data class Empty(
        val reasonKey: String
    ) : BindstitchResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BindstitchResult()
}
