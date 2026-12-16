package io.legado.app.core.text.layout.axle

/**
 * 卷轴卷边落槽侧：RIGHT 右侧被卷起、LEFT 左侧被卷起、NONE 无卷边。
 *
 * 〔为什么单列枚举〕卷边那一侧的页码 / 批注会被卷起遮住，必须挪到对面；方向只取三值，
 * 混进自由字符串会在落槽层产生第四种落点。
 */
enum class AxleSide {

    /** 右侧卷起：右沿不可排字，侧带往左侧翻。 */
    RIGHT,

    /** 左侧卷起：左沿不可排字，侧带往右侧翻。 */
    LEFT,

    /** 无卷边：两侧都可落槽，不做左右互换。 */
    NONE,
}

/**
 * 卷轴轴头与卷边规格（不可变纯数据）。
 *
 * 〔为什么归 core〕占位尺寸裁决是纯几何计算，不触碰 View / Paint；上层排版只消费钳后的
 * 有效尺寸，坏参数在本件内回落，不抛异常、不留空态。
 *
 * 〔钳制口径〕
 *  - [headPx] / [tailPx] / [rollPx] <0 或非有限：负占位无法成面，判 [invalid] 钳 0。
 *  - [headGapPx] 是上下轴头与正文之间的竖向留白，[rollGapPx] 是卷边与正文之间的横向
 *    留白；负值等于把正文往轴 / 卷里拽、语义反转，钳 0 标 [clamped]。留白只调松紧，
 *    不进非法占位判据，故与 [invalid] 分开留痕。
 *  - [headPx] + [tailPx] 超过页高一半判 [tooTall]：两根轴再加留白会把整页挤成一道缝；
 *    上下各压到页高的四分之一，合占半页，给正文留半页。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取有效字段必得同一结果。
 */
data class AxleSpec(
    /** 上轴头高（px）：tooTall 压轴后为本值。 */
    val headPx: Float,
    /** 下轴头高（px）：tooTall 压轴后为本值。 */
    val tailPx: Float,
    /** 卷边宽（px）：被卷起、看不见文字的一侧。 */
    val rollPx: Float,
    /** 轴头与正文之间的竖向留白（px）：上下各一段，扣除时翻倍。 */
    val headGapPx: Float,
    /** 卷边与正文之间的横向留白（px）。 */
    val rollGapPx: Float,
    /** 卷边落槽侧。 */
    val side: AxleSide,
    /** 轴头 / 卷边原始尺寸非法（<0 或非有限）。 */
    val invalid: Boolean,
    /** 两轴之和超页高一半，已各压到页高四分之一。 */
    val tooTall: Boolean,
    /** 留白原始值为负，已钳到 0。 */
    val clamped: Boolean,
) {

    companion object {

        /**
         * 由原始规格拼轴头；尺寸与留白按口径钳制，压轴与钳制留痕。
         *
         * @param headPx 上轴头高（px）；<0 或非有限判 [invalid] 钳 0。
         * @param tailPx 下轴头高（px）；<0 或非有限判 [invalid] 钳 0。
         * @param rollPx 卷边宽（px）；<0 或非有限判 [invalid] 钳 0。
         * @param headGapPx 竖向留白（px）；<0 或非有限钳 0 标 [clamped]。
         * @param rollGapPx 横向留白（px）；<0 或非有限钳 0 标 [clamped]。
         * @param side 卷边落槽侧。
         * @param pageHeightPx 页高（px）；≤0 或非有限时无可比基准，不做 tooTall 判定。
         */
        fun of(
            headPx: Float,
            tailPx: Float,
            rollPx: Float,
            headGapPx: Float,
            rollGapPx: Float,
            side: AxleSide,
            pageHeightPx: Float,
        ): AxleSpec {
            val headInvalid = !headPx.isFinite() || headPx < 0f
            val tailInvalid = !tailPx.isFinite() || tailPx < 0f
            val rollInvalid = !rollPx.isFinite() || rollPx < 0f
            val invalid = headInvalid || tailInvalid || rollInvalid

            var head = if (headInvalid) 0f else headPx
            var tail = if (tailInvalid) 0f else tailPx
            val roll = if (rollInvalid) 0f else rollPx

            val headGapBad = !headGapPx.isFinite() || headGapPx < 0f
            val rollGapBad = !rollGapPx.isFinite() || rollGapPx < 0f
            val clamped = headGapBad || rollGapBad
            val headGap = if (headGapBad) 0f else headGapPx
            val rollGap = if (rollGapBad) 0f else rollGapPx

            val pageH = if (!pageHeightPx.isFinite() || pageHeightPx <= 0f) 0f else pageHeightPx
            var tooTall = false
            if (pageH > 0f && head + tail > pageH / 2f) {
                // 两轴合占已过半页：各压四分之一，合占半页，正文至少还有半页。
                tooTall = true
                val quarter = pageH / 4f
                head = quarter
                tail = quarter
            }

            return AxleSpec(
                headPx = head,
                tailPx = tail,
                rollPx = roll,
                headGapPx = headGap,
                rollGapPx = rollGap,
                side = side,
                invalid = invalid,
                tooTall = tooTall,
                clamped = clamped,
            )
        }
    }
}
