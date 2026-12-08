package io.legado.app.core.host.sleeveblank

/**
 * 护书套空态诊断输入。
 * openingWidth 开口宽（毫米，整数）；sleeveLength 套长（毫米，整数）；
 * bookHeight 书高（毫米，整数）；nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 * 为什么三种空态一起判：开口为零、套长非法、书高为零要分别给不同文案与建议，
 * 混在一个提示里会让用户不知道该补开口、补套长还是补书。
 */
data class SleeveblankInput(
    val openingWidth: Int,
    val sleeveLength: Int,
    val bookHeight: Int,
    val nowMs: Long
)

/**
 * 空态诊断结果四态，禁 null。
 * Ready 三项均有效文案；Degraded 套长为零待补；
 * Empty 开口或书高为零；Failed 套长非法或其余尺寸为负。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class SleeveblankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveblankResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveblankResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveblankResult()
}
