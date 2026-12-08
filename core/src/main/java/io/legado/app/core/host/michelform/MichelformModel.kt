package io.legado.app.core.host.michelform

/**
 * 含笑纹瓣位配比模型（纯 JVM 整数，不读系统钟、不做 IO、不依赖平台类）。
 *
 * 判定口径：瓣数、花径为负落 Failed；瓣数为零落 Empty；花径为零落 Empty；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；
 * 瓣缘弧高 = 半径 × 每瓣角 / 360（半径 = 花径 / 2，全程整数，除法前先判零）；
 * 每瓣角 < 36 度判需减瓣，落 Degraded；其余落 Ready。
 * nowMs 仅作入参透传，禁止在模型内取系统时钟。
 */
private const val FULL_ANGLE = 360
private const val REDUCE_ANGLE = 36

/** 单瓣计算结论（不可变，纯整数；单位与花径一致）。 */
data class MichelformPetal(
    val perAngle: Int,
    val edgeRise: Int,
    val reducePetals: Boolean,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed；空值由状态承载，禁 null 兜底。 */
sealed class MichelformState {

    /** 配比成立：瓣角充裕，可直接压印。 */
    data class Ready(val petal: MichelformPetal, val nowMs: Long) : MichelformState()

    /** 瓣角偏瘦，需减瓣后再压；结论仍可读。 */
    data class Degraded(
        val petal: MichelformPetal,
        val reasonKey: String,
        val nowMs: Long,
    ) : MichelformState()

    /** 空态：输入不足以成纹，附文案键与建议。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
        val nowMs: Long,
    ) : MichelformState()

    /** 非法态：输入越界，不可继续计算。 */
    data class Failed(val reasonKey: String, val nowMs: Long) : MichelformState()
}

/** 瓣位配比状态迁移器；无内部时钟，无平台依赖。 */
class MichelformModel {

    /**
     * 由瓣数与花径推每瓣角、瓣缘弧高与减瓣建议。
     * @param petalCount 瓣数（正整数）
     * @param flowerDiameter 花径（正整数，单位自定义）
     * @param nowMs 调用方传入的时间戳；模型不取系统时钟
     */
    fun evaluate(petalCount: Int, flowerDiameter: Int, nowMs: Long): MichelformState {
        if (petalCount < 0 || flowerDiameter < 0) {
            return MichelformState.Failed("michelform-invalid-input", nowMs)
        }
        if (petalCount == 0) {
            return MichelformState.Empty(
                reasonKey = "michelform-petal-zero",
                suggestion = "补足瓣数后再压印",
                nowMs = nowMs,
            )
        }
        if (flowerDiameter == 0) {
            return MichelformState.Empty(
                reasonKey = "michelform-diameter-zero",
                suggestion = "订正花径为正整数",
                nowMs = nowMs,
            )
        }
        val perAngle = FULL_ANGLE / petalCount
        val radius = flowerDiameter / 2
        val edgeRise = if (radius == 0) 0 else radius * perAngle / FULL_ANGLE
        val reducePetals = perAngle < REDUCE_ANGLE
        val petal = MichelformPetal(
            perAngle = perAngle,
            edgeRise = edgeRise,
            reducePetals = reducePetals,
        )
        return if (reducePetals) {
            MichelformState.Degraded(
                petal = petal,
                reasonKey = "michelform-angle-thin",
                nowMs = nowMs,
            )
        } else {
            MichelformState.Ready(petal = petal, nowMs = nowMs)
        }
    }
}
