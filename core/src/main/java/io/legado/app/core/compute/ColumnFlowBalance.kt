package io.legado.app.core.compute

/**
 * 多列流式排版的列高平衡（纯 JVM 函数内核，零 Android / ui 依赖）。
 *
 * 为什么归 core：给定内容块序列与各块高度后，「块归哪一列、各列高差多少」是纯算术与
 * 边界决策；不触碰平台 `Paint` / `View`、不读皮肤谱系，只出「每列持有哪些块序号、列高、
 * 平衡残差、是否收敛」的决策数据，供接线层逐列消费。
 *
 * 〔与 W91 双栏同步 [DualColumnSync] 分工〕W91 管双栏滚动同步、翻页接力光标、两书
 * 对照进度对齐；本件不管滚动同步、不管接力顺序、不管对照对齐，只做多列之间的块归属与
 * 列高拉平。双栏场景由上层先取本件分配、再交 W91 接同步，本件不反向依赖 W91。
 *
 * 〔与 W55 分页预算 [HorizontalPaginationBudget] 分工〕W55 管单栏页序：每页几行、
 * 块切点落在哪段、插图绕排占位；本件不管分页、不管单行容量、不管段内拆行，只在「块高
 * 已由上游估定」的序列上求列高分配。块内行数估算归 W55 / 断行层，本件整块（段落 /
 * 表 / 图）整体迁移，绝不把一个块切进两列。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [HorizontalPaginationBudget] 同口径，不做
 * px / dp / sp 换算；决策序列与原文块下标逐一对齐，不静默丢块。无法合法落位的请求
 * 落 [ColumnFlowResult.Unbalanced] 或 [ColumnFlowResult.InsufficientData] 并带非空
 * 原因，由上层显式消费。
 */
object ColumnFlowBalance {

    /**
     * 默认平衡容差（格）：最高列与最低列高差 ≤ 此值判收敛。
     *
     * 依据：读者对相邻栏高差不到两三格基本无感，超出须显式标未平衡；容差集中此处，
     * 不在调用方散落魔法数。
     */
    const val DEFAULT_BALANCE_TOLERANCE_CELLS: Int = 2

    /**
     * 默认迭代上限（轮）：每轮从最高列向最低方向迁移一个整块，硬截断防死循环。
     *
     * 依据：列数与块数有限，改善迁移轮次远低于块总数；32 轮仍不收口即局部受限，
     * 交上层调列宽 / 字号，不在内核里无限挪块。
     */
    const val DEFAULT_MAX_ITERATIONS: Int = 32

