package io.legado.app.core.host.michelblank

/**
 * 含笑纹空态兜底模型（纯 JVM 整数，不读系统钟、不做 IO、不依赖平台类）。
 *
 * 三种空态口径：
 * 1. 瓣数为 0 → petal-zero，建议先补瓣数再出纹；
 * 2. 花径非法（0 或负值） → diameter-invalid，建议花径订正为正整数；
 * 3. 花数为 0 → flower-zero，建议添注花数再排布。
 * 瓣数、花数为负落 Failed；花径小于瓣数落 Degraded（布瓣偏挤，软性提醒）；其余落 Ready。
 * nowMs 仅作入参透传，禁止在模型内取系统时钟。
 */

/** 已通过空态校验的版式留档（不可变，纯整数）。 */
data class MichelblankLayout(
    val petalCount: Int,
    val flowerDiameter: Int,
    val flowerCount: Int,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；空值由状态承载，禁 null 兜底。 */
sealed class MichelblankState {

    /** 版式成立：三项输入齐备且相称。 */
    data class Ready(val layout: MichelblankLayout, val nowMs: Long) : MichelblankState()

    /** 版式偏挤：花径小于瓣数，需放宽花径；结论仍可读。 */
    data class Degraded(
        val layout: MichelblankLayout,
        val reasonKey: String,
        val nowMs: Long,
    ) : MichelblankState()

    /** 空态：三项之一不足以成纹，附文案键与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
        val nowMs: Long,
    ) : MichelblankState()

    /** 非法态：瓣数或花数越界为负，不可继续计算。 */
    data class Failed(val reasonKey: String, val nowMs: Long) : MichelblankState()
}

/** 空态兜底状态迁移器；无内部时钟，无平台依赖。 */
class MichelblankModel {

    /**
     * 由瓣数、花径、花数判定落入哪一空态，或给出留档版式。
     * @param petalCount 瓣数（非负整数）
     * @param flowerDiameter 花径（正整数为合法；0 与负均按非法空态处理）
     * @param flowerCount 花数（非负整数）
     * @param nowMs 调用方传入的时间戳；模型不取系统时钟
     */
    fun evaluate(
        petalCount: Int,
        flowerDiameter: Int,
        flowerCount: Int,
        nowMs: Long,
    ): MichelblankState {
        if (petalCount < 0 || flowerCount < 0) {
            return MichelblankState.Failed("michelblank-invalid-input", nowMs)
        }
        if (petalCount == 0) {
            return MichelblankState.Empty(
                reasonKey = "michelblank-petal-zero",
                suggestion = "先补瓣数再出纹",
                nowMs = nowMs,
            )
        }
        if (flowerDiameter <= 0) {
            return MichelblankState.Empty(
                reasonKey = "michelblank-diameter-invalid",
                suggestion = "花径须为正整数",
                nowMs = nowMs,
            )
        }
        if (flowerCount == 0) {
            return MichelblankState.Empty(
                reasonKey = "michelblank-flower-zero",
                suggestion = "添注花数再排布",
                nowMs = nowMs,
            )
        }
        val layout = MichelblankLayout(
            petalCount = petalCount,
            flowerDiameter = flowerDiameter,
            flowerCount = flowerCount,
        )
        return if (flowerDiameter < petalCount) {
            MichelblankState.Degraded(
                layout = layout,
                reasonKey = "michelblank-diameter-thin",
                nowMs = nowMs,
            )
        } else {
            MichelblankState.Ready(layout = layout, nowMs = nowMs)
        }
    }
}
