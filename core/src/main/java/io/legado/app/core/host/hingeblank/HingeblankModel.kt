package io.legado.app.core.host.hingeblank

/**
 * 压槽空态诊断输入。
 * grooveDepth 槽深；coverThickness 封厚；spineLength 轴长；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么三种空态一起判：槽深为零、封厚非法、轴长为零要分别给不同文案与建议，
 * 混在一个提示里会让用户不知道该开槽、换封还是补轴。
 */
data class HingeblankInput(
    val grooveDepth: Int,
    val coverThickness: Int,
    val spineLength: Int,
    val nowMs: Long
)

/**
 * 压槽空态诊断结果四态，禁 null。
 * Ready 装配正常文案；Degraded 槽浅于封厚建议加深；
 * Empty 槽深为零或轴长为零；Failed 负值或封厚非法。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class HingeblankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeblankResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeblankResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeblankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeblankResult()
}
