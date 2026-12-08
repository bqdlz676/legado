package io.legado.app.core.host.slipcaseblank

/**
 * 函套空态输入。
 * totalThickness 套内总厚；cavityLength / cavityHeight 套内腔长高；
 * drawnDistance 抽出距离，全部纯整数长度单位；nowMs 由壳层传入。
 * 为什么独立成包：空态文案与建议需要单独收口，避免散落在各绘制分支里。
 */
data class SlipcaseblankInput(
    val totalThickness: Int,
    val cavityLength: Int,
    val cavityHeight: Int,
    val drawnDistance: Int,
    val nowMs: Long
)

/**
 * 空态结果四态，禁 null。
 * Ready 数据齐备可正常展示；Degraded 抽出超出总厚需推回；
 * Empty 命中三种空态之一（无书 / 内腔非法 / 未抽出），带文案键与建议键；
 * Failed 入参非法。
 */
sealed class SlipcaseblankResult {
    data class Ready(
        val activeKey: String,
        val suggestionKey: String
    ) : SlipcaseblankResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String
    ) : SlipcaseblankResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String
    ) : SlipcaseblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : SlipcaseblankResult()
}
