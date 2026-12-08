package io.legado.app.core.host.michelweight

/**
 * 含笑纹压深称量模型（纯 JVM 整数，不读系统钟、不做 IO、不依赖平台类）。
 *
 * 判定口径：纸厚、压深为负落 Failed；纸厚为零落 Failed；压深为零落 Empty；
 * 压穿阈值 = 纸厚 × 3 / 5（整数商，乘法先于除法，避免先除丢精度）；
 * 压深 > 阈值判压穿，落 Degraded；凸高 = 压深（背面隆起与压深同值，整数）；
 * 建议压深：压穿时回落到 纸厚 × 2 / 5，未压穿时维持原压深。
 * nowMs 仅作入参透传，禁止在模型内取系统时钟。
 */
private const val PIERCE_NUMERATOR = 3
private const val DEPTH_DENOMINATOR = 5
private const val SAFE_NUMERATOR = 2

/** 单次压印称量结论（不可变，纯整数）。 */
data class MichelweightImpression(
    val reliefHeight: Int,
    val pierced: Boolean,
    val suggestedDepth: Int,
    val safeThreshold: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；空值由状态承载，禁 null 兜底。 */
sealed class MichelweightState {

    /** 压深安全：凸高可成纹，未压穿。 */
    data class Ready(val impression: MichelweightImpression, val nowMs: Long) : MichelweightState()

    /** 已压穿：给出回落建议压深；结论仍可读。 */
    data class Degraded(
        val impression: MichelweightImpression,
        val reasonKey: String,
        val nowMs: Long,
    ) : MichelweightState()

    /** 空态：压深为零，无纹可压，附文案键与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
        val nowMs: Long,
    ) : MichelweightState()

    /** 非法态：输入越界，不可继续计算。 */
    data class Failed(val reasonKey: String, val nowMs: Long) : MichelweightState()
}

/** 压深称量状态迁移器；无内部时钟，无平台依赖。 */
class MichelweightModel {

    /**
     * 由压深与纸厚推凸高、压穿判定与建议压深。
     * @param pressDepth 压深（非负整数，单位自定义）
     * @param paperThickness 纸厚（正整数，单位与压深一致）
     * @param nowMs 调用方传入的时间戳；模型不取系统时钟
     */
    fun evaluate(pressDepth: Int, paperThickness: Int, nowMs: Long): MichelweightState {
        if (paperThickness <= 0 || pressDepth < 0) {
            return MichelweightState.Failed("michelweight-invalid-input", nowMs)
        }
        if (pressDepth == 0) {
            return MichelweightState.Empty(
                reasonKey = "michelweight-depth-zero",
                suggestion = "下压压深至安全区间再成纹",
                nowMs = nowMs,
            )
        }
        val safeThreshold = paperThickness * PIERCE_NUMERATOR / DEPTH_DENOMINATOR
        val pierced = pressDepth > safeThreshold
        val suggestedDepth = if (pierced) {
            paperThickness * SAFE_NUMERATOR / DEPTH_DENOMINATOR
        } else {
            pressDepth
        }
        val impression = MichelweightImpression(
            reliefHeight = pressDepth,
            pierced = pierced,
            suggestedDepth = suggestedDepth,
            safeThreshold = safeThreshold,
        )
        return if (pierced) {
            MichelweightState.Degraded(
                impression = impression,
                reasonKey = "michelweight-pierced",
                nowMs = nowMs,
            )
        } else {
            MichelweightState.Ready(impression = impression, nowMs = nowMs)
        }
    }
}
