package io.legado.app.core.host.hingealign

/**
 * 两半对齐诊断输入。
 * deviation 对齐偏差（单位：百分之一页宽）；pageWidth 页宽（单位：像素）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么两个量一起判：偏差要折成错位像素才看得懂，
 * 只给比例不给页宽，用户无法判断纸面错位程度。
 */
data class HingealignInput(
    val deviation: Int,
    val pageWidth: Int,
    val nowMs: Long
)

/**
 * 两半对齐诊断结果四态，禁 null。
 * Ready 偏差在容差内；Degraded 偏差大于 2 需重压；
 * Empty 页宽为零无可校面；Failed 负值非法。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class HingealignResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val misalignPx: Int,
        val suggestedPressure: Int,
        val nowMs: Long
    ) : HingealignResult()

    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val misalignPx: Int,
        val suggestedPressure: Int,
        val nowMs: Long
    ) : HingealignResult()

    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingealignResult()

    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : HingealignResult()
}
