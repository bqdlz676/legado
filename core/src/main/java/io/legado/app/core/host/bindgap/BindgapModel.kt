package io.legado.app.core.host.bindgap

/**
 * 帖间缝隙输入。
 * sigThickness 单帖厚度（纯整数长度单位）；tension 缝线张力，取值 0..1000，
 * 0 为完全松弛，1000 为拉紧到极限。
 * 为什么张力用千分比：避免浮点，缝隙按厚度的千分比折减，口径全链一致。
 */
data class BindgapInput(
    val sigThickness: Int,
    val tension: Int
)

/**
 * 帖间缝隙结果四态，禁 null。
 * Ready 给出缝隙、是否需加衬、衬条数与松弛千分比；
 * Degraded 张力拉满缝隙归零但线满负荷；Empty 帖厚为零；Failed 入参非法。
 */
sealed class BindgapResult {
    data class Ready(
        val gap: Int,
        val needInsert: Boolean,
        val insertCount: Int,
        val relaxedMilli: Int
    ) : BindgapResult()

    data class Degraded(
        val gap: Int,
        val reasonKey: String
    ) : BindgapResult()

    data class Empty(
        val reasonKey: String
    ) : BindgapResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BindgapResult()
}
