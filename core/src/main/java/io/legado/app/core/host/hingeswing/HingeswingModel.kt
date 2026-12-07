package io.legado.app.core.host.hingeswing

/**
 * 翻页轴位移诊断输入。
 * swingAngle 翻动角度（整数度，0–180）；spineLength 轴长（单位：0.1mm）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么两个量一起判：位移由轴长张成、由角度放大，
 * 只看角度判断撕页会把短轴误判成撕页。
 */
data class HingeswingInput(
    val swingAngle: Int,
    val spineLength: Int,
    val nowMs: Long
)

/**
 * 翻页轴位移诊断结果四态，禁 null。
 * Ready 位移在安全区间；Degraded 位移超过轴长四分之一判撕页；
 * Empty 轴长为零；Failed 负值、角度越界或轴长非法。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class HingeswingResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val displacement: Int,
        val quarter: Int,
        val suggestedAngle: Int,
        val nowMs: Long
    ) : HingeswingResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val displacement: Int,
        val quarter: Int,
        val suggestedAngle: Int,
        val nowMs: Long
    ) : HingeswingResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeswingResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingeswingResult()
}
