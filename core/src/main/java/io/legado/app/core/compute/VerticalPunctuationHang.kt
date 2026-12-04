package io.legado.app.core.compute

/**
 * 竖排禁则与标点悬挂（纯函数内核，零 Android / ui 依赖）。
 *
 * 为什么归 core：行首避头（闭侧标点 / 句读不得起列）、行尾避尾（开侧标点不得收列）、
 * 悬挂式挤压（行首标点突到版心外侧不占格）、连续标点合并、注音带占位行内避让，都是
 * 给定字符池、列高、悬挂上限与禁则表后的栅格规则判定；不触碰平台 `Paint` / `View`、
 * 不读皮肤与字号谱系。字形墨色、列宽、字距、x/y 坐标整层后置，本件只出「每列每个字符
 * 落哪一格、是否悬挂、悬挂偏移多少、是否合并、是否避让注音带」的布局表，供分页引擎·竖排
 * 模式接线层逐列消费。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [VerticalPunctuationPolicy] /
 * [VerticalPaginationBudget] 同口径，不做 px / dp / sp 换算。决策序列与原文逐字对齐，
 * 不允许静默丢字符：禁则无法消解、悬挂越限、超长标点串走 [VerticalHangResult.Rejected]；
 * 空池、缺禁则表走 [VerticalHangResult.InsufficientData]，禁 `null` 兜底、禁默认值降级。
 *
 * 〔衔接点〕
 * - 与 W14 [VerticalPunctuationPolicy]：该件逐字出压缩 / 悬挂 / 拒绝决策；本件在列级
 *   栅格上把决策落成「字符 → 格位 / 偏移」布局表，不重复判字宽，半格预算沿用同口径常量。
 * - 与 W33 [VerticalPaginationBudget]：列高、可用格位由分页预算给定；本件不跨列归并
 *   章节边界，不造页级切点。
 * - 与 W47 [VerticalRubyBandContract]：注音带横向争位归该件；本件只按传入的预留槽集合
 *   在列内避让，不反推带宽。
 * - 渲染接线：列序（右起左行）、突出版心外的实际像素偏移、叠用错排距离归接线层另单。
 */
object VerticalPunctuationHang {

    // ---- 几何常量（格 / 比例；阈值集中此处，分支内不散落魔法数） ----

    /** 普通字符占格数：CJK 等宽一字一格，窄体西文收窄归接线层度量（同 W14 同口径常量）。 */
    const val NORMAL_GRID_CELLS: Float = 1f

    /** 连续标点合并后第二个起实占格数：叠用句读叠占同一纵列半格错排，避免撑出近一倍列高。 */
    const val MERGED_PUNCT_CELLS: Float = 0.5f

    /** 悬挂突出版心外侧默认偏移（格）：取半格让开笔画又不越下一列身；像素换算归接线层。 */
    const val HANG_PROTRUSION_CELLS: Float = 0.5f

    /** 悬挂标点行内累计占格数：记 0 格，列高累积不含悬挂标点，避免把下一列撑折。 */
    const val SUSPENDED_INLINE_CELLS: Float = 0f

