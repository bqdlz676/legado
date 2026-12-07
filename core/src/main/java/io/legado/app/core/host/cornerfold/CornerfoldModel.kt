package io.legado.app.core.host.cornerfold

/**
 * 折角适配诊断输入。
 * foldSide 折角边长；pageWidth 书页可见宽度；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么折边长与页宽放一起：折后还露多少正文、会不会压住字，
 * 都要把折边长放回页宽口径里才算得出来。
 */
data class CornerfoldInput(
    val foldSide: Int,
    val pageWidth: Int,
    val nowMs: Long
)

/**
 * 折角诊断结果四态，禁 null。
 * Ready 折角不盖字；Degraded 折过宽压住文字需收小；
 * Empty 页宽为零或折边长为零；Failed 任一输入为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class CornerfoldResult {
    data class Ready(
        val visibleWidth: Int,
        val coversText: Boolean,
        val suggestedFold: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : CornerfoldResult()

    data class Degraded(
        val visibleWidth: Int,
        val suggestedFold: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerfoldResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerfoldResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerfoldResult()
}
