package io.legado.app.core.host.michelstep

/**
 * 含笑纹花层排布模型（纯 JVM 整数，不读系统钟、不做 IO、不依赖平台类）。
 *
 * 判定口径：花数、叶间距、枝长、花径为负落 Failed；花数为零落 Empty；花径为零落 Empty；
 * 每花层高 = 枝长 / 花数（整数商，除法前先判花数为零）；
 * 末花余高 = 枝长 - 花数 × 每花层高（整数余数）；
 * 层高 < 花径判需减花，落 Degraded；其余落 Ready。
 * nowMs 仅作入参透传，禁止在模型内取系统时钟。
 */

/** 单轮花层排布结论（不可变，纯整数）。 */
data class MichelstepTier(
    val tierHeight: Int,
    val remainder: Int,
    val reduceFlowers: Boolean,
    val leafGap: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；空值由状态承载，禁 null 兜底。 */
sealed class MichelstepState {

    /** 排布成立：层高足以承花，可直接压印。 */
    data class Ready(val tier: MichelstepTier, val nowMs: Long) : MichelstepState()

    /** 层高不足，需减花后再排；结论仍可读。 */
    data class Degraded(
        val tier: MichelstepTier,
        val reasonKey: String,
        val nowMs: Long,
    ) : MichelstepState()

    /** 空态：输入不足以成层，附文案键与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
        val nowMs: Long,
    ) : MichelstepState()

    /** 非法态：输入越界，不可继续计算。 */
    data class Failed(val reasonKey: String, val nowMs: Long) : MichelstepState()
}

/** 花层排布状态迁移器；无内部时钟，无平台依赖。 */
class MichelstepModel {

    /**
     * 由花数、叶间距、枝长与花径推每花层高、末花余高与减花建议。
     * @param flowerCount 花数（正整数）
     * @param leafGap 叶间距（正整数，仅作排布参照）
     * @param stemLength 枝长（正整数，单位与花径一致）
     * @param flowerDiameter 花径（正整数）
     * @param nowMs 调用方传入的时间戳；模型不取系统时钟
     */
    fun evaluate(
        flowerCount: Int,
        leafGap: Int,
        stemLength: Int,
        flowerDiameter: Int,
        nowMs: Long,
    ): MichelstepState {
        if (flowerCount < 0 || leafGap < 0 || stemLength < 0 || flowerDiameter < 0) {
            return MichelstepState.Failed("michelstep-invalid-input", nowMs)
        }
        if (flowerCount == 0) {
            return MichelstepState.Empty(
                reasonKey = "michelstep-flower-zero",
                suggestion = "添注花数再排布",
                nowMs = nowMs,
            )
        }
        if (flowerDiameter == 0) {
            return MichelstepState.Empty(
                reasonKey = "michelstep-diameter-zero",
                suggestion = "订正花径为正整数",
                nowMs = nowMs,
            )
        }
        val tierHeight = stemLength / flowerCount
        val remainder = stemLength - flowerCount * tierHeight
        val reduceFlowers = tierHeight < flowerDiameter
        val tier = MichelstepTier(
            tierHeight = tierHeight,
            remainder = remainder,
            reduceFlowers = reduceFlowers,
            leafGap = leafGap,
        )
        return if (reduceFlowers) {
            MichelstepState.Degraded(
                tier = tier,
                reasonKey = "michelstep-tier-thin",
                nowMs = nowMs,
            )
        } else {
            MichelstepState.Ready(tier = tier, nowMs = nowMs)
        }
    }
}
