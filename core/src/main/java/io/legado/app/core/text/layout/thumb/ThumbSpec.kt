package io.legado.app.core.text.layout.thumb

/**
 * 缩略规格：目标框与源页尺寸；缩放比按最小比保持比例，过小钳到 [MIN_SCALE]。
 *
 * 〔为什么按最小比〕缩略不是铺满目标框：宽高比不一致时取 min，保证整页进框、不裁边；
 * 溢出方向留空由上层对齐，本层不算留白。
 *
 * 〔非法口径〕任一尺寸 ≤0 判 [invalid]：坏尺寸不进除法（除零 / 负比会出负缩放），
 * 回执比例落 0，不回写任何参数。
 *
 * 〔钳制口径〕原始比例 < 1/64 时钳到 1/64 并标 [clamped]：再小的源页缩下去已是一片
 * 灰，保留下限档位，避免上层拿到 0 量级比例后按像素取整时丢整页。
 *
 * @property targetW 目标框宽（px，>0 才有效）。
 * @property targetH 目标框高（px，>0 才有效）。
 * @property srcW 源页宽（px，>0 才有效）。
 * @property srcH 源页高（px，>0 才有效）。
 */
data class ThumbSpec(
    val targetW: Int,
    val targetH: Int,
    val srcW: Int,
    val srcH: Int,
) {

    /** 任一入参 ≤0：规格非法，不参与缩放。 */
    val invalid: Boolean
        get() = targetW <= 0 || targetH <= 0 || srcW <= 0 || srcH <= 0

    /** 未钳制的原始最小比；非法时落 0，避免除零。 */
    private val rawScale: Double
        get() = if (invalid) 0.0 else minOf(targetW.toDouble() / srcW, targetH.toDouble() / srcH)

    /** 原始比例过小：已被下限钳制。 */
    val clamped: Boolean
        get() = !invalid && rawScale < MIN_SCALE

    /** 缩放比：保持比例的最小比；非法落 0，过小钳到 [MIN_SCALE]。 */
    val scale: Double
        get() = if (invalid) 0.0 else rawScale.coerceAtLeast(MIN_SCALE)

    companion object {

        /** 比例下限：1/64；再小的缩略不可辨，钳住供上层保档位。 */
        const val MIN_SCALE: Double = 1.0 / 64.0

        /** 拼规格；非法标记由 [invalid] 对外披露，本层不回落默认尺寸。 */
        fun of(targetW: Int, targetH: Int, srcW: Int, srcH: Int): ThumbSpec =
            ThumbSpec(targetW, targetH, srcW, srcH)
    }
}
