package io.legado.app.core.a2.seal2

/** 印面三型：方 / 圆 / 椭圆。 */
enum class SealShape {
    /** 方形印面。 */
    SQUARE,

    /** 圆形印面。 */
    CIRCLE,

    /** 椭圆印面。 */
    OVAL,
}

/**
 * 落印结果。
 *
 * @param shape 印面型制
 * @param size 印面尺寸；≤0 判 invalid，尺寸记 0
 * @param concentration 朱砂浓度，钳到 0..1
 * @param pressure 落印压感，钳到 0..1
 * @param defectRatio 残缺比例 = 1 − 压感：轻压着墨不全，残缺随压感下降
 * @param broken 残缺比例超阈值，提示重盖
 * @param invalid 印面尺寸非正
 */
data class StampResult(
    val shape: SealShape,
    val size: Double,
    val concentration: Double,
    val pressure: Double,
    val defectRatio: Double,
    val broken: Boolean,
    val invalid: Boolean,
)

/**
 * 印章落印器：按印面型制、尺寸、朱砂浓度与压感折算残缺程度。
 *
 * 残缺与压感分开记：压感是施力输入，残缺是落印品相输出；上层既要回看按压力道，
 * 也要按残缺比决定是否提示重盖，混成一个数会丢对账口径。
 */
object Stamp {

    /** 残缺比超过此值判 broken，提示重盖。 */
    const val BROKEN_THRESHOLD: Double = 0.6

    /**
     * 落印一次。
     *
     * 口径：尺寸 ≤0 判 invalid，尺寸记 0；浓度与压感越界分别钳到 0..1；
     * 残缺比 = 1 − 压感，合法件残缺 >0.6 标 broken。
     */
    fun stamp(shape: SealShape, size: Double, concentration: Double, pressure: Double): StampResult {
        val invalid = size <= 0.0
        val safeSize = if (invalid) 0.0 else size
        val safeConcentration = concentration.coerceIn(0.0, 1.0)
        val safePressure = pressure.coerceIn(0.0, 1.0)
        val defectRatio = 1.0 - safePressure
        val broken = !invalid && defectRatio > BROKEN_THRESHOLD
        return StampResult(
            shape = shape,
            size = safeSize,
            concentration = safeConcentration,
            pressure = safePressure,
            defectRatio = defectRatio,
            broken = broken,
            invalid = invalid,
        )
    }
}
