package io.legado.app.core.text.layout.vertical

/**
 * 竖排逐列布局的度量规格（纯几何，单位为「格」：一字身 = 1 格，本件不做 px / sp 换算）。
 *
 * 为什么归 core：列宽、字高、字距、列距都是给定正文后的几何常量，不触碰平台 Paint / View、
 * 不读皮肤与字号谱系；与横排度量件互不引用，横竖切换时由接线层各取各的规格。
 *
 * 〔坐标口径〕原点在版心右上角，y 轴向下；column = 0 为最右列，列号自右向左递增。
 *
 * 〔单位口径〕本件所有长度字段同为格，浮点；纵向步距与横向步距由字段派生，不在构造参数里
 * 重复传入，避免两个口径各填一套日后对不上。
 */
data class VerticalMetrics(
    /** 字高：单个汉字的字身边长（格）。 */
    val charHeight: Float,
    /** 字距：纵向相邻两字之间的留白（格）。 */
    val charGap: Float,
    /** 列宽：单列在横向上占的身宽（格）。 */
    val columnWidth: Float,
    /** 列距：相邻两列之间的水平留白（格）。 */
    val columnGap: Float,
    /** 每列可容纳字数：逐字下行满此高度即换列。 */
    val columnCapacity: Int,
) {

    /** 纵向行步距：字高 + 字距；下一字的 yStart 由本行 yStart 累加此值。 */
    val rowPitch: Float get() = charHeight + charGap

    /** 横向列步距：列宽 + 列距；下一相对列的横向偏移由本值累加（方向向左，接线层换算 x）。 */
    val columnPitch: Float get() = columnWidth + columnGap

    /** 规格是否可参与排版：字高 / 列宽必须为正，间距与容量不得为负。 */
    val isValid: Boolean
        get() = charHeight > 0f && columnWidth > 0f &&
                charGap >= 0f && columnGap >= 0f && columnCapacity > 0

    companion object {

        /**
         * 字距默认比例：半字高。
         *
         * 为什么取半字高：竖排字字上下相接，若字距为零则相邻字身外框上下相碰、笔画在视觉上
         * 粘连；半字高留出一条呼吸缝，与横排半行距的可读惯例对称，疏朗而不松散。该比例只作
         * 默认值，接线层可按版式档位覆写。
         */
        const val DEFAULT_CHAR_GAP_RATIO: Float = 0.5f

        /** 列距默认比例：半字宽，与字距在横纵两个方向上保持同一留白量级。 */
        const val DEFAULT_COLUMN_GAP_RATIO: Float = 0.5f

        /**
         * 工厂入口：字距缺省取半字高，列宽缺省等于字高（汉字等身），列距缺省半字宽。
         * 非合法取值不在此拦截，由 [isValid] 给出判定，布局件按显式分支兜底不抛异常。
         */
        fun of(
            charHeight: Float,
            columnCapacity: Int,
            columnWidth: Float = charHeight,
            charGap: Float = charHeight * DEFAULT_CHAR_GAP_RATIO,
            columnGap: Float = charHeight * DEFAULT_COLUMN_GAP_RATIO,
        ): VerticalMetrics = VerticalMetrics(
            charHeight = charHeight,
            charGap = charGap,
            columnWidth = columnWidth,
            columnGap = columnGap,
            columnCapacity = columnCapacity,
        )
    }
}
