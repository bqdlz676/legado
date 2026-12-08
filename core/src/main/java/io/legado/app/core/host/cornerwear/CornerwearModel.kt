package io.legado.app.core.host.cornerwear

/**
 * 书角磨损诊断输入。
 * turnCount 累计翻动次数；paperGrade 纸质等级 1（最糙）至 5（最韧）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么翻动次数与纸质放一起：同样翻一百次，糙纸与韧纸掉角速度不同，
 * 磨损度必须把纸质折减进去才有意义。
 */
data class CornerwearInput(
    val turnCount: Int,
    val paperGrade: Int,
    val nowMs: Long
)

/**
 * 磨损诊断结果四态，禁 null。
 * Ready 磨损轻度；Degraded 磨损偏重或已破角；
 * Empty 尚未翻动；Failed 次数为负或纸质等级非法。
 * wear 统一收口在 0–1000；broken 为磨损度超过 800 的破角标记。
 */
sealed class CornerwearResult {
    data class Ready(
        val wear: Int,
        val broken: Boolean,
        val suggestReplace: Boolean,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : CornerwearResult()

    data class Degraded(
        val wear: Int,
        val broken: Boolean,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerwearResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerwearResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : CornerwearResult()
}
