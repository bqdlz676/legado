package io.legado.app.core.host.slipcasedraw

/**
 * 函套抽拉输入。
 * totalThickness 套内书籍总厚（纯整数长度单位）；drawnDistance 已抽出距离，
 * 口径与总厚一致；nowMs 由壳层传入，宿主不取系统时钟。
 * 为什么全部整数：抽出比例按千分比折算，避免浮点在厚薄两端丢精度。
 */
data class SlipcasedrawInput(
    val totalThickness: Int,
    val drawnDistance: Int,
    val nowMs: Long
)

/**
 * 抽拉结果四态，禁 null。
 * Ready 给出抽出千分比、是否露出书名、剩余厚；
 * Degraded 抽出距离超过套内总厚，按满抽收口；
 * Empty 套内无书；Failed 入参非法。
 */
sealed class SlipcasedrawResult {
    data class Ready(
        val ratioMilli: Int,
        val titleRevealed: Boolean,
        val remainingThickness: Int,
        val drawnDistance: Int
    ) : SlipcasedrawResult()

    data class Degraded(
        val ratioMilli: Int,
        val remainingThickness: Int,
        val reasonKey: String
    ) : SlipcasedrawResult()

    data class Empty(
        val reasonKey: String
    ) : SlipcasedrawResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : SlipcasedrawResult()
}
