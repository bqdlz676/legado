package io.legado.app.core.text.layout.dualline

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * 注文双列切块器：按行宽折行，再分到左右两列等高段落块。
 *
 * 〔切点口径〕切分只落在整字边界（按字序号截断，不在半个字中间落刀）；
 * 还原口径：左列各行自上而下 + 右列各行自上而下拼回，逐字等于原文。
 *
 * 〔等高口径〕先按自然流向左列排满一行正文可容的注行数，余量进右列；
 * 两列高差超过一个注行时重切均分行数，重切块标 [SplitResult.uneven]，重切后高差 ≤1 行。
 */
object DualSplit {

    /**
     * 把注文切成 1 或 2 列等高段落块。
     *
     * @param note 注文原文；原样保留，只在列界断开。
     * @param cell 注格规格；无效规格回落默认几何。
     * @param columns 目标列数；只认 1 或 2，其余回落 1 并标 invalid。
     * @param charsPerColumnLine 单列每行字数；≤0 时按 [NoteCell.charsPerColumnLine] 折算。
     */
    fun split(
        note: String,
        cell: NoteCell,
        columns: Int,
        charsPerColumnLine: Int = 0,
    ): SplitResult {
        val invalidColumns = columns !in 1..2
        if (note.isBlank()) {
            return SplitResult(
                note = note,
                requestedColumns = columns,
                columns = 1,
                rows = emptyList(),
                left = emptyList(),
                right = emptyList(),
                invalid = invalidColumns,
                empty = true,
                uneven = false,
            )
        }

        val effectiveColumns = if (invalidColumns) 1 else columns
        val capacity = if (charsPerColumnLine > 0) {
            charsPerColumnLine
        } else {
            cell.charsPerColumnLine
        }.coerceAtLeast(1)
        val rows = foldRows(note, capacity)

        if (effectiveColumns == 1) {
            return SplitResult(
                note = note,
                requestedColumns = columns,
                columns = 1,
                rows = rows,
                left = rows,
                right = emptyList(),
                invalid = invalidColumns,
                empty = false,
                uneven = false,
            )
        }

        // 自然流向：左列先排满一行正文可容的注行数，余量进右列。
        val capPerColumn = cell.linesPerBodyLine.coerceAtLeast(1)
        val naturalLeft = rows.take(min(rows.size, capPerColumn))
        val naturalRight = rows.drop(naturalLeft.size)
        val uneven = abs(naturalLeft.size - naturalRight.size) > 1

        val left: List<String>
        val right: List<String>
        if (uneven) {
            // 重切均分行数：左列取上半（奇数行归左列），右列取余；高差恒 ≤1。
            val leftCount = ceil(rows.size / 2.0).toInt()
            left = rows.take(leftCount)
            right = rows.drop(leftCount)
        } else {
            left = naturalLeft
            right = naturalRight
        }

        return SplitResult(
            note = note,
            requestedColumns = columns,
            columns = 2,
            rows = rows,
            left = left,
            right = right,
            invalid = invalidColumns,
            empty = false,
            uneven = uneven,
        )
    }

    /**
     * 按行宽折行；整字截断，不补字、不改写注文。
     * 暴露给同包分布层复用，避免两处折行口径漂移。
     */
    fun foldRows(source: String, capacity: Int): List<String> {
        val safeCapacity = capacity.coerceAtLeast(1)
        val out = mutableListOf<String>()
        var rest = source
        while (rest.isNotEmpty()) {
            val end = min(rest.length, safeCapacity)
            out += rest.substring(0, end)
            rest = rest.substring(end)
        }
        return out
    }
}

/**
 * 一条注文的切块结果：折行行序列 + 左右列段落块 + 留痕标记。
 *
 * @property note 原始注文，回链原文用。
 * @property requestedColumns 调用方请求的列数；非法值记入 [invalid]。
 * @property columns 生效列数（1 或 2）。
 * @property rows 折行后的注文行序列，序与注文一致。
 * @property left 左列行序列；自上而下。
 * @property right 右列行序列；单列时为空表。
 * @property invalid 列数非法回落 1。
 * @property empty 注文为空或纯空白。
 * @property uneven 两列高差曾超一个注行，已重切使差 ≤1 行。
 */
data class SplitResult(
    val note: String,
    val requestedColumns: Int,
    val columns: Int,
    val rows: List<String>,
    val left: List<String>,
    val right: List<String>,
    val invalid: Boolean,
    val empty: Boolean,
    val uneven: Boolean,
) {

    /** 是否双列落位：右列有内容才算双列，右列空不撑虚列。 */
    val twoColumn: Boolean get() = columns == 2 && right.isNotEmpty()

    /** 还原：左列行序 + 右列行序逐字拼回原文（空注为空串）。 */
    fun restored(): String = left.joinToString("") + right.joinToString("")
}
