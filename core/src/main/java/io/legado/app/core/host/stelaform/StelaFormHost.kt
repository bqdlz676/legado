package io.legado.app.core.host.stelaform

import kotlin.math.abs
import kotlin.math.min

/**
 * 碑形推算门面：把录入的碑面尺寸与行列格转成确定的界格结论。
 *
 * 设计理由：本层面向离线数据清洗与批量建档，调用方可能拿到残缺、错位的录入；
 * 因此一切异常都收敛为错误码返回，不向调用链抛异常，保证批量流程不被单条脏数据打断。
 */
class StelaFormHost {

    /**
     * 推算单块碑面。
     *
     * 校验顺序写死为：非数值 → 尺寸零/负/超巨 → 格数零/负 → 留边占面 → 字格过密。
     * 顺序原因：先排除无法参与运算的值（NaN、负），再排除越界值，最后才做密度判断；
     * 若先做密度除法，负值会得出无意义的格宽，干扰错误归因。
     */
    fun analyze(input: StelaFormInput): StelaFormResult {
        return try {
            analyzeUnsafe(input)
        } catch (t: Throwable) {
            // 兜底：任何未预见的计算异常都转成 INTERNAL 确定对象，不向外抛。
            fail(
                input,
                StelaFormCode.INTERNAL,
                "计算被未预见异常打断：${t.javaClass.simpleName}"
            )
        }
    }

    private fun analyzeUnsafe(input: StelaFormInput): StelaFormResult {
        val h = input.heightMm
        val w = input.widthMm

        // 第一步：非数值拦截。NaN 参与比较与除法会继续传染，必须最先挡下。
        if (h.isNaN() || w.isNaN()) {
            return fail(input, StelaFormCode.NAN_INPUT, "碑面高或宽为非数值")
        }

        // 第二步：尺寸合法性。零面积碑面不存在；负宽高属录入方向错误。
        if (h == 0.0 || w == 0.0) {
            return fail(input, StelaFormCode.ZERO_DIMENSION, "碑面高或宽为零")
        }
        if (h < 0.0 || w < 0.0) {
            return fail(input, StelaFormCode.NEGATIVE_DIMENSION, "碑面高或宽为负")
        }

        // 第三步：超巨拦截。超过上限先退回人工复核，避免除出失真的字格尺寸。
        if (h > StelaFormResult.MAX_DIMENSION_MM || w > StelaFormResult.MAX_DIMENSION_MM) {
            return fail(input, StelaFormCode.HUGE_DIMENSION, "碑面尺寸超出可核算上限")
        }

        // 第四步：格数合法性。零格无碑文；负格同属录入错误。
        if (input.rows == 0 || input.cols == 0) {
            return fail(input, StelaFormCode.ZERO_GRID, "行列格数为零")
        }
        if (input.rows < 0 || input.cols < 0) {
            return fail(input, StelaFormCode.NEGATIVE_GRID, "行列格数为负")
        }

        // 第五步：留边校核。四周各留参考边后若可用面非正，说明碑面小到容不下边距，
        // 常见于残块录入；单列错误码，不把负的可用面传给字格切分。
        val margin = StelaFormResult.DEFAULT_MARGIN_MM
        val innerW = w - 2.0 * margin
        val innerH = h - 2.0 * margin
        if (innerW <= 0.0 || innerH <= 0.0) {
            return StelaFormResult(
                code = StelaFormCode.MARGIN_OVERFLOW,
                heightMm = h,
                widthMm = w,
                rows = input.rows,
                cols = input.cols,
                cellWidthMm = 0.0,
                cellHeightMm = 0.0,
                capacity = 0L,
                residualWidthMm = 0.0,
                residualHeightMm = 0.0,
                innerWidthMm = innerW,
                innerHeightMm = innerH,
                cellsPerSqCm = 0.0,
                assumedMarginMm = margin,
                valid = false,
                note = "参考留边占满碑面，可用面非正"
            )
        }

        // 第六步：字格切分。等距界格下，格宽为宽除列、格高为高除行。
        val cellW = w / input.cols
        val cellH = h / input.rows

        // 密度判断：字格小于最小字格，说明行列过密，字面放不下可读文字。
        if (cellW < StelaFormResult.MIN_CELL_MM || cellH < StelaFormResult.MIN_CELL_MM) {
            return StelaFormResult(
                code = StelaFormCode.DENSE_CELL,
                heightMm = h,
                widthMm = w,
                rows = input.rows,
                cols = input.cols,
                cellWidthMm = cellW,
                cellHeightMm = cellH,
                capacity = 0L,
                residualWidthMm = 0.0,
                residualHeightMm = 0.0,
                innerWidthMm = innerW,
                innerHeightMm = innerH,
                cellsPerSqCm = 0.0,
                assumedMarginMm = margin,
                valid = false,
                note = "单字格低于最小字格阈值，界格过密"
            )
        }

        // 界格余量：宽向/高向各自减去整排格占去的尺寸；等距除法下残差接近零，
        // 除不尽时残差留在本字段，供排版时在边部微调，不再二次切分格子。
        val residualW = w - cellW * input.cols
        val residualH = h - cellH * input.rows
        val capacity = input.rows.toLong() * input.cols.toLong()
        val density = densityPerCm2(h, w, capacity)

        return StelaFormResult(
            code = StelaFormCode.OK,
            heightMm = h,
            widthMm = w,
            rows = input.rows,
            cols = input.cols,
            cellWidthMm = cellW,
            cellHeightMm = cellH,
            capacity = capacity,
            residualWidthMm = residualW,
            residualHeightMm = residualH,
            innerWidthMm = innerW,
            innerHeightMm = innerH,
            cellsPerSqCm = density,
            assumedMarginMm = margin,
            valid = true,
            note = "界格合法，可按行列排字"
        )
    }

