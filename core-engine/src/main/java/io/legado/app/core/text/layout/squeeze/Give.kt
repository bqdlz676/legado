package io.legado.app.core.text.layout.squeeze

/**
 * 整段让行裁决结果（不可变）。
 *
 * 〔档位口径〕
 *  - [Inline]：段长 ≤ 本行剩余宽，留在本行排完，无需让行。
 *  - [GiveLine]：段长超出剩余宽、但不超过一整行；整段挪下一行从头排，不在本行列尾硬塞。
 *  - [MustPress]：段长超过一整行，整段挪行也放不下，只能走挤压，让行无意义。
 *  - [Invalid]：整行宽为非正，版面模型非法。
 */
sealed class GiveVerdict {

    /** 段长在本行剩余宽之内，行内排完。 */
    object Inline : GiveVerdict()

    /** 整段让出本行，挪到下一行。 */
    object GiveLine : GiveVerdict()

    /** 段超一整行，让行无用，只能挤压。 */
    object MustPress : GiveVerdict()

    /** 整行宽非正，模型非法。 */
    object Invalid : GiveVerdict()
}

/**
 * 整段让行判定：一段引文 / 注文是留在本行、整段下沉，还是只能挤压。
 *
 * 〔为什么必须先比对整行宽〕让行成立的前提是下一行整行装得下；若一段比一整行还长，
 * 下沉到下一行照样溢出，会在行间反复下推形成死循环。故超整行直接判 [MustPress]，
 * 把局面交回挤压层，不让行层空转。纯函数，不改入参。
 */
object Give {

    /**
     * 裁决一段文字的落行方式。
     *
     * @param segmentPx 本段总宽（px）。
     * @param availPx 本行剩余可用宽（px）。
     * @param linePx 一整行的版心宽（px）；≤0 判 [GiveVerdict.Invalid]。
     */
    fun give(
        segmentPx: Double,
        availPx: Double,
        linePx: Double,
    ): GiveVerdict {
        if (linePx <= 0.0) return GiveVerdict.Invalid
        if (segmentPx <= availPx) return GiveVerdict.Inline
        if (segmentPx <= linePx) return GiveVerdict.GiveLine
        return GiveVerdict.MustPress
    }
}
