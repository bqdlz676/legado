package io.legado.app.ui.code

/**
 * 制表位宽度 × 缩进层级换算器：纯函数、零平台依赖，把缩进层级正算成行首显示列位，
 * 并把制表宽度非正 / 超上限、列位上限非正、层级上限非法、层级为负 / 超上限、空格与制表符
 * 混用、行内多制表符八类边界落成 sealed 拒绝分支。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 绘制度量的纯口径内核，先算「某一层级的
 * 行首应落在哪一列、是否超出列位上限」，再接绘制与缩进补全；换算规则固定为确定性函数，
 * 同输入恒得同输出，列位顺序不依赖任何 hash 遍历序。
 *
 * 口径固定：
 * - 行首基线列位 = `层级 × 制表宽度`，天然落在制表位上；任意列向的下一制表位由
 *   [stopAfter] 取整到严格大于当前列的第一个 `tabWidth` 倍数档；
 * - 列位超上限按确定序夹取到 `maxColumns`，并在结果上打 [TabStopState.Resolved.clamped]
 *   标记，原始列位保留供对账；不静默把夹取后的列位说成未越界；
 * - 前缀只用于混用闸与多制表符闸，列位基线由层级正算，不逐字符展开前缀。
 *
 * 与同包 `CodeIndentMachine` 分工（W22）：后者从行首空白反推层级与列数；本件层级已是
 * 输入，只做层级到列位的正算与越界闸，二者方向相反、互不引用、可独立单测。
 */
object TabStopConverter {

    /** 合法行首空白：半角空格。 */
    private const val SPACE: Char = ' '

    /** 合法行首空白：水平制表符。 */
    private const val TAB: Char = '\t'

