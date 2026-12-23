package io.legado.app.core.host.hingegroove

/**
 * 压槽折角诊断输入。
 * grooveDepth 槽深（单位：0.1mm）；coverThickness 封厚（单位：0.1mm）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么两个量一起判：封厚决定折线张力，槽深决定让位空间，
 * 单看任一项都推不出可活动角度。
 */
data class HingegrooveInput(
    val grooveDepth: Int,
    val coverThickness: Int,
    val nowMs: Long
)

/**
 * 压槽折角诊断结果四态，禁 null。
 * Ready 折角充裕；Degraded 角度小于 60 度需加深；
 * Empty 槽深为零；Failed 负值或封厚非法。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class HingegrooveResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val angle: Int,
        val needDeepen: Boolean,
        val suggestedDepth: Int,
        val nowMs: Long
    ) : HingegrooveResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val angle: Int,
        val suggestedDepth: Int,
        val nowMs: Long
    ) : HingegrooveResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingegrooveResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingegrooveResult()
}
