package io.legado.app.core.text.layout.register

/**
 * 错版判定档位。
 */
enum class RegisterVerdict {

    /** 偏差在单档容差内：两版对齐，可直接叠印。 */
    ALIGNED,

    /** 偏差超单档但未破两档：轻微重影，人眼可接受但须留痕，供上层观察。 */
    SLIGHT,

    /** 偏差破两档：错版，必须上报，不得靠本层硬拉。 */
    MISPRINT;
}

/**
 * 容差判定回执。
 *
 * 〔容差口径〕单档容差 = 字号 × 可注入比例；两档为单档的两倍。
 * 偏差 ≤ 单档 [RegisterVerdict.ALIGNED]；≤ 两档 [RegisterVerdict.SLIGHT]；
 * 破两档 [RegisterVerdict.MISPRINT]。两档分立是为把「可接受的轻微重影」
 * 和「必须上报的错版」分开；只设单档会把二者混成一类。
 *
 * 〔回落口径〕字号 ≤0 回落默认字号 24px；比例 ≤0 回落默认 0.06；
 * 回落均标 [assumed] 并置 [invalid]，坏参数不进乘法放大。
 *
 * @property distance 待判欧氏距离（px）。
 * @property charSizePx 解析后字号（px）；坏参回落 24。
 * @property ratio 解析后可注入比例；坏参回落 0.06。
 * @property threshold 单档容差（px）。
 * @property doubleThreshold 两档容差（px）。
 * @property verdict 判定档位。
 * @property invalid 字号或比例坏参已回落。
 * @property assumed 坏参回落默认值的留痕。
 */
data class RegisterTolerance(
    val distance: Double,
    val charSizePx: Double,
    val ratio: Double,
    val threshold: Double,
    val doubleThreshold: Double,
    val verdict: RegisterVerdict,
    val invalid: Boolean,
    val assumed: Boolean,
) {

    companion object {

        /** 字号坏参回落基准（px）；与全层字号兜底口径一致。 */
        const val DEFAULT_CHAR_SIZE: Double = 24.0

        /** 比例坏参回落基准：单字宽的 6% 内视为可注入偏移。 */
        const val DEFAULT_RATIO: Double = 0.06

        /**
         * 判错版：[distance] 为两版欧氏距离；[ratio] 为可注入偏移占字号的比例。
         */
        fun tolerance(
            distance: Double,
            charSizePx: Double,
            ratio: Double = DEFAULT_RATIO,
        ): RegisterTolerance {
            val sizeInvalid = !(charSizePx > 0.0)
            val ratioInvalid = !(ratio > 0.0)
            val resolvedSize = if (sizeInvalid) DEFAULT_CHAR_SIZE else charSizePx
            val resolvedRatio = if (ratioInvalid) DEFAULT_RATIO else ratio
            val assumed = sizeInvalid || ratioInvalid
            val invalid = assumed

            val threshold = resolvedSize * resolvedRatio
            val doubleThreshold = threshold * 2.0
            // 非有限距离无可比口径：按破两档处理，避免 NaN 吞掉判定。
            val finiteDistance = if (distance.isFinite()) distance else Double.POSITIVE_INFINITY
            val verdict = when {
                finiteDistance <= threshold -> RegisterVerdict.ALIGNED
                finiteDistance <= doubleThreshold -> RegisterVerdict.SLIGHT
                else -> RegisterVerdict.MISPRINT
            }
            return RegisterTolerance(
                distance = distance,
                charSizePx = resolvedSize,
                ratio = resolvedRatio,
                threshold = threshold,
                doubleThreshold = doubleThreshold,
                verdict = verdict,
                invalid = invalid,
                assumed = assumed,
            )
        }
    }
}
