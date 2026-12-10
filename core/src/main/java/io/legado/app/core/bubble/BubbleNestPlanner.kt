package io.legado.app.core.bubble

/**
 * 气泡正文嵌套列表层级判定纯 JVM 内核（A 段纯新增，只落规则；不接 UI、不触网、不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「一组行清单按缩进空格数各属哪一层级、哪些行超上限被夹取、哪些行跳层非法」：
 * 吃行清单，出密封结论。不识别编号标记、不配脚注、不校验链接协议；编号重排归 [BubbleListNumberer]，
 * 脚注配对归 [BubbleFootnoteParser]，链接白名单归 [LinkGuard]，排版测量与气泡展示归后置接线层。
 *
 * 〔换算口径，固定〕层级 = 原始缩进空格数整除缩进单位（非整数倍向下取整）；输出缩进量 = 生效层级 ×
 * 单位；层级超 [NestBudget.MAX_LEVEL] 夹取到上限并逐行留痕；相对上一行原始层级增超过 1 判跳层
 * 拒绝；缩进单位为 0、缩进为负、行集为空、行数超上限分别落拒绝态。跳层按原始计算层级判定，夹取
 * 只压生效层级，不改跳层口径。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等），输出按行序号升序稳定
 * 排列，不依赖集合 hash 序；禁随机、禁 `null` 兜底、禁静默降级、禁静默夹取。
 */
object BubbleNestPlanner {

    /**
     * 判定入口：对一组行清单做层级换算、上限夹取与跳层校验，出密封结论。
     *
     * 校验次序：空行集闸 → 行数超上限闸 → 缩进单位零闸 → 负缩进闸 → 逐行换算 / 跳层闸 / 夹取收口。
     * 任一非法维度落封闭 sealed 分支，不抛异常、不补默认结论。
     *
     * @param rows 待判定行清单；空集 / 超上限 / 负缩进 / 跳层分别落 [BubbleNestState.Rejected]。
     * @param indentUnit 缩进单位（一层级对应空格数）；默认 [NestBudget.INDENT_UNIT]，为 0 落拒绝。
     * @return 密封结论三分支：[BubbleNestState.Layered] / [BubbleNestState.Clamped] /
     *   [BubbleNestState.Rejected]。
     */
    fun plan(rows: List<BubbleNestRow>, indentUnit: Int = NestBudget.INDENT_UNIT): BubbleNestState {
        // 边界一：行集为空——无可判定对象，落空清单拒绝，不造默认层级。
        if (rows.isEmpty()) {
            return BubbleNestState.Rejected(
                reason = NestRejectReason.EMPTY_ROWS,
                message = "行清单为空，无嵌套列表可判定，须上层补正文",
                rowCount = rows.size,
            )
        }

        // 边界二：行数超上限——拒绝判定，交上层分段，不在内核做长尾全量换算。
        if (rows.size > NestBudget.MAX_ROWS) {
            return BubbleNestState.Rejected(
                reason = NestRejectReason.TOO_MANY_ROWS,
                message = "行数 ${rows.size} 超过上限 ${NestBudget.MAX_ROWS}，交上层分段",
                rowCount = rows.size,
            )
        }

        // 边界三：缩进单位为 0——整除口径非法，层级无从换算，不猜默认档位。
        if (indentUnit == 0) {
            return BubbleNestState.Rejected(
                reason = NestRejectReason.UNIT_ZERO,
                message = "缩进单位为 0，层级整除口径非法，须上层给正整数档位",
                rowCount = rows.size,
            )
        }

        // 边界四：缩进为负——行首空白只能 ≥ 0；先于逐行换算拦下，避免负缩进参与层级比较。
        rows.forEachIndexed { index, row ->
            if (row.rawIndentSpaces < 0) {
                return BubbleNestState.Rejected(
                    reason = NestRejectReason.NEGATIVE_INDENT,
                    message = "第 $index 行缩进 ${row.rawIndentSpaces} 为负，缩进只能 ≥ 0，须上层修正行首空白",
                    rowCount = rows.size,
                )
            }
        }

        val records = ArrayList<NestRecord>(rows.size)
        var previousLevel: Int? = null
        var maxLevel = 0
        var clampedCount = 0

        rows.forEachIndexed { index, row ->
            // 层级 = 缩进空格数整除单位；非负整数除法即向下取整，非整数倍余量不计入层级。
            val rawLevel = row.rawIndentSpaces / indentUnit
            val clamped = rawLevel > NestBudget.MAX_LEVEL
            val effectiveLevel = if (clamped) NestBudget.MAX_LEVEL else rawLevel

            // 跳层闸：相对上一行原始层级增超过 1 拒绝；回退（层级下降）允许，首行无上一层不判跳层。
            val previous = previousLevel
            if (previous != null && rawLevel - previous > 1) {
                return BubbleNestState.Rejected(
                    reason = NestRejectReason.JUMP_LEVEL,
                    message = "第 $index 行层级 $rawLevel 相对上层 $previous 跳层（增超过 1），须补中间层或拆段",
                    rowCount = rows.size,
                )
            }
            previousLevel = rawLevel

            if (clamped) clampedCount++
            maxLevel = maxOf(maxLevel, effectiveLevel)
            records.add(
                NestRecord(
                    rowIndex = index,
                    level = effectiveLevel,
                    indentSpaces = effectiveLevel * indentUnit,
                    originalLevel = rawLevel,
                    clamped = clamped,
                ),
            )
        }

        return if (clampedCount == 0) {
            BubbleNestState.Layered(records = records, maxLevel = maxLevel, rowCount = rows.size)
        } else {
            BubbleNestState.Clamped(
                records = records,
                maxLevel = maxLevel,
                rowCount = rows.size,
                clampedCount = clampedCount,
            )
        }
    }
}
