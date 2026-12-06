package io.legado.app.core.share.format

/**
 * 九宫格切分：正文段落按「段数配额 + 每格字数上限」确定性分配进格子，余数靠前格。
 *
 * 为什么归 core：分格配额与余数归属是纯规则，不碰画布 / 网络 / 存储；本件不读时钟、
 * 不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。
 * 格子贴图、圆角与排版渲染归接线层，本件只出每格文字与字数。
 *
 * 〔口径冻结〕
 * - 格数固定 9（[GRID_CELLS]）；段落数 ≤ 格数时一段一格，多余空格文字为空串。
 * - 段落数 > 格数：先按段数均摊配额，基数 `n / cells`，余数 `n % cells` 个配额
 *   分给最前的余数个格子（余 1 → 第 1 格多一段；余 2 → 第 1、2 格各多一段）。
 * - 每格字数超 [maxCharsPerCell] 时，单段硬切、切口留「…」；溢出段落顺延下一格，
 *   不跨格拼接半句。空格位保留空串，供九宫格占位渲染。
 * - 空白段落先剔除再配额；纯函数，不改动入参列表。
 */
object GridFormat {

    /** 九宫格固定格数；改格数即破坏主流九宫格视觉口径，禁随意调。 */
    const val GRID_CELLS: Int = 9

    /** 每格默认字数上限（字）；长图 / 卡片通道另有各自上限，不在本件混用。 */
    const val DEFAULT_CHARS_PER_CELL: Int = 120

    /**
     * 单格产物（不可变纯数据）。
     *
     * @param index 格序号（1 起始）
     * @param text 格内文字；段落间以换行连接；空格位为空串
     * @param charCount 格内字数（不含换行符）
     */
    data class GridCell(
        val index: Int,
        val text: String,
        val charCount: Int,
    )

    /**
     * 把段落表切成九宫格；返回固定 [cells] 个格位，顺序即格序。
     *
     * @param paragraphs 正文段落表；空白段先剔除。
     * @param maxCharsPerCell 每格字数上限；< 1 兜底为 1。
     * @param cells 格数；< 1 兜底为 [GRID_CELLS]。
     */
    fun split(
        paragraphs: List<String>,
        maxCharsPerCell: Int = DEFAULT_CHARS_PER_CELL,
        cells: Int = GRID_CELLS,
    ): List<GridCell> {
        val slotCount = if (cells < 1) GRID_CELLS else cells
        val budget = if (maxCharsPerCell < 1) 1 else maxCharsPerCell
        val clean = paragraphs.map { it.trim() }.filter { it.isNotEmpty() }

        val quotas = quota(clean.size, slotCount)
        val assigned = Array(slotCount) { mutableListOf<String>() }
        val cursor = ArrayList<String>(clean)
        for (slot in 0 until slotCount) {
            repeat(quotas[slot]) {
                if (cursor.isEmpty()) return@repeat
                assigned[slot] += cursor.removeFirst()
            }
        }
        // 配额分完仍有剩余（段数被格数整除时不会发生；兜底顺延末格，不丢段）。
        assigned[slotCount - 1] += cursor

        // 逐格贴字数预算：上一格贴不下的片段顺延下一格；末格不再顺延，承接全部剩余片段。
        val spills = mutableListOf<String>()
        val fitted = mutableListOf<List<String>>()
        for (slot in 0 until slotCount) {
            val (kept, spilled) = fitToBudget(assigned[slot] + spills, budget)
            spills.clear()
            spills += spilled
            fitted += kept
        }
        if (spills.isNotEmpty() && fitted.isNotEmpty()) {
            fitted[fitted.size - 1] = fitted.last() + spills
        }

        return fitted.mapIndexed { slot, lines ->
            GridCell(
                index = slot + 1,
                text = lines.joinToString("\n"),
                charCount = lines.sumOf { it.length },
            )
        }
    }

    /** 段数配额：基数均摊，余数靠前格；n = 0 时全零配额。 */
    private fun quota(paragraphCount: Int, slotCount: Int): IntArray {
        val base = paragraphCount / slotCount
        val rem = paragraphCount % slotCount
        return IntArray(slotCount) { slot -> base + if (slot < rem) 1 else 0 }
    }

    /** 格内贴字数预算：超预算的片段顺延下一格；返回（入格片段, 溢出片段）。 */
    private fun fitToBudget(lines: List<String>, budget: Int): Pair<List<String>, List<String>> {
        val kept = mutableListOf<String>()
        val spilled = mutableListOf<String>()
        var count = 0
        for (line in lines) {
            for (piece in hardSplit(line, budget)) {
                if (count + piece.length > budget && kept.isNotEmpty()) {
                    spilled += piece
                    continue
                }
                kept += piece
                count += piece.length
            }
        }
        return kept to spilled
    }

    /** 单段硬切：段长 ≤ 预算整段返回；超限按预算切片，非末片预留一字给「…」留痕。 */
    private fun hardSplit(paragraph: String, budget: Int): List<String> {
        if (paragraph.length <= budget) return listOf(paragraph)
        val out = mutableListOf<String>()
        var cursor = 0
        while (cursor < paragraph.length) {
            val last = cursor + budget >= paragraph.length
            val end = if (last) paragraph.length else (cursor + budget - 1).coerceAtLeast(cursor + 1)
            val slice = paragraph.substring(cursor, end)
            out += if (last) slice else slice + "…"
            cursor = end
        }
        return out
    }
}
