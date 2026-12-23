package io.legado.app.core.host.cornerguard

/**
 * 护角适配诊断输入。
 * guardSide 护角边长；pageThickness 书页累计厚度（整数口径，零与负值另判）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么把边长与厚度放一起：护角能否包住一角，由边长对折厚的余量决定，
 * 单看任何一项都判不出够不够包。
 */
data class CornerguardInput(
    val guardSide: Int,
    val pageThickness: Int,
    val nowMs: Long
)

/**
 * 护角诊断结果四态，禁 null。
 * Ready 边长够包；Degraded 过厚需加长护角；
 * Empty 边长为零或厚度为零；Failed 任一输入为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class CornerguardResult {
    data class Ready(
        val coveragePages: Int,
        val enoughWrap: Boolean,
        val suggestedSide: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : CornerguardResult()

    data class Degraded(
        val coveragePages: Int,
        val suggestedSide: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerguardResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerguardResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerguardResult()
}
