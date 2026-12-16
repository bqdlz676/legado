package io.legado.app.core.text.layout.glyphrun

/**
 * 自洽校验问题分类。
 */
enum class IssueKind {
    /** 指令数与原文长度不等。 */
    LENGTH_MISMATCH,

    /** 序号处指令字符与原文字符不一致。 */
    CHAR_MISMATCH,

    /** 横座标出页（<0 或 ≥ 页宽）。 */
    X_OUT_OF_PAGE,

    /** 纵座标出页（<0 或 ≥ 页高）。 */
    Y_OUT_OF_PAGE,

    /** 预留序号区间越出本行字符范围。 */
    RESERVE_SPAN_INVALID,

    /** 上槽预留超出行上可用空间。 */
    RESERVE_TOP_OVERFLOW,

    /** 下槽预留超出行下可用空间。 */
    RESERVE_BOTTOM_OVERFLOW,
}

/**
 * 一条自洽问题。
 *
 * @property kind 问题分类。
 * @property ordinal 越界字符序号；与字符 / 座标无关的问题为 null。
 * @property message 人话留痕，供上层定位与回报。
 */
data class Issue(
    val kind: IssueKind,
    val ordinal: Int?,
    val message: String,
)

/** 校验结果：ok 为问题清单是否为空；清单本身只读。 */
data class ValidationResult(val issues: List<Issue>) {
    val ok: Boolean get() = issues.isEmpty()
}

/**
 * 指令流自洽校验：字数守恒、座标不出页、预留不超上下边界。
 *
 * 为什么由校验层集中查：绘制层只照指令画，不该再回头核对原文；三类边界若漏到
 * 绘制期才暴露，就是线压字 / 字出页 / 预留裁切，代价远高于装配后一次纯函数扫描。
 */
object RunValidator {

    /**
     * 一行校验上下文：指令流与其所在版面的几何边界。
     *
     * @property text 本行原文，守恒与逐字比对的基准。
     * @property runs 待校指令流。
     * @property pageWidth 版心宽（px），合法 x ∈ [0, pageWidth)。
     * @property pageHeight 版面高（px），合法 y ∈ [0, pageHeight)。
     * @property lineTop 本行顶沿纵座标（px），上槽可用空间的上界基准。
     * @property reserves 本行预留区；参与上下槽垂直边界核算。
     * @property fontSize 字高口径（px），算行高用。
     * @property lineGap 行距（px），算行高用。
     */
    data class Context(
        val text: String,
        val runs: GlyphRunList,
        val pageWidth: Int,
        val pageHeight: Int,
        val lineTop: Int,
        val reserves: List<ReserveBox> = emptyList(),
        val fontSize: Float = 0f,
        val lineGap: Float = 0f,
    )

    /** 逐趟扫描；纯函数，不改入参，返回全部问题（空表即全合法）。 */
    fun validate(context: Context): ValidationResult {
        val issues = ArrayList<Issue>()
        val text = context.text
        val runs = context.runs

        // ① 字数守恒：指令条数对原文长度；不等长时不再逐字比对，序数对不齐。
        if (runs.size != text.length) {
            issues += Issue(
                IssueKind.LENGTH_MISMATCH,
                null,
                "指令数 ${runs.size} 与原文字数 ${text.length} 不等",
            )
        } else {
            for (i in 0 until runs.size) {
                if (runs[i].char != text[i]) {
                    issues += Issue(
                        IssueKind.CHAR_MISMATCH,
                        i,
                        "序号 $i 指令字符 ${runs[i].char} 与原文 ${text[i]} 不符",
                    )
                }
            }
        }

        // ② 座标不出页：逐字给越界序号，供上层回查是哪一字推出去的。
        for (i in 0 until runs.size) {
            val run = runs[i]
            if (run.x < 0 || run.x >= context.pageWidth) {
                issues += Issue(
                    IssueKind.X_OUT_OF_PAGE,
                    i,
                    "序号 $i 横座标 ${run.x} 越界（页宽 ${context.pageWidth}）",
                )
            }
            if (run.y < 0 || run.y >= context.pageHeight) {
                issues += Issue(
                    IssueKind.Y_OUT_OF_PAGE,
                    i,
                    "序号 $i 纵座标 ${run.y} 越界（页高 ${context.pageHeight}）",
                )
            }
        }

        // ③ 预留区：序号区间先对本行长度，再核上下槽垂直空间。
        for (box in context.reserves) {
            if (box.start < 0 || box.endExclusive > text.length || box.start >= box.endExclusive) {
                issues += Issue(
                    IssueKind.RESERVE_SPAN_INVALID,
                    box.start,
                    "预留区间 [${box.start}, ${box.endExclusive}) 越出行长 ${text.length}",
                )
            }
        }

        val topReserve = context.reserves.filter { it.onTop }.maxOfOrNull { it.thickness } ?: 0f
        val bottomReserve = context.reserves.filter { !it.onTop }.maxOfOrNull { it.thickness } ?: 0f
        val lineHeight = ReserveBox.lineHeightOf(context.fontSize, context.lineGap, context.reserves)

        if (topReserve > context.lineTop) {
            issues += Issue(
                IssueKind.RESERVE_TOP_OVERFLOW,
                null,
                "上槽预留 $topReserve 超出行上空间 ${context.lineTop}",
            )
        }
        val belowLine = context.pageHeight - context.lineTop - lineHeight
        if (bottomReserve > belowLine) {
            issues += Issue(
                IssueKind.RESERVE_BOTTOM_OVERFLOW,
                null,
                "下槽预留 $bottomReserve 超出行下空间 $belowLine",
            )
        }

        return ValidationResult(issues.toList())
    }
}
