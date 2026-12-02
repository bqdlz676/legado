package io.legado.app.ui.code

/**
 * 编辑器缩进裁决器：纯函数、零平台依赖，把一行行首空白换算成字符数 / 显示列数，
 * 并把宽度非法、Tab 与空格混用、非法空白字符、风格不匹配四类边界落成 sealed 拒绝分支。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 绘制度量的纯口径内核，先裁决「这行
 * 行首缩了几格、落在哪一列」，再接绘制与缩进补全；换算规则固定为确定性函数，同输入
 * 恒得同输出，结果顺序不依赖任何 hash 遍历序。
 *
 * 与 core/compute/IndentHierarchy.kt 分工（W22 域区别）：后者是阅读排版域，算段落
 * 首行缩进字数、引文嵌套层级与版心触底回退，单位为「一字身宽一格」；本件是代码编辑器
 * 域，算源码行首空格 / Tab 的显示列数与制表位对齐，二者输入体裁、单位口径、决策对象
 * 均不同，互不引用、可独立单测。
 */
object CodeIndentMachine {

    /** 合法行首空白：半角空格。 */
    private const val SPACE: Char = ' '

    /** 合法行首空白：水平制表符。 */
    private const val TAB: Char = '\t'

    /**
     * 初始状态：默认配置已应用，尚未裁决任何行。
     *
     * @return [CodeIndentState.Applied] 携带 [CodeIndentConfig.default]。
     */
    fun initial(): CodeIndentState =
        CodeIndentState.Applied(CodeIndentConfig.default)

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[CodeIndentEvent.Reset] 恒回到默认配置已应用态。
     */
    fun reduce(state: CodeIndentState, event: CodeIndentEvent): CodeIndentState =
        when (event) {
            is CodeIndentEvent.Reset -> initial()
            is CodeIndentEvent.ApplyConfig -> validateConfig(event.config)
            is CodeIndentEvent.AnalyzeLine -> {
                val config = (state as? CodeIndentState.Applied)?.config
                    ?: CodeIndentConfig.default
                analyze(event.line, config)
            }
        }

    /**
     * 校验配置是否落在宽度允许集内。
     *
     * @param config 待校验配置。
     * @return 合法落 [CodeIndentState.Applied]；软缩进档或 Tab 宽越界落
     * [CodeIndentState.Rejected]，原因为 [IndentRejectReason.WIDTH_NOT_ALLOWED]。
     */
    fun validateConfig(config: CodeIndentConfig): CodeIndentState {
        if (config.softIndentSpaces !in CodeIndentConfig.ALLOWED_SOFT_INDENT_SPACES) {
            return CodeIndentState.Rejected(
                reason = IndentRejectReason.WIDTH_NOT_ALLOWED,
                detail = "软缩进空格数 ${config.softIndentSpaces} 不在允许集 " +
                    "${CodeIndentConfig.ALLOWED_SOFT_INDENT_SPACES} 内",
            )
        }
        if (config.tabDisplayWidth !in CodeIndentConfig.ALLOWED_TAB_DISPLAY_WIDTHS) {
            return CodeIndentState.Rejected(
                reason = IndentRejectReason.WIDTH_NOT_ALLOWED,
                detail = "Tab 显示宽度 ${config.tabDisplayWidth} 不在允许集 " +
                    "${CodeIndentConfig.ALLOWED_TAB_DISPLAY_WIDTHS} 内",
            )
        }
        return CodeIndentState.Applied(config)
    }

    /**
     * 批量裁决：按输入顺序返回等长状态序列，逐行独立裁决，不合并、不去重；
     * 输出顺序即输入顺序，不依赖集合遍历的 hash 序。
     *
     * @param lines 待裁决行序列。
     * @param config 阈值配置，缺省取 [CodeIndentConfig.default]。
     * @return 与 `lines` 同序、等长的 [CodeIndentState] 列表。
     */
    fun analyzeAll(
        lines: List<String>,
        config: CodeIndentConfig = CodeIndentConfig.default,
    ): List<CodeIndentState> = lines.map { analyze(it, config) }