    /**
     * 浮点比较容差（格）：悬挂上限、占格余量比较用；口径同 [VerticalPaginationBudget.SQUEEZE_EPSILON]，
     * 避免「恰好到限」被误判越限。
     */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一段字符池出竖排禁则 / 悬挂布局表。
     *
     * 校验顺序：列高几何闸 → 空字符池闸 → 禁则表缺失闸 → 悬挂上限负闸 → 预留槽非法闸 →
     * 逐列走格（行尾避尾 → 列满起新列 → 行首避头悬挂 / 回拉 → 落位 / 合并 / 避让）。
     * 任一非法维度落封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级。
     *
     * @param request 字符池、列高、悬挂上限、禁则表、注音预留槽序列；字段口径见 [HangRequest]。
     * @return 四态互斥结果：[VerticalHangResult.Laid] / [VerticalHangResult.Squeezed] /
     *   [VerticalHangResult.Rejected] / [VerticalHangResult.InsufficientData]。
     */
    fun plan(request: HangRequest): VerticalHangResult {
        // 列高闸：列高 ≤ 0 时纵列无可用格位，属几何非法；不按 0 高静默兜底。
        if (request.columnHeightCells <= 0) {
            return VerticalHangResult.Rejected(
                "列高为 ${request.columnHeightCells} 格（≤ 0），纵列无可用格位；须上层回传有效列高",
            )
        }

        // 空池闸：无字符可排，属数据不足；不产出空列布局表。
        if (request.text.isEmpty()) {
            return VerticalHangResult.InsufficientData(
                "字符池为空：无字符可做禁则 / 悬挂布局，须上层先补章节正文后再排",
            )
        }

        // 禁则表缺失闸：避头 / 避尾 / 可悬挂集都来自禁则表；表缺失时本件不自造默认集兜底，
        // 避免不同排版器各猜一份禁则口径。
        val kinsoku = request.kinsoku
            ?: return VerticalHangResult.InsufficientData(
                "禁则表缺失：行首 / 行尾禁则与可悬挂集未传入；须上层回传有效禁则表",
            )

        // 悬挂上限负闸：负上限与悬挂语义冲突，几何非法；上限 0 表示禁止悬挂，合法。
        if (request.hangingCapCells < -SQUEEZE_EPSILON) {
            return VerticalHangResult.Rejected(
                "悬挂上限为 ${request.hangingCapCells} 格（负），与悬挂语义冲突；须上层回传非负上限",
            )
        }

        // 预留槽闸：注音带预留槽下标须非负；负下标属规格数据非法。
        request.rubyReservedSlots.forEachIndexed { columnIndex, slots ->
            slots.forEach { slot ->
                if (slot < 0) {
                    return VerticalHangResult.InsufficientData(
                        "第 $columnIndex 列注音预留槽下标为负：$slot；须上层回传非负预留槽",
                    )
                }
            }
        }

        val columns = mutableListOf<MutableColumnLayout>()
        var current = MutableColumnLayout(
            columnIndex = 0,
            reservedSlots = reservedOf(request, 0),
            entries = mutableListOf(),
        )
        columns += current

        var consecutivePunct = 0
        val text = request.text

        for (index in text.indices) {
            val ch = text[index]
            val isPunct = ch in kinsoku.headForbidden ||
                ch in kinsoku.tailForbidden ||
                ch in kinsoku.hangable
            consecutivePunct = if (isPunct) consecutivePunct + 1 else 0

            // 超长标点串闸：超出合并上限的标点属残篇 / 乱码 / 断句失败，逐字拒绝但保留决策位，
            // 不静默裁尾、不吞字符（口径同 [VerticalPunctuationPolicy.MAX_CONSECUTIVE_PUNCT]）。
            if (consecutivePunct > kinsoku.maxConsecutivePunct) {
                return VerticalHangResult.Rejected(
                    "超长标点串：连续第 $consecutivePunct 个标点，超过上限 " +
                        "${kinsoku.maxConsecutivePunct} 个；须上层分句清洗后再排",
                )
            }

            // 行尾避尾：开侧标点不得收列尾；后面仍有字符时先起新列，不把括号留在列末。
            if (ch in kinsoku.tailForbidden && index < text.length - 1 &&
                current.nextFreeSlot(request.columnHeightCells) == request.columnHeightCells - 1
            ) {
                current = MutableColumnLayout(
                    columnIndex = columns.size,
                    reservedSlots = reservedOf(request, columns.size),
                    entries = mutableListOf(),
                )
                columns += current
            }

            // 列满起新列：当前列无可用格位时，开下一列再落位。
            var slot = current.nextFreeSlot(request.columnHeightCells)
            if (slot == null) {
                current = MutableColumnLayout(
                    columnIndex = columns.size,
                    reservedSlots = reservedOf(request, columns.size),
                    entries = mutableListOf(),
                )
                columns += current
                slot = current.nextFreeSlot(request.columnHeightCells)
                    ?: return VerticalHangResult.Rejected("新列仍无可用落格槽位，列高不足，须上层调大列高后再排")
            }
            val resolvedSlot: Int = slot!!

            // 行首避头：闭侧 / 句读落在新列首格属禁则；先试悬挂，挂不出去再回拉上一列列尾，
            // 两路径都不通则拒绝，交上层回排。
            if (current.entries.isEmpty() && ch in kinsoku.headForbidden) {
                val hangOffset = tryHang(ch, kinsoku, request.hangingCapCells)
                if (hangOffset != null) {
                    current.entries += CellEntry(
                        index = index,
                        char = ch,
                        slot = 0,
                        gridCells = SUSPENDED_INLINE_CELLS,
                        hangingOffsetCells = hangOffset,
                        occupiesCell = false,
                        merged = false,
                        avoidedRuby = false,
                    )
                    continue
                }
                if (pullBackToPrevious(columns, index, ch, request.columnHeightCells)) {
                    continue
                }
                return VerticalHangResult.Rejected(
                    "行首禁则：字符「$ch」落新列首格，不可悬挂且上一列列满，无法消解；" +
                        "须上层回拉上一列或调大列高后再排",
                )
            }

            // 普通落位 / 合并：叠用标点从第二个起半格合并；预留槽被跳过的条目标记避让。
            val merged = consecutivePunct > 1
            val cells = if (merged) MERGED_PUNCT_CELLS else NORMAL_GRID_CELLS
            val avoidedRuby = current.wasSlotSkippedByRuby(resolvedSlot, request.columnHeightCells)
            current.entries += CellEntry(
                index = index,
                char = ch,
                slot = resolvedSlot,
                gridCells = cells,
                hangingOffsetCells = 0f,
                occupiesCell = true,
                merged = merged,
                avoidedRuby = avoidedRuby,
            )
        }

        // 回拉路径可能留下一个未落位的尾列；空列不进布局表，列序与字符池不漏不重。
        val laidColumns = columns.map { it.toImmutable() }.filter { it.entries.isNotEmpty() }
        val hungEntries = laidColumns.flatMap { it.entries }.filter { !it.occupiesCell }
        val squeezed = laidColumns.flatMap { it.entries }.any { it.merged || !it.occupiesCell }

        return if (squeezed) {
            val mergedCount = laidColumns.flatMap { it.entries }.count { it.merged }
            val hungCount = hungEntries.size
            VerticalHangResult.Squeezed(
                columns = laidColumns,
                reason = buildString {
                    append("启用挤压：合并标点 $mergedCount 个、悬挂标点 $hungCount 个；")
                    append("合并按半格预算，悬挂不占版心格位，偏移受悬挂上限约束")
                },
            )
        } else {
            VerticalHangResult.Laid(columns = laidColumns, hung = hungEntries)
        }
    }

