package io.legado.app.core.host.sealcarveform

import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 形制测算宿主：纯函数式编排规格校验与几何排算。
 * 为什么不持有可变计算状态：同一规格重复测算必须得到同一布局，保证幂等可回放。
 * 留痕字段仅记录最近一次输入输出，供统计读取，不参与下一次计算。
 */
class SealcarveFormHost {

    /** 最近一次送入的规格；无记录时为 null，宿主对外不直接暴露该字段。 */
    private var lastSpec: FormSpec? = null

    /** 最近一次密封结果；与 lastSpec 成对出现或同时缺省。 */
    private var lastResult: FormResult? = null

    /** 事件留痕序列：按发生顺序追加，供回放本次宿主经历的规格与结果。 */
    private val events = mutableListOf<FormEvent>()

    /**
     * 主入口：校验 → 排算 → 密封返回。
     * 任何越界都返回 Failure，不抛异常；除零在校验通过后才进入，故不会触发。
     */
    fun evaluate(spec: FormSpec): FormResult {
        lastSpec = spec
        events.add(FormEvent.SpecSet(spec))
        events.add(FormEvent.ComputeRequested)

        val issue = validate(spec)
        val result = if (issue != null) {
            FormResult.Failure(issue.code, issue.message)
        } else {
            FormResult.Success(layoutOf(spec))
        }

        lastResult = result
        events.add(FormEvent.ResultEmitted(result))
        return result
    }

    /** 读取最近一次结果；宿主侧空态由调用方按密封态判断，不返回半成品对象。 */
    fun lastResult(): FormResult? = lastResult

    /** 读取事件序列的快照副本，避免外部改写内部留痕。 */
    fun eventHistory(): List<FormEvent> = events.toList()

    /** 便捷判真：成功态才算测算落地。 */
    fun isSuccess(result: FormResult): Boolean = result is FormResult.Success

    /**
     * 校验顺序说明：先查 NaN，再查非正，最后查上下限。
     * 为什么 NaN 必须最先：Double 与 NaN 的大小比较恒为 false，放到区间判断后会漏网。
     */
    private fun validate(spec: FormSpec): ValidationIssue? {
        if (spec.sideMm.isNaN() || spec.plinthMm.isNaN()) {
            return ValidationIssue(
                FormErrorCode.NOT_A_NUMBER,
                "边长或印台高为 NaN，无法参与几何运算"
            )
        }
        if (spec.sideMm == 0.0) {
            return ValidationIssue(FormErrorCode.EMPTY_SIDE, "印面边长为零，印面无从起算")
        }
        if (spec.sideMm < 0.0) {
            return ValidationIssue(FormErrorCode.INVALID_SIDE, "印面边长为负，石料尺度不可为负")
        }
        if (spec.plinthMm <= 0.0) {
            return ValidationIssue(FormErrorCode.INVALID_PLINTH, "印台高非正，持钤体不成立")
        }
        if (spec.chars <= 0) {
            return ValidationIssue(FormErrorCode.INVALID_CHARS, "字数非正整数，章法无从排起")
        }
        if (spec.sideMm > FORM_SIDE_MAX_MM || spec.plinthMm > FORM_PLINTH_MAX_MM ||
            spec.chars > FORM_CHARS_MAX
        ) {
            return ValidationIssue(FormErrorCode.OVERSIZE, "参数超出形制上限，需转多面印口径")
        }
        if (spec.sideMm < FORM_SIDE_MIN_MM || spec.plinthMm < FORM_PLINTH_MIN_MM ||
            spec.chars < FORM_CHARS_MIN
        ) {
            return ValidationIssue(FormErrorCode.UNDERSIZE, "参数低于形制下限，不足以成印")
        }
        return null
    }

    /** 校验问题内部载体：code 与 message 成对，解包后直接进 Failure。 */
    private data class ValidationIssue(val code: FormErrorCode, val message: String)

