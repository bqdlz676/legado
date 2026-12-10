package io.legado.app.core.a2.rubbing2

/**
 * 石面品相快照。
 *
 * @param threshold 噪声阈值（越界已钳到 0..1）
 * @param flowerCount 石花斑块数，随阈值确定性增长
 * @param erosionRatio 字口崩缺比例 0..1
 * @param eroded 崩缺比例 >0.5，字口已残，提示换拓本
 * @param clamped 阈值越界被钳制
 */
data class StoneResult(
    val threshold: Double,
    val flowerCount: Int,
    val erosionRatio: Double,
    val eroded: Boolean,
    val clamped: Boolean,
)

/** 石面检视器：石花斑块按噪声阈值生成，字口崩缺单独记账。 */
object Stone {

    /** 崩缺比超过此值标 eroded，提示换拓本；恰 0.5 归合法。 */
    const val ERODED_THRESHOLD: Double = 0.5

    /** 阈值满格时的斑块上限，避免石花铺满石面盖住字口。 */
    private const val MAX_PLAQUES: Int = 12

    /**
     * 检视一处石面。
     *
     * 阈值越界（0..1）钳制并标 clamped；斑块数由阈值与上限相乘取整，
     * 同输入同输出，便于对账回放；崩缺比先钳 0..1 再判 eroded。
     */
    fun examine(threshold: Double, erosionRatio: Double): StoneResult {
        val clamped = threshold < 0.0 || threshold > 1.0
        val safeThreshold = threshold.coerceIn(0.0, 1.0)
        val safeErosion = erosionRatio.coerceIn(0.0, 1.0)
        val flowerCount = (safeThreshold * MAX_PLAQUES).toInt()
        return StoneResult(
            threshold = safeThreshold,
            flowerCount = flowerCount,
            erosionRatio = safeErosion,
            eroded = safeErosion > ERODED_THRESHOLD,
            clamped = clamped,
        )
    }
}
