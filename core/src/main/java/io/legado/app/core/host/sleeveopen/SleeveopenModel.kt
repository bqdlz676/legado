package io.legado.app.core.host.sleeveopen

/**
 * 护书套开口匹配输入。
 * openingWidth 开口宽（毫米，整数）；bookThickness 书厚（毫米，整数）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么只收整数：布套裁剪按毫米档定量，小数余量只会带来伪精度，口径统一为整数。
 */
data class SleeveopenInput(
    val openingWidth: Int,
    val bookThickness: Int,
    val nowMs: Long
)

/**
 * 开口匹配结果四态，禁 null。
 * Ready 余量充足，附是否需束带；Degraded 套口过窄余量为负；
 * Empty 书厚为零；Failed 尺寸为负或非法。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class SleeveopenResult {
    data class Ready(
        val margin: Int,
        val needsBand: Boolean,
        val suggestedWidth: Int,
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveopenResult()

    data class Degraded(
        val margin: Int,
        val suggestedWidth: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveopenResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveopenResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleeveopenResult()
}