    /**
     * 把内容块序列分配进 N 列，使各列高度尽量接近。
     *
     * 校验顺序：空序列闸 → 列数闸 → 迭代上限闸 → 块高负值闸 → 容差越界闸 → 单列退化 →
     * 顺次基线 → 逐轮整块迁移平衡。任一非法维度落封闭 sealed 分支，禁 `null` 兜底、
     * 禁默认值静默降级。
     *
     * 算法口径：先按块原序顺次切成 N 段基线（段内块数尽量均分），求基准列高；随后每轮
     * 定位最高列与最低列，把最高列端部的一个整块迁向相邻矮列（末列不满时由前列末块
     * 回填前移），仅接受迁移后残差严格下降的走法；残差 ≤ 容差判收敛，达到迭代上限或
     * 再无改善迁移则收口为未平衡。整块不可拆分，迁移以块为单位。
     *
     * @param blocks 待分配内容块序列；顺序即正文出现顺序；空序列落 [ColumnFlowResult.InsufficientData]。
     * @param columnCount 目标列数；≤ 0 落 [ColumnFlowResult.Unbalanced]；= 1 落 [ColumnFlowResult.SingleColumn]。
     * @param toleranceCells 平衡残差容差（格，非负且不超过总块高）；越界落 [ColumnFlowResult.Unbalanced]。
     * @param maxIterations 平衡迭代上限（轮，≥ 1）；≤ 0 落 [ColumnFlowResult.Unbalanced]。
     * @return 四态互斥结果：已平衡 / 未平衡（带残差与原因）/ 单列退化 / 数据不足。
     */
    fun balance(
        blocks: List<BalanceBlock>,
        columnCount: Int,
        toleranceCells: Int = DEFAULT_BALANCE_TOLERANCE_CELLS,
        maxIterations: Int = DEFAULT_MAX_ITERATIONS,
    ): ColumnFlowResult {
        if (blocks.isEmpty()) {
            return ColumnFlowResult.InsufficientData(
                "内容块序列为空：无段落 / 表 / 图可分列，须上层先补章节正文后再排",
            )
        }
        if (columnCount <= 0) {
            return ColumnFlowResult.Unbalanced(
                columns = emptyList(),
                residual = 0,
                reason = "列数为 $columnCount（≤ 0），几何非法；须上层回传 ≥ 1 的有效列数",
            )
        }
        if (maxIterations <= 0) {
            return ColumnFlowResult.Unbalanced(
                columns = emptyList(),
                residual = 0,
                reason = "迭代上限为 $maxIterations（≤ 0），规格非法；上限只允许 ≥ 1",
            )
        }
        blocks.forEachIndexed { index, block ->
            if (block.heightCells < 0) {
                return ColumnFlowResult.Unbalanced(
                    columns = emptyList(),
                    residual = 0,
                    reason = "第 $index 块高 ${block.heightCells} 格为负，几何非法；块高只允许非负，" +
                        "须上层回传有效块高",
                )
            }
        }
        val totalHeight = blocks.sumOf { it.heightCells }
        if (toleranceCells < 0) {
            return ColumnFlowResult.Unbalanced(
                columns = emptyList(),
                residual = 0,
                reason = "平衡容差为 $toleranceCells 格（负），规格非法；容差只允许非负",
            )
        }
        // 总块高为 0（全零高块）时残差恒为 0，容差越界闸空转，不把合法零高内容驳回。
        if (totalHeight > 0 && toleranceCells > totalHeight) {
            return ColumnFlowResult.Unbalanced(
                columns = emptyList(),
                residual = 0,
                reason = "平衡容差 $toleranceCells 格超过内容总高 $totalHeight 格（越界）；" +
                    "容差不得大于全部块高之和",
            )
        }
        if (columnCount == 1) {
            val allocation = ColumnAllocation(
                columnIndex = 0,
                blockIndices = blocks.indices.toList(),
                heightCells = totalHeight,
            )
            return ColumnFlowResult.SingleColumn(
                columns = listOf(allocation),
                reason = "请求单列：无并列可平衡，全部 ${blocks.size} 块顺次归入唯一列；" +
                    "滚动同步与页序归 W91 / W55，不在本件处理",
            )
        }

        val cuts = baselineCuts(blocks.size, columnCount)
        var rounds = 0
        while (true) {
            val heights = heightsOf(cuts, blocks)
            val residual = residualOf(heights)
            if (residual <= toleranceCells) {
                return ColumnFlowResult.Balanced(
                    columns = allocationsOf(cuts, blocks),
                    residual = residual,
                )
            }
            if (rounds >= maxIterations) {
                return ColumnFlowResult.Unbalanced(
                    columns = allocationsOf(cuts, blocks),
                    residual = residual,
                    reason = "达到迭代上限 $maxIterations 轮仍未收敛：残差 $residual 格超过容差 " +
                        "$toleranceCells 格；整块不可拆分，剩余高差由上层调整列宽 / 字号后重排",
                )
            }
            val move = pickImprovingMove(cuts, blocks, heights)
                ?: return ColumnFlowResult.Unbalanced(
                    columns = allocationsOf(cuts, blocks),
                    residual = residual,
                    reason = "相邻列间已无可改善的整块迁移：最高列仅剩整块，或迁移后残差不降；" +
                        "残差 $residual 格，上层可调整列宽 / 字号后重排",
                )
            applyMove(cuts, move)
            rounds += 1
        }
    }

    /**
     * 基线切分：M 块顺次切 N 段，段内块数按商 + 余数尽量均分；`cuts[c]` 为第 c 列首块
     * 下标，`cuts[N]` 为块总数。基线只决定起点列高，高差由后续整块迁移轮次拉平。
     */
    private fun baselineCuts(blockCount: Int, columnCount: Int): MutableList<Int> {
        val base = blockCount / columnCount
        val remainder = blockCount % columnCount
        val cuts = ArrayList<Int>(columnCount + 1)
        var cursor = 0
        for (column in 0 until columnCount) {
            cuts += cursor
            cursor += base + if (column < remainder) 1 else 0
        }
        cuts += cursor
        return cuts
    }

    /** 由切分边界汇总各列高度；边界不变则列高不变，不在循环里重复累计。 */
    private fun heightsOf(cuts: List<Int>, blocks: List<BalanceBlock>): List<Int> =
        cuts.zipWithNext { start, end ->
            blocks.subList(start, end).sumOf { it.heightCells }
        }

