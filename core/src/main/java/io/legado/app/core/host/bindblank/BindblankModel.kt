package io.legado.app.core.host.bindblank

/**
 * 装订空态诊断输入。
 * quires 帖数；pagesPerSig 每帖页数；threadDiameter 线径；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么三种空态一起判：帖数为零、页数为零、线径非法要分别给不同文案与建议，
 * 混在一个提示里会让用户不知道该补帖、补页还是换线。
 */
data class BindblankInput(
    val quires: Int,
    val pagesPerSig: Int,
    val threadDiameter: Int,
    val nowMs: Long
)

/**
 * 空态诊断结果四态，禁 null。
 * Ready 装配正常文案；Degraded 帖过厚建议拆帖；
 * Empty 帖数或页数为零；Failed 线径非法或负值。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class BindblankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : BindblankResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : BindblankResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : BindblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : BindblankResult()
}
