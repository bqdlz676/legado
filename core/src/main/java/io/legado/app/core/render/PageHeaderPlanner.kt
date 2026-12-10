package io.legado.app.core.render

/**
 * 页眉页脚排版截断规划器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一行三段文本（书名 / 章节名 / 页码）与可用格宽，输出 [PageHeaderState] 三态之一：
 * 已排版（三段贪心分配 + 截断位置回报）、已省略（不足最小段宽的整段省略）、拒绝（带原因码）。
 * 本件不读字形度量、不读皮肤字号、不做折行分页；真实字形宽度由接线层度量端口回填。
 *
 * 〔判定顺序〕可用宽度闸 → 字段上限闸 → 页码合法性闸 → 页码段完整预留 → 剩余格宽按字数
 * 比例贪心分配 → 不足最小段宽的段整段省略并回释放宽 → 保留段超宽截断加省略号并回报位置。
 * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认段。
 *
 * 〔幂等口径〕纯函数：同一 [PageHeaderContent] 与同一配置重复规划，状态、字段与事件序列逐项
 * 相等；不依赖调用次序、不保留跨段可变状态、不依赖哈希序（段顺序固定 LEFT, MIDDLE, RIGHT）。
 */
object PageHeaderPlanner {

    /** 规划规格：最小段宽 / 字段上限 / 省略号字符集中一处注入，阈值边界见 [PageHeaderThresholds]。 */
    data class PlanConfig(
        val minSegmentCells: Float = PageHeaderThresholds.MIN_SEGMENT_CELLS,
        val maxFieldChars: Int = PageHeaderThresholds.MAX_FIELD_CHARS,
        val ellipsisChar: Char = PageHeaderThresholds.ELLIPSIS_CHAR,
    ) {
        companion object {
            /** 默认规格：最小段宽两格、字段上限 24 字、省略号「…」；接线层可按页面口径覆盖。 */
            val Default: PlanConfig = PlanConfig()
        }
    }

    /** 规划结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。 */
    data class PlanOutcome(
        val state: PageHeaderState,
        val events: List<PageHeaderEvent>,
    )

    /** 浮点比较容差：格宽折算的半格误差不参与截断判定。 */
    private const val WIDTH_EPS: Double = 1e-6

    /** 段固定顺序：左、中、右；分配与事件记录恒按此序，不依赖哈希序。 */
    private val ROLE_ORDER = listOf(SegmentRole.LEFT, SegmentRole.MIDDLE, SegmentRole.RIGHT)

    /**
     * 单行规划便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param content 一行三段输入（书名 / 章节名 / 页码 / 可用格宽）。
     * @param config 规划规格，缺省走 [PlanConfig.Default]。
     * @return 三态互斥规划结果。
     */
    fun plan(
        content: PageHeaderContent,
        config: PlanConfig = PlanConfig.Default,
    ): PageHeaderState = planWithEvents(content, config).state