    /** 平衡残差 = 最高列高 − 最低列高（非负）；全零块时残差为 0。 */
    private fun residualOf(heights: List<Int>): Int =
        heights.maxOrNull()!! - heights.minOrNull()!!

    /**
     * 挑选本轮改善迁移：定位最高列与最低列，尝试左迁首块 / 右迁末块两个方向；只保留
     * 迁移后残差严格下降的走法，防止两列之间来回挪块振荡。
     */
    private fun pickImprovingMove(
        cuts: List<Int>,
        blocks: List<BalanceBlock>,
        heights: List<Int>,
    ): Move? {
        val tallest = heights.indices.maxByOrNull { heights[it] }!!
        val shortest = heights.indices.minByOrNull { heights[it] }!!
        val currentResidual = residualOf(heights)

        val candidates = ArrayList<Candidate>()

        // 左迁：最高列首块归入左邻列（左邻即最低列时方向优先）。
        if (tallest > 0) {
            val firstIndex = cuts[tallest]
            if (cuts[tallest + 1] - firstIndex > 1) {
                val blockHeight = blocks[firstIndex].heightCells
                val nextHeights = heights.toMutableList()
                nextHeights[tallest] -= blockHeight
                nextHeights[tallest - 1] += blockHeight
                val nextResidual = residualOf(nextHeights)
                if (nextResidual < currentResidual) {
                    candidates += Candidate(
                        move = Move(
                            from = tallest,
                            to = tallest - 1,
                            blockIndex = firstIndex,
                            side = MoveSide.Left,
                        ),
                        nextResidual = nextResidual,
                        towardShortest = tallest - 1 == shortest,
                    )
                }
            }
        }

        // 右迁：最高列末块归入右邻列；末列不满时由前列末块回填前移，走此分支。
        if (tallest < heights.size - 1) {
            val lastIndex = cuts[tallest + 1] - 1
            if (lastIndex - cuts[tallest] > 0) {
                val blockHeight = blocks[lastIndex].heightCells
                val nextHeights = heights.toMutableList()
                nextHeights[tallest] -= blockHeight
                nextHeights[tallest + 1] += blockHeight
                val nextResidual = residualOf(nextHeights)
                if (nextResidual < currentResidual) {
                    candidates += Candidate(
                        move = Move(
                            from = tallest,
                            to = tallest + 1,
                            blockIndex = lastIndex,
                            side = MoveSide.Right,
                        ),
                        nextResidual = nextResidual,
                        towardShortest = tallest + 1 == shortest,
                    )
                }
            }
        }
        if (candidates.isEmpty()) return null

        // 确定性择优：先朝最低列方向，再取残差下降更多；同分左迁优先、列号小者优先，
        // 保证同输入两次运行结果逐字节一致。
        return candidates.sortedWith(
            compareBy(
                { !it.towardShortest },
                { it.nextResidual },
                { it.move.side.ordinal },
                { it.move.from },
            ),
        ).first().move
    }

    /** 落边界：左迁右移 `cuts[from]`，右迁左移 `cuts[to]`；整块随边界走，不产生半块。 */
    private fun applyMove(cuts: MutableList<Int>, move: Move) {
        when (move.side) {
            MoveSide.Left -> cuts[move.from] += 1
            MoveSide.Right -> cuts[move.to] -= 1
        }
    }

    /** 由切分边界生成各列不可变分配记录。 */
    private fun allocationsOf(
        cuts: List<Int>,
        blocks: List<BalanceBlock>,
    ): List<ColumnAllocation> {
        val out = ArrayList<ColumnAllocation>(cuts.size - 1)
        for (column in 0 until cuts.size - 1) {
            val start = cuts[column]
            val end = cuts[column + 1]
            out += ColumnAllocation(
                columnIndex = column,
                blockIndices = (start until end).toList(),
                heightCells = blocks.subList(start, end).sumOf { it.heightCells },
            )
        }
        return out
    }

    /** 迁移候选的内部比较载体；不进对外结果契约。 */
    private data class Candidate(
        val move: Move,
        val nextResidual: Int,
        val towardShortest: Boolean,
    )

    /** 一次整块迁移的落点记录（内核内部状态）。 */
    private data class Move(
        val from: Int,
        val to: Int,
        val blockIndex: Int,
        val side: MoveSide,
    )