    /**
     * 判定禁则字符可否悬挂：属可悬挂集且默认偏移不超上限；可挂返回偏移格数，否则 `null`。
     */
    private fun tryHang(
        ch: Char,
        kinsoku: PunctuationKinsoku,
        hangingCapCells: Float,
    ): Float? {
        if (ch !in kinsoku.hangable) return null
        if (HANG_PROTRUSION_CELLS > hangingCapCells + SQUEEZE_EPSILON) return null
        return HANG_PROTRUSION_CELLS
    }

    /**
     * 行首禁则回拉：把禁则字符塞回上一列列尾第一个可用格并落进上一列；
     * 上一列不存在或已满返回 `false`，条目不进当前列。
     */
    private fun pullBackToPrevious(
        columns: List<MutableColumnLayout>,
        index: Int,
        ch: Char,
        columnHeightCells: Int,
    ): Boolean {
        val previous = columns.getOrNull(columns.size - 2) ?: return false
        val prevSlot = previous.nextFreeSlot(columnHeightCells) ?: return false
        previous.entries += CellEntry(
            index = index,
            char = ch,
            slot = prevSlot,
            gridCells = NORMAL_GRID_CELLS,
            hangingOffsetCells = 0f,
            occupiesCell = true,
            merged = false,
            avoidedRuby = previous.wasSlotSkippedByRuby(prevSlot, columnHeightCells),
        )
        return true
    }

