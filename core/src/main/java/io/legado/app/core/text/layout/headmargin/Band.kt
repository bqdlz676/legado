package io.legado.app.core.text.layout.headmargin

/**
 * 书眉方位：[HEAD] 页眉、[FOOT] 页脚。竖排书写时两条带仍分上下沿，方位语义不随方向转。
 */
enum class HeadSide { HEAD, FOOT }

/**
 * 书眉带（不可变纯数据）：落在页眉或页脚的一条题名带，占高与原文留痕。
 *
 * 〔为什么归 core〕书眉占高与题名收束是纯计算，不触碰 View / Paint；坏参数在本件内回落，
 * 不抛异常、不留空态。上层排版层只消费钳后的有效占高，原文是否残缺由标记回源。
 *
 * 〔钳制口径〕
 *  - 方位串非 HEAD / FOOT：判 [invalid]，归 [HeadSide.FOOT] 并标 [assumed]——未知方位不擅自
 *    放页眉，先落页脚这一兜底位。
 *  - [heightPx] ≤0 或非有限：判 [invalid]，回落一行高（默认 [DEFAULT_LINE_HEIGHT_PX]）并标
 *    [assumed]；占高为零的书眉带会把正文挤成零行，故必须兜到最小一行。
 *  - [text] 去空白后为空：标 [blank]。空书眉本身允许（该页不放题名），但必须留痕，不能把
 *    空串当成「已填好的书眉」传给对齐层。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取有效字段必得同一结果。
 */
data class Band(
    /** 钳后方位：未知回落 [HeadSide.FOOT]。 */
    val side: HeadSide,
    /** 钳后带高（px）：坏高回落到一行高。 */
    val heightPx: Float,
    /** 原始书眉文字（未去空白，空书眉原样保留留痕）。 */
    val text: String,
    /** 方位或占高非法，回落过兜底值。 */
    val invalid: Boolean,
    /** 曾按兜底口径取值（方位归位、占高回落任一）。 */
    val assumed: Boolean,
    /** 文字去空白后为空：空书眉允许，但留痕待上层决定是否隐藏。 */
    val blank: Boolean,
) {

    companion object {

        /** 坏占高回落的一行高（px）：一页书眉再窄也要容下一行字。 */
        const val DEFAULT_LINE_HEIGHT_PX: Float = 24f

        /**
         * 由原始规格拼书眉带；非法方位 / 占高按口径回落并留痕。
         *
         * @param sideRaw 方位原文；仅 HEAD（忽略大小写）认页眉，其余一律判未知归页脚。
         * @param heightPx 带高（px）；≤0 或非有限回落一行高。
         * @param text 书眉文字；去空白为空标 [Band.blank]，原文保留。
         * @param lineHeightPx 一行高兜底基准（px）；自身 ≤0 或非有限时退回 [DEFAULT_LINE_HEIGHT_PX]。
         */
        fun of(
            sideRaw: String,
            heightPx: Float,
            text: String,
            lineHeightPx: Float = DEFAULT_LINE_HEIGHT_PX,
        ): Band {
            val knownHead = sideRaw.equals("HEAD", ignoreCase = true)
            val side = if (knownHead) HeadSide.HEAD else HeadSide.FOOT
            val sideAssumed = !knownHead

            val heightInvalid = !heightPx.isFinite() || heightPx <= 0f
            val fallbackLine = if (lineHeightPx.isFinite() && lineHeightPx > 0f) {
                lineHeightPx
            } else {
                DEFAULT_LINE_HEIGHT_PX
            }
            val safeHeight = if (heightInvalid) fallbackLine else heightPx

            return Band(
                side = side,
                heightPx = safeHeight,
                text = text,
                invalid = sideAssumed || heightInvalid,
                assumed = sideAssumed || heightInvalid,
                blank = text.isBlank(),
            )
        }
    }
}