    /** 整块迁移方向：左 = 最高列首块给左邻；右 = 最高列末块给右邻（末列回填前移）。 */
    private enum class MoveSide {
        /** 首块迁往左邻列。 */
        Left,

        /** 末块迁往右邻列（末列回填前移方向）。 */
        Right,
    }
}

/**
 * 待分列的内容块；整块不可拆分：段落 / 表 / 图整体在列间迁移，段内不切行、图不裁半。
 *
 * @param heightCells 块高（格，非负；负值由 [ColumnFlowBalance.balance] 显式驳回）。
 * @param kind 块类型；类型只做语义标注，平衡算法对三类块同权处理。
 */
data class BalanceBlock(
    val heightCells: Int,
    val kind: FlowBlockKind,
)

/** 内容块类型：段落走文字流；表与图为整块占位，高度由上游断行 / 度量端口估定。 */
sealed class FlowBlockKind {

    /** 正文段落；段内行数估算归断行层，本件只按整块高度参与列高平衡。 */
    data object Paragraph : FlowBlockKind()

    /** 表格块；整表不跨列拆分，高度由上游表格度量端口估定。 */
    data object Table : FlowBlockKind()

    /** 插图块；整图不跨列拆分，绕排占位归 W55 分页预算，本件只搬整块。 */
    data object Figure : FlowBlockKind()
}

/**
 * 单列分配记录（不可变纯数据；平衡函数只读它，不就地改任何字段）。
 *
 * @param columnIndex 列序号（0 起始，从左到右）。
 * @param blockIndices 本列持有的块下标（升序；与原序列一一对应，不漏不重）。
 * @param heightCells 本列累计块高（格；= 所持各块高度之和）。
 */
data class ColumnAllocation(
    val columnIndex: Int,
    val blockIndices: List<Int>,
    val heightCells: Int,
) {
    /** 本列块数；0 表示空列（边界分支留位，正常平衡结果不空列）。 */
    val blockCount: Int
        get() = blockIndices.size

    /** 本列块序号区间：首块下标 .. 末块下标；空列为 -1..-1。 */
    val blockRange: IntRange
        get() = if (blockIndices.isEmpty()) {
            -1..-1
        } else {
            blockIndices.first()..blockIndices.last()
        }
}

/**
 * 列高平衡封闭结果：已平衡 / 未平衡 / 单列退化 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：栏间分隔线、栏内留白、列宽像素值由后置皮肤 / 接线层按决策类型
 * 取值；本件只出块归属与列高决策数据。
 */
sealed class ColumnFlowResult {

    /**
     * 已平衡：最高列与最低列高差在容差内，整块分配完成。
     *
     * @param columns 各列分配记录（顺序：从左到右）。
     * @param residual 平衡残差（最高列高 − 最低列高，非负，≤ 容差）。
     */
    data class Balanced(
        val columns: List<ColumnAllocation>,
        val residual: Int,
    ) : ColumnFlowResult()

    /**
     * 未平衡：达到迭代上限仍未收敛，或相邻列间已无可改善的整块迁移；已停在可渲染边界
     * 并带残差与原因，上层可调整列宽 / 字号后重排。非法规格（列数 ≤ 0、块高为负、上限
     * ≤ 0、容差越界）也落本态，`columns` 为空列表。
     *
     * @param columns 各列分配记录；非法规格分支为空列表。
     * @param residual 收口时残差（最高列高 − 最低列高，非负）；非法规格记 0。
     * @param reason 未平衡 / 驳回成因（中文短句，含数值与处置方向，可直接展示核对）。
     */
    data class Unbalanced(
        val columns: List<ColumnAllocation>,
        val residual: Int,
        val reason: String,
    ) : ColumnFlowResult()

    /**
     * 单列退化：请求列数为 1，无并列可平衡；全部块顺次归入唯一列，不做高差比较。
     *
     * @param columns 唯一列的分配记录。
     * @param reason 退化成因与分工边界（中文短句）。
     */
    data class SingleColumn(
        val columns: List<ColumnAllocation>,
        val reason: String,
    ) : ColumnFlowResult()

    /**
     * 数据不足：内容块序列为空；上层须先补章节正文再排，不得猜默认位置兜底。
     *
     * @param reason 数据不足成因（中文短句，含处置方向）。
     */
    data class InsufficientData(
        val reason: String,
    ) : ColumnFlowResult()
}
