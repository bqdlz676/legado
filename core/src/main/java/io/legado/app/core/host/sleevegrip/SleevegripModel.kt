package io.legado.app.core.host.sleevegrip

/**
 * 束带夹紧输入。
 * tension 张力档位（0–1000，整数）；pages 页数（整数）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么夹紧力走整数分档：布带受力只按档位回传，不引入浮点形变曲线。
 */
data class SleevegripInput(
    val tension: Int,
    val pages: Int,
    val nowMs: Long
)

/**
 * 束带夹紧结果四态，禁 null。
 * Ready 张力安全；Degraded 张力过高压变形；
 * Empty 页数为零；Failed 张力越界或页数为负。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class SleevegripResult {
    data class Ready(
        val force: Int,
        val suggestedTension: Int,
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevegripResult()

    data class Degraded(
        val force: Int,
        val suggestedTension: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevegripResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevegripResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevegripResult()
}