    /** 取某列注音预留槽；请求序列未覆盖该列时按空集处理，不反推带宽。 */
    private fun reservedOf(request: HangRequest, columnIndex: Int): Set<Int> =
        request.rubyReservedSlots.getOrElse(columnIndex) { emptySet() }
}

/**
 * 单列可变走格容器（内部用；落定后转不可变 [ColumnLayout]）。
 *
 * @param columnIndex 列下标（回源定位用；竖排列序右起左行归接线层）。
 * @param reservedSlots 注音带预留槽集合；这些格位不排正文。
 * @param entries 本列已落位条目序列。
 */
private class MutableColumnLayout(
    val columnIndex: Int,
    val reservedSlots: Set<Int>,
    val entries: MutableList<CellEntry>,
) {
    /** 已占格位集合（悬挂条目不占格，不计入占用）。 */
    private fun occupiedSlots(): Set<Int> =
        entries.filter { it.occupiesCell }.map { it.slot }.toSet()

    /** 下一个可用正文格位；无可用格返回 `null`。预留槽与已占槽均跳过。 */
    fun nextFreeSlot(columnHeightCells: Int): Int? {
        val occupied = occupiedSlots()
        for (slot in 0 until columnHeightCells) {
            if (slot !in reservedSlots && slot !in occupied) return slot
        }
        return null
    }

    /** 落位格是否跳过过预留槽：到达目标格位之前遇到过预留槽即记避让。 */
    fun wasSlotSkippedByRuby(slot: Int, columnHeightCells: Int): Boolean {
        var sawReserved = false
        for (candidate in 0 until columnHeightCells) {
            if (candidate == slot) return sawReserved
            if (candidate in reservedSlots) sawReserved = true
        }
        return false
    }

    /** 转不可变布局表条目，列下标与预留槽原样留存。 */
    fun toImmutable(): ColumnLayout =
        ColumnLayout(columnIndex = columnIndex, reservedSlots = reservedSlots, entries = entries.toList())
}

/**
 * 竖排禁则表（不可变纯数据；判定函数只读它，不就地改集合）。
 *
 * @param headForbidden 行首禁则集：不得起列的闭侧标点 / 句读（如 。，、；：？！」』）。
 * @param tailForbidden 行尾禁则集：不得收列的开侧标点（如 「『（）
 * @param hangable 可悬挂集：行首禁则中允许突出版心外侧消解的句读；其余禁则只能回拉上一列。
 * @param maxConsecutivePunct 连续标点合并上限；超过即按超长标点串拒绝。
 */
data class PunctuationKinsoku(
    val headForbidden: Set<Char>,
    val tailForbidden: Set<Char>,
    val hangable: Set<Char>,
    val maxConsecutivePunct: Int,
) {
    companion object {
        /**
         * 默认竖排禁则表（传统汉文标点口径）。
         *
         * 依据：行首避头收闭引号 / 闭括号与句读；行尾避尾收开引号 / 开括号；可悬挂集只含
         * 句读，括注开闭对不悬挂。上层可传自定义表替换，本默认集仅作夹具与回退口径。
         */
        val Default: PunctuationKinsoku = PunctuationKinsoku(
            headForbidden = setOf('。', '，', '、', '；', '：', '？', '！', '」', '』'),
            tailForbidden = setOf('「', '『', '（'),
            hangable = setOf('。', '，', '、', '；', '：', '？', '！'),
            maxConsecutivePunct = 4,
        )
    }
}

