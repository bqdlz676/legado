package io.legado.app.core.host.cornerblank

/**
 * 书角空态诊断输入。
 * guardSide 护角边长；pageThickness 书页累计厚度；pageWidth 书页可见宽度；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么三项一起判：边长为零、页厚非法、页宽为零是三种不同空态，
 * 必须分别给文案与建议，混在一条提示里用户无从下手。
 */
data class CornerblankInput(
    val guardSide: Int,
    val pageThickness: Int,
    val pageWidth: Int,
    val nowMs: Long
)

/**
 * 书角空态结果四态，禁 null。
 * Ready 三项齐备可装配；Degraded 边长余量不足；
 * Empty 命中三种空态之一；Failed 任一输入为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class CornerblankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : CornerblankResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerblankResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerblankResult()
}
