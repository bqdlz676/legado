package io.legado.app.core.cardpost.layout

import kotlin.math.floor
import kotlin.math.min

/**
 * 摘录卡片排版门面 · 画布尺寸 + 字号 → 行数 / 行高 / 边距比例决策（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出「版心多大、每行几字、可排几行、哪些段排入、哪些段溢出留痕」的
 * 决策数据；卡面绘制、底纹、墨色、暖金辉光与 PNG 导出归接线层另单。
 *
 * 校验顺序：正文空白占位闸 → 画布几何闸 → 边距闸 → 字体档闸 → 行高闸 → 容量闸 → 段落
 * 贪心排布。任一非法维度落 [CardPostLayoutResult.InsufficientData]，禁 `null` 兜底、
 * 禁静默降级；空白正文落 [CardPostLayoutResult.Placeholder]，给占位而非崩溃。
 */
object CardPostLayout {

    /** 占位展示文案：正文空白时卡面落此文案；固定常量，不依输入猜字。 */
    const val PLACEHOLDER_TEXT: String = "（摘录为空）"

    /**
     * 对一段摘录出卡片排版决策。
     * @param spec 正文 + 画布几何 + 字体档。
     * @return 三态互斥结果：排入 / 占位 / 数据不足。
     */
    fun plan(spec: CardPostSpec): CardPostLayoutResult {
        // 占位闸：空白正文不进几何推演；占位是正常展示态，不是异常。
        val body = spec.body.trim()
        if (body.isEmpty()) {
            return CardPostLayoutResult.Placeholder(
                placeholderText = PLACEHOLDER_TEXT,
                reason = "正文空白：无有效字符，按占位文案渲染，不崩溃、不猜默认排版",
            )
        }

        val frame = spec.frame
        // 画布几何闸：宽 / 高任一非正，版心无从算起；不按 0 宽静默兜底。
        if (frame.widthCells <= 0f || frame.heightCells <= 0f) {
            return CardPostLayoutResult.InsufficientData(
                "画布宽 ${frame.widthCells} 格 / 高 ${frame.heightCells} 格存在非正数，几何非法；" +
                    "须上层回传有效卡面尺寸",
            )
        }
        // 边距闸：边距只允许非负；双边留白超过短边则版心无位置。
        if (frame.marginCells < 0f) {
            return CardPostLayoutResult.InsufficientData(
                "边距为 ${frame.marginCells} 格（负），几何非法；留白只允许非负",
            )
        }
        val shortSide = min(frame.widthCells, frame.heightCells)
        if (frame.marginCells * 2f > shortSide + CardPostLayoutConstants.SQUEEZE_EPSILON) {
            return CardPostLayoutResult.InsufficientData(
                "双边留白 ${frame.marginCells * 2f} 格超过卡面短边 $shortSide 格，版心无可用位置；" +
                    "须上层收窄留白或放大卡面",
            )
        }

        val typography = spec.typography
        // 字体档闸：字号 / 行距系数任一非正，行高与每行字数无从折算。
        if (typography.fontSizePx <= 0f) {
            return CardPostLayoutResult.InsufficientData(
                "字号 ${typography.fontSizePx}px（≤ 0），几何非法；须上层回传正字号",
            )
        }
        if (typography.lineSpacingRatio <= 0f) {
            return CardPostLayoutResult.InsufficientData(
                "行距系数 ${typography.lineSpacingRatio}（≤ 0），规格非法；须上层回传正行距系数",
            )
        }

        // 版心几何：四边边距对称扣减；上下 / 左右各扣一份 margin。
        val innerWidth = frame.widthCells - frame.marginCells * 2f
        val innerHeight = frame.heightCells - frame.marginCells * 2f
        // 行高占格：字号按基准字号折算字身格，再乘行距系数；行高为后续行数测算的分母。
        val lineHeightCells =
            (typography.fontSizePx / CardPostLayoutConstants.REF_BODY_FONT_SIZE_PX) *
                typography.lineSpacingRatio
        if (lineHeightCells <= CardPostLayoutConstants.SQUEEZE_EPSILON) {
            return CardPostLayoutResult.InsufficientData(
                "行高折算后 $lineHeightCells 格 ≤ 0，几何非法；须上层回传正字号与正行距",
            )
        }

        // 每行字数 / 每栏行数：整格折算向下取整；不足 1 判容量非法，不按 0 宽兜底。
        val charsPerLine = floor(innerWidth / CardPostLayoutConstants.CJK_CHAR_CELLS).toInt()
        val linesPerColumn = floor(innerHeight / lineHeightCells).toInt()
        if (charsPerLine < 1 || linesPerColumn < 1) {
            return CardPostLayoutResult.InsufficientData(
                "版心 $innerWidth 格宽 × $innerHeight 格高容不下一行一字（每行 $charsPerLine 字 / " +
                    "每栏 $linesPerColumn 行）；须上层放大卡面或放大字号预算",
            )
        }

        // 段落贪心排布：按顺序累加整段行数；排不下的整段标 carriedOver 留痕，不拦腰切段。
        val paragraphs = CardPostParagraphSplit.split(body)
        val slices = ArrayList<ParagraphSlice>(paragraphs.size)
        var usedLines = 0
        var carriedOver = false
        paragraphs.forEachIndexed { index, paragraph ->
            val lines = CardPostParagraphSplit.linesFor(paragraph, charsPerLine)
            if (!carriedOver && usedLines + lines <= linesPerColumn) {
                slices.add(ParagraphSlice(index, paragraph, lines, carriedOver = false))
                usedLines += lines
            } else {
                // 一旦某段溢出，其后段落一律留痕：保证同卡内段落完整，余文交上层分段成卡。
                carriedOver = true
                slices.add(ParagraphSlice(index, paragraph, lines, carriedOver = true))
            }
        }

        val snapshot = CardPostLayoutSnapshot(
            frame = frame,
            innerWidthCells = innerWidth,
            innerHeightCells = innerHeight,
            lineHeightCells = lineHeightCells,
            charsPerLine = charsPerLine,
            linesPerColumn = linesPerColumn,
            slices = slices,
            truncated = carriedOver,
        )
        return CardPostLayoutResult.Laid(snapshot)
    }
}
