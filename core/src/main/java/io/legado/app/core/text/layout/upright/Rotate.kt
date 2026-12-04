package io.legado.app.core.text.layout.upright

/**
 * 旋转口径：全直立 / 半角西文数字转九十度 / 按片段长度自动取舍。
 */
enum class RotateMode {

    /** 全部直立：全角口径，任何片段都不横躺。 */
    UPRIGHT,

    /** 半角 LATIN / DIGIT 顺时针转九十度；HAN / PUNCT 直立。 */
    ROTATE90,

    /** 按片段长度取舍：长片段横躺，短片段逐字直立；取舍结果标 [RotatedRun.autoChosen]。 */
    AUTO,
}

/**
 * 旋转裁决结果。
 *
 * @param rotated 是否横躺（输出必带）；false 即直立占格。
 * @param autoChosen 该取舍由 AUTO 规则给出。
 * @param invalid 裁决被拒绝：汉字被要求旋转等不可执行情形，保持直立。
 */
data class RotatedRun(
    val run: Run,
    val rotated: Boolean,
    val autoChosen: Boolean = false,
    val invalid: Boolean = false,
)

/**
 * 方向裁决：只决定转不转，不算占列（归 [Fit]），不画字形。
 */
object Rotate {

    /** AUTO 阈值：半角片段码点数达到此列数才横躺，不足则逐字直立。 */
    const val DEFAULT_AUTO_THRESHOLD: Int = 2

    /**
     * 裁决一个片段的旋转方向。
     *
     * @param run 待裁决片段。
     * @param mode 旋转口径。
     * @param autoThreshold AUTO 横躺阈值（码点 / 列数）。
     * @param forceRotate 上层强制要求旋转；用于校验汉字拒绝路径。
     */
    fun rotate(
        run: Run,
        mode: RotateMode,
        autoThreshold: Int = DEFAULT_AUTO_THRESHOLD,
        forceRotate: Boolean = false,
    ): RotatedRun {
        // 汉字被要求旋转：拒绝并保持直立——汉字转了就不是书。
        // 普通口径下汉字本就直立，不算拒绝；只有上层显式要求转汉字才判 invalid。
        if (run.kind == RunKind.HAN && forceRotate) {
            return RotatedRun(run, rotated = false, invalid = true)
        }

        return when (mode) {
            RotateMode.UPRIGHT -> RotatedRun(run, rotated = false)

            RotateMode.ROTATE90 -> {
                val canRotate = run.halfWidth &&
                    (run.kind == RunKind.LATIN || run.kind == RunKind.DIGIT)
                RotatedRun(run, rotated = canRotate)
            }

            RotateMode.AUTO -> {
                val eligible = run.halfWidth &&
                    (run.kind == RunKind.LATIN || run.kind == RunKind.DIGIT)
                if (!eligible) {
                    RotatedRun(run, rotated = false, autoChosen = false)
                } else {
                    val layDown = run.codePointCount >= autoThreshold
                    RotatedRun(run, rotated = layDown, autoChosen = true)
                }
            }
        }
    }
}
