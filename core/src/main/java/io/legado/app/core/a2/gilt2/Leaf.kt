package io.legado.app.core.a2.gilt2

/**
 * 描金箔片回执。
 *
 * @param size 箔片尺寸；非法尺寸落到 0
 * @param metal 归一后的金属度 0..1，0 为哑粉、1 为足金
 * @param invalid true＝箔片尺寸 ≤0，不构成可贴金片
 * @param clamped true＝金属度越界，已钳到 0..1
 */
data class Leaf(
    val size: Double,
    val metal: Double,
    val invalid: Boolean,
    val clamped: Boolean,
) {

    companion object {
        /**
         * 描金箔片：箔片尺寸与金属度。
         *
         * 为什么尺寸非法直接作废而金属度只钳制：尺寸 ≤0 贴上去什么也看不见，留着会在铺贴层
         * 占一个空位；金属度只是光泽强弱，越界值收成边界色仍可参与画面，不致整片作废。
         */

        /**
         * 核定一片金箔。尺寸 ≤0 判 invalid 落 0；金属度越界钳 0..1 标 clamped。
         */
        fun foil(size: Double, metal: Double): Leaf {
            val metalClamped = metal !in 0.0..1.0
            val metalNorm = metal.coerceIn(0.0, 1.0)
            if (size <= 0.0) {
                return Leaf(size = 0.0, metal = metalNorm, invalid = true, clamped = metalClamped)
            }
            return Leaf(size = size, metal = metalNorm, invalid = false, clamped = metalClamped)
        }
    }
}