    /**
     * 裁决单行：取行首空白前缀换算字符数与显示列数；末尾空白不计入缩进。
     *
     * 校验顺序：配置宽度闸 → 非法字符闸 → 混用闸 → 风格匹配闸 → 列数换算。任一非法
     * 维度落封闭 sealed 分支，不抛裸异常、不补默认缩进、不在 Tab 与空格间静默取其一。
     *
     * @param line 待裁决整行原文（可为空串）。
     * @param config 阈值配置，缺省取 [CodeIndentConfig.default]。
     * @return 行首缩进量 / 已应用（配置态不在此入口产生）/ 拒绝三态之一。
     */
    fun analyze(
        line: String,
        config: CodeIndentConfig = CodeIndentConfig.default,
    ): CodeIndentState {
        validateConfig(config).let { invalid ->
            if (invalid is CodeIndentState.Rejected) return invalid
        }

        var index = 0
        var spaceCount = 0
        var tabCount = 0
        var columns = 0
        var sawSpace = false
        var sawTab = false

        while (index < line.length) {
            val c = line[index]
            when {
                c == SPACE -> {
                    spaceCount += 1
                    sawSpace = true
                    columns += 1
                    index += 1
                }
                c == TAB -> {
                    tabCount += 1
                    sawTab = true
                    columns = tabStopAfter(columns, config.tabDisplayWidth)
                    index += 1
                }
                c.isWhitespace() -> {
                    // 非法空白：全角空格 / 不间断空格 / 换页 / 纵向制表符等，行首直接拒绝。
                    return CodeIndentState.Rejected(
                        reason = IndentRejectReason.ILLEGAL_LEADING_CHARACTER,
                        detail = "行首第 $index 列出现非法空白字符 " +
                            "U+${c.code.toString(16).uppercase().padStart(4, '0')}（${visibleName(c)}）",
                        conflictColumn = index,
                    )
                }
                else -> break
            }

            // 混用闸：同一行首同时出现 Tab 与空格，拒绝并带首个冲突列（第二种空白首次出现处）。
            if (sawSpace && sawTab) {
                return CodeIndentState.Rejected(
                    reason = IndentRejectReason.MIXED_TAB_AND_SPACE,
                    detail = "行首混用 Tab 与空格：第 ${index - 1} 列起与前一种空白冲突，禁止静默取其一",
                    conflictColumn = index - 1,
                )
            }
        }

        val leadingChars = spaceCount + tabCount
        if (leadingChars == 0) {
            // 空行 / 首字符即正文：零缩进合法，层级记 0。
            return CodeIndentState.LineIndent(
                leadingChars = 0,
                displayColumns = 0,
                leadingStyle = config.style,
                indentLevel = 0,
            )
        }

        // 风格匹配闸：配置风格与行首实际空白类型不符属非法配置组合，拒绝而非换算。
        when (config.style) {
            IndentStyle.SOFT_SPACES -> if (tabCount > 0) {
                return CodeIndentState.Rejected(
                    reason = IndentRejectReason.STYLE_MISMATCH,
                    detail = "配置为软缩进（空格），行首却出现 $tabCount 个 Tab",
                )
            }
            IndentStyle.HARD_TAB -> if (spaceCount > 0) {
                return CodeIndentState.Rejected(
                    reason = IndentRejectReason.STYLE_MISMATCH,
                    detail = "配置为硬 Tab，行首却出现 $spaceCount 个空格",
                )
            }
        }

        val leadingStyle = if (tabCount > 0) IndentStyle.HARD_TAB else IndentStyle.SOFT_SPACES
        val level = when (leadingStyle) {
            IndentStyle.SOFT_SPACES -> spaceCount / config.softIndentSpaces
            IndentStyle.HARD_TAB -> tabCount
        }
        return CodeIndentState.LineIndent(
            leadingChars = leadingChars,
            displayColumns = columns,
            leadingStyle = leadingStyle,
            indentLevel = level,
        )
    }

    /**
     * 硬 Tab 制表位推进：从当前列推进到下一制表位。制表位按列宽整除对齐，不是等宽累加——
     * 即落点为严格大于当前列的第一个 `tabWidth` 整数倍；当前列正好整除时也跳到下一档。
     *
     * @param currentColumn 推进前所在显示列（0 起）。
     * @param tabWidth 制表位列宽（须为允许集内正数）。
     * @return 推进后的显示列；`tabWidth ≤ 0` 时原样返回当前列（兜底，正常路径宽度已校验）。
     */
    fun tabStopAfter(currentColumn: Int, tabWidth: Int): Int {
        if (tabWidth <= 0) return currentColumn
        return ((currentColumn / tabWidth) + 1) * tabWidth
    }

    /** 非法空白字符的可读名；非常见符号回退到码元本身，保证细节串不空。 */
    private fun visibleName(c: Char): String = when (c) {
        '\u3000' -> "全角空格"
        '\u00A0' -> "不间断空格"
        '\u000C' -> "换页符"
        '\u000B' -> "纵向制表符"
        '\u2002' -> "短破折号空格"
        '\u2003' -> "长破折号空格"
        '\u2009' -> "窄空格"
        '\u200A' -> "发丝空格"
        else -> "其他空白"
    }
}
