package io.legado.app.core.text.layout.ruling

/**
 * 乌丝栏界行规格：列数、列距、线粗、隔列步长、是否只画外框。
 *
 * 〔归一口径〕脏输入就地归一不抛异常：列数 / 列距非正判 invalid，规则层返空；
 * 线粗非正回落 1px、步长非正回落 1，均标 assumed；线粗超过列距三成标 tooThick 并压到三成，
 * 线粗不能吃掉字位。本件只算规格与留痕，不画线、不绑平台。
 */
class GridSpec(
    val colCount: Int,
    val colPitchPx: Double,
    val thicknessPx: Double,
    val everyN: Int,
    val outerFrameOnly: Boolean,
) {
    /** 规格含脏成分：列数 / 列距非正会导致规则层返空，线粗 / 步长非正走回落档。 */
    val invalid: Boolean =
        colCount <= 0 || colPitchPx <= 0 || thicknessPx <= 0 || everyN <= 0

    /** 线粗 / 步长脏值已回落默认档的留痕。 */
    val assumed: Boolean

    /** 线粗曾超过列距三成、已被压到三成上限的留痕。 */
    val tooThick: Boolean

    /** 归一后线粗 px（assumed / tooThick 回落后的值）。 */
    val effectiveThicknessPx: Double

    /** 归一后隔列步长（assumed 回落 1）。 */
    val effectiveEveryN: Int

    init {
        val thicknessAssumed = thicknessPx <= 0
        val everyAssumed = everyN <= 0
        assumed = thicknessAssumed || everyAssumed
        val rawThickness = if (thicknessAssumed) DEFAULT_THICKNESS_PX else thicknessPx
        val pitch = if (colPitchPx > 0.0) colPitchPx else 0.0
        val cap = pitch * THICKNESS_RATIO_CAP
        tooThick = pitch > 0.0 && rawThickness > cap
        effectiveThicknessPx = if (tooThick) cap else rawThickness
        effectiveEveryN = if (everyAssumed) DEFAULT_EVERY_N else everyN
    }

    companion object {
        /** 线粗脏值回落档：1px 是多数屏上不断线的最低整数线宽。 */
        const val DEFAULT_THICKNESS_PX: Double = 1.0

        /** 步长脏值回落档：每列一条界行。 */
        const val DEFAULT_EVERY_N: Int = 1

        /** 线粗占列距上限：三成以外即侵入字位。 */
        const val THICKNESS_RATIO_CAP: Double = 0.3
    }
}