    /** 非法结论统一构造：数值字段给零兜底，保证结果对象自身可被安全聚合。 */
    private fun fail(
        input: StelaFormInput,
        code: StelaFormCode,
        note: String
    ): StelaFormResult {
        return StelaFormResult(
            code = code,
            heightMm = if (input.heightMm.isNaN()) 0.0 else input.heightMm,
            widthMm = if (input.widthMm.isNaN()) 0.0 else input.widthMm,
            rows = input.rows,
            cols = input.cols,
            cellWidthMm = 0.0,
            cellHeightMm = 0.0,
            capacity = 0L,
            residualWidthMm = 0.0,
            residualHeightMm = 0.0,
            innerWidthMm = 0.0,
            innerHeightMm = 0.0,
            cellsPerSqCm = 0.0,
            assumedMarginMm = StelaFormResult.DEFAULT_MARGIN_MM,
            valid = false,
            note = note
        )
    }

    /** 格宽高比：宽除高；非法结果格面为零，比值取零不抛除零异常。 */
    fun cellAspectRatio(result: StelaFormResult): Double {
        if (!result.valid || result.cellHeightMm <= 0.0) {
            return 0.0
        }
        return result.cellWidthMm / result.cellHeightMm
    }

    /** 是否近方格：比偏离 1 在容差内判为方格；横碑长方界格不会误判。 */
    fun isSquareCell(result: StelaFormResult): Boolean {
        val ratio = cellAspectRatio(result)
        if (ratio <= 0.0) {
            return false
        }
        val deviation = abs(ratio - 1.0)
        return deviation <= StelaFormResult.SQUARE_TOLERANCE
    }

    /**
     * 给定格高，推算碑面可容行数：可用高除格高向下取整。
     * 适用条件：仅对合法结论估算；非法结果返回零行。
     */
    fun rowsFittingHeight(result: StelaFormResult): Int {
        if (!result.valid || result.cellHeightMm <= 0.0) {
            return 0
        }
        val usable = min(result.innerHeightMm, result.heightMm)
        return (usable / result.cellHeightMm).toInt()
    }

    /** 每平方厘米格数：面积由毫米换算为厘米（除 100）；面积极小或非法时取零。 */
    fun densityPerCm2(heightMm: Double, widthMm: Double, capacity: Long): Double {
        val areaCm2 = heightMm * widthMm / 100.0
        if (areaCm2 <= 0.0 || capacity <= 0L) {
            return 0.0
        }
        return capacity.toDouble() / areaCm2
    }

    /** 绝对残差：余量只看大小、不分方向，供统计层比较格面贴合程度。 */
    fun residualMagnitude(result: StelaFormResult): Double {
        return abs(result.residualWidthMm) + abs(result.residualHeightMm)
    }
}
