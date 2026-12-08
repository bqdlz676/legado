package io.legado.app.core.host.sleevefit

/**
 * 护书套长度贴合输入。
 * sleeveLength 套长（毫米，整数）；bookHeight 书高（毫米，整数）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么用千分比：覆盖比例要同时表达整数档位与不露脊阈值 800，千分比避免小数。
 */
data class SleevefitInput(
    val sleeveLength: Int,
    val bookHeight: Int,
    val nowMs: Long
)

/**
 * 长度贴合结果四态，禁 null。
 * Ready 覆盖达到阈值不露脊；Degraded 露脊需加长；
 * Empty 书高为零；Failed 尺寸为负或非法。
 * 每态都带 reasonKey 与 suggestionKey，壳层只做文案翻译，不自行判断。
 */
sealed class SleevefitResult {
    data class Ready(
        val ratio: Int,
        val exposesSpine: Boolean,
        val suggestedLength: Int,
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevefitResult()

    data class Degraded(
        val ratio: Int,
        val exposesSpine: Boolean,
        val suggestedLength: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevefitResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevefitResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : SleevefitResult()
}
