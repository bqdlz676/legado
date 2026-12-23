package io.legado.app.core.scrollletter.seal

/**
 * 落款印章门面 · 字数避让 + 重叠下移 → 印章落位决策（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出「每枚印章落在第几行、x / y 几何、避让宽度、是否下移」决策数据；
 * 印面绘制、朱钤肌理、暖金辉光归接线层另单。
 *
 * 校验顺序：空列表占位闸 → 版心几何闸 → 行高 / 锚点闸 → 逐枚印面闸 → 贪心排布。
 * 同行放不下或与既有带重叠时，下移一行重排，绝不叠印；任一非法维度落
 * [SealResult.InsufficientData]，禁 `null` 兜底、禁静默降级。
 */
object SealPlanner {

    /** 占位展示文案：无印章时落款区落此文案；固定常量，不依输入猜字。 */
    const val PLACEHOLDER_TEXT: String = "（落款无印）"

    /**
     * 对一列印章出避让落位决策。
     * @param spec 版心宽 / 行高 / 锚点 / 印章序列。
     * @return 三态互斥结果：排入 / 占位 / 数据不足。
     */
    fun plan(spec: SealPlannerSpec): SealResult {
        // 占位闸：空序列不进几何推演；占位是正常展示态，不是异常。
        if (spec.stamps.isEmpty()) {
            return SealResult.Placeholder(
                placeholderText = PLACEHOLDER_TEXT,
                reason = "落款无印章：序列为空，按占位文案渲染，不崩溃、不猜默认位置",
            )
        }
        // 版心几何闸：宽非正则避让宽度无从比较；不按 0 宽兜底。
        if (spec.pageWidthCells <= 0f) {
            return SealResult.InsufficientData(
                "落款区宽 ${spec.pageWidthCells} 格（≤ 0），几何非法；须上层回传正版心宽",
            )
        }
        // 行高闸：行高非正则下移后的 y 坐标无从折算。
        if (spec.rowHeightCells <= 0f) {
            return SealResult.InsufficientData(
                "行高 ${spec.rowHeightCells} 格（≤ 0），几何非法；须上层回传正行高",
            )
        }
        // 锚点闸：首行锚点只允许非负；负锚点会把印面推出版心上缘。
        if (spec.topAnchorY < 0f) {
            return SealResult.InsufficientData(
                "首行锚点 ${spec.topAnchorY} 格（负），几何非法；锚点只允许非负",
            )
        }
        // 逐枚印面闸：边长非正不参与排布；先整列校验再落位，避免排一半抛半成品。
        spec.stamps.forEachIndexed { index, stamp ->
            if (stamp.stampSizeCells <= 0f) {
                return SealResult.InsufficientData(
                    "第 $index 枚印章边长 ${stamp.stampSizeCells} 格（≤ 0），几何非法；" +
                        "须上层回传正印面边长",
                )
            }
        }

        val bands = ArrayList<SealBand>(spec.stamps.size)
        var row = 0
        var cursorX = 0f
        var wrapped = false

        spec.stamps.forEachIndexed { index, stamp ->
            val label = stamp.label.trim()
            val width = SealAvoidance.reservedWidth(label, stamp.stampSizeCells)
            // 单枚超版心：再怎么下移也排不下，直接数据不足，不留悬空印面。
            if (width > spec.pageWidthCells + SealConstants.EPSILON) {
                return SealResult.InsufficientData(
                    "第 $index 枚印章避让宽 $width 格超出版心 ${spec.pageWidthCells} 格；" +
                        "须上层放大版心或收窄落款",
                )
            }

            var placedRow = row
            var x = cursorX
            var dropped = false
            // 同行放不下：整枚下移一行，行首重排；不在行内硬挤。
            if (x + width > spec.pageWidthCells + SealConstants.EPSILON) {
                row += 1
                placedRow = row
                x = 0f
                dropped = true
                wrapped = true
            } else {
                // 同行重叠判定：与本行既有带横向相交则下移，保证不叠印。
                val clash = bands.any {
                    it.row == placedRow && SealAvoidance.overlaps(it.xCells, it.widthCells, x, width)
                }
                if (clash) {
                    row += 1
                    placedRow = row
                    x = 0f
                    dropped = true
                    wrapped = true
                }
            }

            val y = spec.topAnchorY + placedRow * spec.rowHeightCells
            bands.add(SealBand(index, label, x, y, placedRow, width, dropped))
            cursorX = x + width
        }

        val rowsUsed = bands.maxOf { it.row } + 1
        val snapshot = SealSnapshot(
            spec = spec,
            bands = bands,
            rowsUsed = rowsUsed,
            wrapped = wrapped,
        )
        return SealResult.Laid(snapshot)
    }
}
