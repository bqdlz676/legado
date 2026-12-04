package io.legado.app.core.text.layout.sidenote

/**
 * 批注落点方位：[LEFT] 左页边、[RIGHT] 右页边、[INNER] 订口内边、[OUTER] 翻口外边。
 * 竖排时左右语义仍按页面几何方位，不随书写方向翻转。
 */
enum class NoteSide { LEFT, RIGHT, INNER, OUTER }

/**
 * 页边批注（不可变纯数据）：一条旁批 / 眉批 / 夹注锚在正文某行某字，需求尺寸与方位随原文留痕。
 *
 * 〔为什么归 core〕锚点与需求尺寸是纯几何裁决，不触碰 View / Paint；坏参数在本件内回落，
 * 不抛异常、不留空态。上层排版层只消费钳后的有效字段，原文是否残缺由标记回源。
 *
 * 〔钳制口径〕
 *  - 方位串非 LEFT / RIGHT / INNER / OUTER：判 [invalid]，归 [NoteSide.OUTER] 并标
 *    [assumed]——未知方位不擅自压订口，先落翻口这一兜底边。
 *  - [anchorLine] <0：判 [invalid] 跳过（无锚的批注不知道放哪，不许乱放）；本件仍出对象留痕，
 *    由槽位层过滤，不进槽位，锚行原值保留以便回源。
 *  - [anchorChar] <0：钳 0 标 [clamped]；字位越左沿不允许负坐标。
 *  - [textLenPx] ≤0 或非有限：判 [invalid]，回落两行高（每条批注至少占两行，否则挤没了），标
 *    [assumed]；需求宽度原值不另存，回交上层的是钳后需求尺寸。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一输入两次构造必得同一结果。
 */
data class Note(
    /** 批注编号：回查凭据，原样保留。 */
    val noteId: String,
    /** 锚定正文行号（钳前原值；<0 判 [invalid]，由槽位层跳过）。 */
    val anchorLine: Int,
    /** 锚定字位列号（<0 已钳 0）。 */
    val anchorChar: Int,
    /** 钳后需求尺寸 px：坏值回落两行高，供槽位算占高与超宽裁决。 */
    val textLenPx: Float,
    /** 钳后方位：未知回落 [NoteSide.OUTER]。 */
    val side: NoteSide,
    /** 锚行非法 / 尺寸非法 / 方位未知，任一命中。 */
    val invalid: Boolean,
    /** 曾按兜底口径取值（方位归位、尺寸回落任一）。 */
    val assumed: Boolean,
    /** 锚定字位被钳过 0。 */
    val clamped: Boolean,
) {

    companion object {

        /** 坏行高兜底基准（px）：页边再窄也要容下两行字。 */
        const val DEFAULT_LINE_HEIGHT_PX: Float = 24f

        /** 每条批注的最小行数：单行注在页边会被上下批注挤没，故兜底至少两行。 */
        const val MIN_ROWS_PER_NOTE: Int = 2

        /**
         * 由原始规格拼批注；非法方位 / 锚点 / 尺寸按口径回落并留痕。
         *
         * @param noteId 批注编号；空串原样保留，不上层改写。
         * @param anchorLine 锚定正文行号；<0 判 [invalid]，槽位层跳过。
         * @param anchorChar 锚定字位列号；<0 钳 0 标 [clamped]。
         * @param textLenPx 需求尺寸 px；≤0 或非有限回落两行高。
         * @param sideRaw 方位原文；仅 LEFT / RIGHT / INNER / OUTER（忽略大小写）认位。
         * @param lineHeightPx 一行高兜底基准（px）；自身 ≤0 或非有限时退回 [DEFAULT_LINE_HEIGHT_PX]。
         */
        fun of(
            noteId: String,
            anchorLine: Int,
            anchorChar: Int,
            textLenPx: Float,
            sideRaw: String,
            lineHeightPx: Float = DEFAULT_LINE_HEIGHT_PX,
        ): Note {
            val knownSide = when (sideRaw.trim().uppercase()) {
                "LEFT" -> NoteSide.LEFT
                "RIGHT" -> NoteSide.RIGHT
                "INNER" -> NoteSide.INNER
                "OUTER" -> NoteSide.OUTER
                else -> null
            }
            val sideAssumed = knownSide == null
            val side = knownSide ?: NoteSide.OUTER

            val lineInvalid = anchorLine < 0
            val charClamped = anchorChar < 0
            val safeChar = if (charClamped) 0 else anchorChar

            val lenInvalid = !textLenPx.isFinite() || textLenPx <= 0f
            val fallbackLine = if (lineHeightPx.isFinite() && lineHeightPx > 0f) {
                lineHeightPx
            } else {
                DEFAULT_LINE_HEIGHT_PX
            }
            val safeLen = if (lenInvalid) MIN_ROWS_PER_NOTE * fallbackLine else textLenPx

            return Note(
                noteId = noteId,
                anchorLine = anchorLine,
                anchorChar = safeChar,
                textLenPx = safeLen,
                side = side,
                invalid = lineInvalid || lenInvalid || sideAssumed,
                assumed = sideAssumed || lenInvalid,
                clamped = charClamped,
            )
        }
    }
}
