package io.legado.app.core.text.layout.squeeze

/**
 * 行末残余对齐口径（不可变）。
 *
 * 〔档位口径〕
 *  - [Flush]：残余小于可注入容差，视为排满，不再微调。
 *  - [Spread]：残余 >0 且本行压缩过；残余均摊回字间空隙，把行末补匀。
 *  - [Ragged]：残余 >0 但本行没压过；保持末行不齐，不许为撑满而强拉字距。
 */
sealed class ResidueVerdict {

    /** 残余在容差内，视为齐行。 */
    object Flush : ResidueVerdict()

    /** 残余均摊回字间。 */
    data class Spread(val residuePx: Double) : ResidueVerdict()

    /** 保持参差末行，不强行撑满。 */
    data class Ragged(val residuePx: Double) : ResidueVerdict()
}

/**
 * 残余量与对齐方式的输入规格。
 *
 * @param residuePx 行末残余宽（px）：版心宽 − 已排内容宽。
 * @param tolerancePx 可注入容差（px）；残余小于它即视为排满。≤0 回落 [DEFAULT_TOLERANCE]。
 */
data class ResidueSpec(
    val residuePx: Double,
    val tolerancePx: Double = ResidueSpec.DEFAULT_TOLERANCE,
) {
    companion object {
        /** 缺省容差：半像素以内的缝隙肉眼不可辨，不值得再拉字距。 */
        const val DEFAULT_TOLERANCE: Double = 0.5
    }

    /** 生效容差：注入值非正回落缺省，避免容差被置 0 后把一切残余都判成不齐。 */
    val effectiveTolerancePx: Double
        get() = if (tolerancePx > 0.0) tolerancePx else DEFAULT_TOLERANCE
}

/**
 * 行末残余裁决：先看残余是否小到可忽略，再按本行是否压过决定补匀还是留参差。
 *
 * 〔为什么未压过不许撑满〕一段没被压缩的末行字距已是排版原状，为对齐把字距
 * 拉大到无内容可依的位置，会出现字间洞；末行参差是古籍排版的常态，不强行齐行。
 * 纯函数，不改入参。
 */
object Residue {

    /**
     * 裁决行末残余如何处理。
     *
     * @param press 本行挤压裁决；[PressVerdict.Pressed] 视为压缩过。
     * @param spec 残余量与容差规格。
     */
    fun residue(press: PressVerdict, spec: ResidueSpec): ResidueVerdict {
        if (spec.residuePx <= 0.0 || spec.residuePx < spec.effectiveTolerancePx) {
            return ResidueVerdict.Flush
        }
        return if (press is PressVerdict.Pressed) {
            ResidueVerdict.Spread(spec.residuePx)
        } else {
            ResidueVerdict.Ragged(spec.residuePx)
        }
    }
}