/**
 * 竖排悬挂布局请求（不可变纯数据）。
 *
 * @param text 待排版字符池；空串走 [VerticalHangResult.InsufficientData]。
 * @param columnHeightCells 每列格数（纵向字身格，已扣页面外框）；非正数属几何非法。
 * @param hangingCapCells 悬挂突出版心外侧的上限（格）；负值属几何非法，0 = 禁止悬挂。
 * @param kinsoku 禁则表；`null` 属数据不足，本件不自造默认集兜底。
 * @param rubyReservedSlots 各列注音预留槽下标序列；第 i 个集合对应第 i 列，未覆盖列按空集。
 */
data class HangRequest(
    val text: CharSequence,
    val columnHeightCells: Int,
    val hangingCapCells: Float,
    val kinsoku: PunctuationKinsoku?,
    val rubyReservedSlots: List<Set<Int>> = emptyList(),
)

/**
 * 单列落位条目（不可变；与原文逐字对齐，禁重排跳号）。
 *
 * @param index 原文字符下标（回源定位用）。
 * @param char 被落位的原字符（回源核对用，不做字符改写）。
 * @param slot 列内格位下标（0 起，纵向从上到下）；悬挂条目仍记其邻接格位。
 * @param gridCells 行内实占格数；普通字整格、合并标点半格、悬挂记 0 格。
 * @param hangingOffsetCells 突出版心外侧偏移（格）；非悬挂记 0，且不得为负、不得超上限。
 * @param occupiesCell 是否占版心正文格位；悬挂条目为 `false`。
 * @param merged 是否为连续标点合并条（第二个起为 `true`）。
 * @param avoidedRuby 是否因注音预留槽跳过过候选格位。
 */
data class CellEntry(
    val index: Int,
    val char: Char,
    val slot: Int,
    val gridCells: Float,
    val hangingOffsetCells: Float,
    val occupiesCell: Boolean,
    val merged: Boolean,
    val avoidedRuby: Boolean,
)

/**
 * 单列布局表（不可变；与请求列序列首尾相接、不漏列）。
 *
 * @param columnIndex 列下标。
 * @param reservedSlots 本列注音预留槽集合。
 * @param entries 本列落位条目序列（按列内格位顺序）。
 */
data class ColumnLayout(
    val columnIndex: Int,
    val reservedSlots: Set<Int>,
    val entries: List<CellEntry>,
)

/**
 * 竖排禁则 / 悬挂封闭结果：正常落位 / 挤压落位 / 拒绝 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：悬挂实际像素偏移、括注内边距、叠用错排距离由后置皮肤 / 接线层按
 * 条目标记取值。
 */
sealed class VerticalHangResult {

    /**
     * 正常落位：无合并、无悬挂，全部字符在自然格位排下。
     *
     * @param columns 逐列布局表（与字符池首尾相接、不漏字符）。
     * @param hung 悬挂条目序列（正常态下应为空；保留字段供上层统一遍历悬挂位）。
     */
    data class Laid(
        val columns: List<ColumnLayout>,
        val hung: List<CellEntry>,
    ) : VerticalHangResult()

    /**
     * 挤压落位：存在合并标点或悬挂标点；可读性未触下限，上层应记录挤压档位。
     *
     * @param columns 逐列布局表。
     * @param reason 挤压触发原因与合并 / 悬挂计数（中文短句，可直接核对）。
     */
    data class Squeezed(
        val columns: List<ColumnLayout>,
        val reason: String,
    ) : VerticalHangResult()

    /**
     * 拒绝：列高非法、悬挂上限为负、禁则无法消解、超长标点串；上层必须走回排 / 人工分支，
     * 不得把本态解释为「已排版」。
     *
     * @param reason 拒绝原因（中文短句，含数值与处置方向，可直接展示核对）。
     */
    data class Rejected(
        val reason: String,
    ) : VerticalHangResult()

    /**
     * 数据不足 / 规格非法：空字符池、禁则表缺失、预留槽下标为负；上层须先补数据再排，
     * 不得猜默认禁则或默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : VerticalHangResult()
}