    /**
     * 单行规划全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param content 一行三段输入。
     * @param config 规划规格。
     */
    fun planWithEvents(
        content: PageHeaderContent,
        config: PlanConfig = PlanConfig.Default,
    ): PlanOutcome {
        val events = mutableListOf<PageHeaderEvent>()
        events += PageHeaderEvent.ContentReceived(content)

        // 可用宽度闸：非正无格位可排，几何非法，不回退默认宽度。
        if (content.availableCells <= 0f) {
            val state = PageHeaderState.Rejected(
                reason = "可用宽度为 ${content.availableCells} 格（非正）；须上层回传 > 0 的格宽",
                reasonCode = PageHeaderRejectReason.WIDTH_NOT_POSITIVE,
            )
            events += PageHeaderEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 字段上限闸：任一段超上限拒绝，不静默裁字；页码按原始串一并校验。
        val overLimitRole = ROLE_ORDER.firstOrNull { role ->
            textOf(content, role).length > config.maxFieldChars
        }
        if (overLimitRole != null) {
            val state = PageHeaderState.Rejected(
                reason = "${roleName(overLimitRole)}段字符数 ${textOf(content, overLimitRole).length}，" +
                    "超上限 ${config.maxFieldChars}；须上层回传合规字段",
                reasonCode = PageHeaderRejectReason.FIELD_TOO_LONG,
            )
            events += PageHeaderEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 页码合法性闸：非空、纯数字；数字串天然非负，负号 / 字母 / 空白均判非法。
        val pageRaw = content.pageNumber
        val pageTrimmed = pageRaw.trim()
        val pageValid = pageTrimmed.isNotEmpty() && pageTrimmed.all { it.isDigit() }
        events += PageHeaderEvent.PageNumberChecked(pageValid, pageRaw)
        if (!pageValid) {
            val state = PageHeaderState.Rejected(
                reason = "页码「$pageRaw」非法：须为非空纯数字串；页码为保护段，非法不参与排版",
                reasonCode = PageHeaderRejectReason.PAGE_NUMBER_INVALID,
            )
            events += PageHeaderEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        // 页码段完整预留：保护段永不截断；整段放不下则拒绝，不省略页码、不压成省略号。
        val pageWidth = widthCells(pageTrimmed)
        if (pageWidth > content.availableCells + WIDTH_EPS) {
            val state = PageHeaderState.Rejected(
                reason = "页码段宽 ${pageWidth} 格 > 可用 ${content.availableCells} 格；" +
                    "页码禁截断，须上层放宽格宽或回传短页码",
                reasonCode = PageHeaderRejectReason.PAGE_NUMBER_OVERFLOW,
            )
            events += PageHeaderEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        val freeRoles = listOf(SegmentRole.LEFT, SegmentRole.MIDDLE)
            .filter { textOf(content, it).isNotEmpty() }
        val widths = freeRoles.associateWith { widthCells(textOf(content, it)) }
        val budget = content.availableCells - pageWidth

        // 比例贪心分配：需求总量不超预算时整段保留；超预算按字数比例切分，
        // 再把分配不足最小段宽的段整段省略，释放其宽额在保留段间重分。
        var keptRoles = freeRoles
        var elidedRoles: List<SegmentRole> = emptyList()
        if (keptRoles.isNotEmpty()) {
            val demand = widths.values.sumOf { it.toDouble() }.toFloat()
            if (demand > budget + WIDTH_EPS) {
                val rawAlloc = splitProportional(keptRoles, widths, budget)
                val stillKept = rawAlloc.filter { (role, alloc) ->
                    alloc >= config.minSegmentCells - WIDTH_EPS
                }.keys.toList()
                elidedRoles = keptRoles.filter { it !in stillKept }
                keptRoles = stillKept
            }
        }

        val keptAlloc = splitProportional(keptRoles, widths, budget)
        val keptLayouts = keptRoles.map { role ->
            val layout = fitLayout(
                role = role,
                text = textOf(content, role),
                allocCells = keptAlloc[role] ?: 0f,
                ellipsisChar = config.ellipsisChar,
            )
            events += PageHeaderEvent.SegmentAllocated(layout)
            layout
        }
        elidedRoles.forEach { role ->
            val reason = "${roleName(role)}段分配格宽不足最小段宽 " +
                "${config.minSegmentCells}，整段省略，不挤压成单字残影"
            events += PageHeaderEvent.SegmentElided(role, reason)
        }

        val rightLayout = PageHeaderSegmentLayout(
            role = SegmentRole.RIGHT,
            onScreenText = pageTrimmed,
            allocatedCells = pageWidth,
            retainedChars = pageTrimmed.length,
            truncatedAt = null,
            ellipsisAppended = false,
        )
        events += PageHeaderEvent.SegmentAllocated(rightLayout)

        val emptyLayouts = listOf(SegmentRole.LEFT, SegmentRole.MIDDLE)
            .filter { textOf(content, it).isEmpty() }
            .map { role ->
                PageHeaderSegmentLayout(
                    role = role,
                    onScreenText = "",
                    allocatedCells = 0f,
                    retainedChars = 0,
                    truncatedAt = null,
                    ellipsisAppended = false,
                )
            }

        val state: PageHeaderState = if (elidedRoles.isEmpty()) {
            val segments = ROLE_ORDER.map { role ->
                when (role) {
                    SegmentRole.RIGHT -> rightLayout
                    else -> keptLayouts.firstOrNull { it.role == role }
                        ?: emptyLayouts.first { it.role == role }
                }
            }
            PageHeaderState.Placed(
                segments = segments,
                totalCells = segments.sumOf { it.allocatedCells.toDouble() }.toFloat(),
            )
        } else {
            PageHeaderState.Elided(
                kept = keptLayouts + rightLayout,
                elidedRoles = elidedRoles,
                ellipsisChar = config.ellipsisChar,
                reason = "省略段：${elidedRoles.joinToString { roleName(it) }}；" +
                    "页码段完整保留，保留段按比例贪心分配",
            )
        }
        events += PageHeaderEvent.DecisionRecorded(state)
        return PlanOutcome(state, events)
    }

    /** 取段原文：右段为页码，左 / 中段分别为书名 / 章节名。 */
    private fun textOf(content: PageHeaderContent, role: SegmentRole): String = when (role) {
        SegmentRole.LEFT -> content.leftText
        SegmentRole.MIDDLE -> content.middleText
        SegmentRole.RIGHT -> content.pageNumber.trim()
    }

    /** 段角色中文名：原因串回源用，不参与几何计算。 */
    private fun roleName(role: SegmentRole): String = when (role) {
        SegmentRole.LEFT -> "书名（左）"
        SegmentRole.MIDDLE -> "章节（中）"
        SegmentRole.RIGHT -> "页码（右）"
    }

    /** 比例切分：除末段外按字数比例取额，末段吸收舍入余量；同输入同结果，不依赖哈希序。 */
    private fun splitProportional(
        roles: List<SegmentRole>,
        widths: Map<SegmentRole, Float>,
        budget: Float,
    ): Map<SegmentRole, Float> {
        val demand = widths.values.sumOf { it.toDouble() }
        if (roles.isEmpty() || demand <= WIDTH_EPS) {
            return roles.associateWith { 0f }
        }
        val result = linkedMapOf<SegmentRole, Float>()
        var assigned = 0.0
        roles.forEachIndexed { index, role ->
            if (index == roles.lastIndex) {
                result[role] = (budget - assigned).toFloat()
            } else {
                val share = (budget * (widths[role]!! / demand)).toFloat()
                result[role] = share
                assigned += share
            }
        }
        return result
    }

    /**
     * 单段落位核算：自然宽不超分配宽则整段保留；超宽则在「分配宽 − 省略号占格」内
     * 按字宽累计保留，段尾追加省略号，并回报首个被截字符下标。
     */
    private fun fitLayout(
        role: SegmentRole,
        text: String,
        allocCells: Float,
        ellipsisChar: Char,
    ): PageHeaderSegmentLayout {
        val natural = widthCells(text)
        if (natural <= allocCells + WIDTH_EPS) {
            return PageHeaderSegmentLayout(
                role = role,
                onScreenText = text,
                allocatedCells = allocCells,
                retainedChars = text.length,
                truncatedAt = null,
                ellipsisAppended = false,
            )
        }
        val fitCells = allocCells - PageHeaderThresholds.ELLIPSIS_CELLS
        var retain = 0
        var used = 0.0
        for (ch in text) {
            val w = charWidth(ch).toDouble()
            if (used + w > fitCells + WIDTH_EPS) break
            used += w
            retain++
        }
        val shown = text.substring(0, retain) + ellipsisChar
        return PageHeaderSegmentLayout(
            role = role,
            onScreenText = shown,
            allocatedCells = allocCells,
            retainedChars = retain,
            truncatedAt = retain,
            ellipsisAppended = true,
        )
    }

    /** 文本格宽：全角整格、半角半格；空串为 0。 */
    private fun widthCells(text: String): Float =
        text.sumOf { charWidth(it).toDouble() }.toFloat()

    /** 单字符格宽：全角 CJK / 全角符号整格，其余半格。 */
    private fun charWidth(ch: Char): Float =
        if (isFullWidth(ch)) PageHeaderThresholds.FULL_WIDTH_CELLS
        else PageHeaderThresholds.HALF_WIDTH_CELLS

    /** 全角判定：CJK 统一表意 / 扩展 A、CJK 符号区、全角形式区。 */
    private fun isFullWidth(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }
}