    /**
     * 换算入口：按固定校验顺序过闸，合法则产出已换算列位，非法落 [TabStopState.Rejected]。
     *
     * 校验顺序固定：制表宽度闸 → 列位上限闸 → 层级上限闸 → 制表宽度上限闸 → 层级为负闸 →
     * 层级超上限闸 → 前缀混用闸 → 前缀多制表符闸 → 列位正算与夹取；任一非法维度落封闭
     * sealed 分支，不抛裸异常、不补默认层级、不在多类边界间静默取其一。
     *
     * @param request 换算请求（层级、行首前缀、配置）。
     * @return 已换算 / 拒绝两态之一。
     */
    fun resolve(request: TabStopRequest): TabStopState {
        val config = request.config

        if (config.tabWidth <= 0) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.TAB_WIDTH_NON_POSITIVE,
                detail = "制表宽度 ${config.tabWidth} 非正：制表档必须 ≥ 1 列",
            )
        }
        if (config.maxColumns <= 0) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.COLUMN_LIMIT_NON_POSITIVE,
                detail = "列位上限 ${config.maxColumns} 非正：行内容量必须 ≥ 1 列",
            )
        }
        if (config.maxLevel < 0) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.LEVEL_LIMIT_INVALID,
                detail = "层级上限 ${config.maxLevel} 为负：合法层级区间为空，必须 ≥ 0",
            )
        }
        if (config.tabWidth > config.maxTabWidth) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.TAB_WIDTH_OVER_LIMIT,
                detail = "制表宽度 ${config.tabWidth} 超过上限 ${config.maxTabWidth} 列",
            )
        }

        if (request.indentLevel < 0) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.NEGATIVE_LEVEL,
                detail = "缩进层级 ${request.indentLevel} 为负：层级方向无定义，必须 ≥ 0",
            )
        }
        if (request.indentLevel > config.maxLevel) {
            return TabStopState.Rejected(
                reason = TabStopRejectReason.LEVEL_OVER_LIMIT,
                detail = "缩进层级 ${request.indentLevel} 超过上限 ${config.maxLevel} 级",
            )
        }

        val prefixOutcome = validatePrefix(request.leadingPrefix)
        prefixOutcome.rejected?.let { return it }

        val rawColumn = request.indentLevel * config.tabWidth
        val clamped = rawColumn > config.maxColumns
        val column = if (clamped) config.maxColumns else rawColumn

        return TabStopState.Resolved(
            indentLevel = request.indentLevel,
            rawColumn = rawColumn,
            column = column,
            clamped = clamped,
            prefixStyle = prefixOutcome.style,
            config = config,
        )
    }

    /** 前缀校验结果：推断风格 + 可选拒绝分支；合法时 [rejected] 为 null。 */
    private data class PrefixOutcome(
        val style: TabStopPrefixStyle,
        val rejected: TabStopState.Rejected?,
    )

    /**
     * 前缀校验：空格与制表符混用落 [TabStopRejectReason.MIXED_TAB_AND_SPACE]；制表符多于
     * 一个落 [TabStopRejectReason.MULTIPLE_TABS_IN_PREFIX]；合法则回推前缀风格。
     *
     * @param prefix 行首空白前缀。
     * @return 前缀风格与拒绝分支的成对结果；非法时风格取 [TabStopPrefixStyle.EMPTY]。
     */
    private fun validatePrefix(prefix: String): PrefixOutcome {
        var spaceCount = 0
        var tabCount = 0
        var sawSpace = false
        var sawTab = false

        for (index in prefix.indices) {
            when (prefix[index]) {
                SPACE -> {
                    spaceCount += 1
                    sawSpace = true
                }
                TAB -> {
                    tabCount += 1
                    sawTab = true
                }
                else -> continue
            }

            if (sawSpace && sawTab) {
                return PrefixOutcome(
                    style = TabStopPrefixStyle.EMPTY,
                    rejected = TabStopState.Rejected(
                        reason = TabStopRejectReason.MIXED_TAB_AND_SPACE,
                        detail = "行首前缀混用空格与制表符：第 $index 个空白与前一种冲突，" +
                            "禁止静默取其一",
                        offendingIndex = index,
                    ),
                )
            }
            if (tabCount > 1) {
                return PrefixOutcome(
                    style = TabStopPrefixStyle.EMPTY,
                    rejected = TabStopState.Rejected(
                        reason = TabStopRejectReason.MULTIPLE_TABS_IN_PREFIX,
                        detail = "行首前缀出现 $tabCount 个制表符：硬 Tab 一行一档，" +
                            "多 Tab 属畸形缩进",
                        offendingIndex = index,
                    ),
                )
            }
        }

        val style = when {
            tabCount > 0 -> TabStopPrefixStyle.HARD_TAB
            spaceCount > 0 -> TabStopPrefixStyle.SOFT_SPACES
            else -> TabStopPrefixStyle.EMPTY
        }
        return PrefixOutcome(style = style, rejected = null)
    }

    /**
     * 下一制表位：从当前列出发，推进到下一个制表档——严格大于当前列的第一个 `tabWidth`
     * 整数倍；当前列正好整除时也跳到下一档。列号 0 起算。
     *
     * 口径与同包 `CodeIndentMachine.kt:198-201`（`tabStopAfter`）、
     * `TabColumnMapper.kt:164-165`（`nextStop`）一致，三处取整规则不允许各自漂移。
     *
     * @param currentColumn 推进前所在显示列（0 起）。
     * @param tabWidth 制表位列宽（入口闸已校验为正数）。
     * @return 推进后的显示列；`tabWidth ≤ 0` 时原样返回当前列（兜底，正常路径宽度已校验）。
     */
    fun stopAfter(currentColumn: Int, tabWidth: Int): Int {
        if (tabWidth <= 0) return currentColumn
        return ((currentColumn / tabWidth) + 1) * tabWidth
    }
}

/**
 * 制表位换算状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道层级
 * 换算、夹取与前缀校验细节；迁移规则固定为「复位 → 初始空态」「换算请求 →
 * [TabStopConverter.resolve] 结果」。
 */
object TabStopMachine {

    /** 初始状态：层级 0、列位 0、未夹取、空前缀，配置取默认值。 */
    fun initial(): TabStopState = TabStopState.Resolved(
        indentLevel = 0,
        rawColumn = 0,
        column = 0,
        clamped = false,
        prefixStyle = TabStopPrefixStyle.EMPTY,
        config = TabStopConfig.default,
    )

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[TabStopEvent.Reset] 恒回到初始空态。
     */
    fun reduce(state: TabStopState, event: TabStopEvent): TabStopState =
        when (event) {
            is TabStopEvent.Reset -> initial()
            is TabStopEvent.Resolve -> TabStopConverter.resolve(event.request)
        }
}