    /**
     * 几何排算：边框夹逼 → 内膛 → 方阵 → 单字格 → 净体积与损耗体积。
     * 适用条件：校验已通过，chars ≥ 1，sqrt 与除法都不会除零。
     */
    private fun layoutOf(spec: FormSpec): SealFaceLayout {
        val border = borderWidth(spec.sideMm)
        val innerSide = spec.sideMm - 2.0 * border
        val grid = planGrid(spec.chars, innerSide)
        val netVolume = spec.sideMm * spec.sideMm * spec.plinthMm
        val wastage = netVolume * FORM_WASTAGE_RATIO
        val grade = gradeOf(spec.chars)
        return SealFaceLayout(
            sideMm = spec.sideMm,
            plinthMm = spec.plinthMm,
            chars = spec.chars,
            innerSideMm = innerSide,
            charCellMm = grid.cellMm,
            stoneVolumeMm3 = netVolume,
            wastageVolumeMm3 = wastage,
            borderWidthMm = border,
            grade = grade,
            grid = grid
        )
    }

    /**
     * 边框宽：先按比例取，再用毫米上下限夹逼。
     * 为什么要夹逼：比例法则在小料上会压出过细边框，在大料上会撑出过粗边框。
     */
    private fun borderWidth(sideMm: Double): Double {
        val byRatio = sideMm * FORM_BORDER_RATIO
        return when {
            byRatio < FORM_BORDER_MIN_MM -> FORM_BORDER_MIN_MM
            byRatio > FORM_BORDER_MAX_MM -> FORM_BORDER_MAX_MM
            else -> byRatio
        }
    }

    /**
     * 方阵排版：列数取 √n 向上取整，行数取 ceil(n/列数)，单字格按行列较大者除内膛。
     * 为什么按较大者除：保证横竖两个方向的字都落得进格，不会出现单边超格。
     */
    private fun planGrid(chars: Int, innerSideMm: Double): GridPlan {
        val cols = ceil(sqrt(chars.toDouble())).toInt()
        val rows = ceil(chars.toDouble() / cols.toDouble()).toInt()
        val span = if (rows > cols) rows else cols
        val cell = innerSideMm / span.toDouble()
        return GridPlan(rows = rows, cols = cols, cellMm = cell)
    }

    /**
     * 体裁分类：少字为名章，中字为闲章，七字以上作压角，十二字以上归丛印。
     * 为什么按字数切：体裁首先由章法密度决定，尺寸反而是后补的约束。
     */
    private fun gradeOf(chars: Int): FormGrade {
        return when {
            chars <= FORM_NAME_CHARS_MAX -> FormGrade.NAME_SEAL
            chars <= FORM_LEISURE_CHARS_MAX -> FormGrade.LEISURE_SEAL
            chars <= FORM_CORNER_CHARS_MAX -> FormGrade.CORNER_SEAL
            else -> FormGrade.CLUSTER_SEAL
        }
    }

    /**
     * 容字判定：单字格达到落刀下限才算排得下，余量为格宽减下限。
     * 适用条件：布局已生成；若格宽为负（边框过宽），fits 直接判否。
     */
    fun fitCheck(layout: SealFaceLayout): FitReport {
        val margin = layout.charCellMm - FORM_CELL_MIN_MM
        return FitReport(
            fits = layout.charCellMm >= FORM_CELL_MIN_MM && margin >= 0.0,
            cellMm = layout.charCellMm,
            marginMm = margin
        )
    }

    /** 备料毛体积：净体积加损耗体积，供对料时报总量。 */
    fun grossVolume(layout: SealFaceLayout): Double {
        return layout.stoneVolumeMm3 + layout.wastageVolumeMm3
    }

    /** 布局人话描述：供排单与对料时阅读，数值沿用布局对象，不另起口径。 */
    fun describe(layout: SealFaceLayout): String {
        return "边长${trim(layout.sideMm)}mm｜内膛${trim(layout.innerSideMm)}mm｜" +
            "单字格${trim(layout.charCellMm)}mm｜边框${trim(layout.borderWidthMm)}mm｜" +
            "毛体积${trim(grossVolume(layout))}mm³｜${layout.chars}字｜${layout.grade.name}"
    }

    /** 小数修剪：保留两位显示，避免描述串挂着一长串浮点尾数。 */
    private fun trim(value: Double): String {
        val scaled = Math.round(value * 100.0) / 100.0
        return scaled.toString()
    }
}
