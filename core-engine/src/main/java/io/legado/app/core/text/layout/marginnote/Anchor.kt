package io.legado.app.core.text.layout.marginnote

/**
 * 一条边注：批注文本随锚定正文行一起交给本层。
 *
 * @property noteId 批注引用标识；原样回传，不参与锚定裁决。
 * @property text 批注原文；本层不改写、不截断，截断归 [Overflow]。
 * @property targetLine 请求对齐的正文行号；可越界，由 [Anchor] 钳到首行或末行。
 * @property availableLines 侧边页边还能容纳的注文行数；超出即进入溢出裁决。
 * @property footnoteChars 脚注区可承接的字数；整条移脚注时的容量口径。
 */
data class MarginNote(
    val noteId: String,
    val text: String,
    val targetLine: Int,
    val availableLines: Int,
    val footnoteChars: Int,
)

/**
 * 正文一行：基线坐标与行高由分页层注入，本层只取锚点落点。
 *
 * @property baselineY 该行基线纵坐标（px）。
 * @property lineHeight 该行行高（px）；≤0 视为坏行，不锚定。
 */
data class BodyLine(
    val baselineY: Float,
    val lineHeight: Float,
)

/**
 * 锚定结果状态。
 */
enum class AnchorStatus {

    /** 行号与行高均有效，按请求行对齐。 */
    ANCHORED,

    /** 行号或 gap 越界被钳到合法边界；锚仍成立，落点粒度粗了一档。 */
    CLAMPED,

    /** 没有可锚的正文行（行表为空）或锚点行高 ≤0：回退为不锚定，批注只作浮注。 */
    UNANCHORED,
}

/**
 * 锚定结果：对齐行号、基线坐标与解析后的 gap。
 *
 * @property noteId 原样回传的批注标识；不锚定时仍回传，供上层挂浮注。
 * @property lineIndex 钳定后的正文行号；[AnchorStatus.UNANCHORED] 时为 -1。
 * @property baselineY 落点基线纵坐标（锚行基线 + 解析后 gap，px）。
 * @property gap 钳到 ≥0 后的纵向偏移（px）。
 * @property status 锚定状态，见 [AnchorStatus]。
 */
data class AnchorResult(
    val noteId: String?,
    val lineIndex: Int,
    val baselineY: Float,
    val gap: Float,
    val status: AnchorStatus,
)

/**
 * 边注锚定器：纯几何裁决，只决定批注对齐哪一行、落在哪条基线；不画引出线、不换行。
 *
 * 〔对齐口径〕批注跟被批的那句话走：行号越界钳首/末行，不猜邻近句；gap 负值钳 0，
 * 不允许批注漂到锚行上半行以上；锚点行高 ≤0 是坏行，宁可不锚也不挂在无高度的行上。
 */
object Anchor {

    /**
     * 把批注绑到正文某一行。
     *
     * @param note 批注（含请求行号）。
     * @param bodyLines 本页正文行表；空表直接回退不锚定。
     * @param gap 批注基线相对锚行基线的纵向偏移（px）；负值钳 0。
     */
    fun anchor(note: MarginNote, bodyLines: List<BodyLine>, gap: Float): AnchorResult {
        if (bodyLines.isEmpty()) return unanchored(note)

        var clamped = false
        var line = note.targetLine
        if (line < 0) {
            line = 0
            clamped = true
        }
        if (line >= bodyLines.size) {
            line = bodyLines.size - 1
            clamped = true
        }

        val body = bodyLines[line]
        if (body.lineHeight <= 0f) return unanchored(note)

        var resolvedGap = gap
        if (resolvedGap < 0f) {
            resolvedGap = 0f
            clamped = true
        }

        val status = if (clamped) AnchorStatus.CLAMPED else AnchorStatus.ANCHORED
        return AnchorResult(
            noteId = note.noteId,
            lineIndex = line,
            baselineY = body.baselineY + resolvedGap,
            gap = resolvedGap,
            status = status,
        )
    }

    private fun unanchored(note: MarginNote): AnchorResult =
        AnchorResult(
            noteId = note.noteId,
            lineIndex = -1,
            baselineY = 0f,
            gap = 0f,
            status = AnchorStatus.UNANCHORED,
        )
}
