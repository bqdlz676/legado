package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 页边批注版式与引线纯 JVM 内核（零 Android / ui 依赖，只出几何，不做绘制与手势）。
 *
 * 分工口径：W63 [io.legado.app.core.annotate.AnnotationAnchor] 管批注身份（修订后把批注
 * 钉回新正文哪一段），不排框不画引线；W72 [ScrollMountLayout] 管装裱留白口径（天头地脚、
 * 左右隔水、版心宽高），本件只消费其留白结果；本件在页边排框与画引线：横排右栏优先，右栏
 * 不足转左栏，两侧放不下转页末脚注；竖排模式页边改在下方地脚带。墨色、辉光、粒子、Canvas
 * 绘制与拖拽手势归接线 / 视觉层另单。
 *
 * 单位口径：栅格格（一字身 = 1 格），与 [ScrollMountLayout] 同口径；坐标原点为版心左上，
 * x 向右、y 向下，左栏 x 为负。非法输入走 sealed 显式分支，禁 `null` 兜底、禁静默降级。
 * 阈值集中在常量区，函数体内不散落魔法数。
 */
object MarginNoteLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 版心边到批注框的水平气口（格），避免框贴死版心。 */
    const val COLUMN_GAP_CELLS: Float = 0.5f

    /** 引线肘点距批注框边的缩进（格），折线肘点不压框线。 */
    const val GUIDE_INSET_CELLS: Float = 0.5f

    /** 同锚行多条批注在栏内的水平错开步长（格），第二条起逐格右错。 */
    const val STAGGER_CELLS: Float = 0.6f

    /** 批注框最小可用宽（格），窄于此值折不出一行有效字，该侧视为放不下。 */
    const val MIN_BOX_WIDTH_CELLS: Float = 1f

    /** 浮点比较容差（格），贴边判定留余量避免恰好压边被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 批注页边落位入口：右栏避让 → 左栏避让 → 地脚带避让 → 余量转脚注；非法维度落
     * [MarginNoteResult.InsufficientData]，超上限落 [MarginNoteResult.Stacked]，两侧容
     * 不下落 [MarginNoteResult.Footnoted]。纯函数：不读时钟、不抛异常、不改入参列表。
     */
    fun plan(notes: List<MarginNoteInput>, spec: MarginNoteSpec): MarginNoteResult {
        validateSpec(spec)?.let { return it }
        validateNotes(notes, spec)?.let { return it }

        // 落位前按锚行、标识稳定排序，保证同规格两次结果确定。
        val eligible = notes.sortedWith(Comparator { a, b ->
            a.anchorLine.compareTo(b.anchorLine).let { if (it != 0) it else a.noteId.compareTo(b.noteId) }
        })
        val overflow = eligible.drop(spec.maxNotes)
        val kept = eligible.take(spec.maxNotes)

        val placement = if (spec.vertical) placeInBottomBand(kept, spec) else placeHorizontally(kept, spec)

        val compressed = placement.demoted + overflow.map {
            FootnoteEntry(
                noteId = it.noteId,
                anchorLine = it.anchorLine,
                anchorX = it.anchorX,
                text = it.text,
                reason = "条数超上限 ${spec.maxNotes}，本条压缩不进页边",
            )
        }

        return when {
            compressed.isEmpty() -> MarginNoteResult.Placed(
                notes = placement.placed,
                guides = placement.placed.map { it.guide },
            )
            overflow.isNotEmpty() -> MarginNoteResult.Stacked(
                notes = placement.placed,
                compressed = compressed,
                reason = "批注 ${notes.size} 条超上限 ${spec.maxNotes}，${overflow.size} 条压缩；" +
                    "其余 ${placement.demoted.size} 条页边放不下转脚注",
            )
            else -> MarginNoteResult.Footnoted(
                notes = compressed,
                reason = "左右页边 / 地脚带均容不下 ${compressed.size} 条批注，转页末脚注",
            )
        }
    }

    /** 规格闸：尺度、行高字宽、间距、上限、页边宽任一非法即返回数据不足。 */
    private fun validateSpec(spec: MarginNoteSpec): MarginNoteResult.InsufficientData? {
        if (spec.bodyLineCount <= 0) {
            return MarginNoteResult.InsufficientData("正文行数非法：${spec.bodyLineCount}（须 ≥ 1）")
        }
        if (spec.bodyWidthCells <= SQUEEZE_EPSILON || spec.bodyHeightCells <= SQUEEZE_EPSILON) {
            return MarginNoteResult.InsufficientData(
                "版心无可用位置：宽 ${spec.bodyWidthCells} 格、高 ${spec.bodyHeightCells} 格（≤ 0）",
            )
        }
        if (spec.lineHeightCells <= 0f) {
            return MarginNoteResult.InsufficientData("标称行高 ${spec.lineHeightCells} 格（须 > 0）")
        }
        if (spec.charCellWidth <= 0f) {
            return MarginNoteResult.InsufficientData("字身宽 ${spec.charCellWidth} 格（须 > 0）")
        }
        if (spec.verticalGapCells < 0f) {
            return MarginNoteResult.InsufficientData("垂直间距为负：${spec.verticalGapCells} 格（须 ≥ 0）")
        }
        if (spec.maxNotes < 1) {
            return MarginNoteResult.InsufficientData("条数上限 ${spec.maxNotes}（须 ≥ 1）")
        }
        if (spec.vertical) {
            if (spec.bottomBandHeight <= SQUEEZE_EPSILON) {
                return MarginNoteResult.InsufficientData("竖排地脚带高 ${spec.bottomBandHeight} 格（≤ 0）")
            }
        } else if (spec.rightMarginWidth <= SQUEEZE_EPSILON &&
            spec.leftMarginWidth <= SQUEEZE_EPSILON
        ) {
            return MarginNoteResult.InsufficientData(
                "左右页边宽均 ≤ 0：右 ${spec.rightMarginWidth} 格、左 ${spec.leftMarginWidth} 格",
            )
        }
        return null
    }

    /** 批注闸：空列表、标识空白、锚行越界、锚点偏移为负、文本空白逐条显式拒绝。 */
    private fun validateNotes(
        notes: List<MarginNoteInput>,
        spec: MarginNoteSpec,
    ): MarginNoteResult.InsufficientData? {
        if (notes.isEmpty()) {
            return MarginNoteResult.InsufficientData("批注列表为空，无框可排、无引线可画")
        }
        notes.forEach { note ->
            if (note.noteId.isBlank()) {
                return MarginNoteResult.InsufficientData("批注标识为空，无法回源锚定行")
            }
            if (note.anchorLine < 0 || note.anchorLine >= spec.bodyLineCount) {
                return MarginNoteResult.InsufficientData(
                    "批注「${note.noteId}」锚定行 ${note.anchorLine} 越界：正文共 " +
                        "${spec.bodyLineCount} 行（合法区间 [0, ${spec.bodyLineCount})）",
                )
            }
            if (note.anchorX < 0f) {
                return MarginNoteResult.InsufficientData("批注「${note.noteId}」锚点偏移 ${note.anchorX} 格为负")
            }
            if (note.text.isBlank()) {
                return MarginNoteResult.InsufficientData("批注「${note.noteId}」文本为空，空框无版式意义")
            }
        }
        return null
    }

    /** 横排落位：先试右栏，放不下再试左栏，两侧均败收脚注清单。 */
    private fun placeHorizontally(
        kept: List<MarginNoteInput>,
        spec: MarginNoteSpec,
    ): Placement {
        val rightPlaced = mutableListOf<PlacedNote>()
        val leftPlaced = mutableListOf<PlacedNote>()
        val demoted = mutableListOf<FootnoteEntry>()

        kept.forEach { note ->
            val anchorY = anchorY(note, spec)
            val right = placeInSide(note, spec, anchorY, MarginColumn.RIGHT, spec.rightMarginWidth, rightPlaced)
            if (right != null) {
                rightPlaced += right
            } else {
                val left = placeInSide(note, spec, anchorY, MarginColumn.LEFT, spec.leftMarginWidth, leftPlaced)
                if (left != null) {
                    leftPlaced += left
                } else {
                    demoted.add(footnote(note, "左右页边均容不下，转页末脚注"))
                }
            }
        }

        return Placement(placed = rightPlaced + leftPlaced, demoted = demoted)
    }

    /**
     * 单侧栏落位：按锚行垂直避让，同锚行多条水平错开；栏内高度 / 宽度放不下返回 `null` 交
     * 另一侧重试。错开后框宽压到最小宽以下视为该侧放不下，不硬挤。
     */
    private fun placeInSide(
        note: MarginNoteInput,
        spec: MarginNoteSpec,
        anchorY: Float,
        column: MarginColumn,
        marginWidth: Float,
        placed: MutableList<PlacedNote>,
    ): PlacedNote? {
        if (marginWidth <= SQUEEZE_EPSILON) return null

        val sameLineCount = placed.count { it.anchorLine == note.anchorLine }
        val stagger = sameLineCount * STAGGER_CELLS
        val baseX = if (column == MarginColumn.RIGHT) {
            spec.bodyWidthCells + COLUMN_GAP_CELLS
        } else {
            -marginWidth
        }
        val boxWidth = marginWidth - stagger
        if (boxWidth < MIN_BOX_WIDTH_CELLS) return null

        val wrap = wrapEstimate(note.text, boxWidth, spec.charCellWidth, spec.lineHeightCells, spec.bodyHeightCells)
        if (wrap.charsPerLine < 1) return null

        var boxY = anchorY - wrap.boxHeight / 2f
        // 垂直避让：与栏内已落框（含间距）相交则下压到上一框底边 + 间距。
        placed.forEach { prev ->
            val prevBottom = prev.box.yCells + prev.box.heightCells + spec.verticalGapCells
            if (boxY < prevBottom && boxY + wrap.boxHeight > prev.box.yCells) {
                boxY = prevBottom
            }
        }
        if (boxY < 0f) boxY = 0f
        if (boxY + wrap.boxHeight > spec.bodyHeightCells + SQUEEZE_EPSILON) return null

        val boxX = baseX + stagger
        val box = RectCells(boxX, boxY, boxWidth, wrap.boxHeight)
        val guide = sideGuide(note, spec, column, box, anchorY)

        return PlacedNote(
            noteId = note.noteId,
            anchorLine = note.anchorLine,
            anchorX = note.anchorX,
            box = box,
            column = column,
            linesEstimate = wrap.lines,
            charsPerLine = wrap.charsPerLine,
            truncated = wrap.truncated,
            ellipsis = wrap.truncated,
            guide = guide,
        )
    }

    /** 横排引线三点：版心边锚点 → 栏内肘点 → 框边中点。 */
    private fun sideGuide(
        note: MarginNoteInput,
        spec: MarginNoteSpec,
        column: MarginColumn,
        box: RectCells,
        anchorY: Float,
    ): GuidePolyline {
        val midY = box.yCells + box.heightCells / 2f
        return if (column == MarginColumn.RIGHT) {
            val startX = spec.bodyWidthCells
            GuidePolyline(
                start = GuidePoint(startX, anchorY),
                elbow = GuidePoint((startX + box.xCells) / 2f, anchorY),
                end = GuidePoint(box.xCells, midY),
            )
        } else {
            val startX = 0f
            val boxRight = box.xCells + box.widthCells
            GuidePolyline(
                start = GuidePoint(startX, anchorY),
                elbow = GuidePoint((startX + boxRight) / 2f, anchorY),
                end = GuidePoint(boxRight, midY),
            )
        }
    }

    /** 竖排落位：批注框全宽排在正文下方地脚带，纵向逐条避让；带高放不下收脚注清单。 */
    private fun placeInBottomBand(
        kept: List<MarginNoteInput>,
        spec: MarginNoteSpec,
    ): Placement {
        val placed = mutableListOf<PlacedNote>()
        val demoted = mutableListOf<FootnoteEntry>()
        var cursorY = spec.bodyHeightCells

        kept.forEach { note ->
            val boxWidth = spec.bodyWidthCells
            val wrap = wrapEstimate(
                note.text, boxWidth, spec.charCellWidth, spec.lineHeightCells, spec.bottomBandHeight,
            )
            if (wrap.charsPerLine < 1) {
                demoted.add(footnote(note, "地脚带折不出一行有效字"))
                return@forEach
            }
            val boxY = cursorY + spec.verticalGapCells
            if (boxY + wrap.boxHeight > spec.bodyHeightCells + spec.bottomBandHeight + SQUEEZE_EPSILON) {
                demoted.add(footnote(note, "地脚带高度不足，转页末脚注"))
                return@forEach
            }
            val box = RectCells(0f, boxY, boxWidth, wrap.boxHeight)
            val midX = box.xCells + box.widthCells / 2f
            val guide = GuidePolyline(
                start = GuidePoint(note.anchorX, spec.bodyHeightCells),
                elbow = GuidePoint(midX, spec.bodyHeightCells + GUIDE_INSET_CELLS),
                end = GuidePoint(midX, boxY),
            )
            placed.add(
                PlacedNote(
                    noteId = note.noteId,
                    anchorLine = note.anchorLine,
                    anchorX = note.anchorX,
                    box = box,
                    column = MarginColumn.BOTTOM,
                    linesEstimate = wrap.lines,
                    charsPerLine = wrap.charsPerLine,
                    truncated = wrap.truncated,
                    ellipsis = wrap.truncated,
                    guide = guide,
                ),
            )
            cursorY = boxY + wrap.boxHeight
        }

        return Placement(placed = placed, demoted = demoted)
    }

    /**
     * 折行与容量估计：框宽 / 字身宽算每行字数，文本长算所需行数；栏深可容行数截断，超容量
     * 标截断省略（实际截字与省略号绘制归渲染层，本件只出标记与行数）。
     */
    private fun wrapEstimate(
        text: String,
        boxWidth: Float,
        charCell: Float,
        lineHeight: Float,
        depth: Float,
    ): WrapInfo {
        val charsPerLine = floor(boxWidth / charCell).toInt().coerceAtLeast(0)
        if (charsPerLine == 0) {
            return WrapInfo(0, 0, 0, 0, truncated = false, boxHeight = 0f)
        }
        val neededLines = ceil(text.length.toFloat() / charsPerLine).toInt()
        val capacityLines = floor(depth / lineHeight).toInt().coerceAtLeast(0)
        val lines = neededLines.coerceAtMost(capacityLines)
        val truncated = neededLines > capacityLines
        return WrapInfo(
            charsPerLine = charsPerLine,
            neededLines = neededLines,
            capacityLines = capacityLines,
            lines = lines,
            truncated = truncated,
            boxHeight = lines * lineHeight,
        )
    }

    /** 锚点纵坐标：锚行中点（格），引线起点与框垂直居中按它对齐。 */
    private fun anchorY(note: MarginNoteInput, spec: MarginNoteSpec): Float =
        note.anchorLine * spec.lineHeightCells + spec.lineHeightCells / 2f

    /** 脚注条目构造：保留原文与锚行，原因随分支写入。 */
    private fun footnote(note: MarginNoteInput, reason: String): FootnoteEntry =
        FootnoteEntry(
            noteId = note.noteId,
            anchorLine = note.anchorLine,
            anchorX = note.anchorX,
            text = note.text,
            reason = reason,
        )

    /** 落位中间产物：已排框 + 脚注降级清单；不对外暴露。 */
    private data class Placement(
        val placed: List<PlacedNote>,
        val demoted: List<FootnoteEntry>,
    )

    /** 折行估计中间产物：容量与截断标记；不对外暴露。 */
    private data class WrapInfo(
        val charsPerLine: Int,
        val neededLines: Int,
        val capacityLines: Int,
        val lines: Int,
        val truncated: Boolean,
        val boxHeight: Float,
    )
}

/** 批注所在页边方位：右栏 / 左栏 / 竖排下方地脚带。 */
enum class MarginColumn {
    /** 右栏：横排默认优先落位，框在版心右侧。 */
    RIGHT,

    /** 左栏：右栏不足时转入，框在版心左侧（x 为负）。 */
    LEFT,

    /** 下方地脚带：竖排模式页边改在正文下方，框全宽纵向排列。 */
    BOTTOM,
}

/**
 * 待排批注输入（不可变纯数据）。
 *
 * @param noteId 批注标识（回源用，禁空白）
 * @param anchorLine 锚定正文行（0 起始，与 W63 锚点区间同系）
 * @param anchorX 锚定字行内水平偏移（格，版心左缘起算，引线起点）
 * @param text 批注正文；空白走数据不足分支
 */
data class MarginNoteInput(
    val noteId: String,
    val anchorLine: Int,
    val anchorX: Float,
    val text: String,
)

/**
 * 版式规格输入（不可变纯数据；W72 留白口径经上层折算后传入，本件不重算装裱比例）。
 *
 * @param bodyLineCount 正文总行数（锚行越界闸，须 ≥ 1）
 * @param bodyWidthCells 版心宽（格，引线起点 x 与竖排框宽按它取）
 * @param bodyHeightCells 版心高（格，横排栏内高度闸按它取）
 * @param rightMarginWidth 右栏可用宽（格，≤ 0 该侧不可用）
 * @param leftMarginWidth 左栏可用宽（格，≤ 0 该侧不可用）
 * @param bottomBandHeight 竖排地脚带可用高（格，横排不用）
 * @param lineHeightCells 标称行高（格，与 W72 行高口径同系）
 * @param charCellWidth 一字身宽（格，折行每行字数按它估计）
 * @param verticalGapCells 相邻批注垂直避让间距（格，须 ≥ 0）
 * @param maxNotes 页边批注条数上限；超出部分压缩进脚注清单
 * @param vertical 竖排模式：`true` 时页边改在下方地脚带，左右栏不参与落位
 */
data class MarginNoteSpec(
    val bodyLineCount: Int,
    val bodyWidthCells: Float,
    val bodyHeightCells: Float,
    val rightMarginWidth: Float,
    val leftMarginWidth: Float,
    val bottomBandHeight: Float,
    val lineHeightCells: Float,
    val charCellWidth: Float,
    val verticalGapCells: Float,
    val maxNotes: Int,
    val vertical: Boolean,
)

/**
 * 引线折线三点（格坐标，不可变）：起点贴版心 / 锚字，肘点折向框边，终点贴批注框边。
 */
data class GuidePolyline(
    val start: GuidePoint,
    val elbow: GuidePoint,
    val end: GuidePoint,
)

/** 引线折点坐标（格）；x 向右、y 向下，左栏 x 可为负。 */
data class GuidePoint(
    val x: Float,
    val y: Float,
)

/**
 * 已落位批注（不可变纯几何；原文不丢，截断只标不改字）。
 *
 * @param noteId 批注标识（回源 W63 锚点记录）
 * @param anchorLine 锚定正文行（0 起始）
 * @param anchorX 锚定字行内偏移（格）
 * @param box 批注框矩形（格坐标）
 * @param column 落位方位：右栏 / 左栏 / 地脚带
 * @param linesEstimate 折行后实际占用行数（超容量时为可容行数）
 * @param charsPerLine 每行可容字数（按框宽 / 字身宽估计）
 * @param truncated 批注过长被可容行数截断；省略号随框交渲染层
 * @param ellipsis 截断标省略：与 [truncated] 同态，省略号绘制归视觉层
 * @param guide 从锚定字到框边的折线三点
 */
data class PlacedNote(
    val noteId: String,
    val anchorLine: Int,
    val anchorX: Float,
    val box: RectCells,
    val column: MarginColumn,
    val linesEstimate: Int,
    val charsPerLine: Int,
    val truncated: Boolean,
    val ellipsis: Boolean,
    val guide: GuidePolyline,
)

/**
 * 脚注条目（不可变纯数据；页边放不下或被上限压缩的批注原样保留，交上层排页末脚注）。
 *
 * @param noteId 批注标识
 * @param anchorLine 锚定正文行（0 起始，脚注回链用）
 * @param anchorX 锚定字行内偏移（格）
 * @param text 批注原文（未截断、未改写）
 * @param reason 降级 / 压缩原因（中文短句，可直接展示）
 */
data class FootnoteEntry(
    val noteId: String,
    val anchorLine: Int,
    val anchorX: Float,
    val text: String,
    val reason: String,
)

/**
 * 页边版式封闭结果：已落位 / 超上限压缩 / 转脚注 / 数据不足 四态互斥，禁 `null`。
 * 实际绘制、引线手势与批注拖拽归接线层另单。
 */
sealed class MarginNoteResult {

    /** 全部批注落进页边：框几何、折行估计与引线均已出齐。 */
    data class Placed(
        val notes: List<PlacedNote>,
        val guides: List<GuidePolyline>,
    ) : MarginNoteResult()

    /** 条数超上限压缩：上限内照常落位，超出部分与放不下的收进压缩清单。 */
    data class Stacked(
        val notes: List<PlacedNote>,
        val compressed: List<FootnoteEntry>,
        val reason: String,
    ) : MarginNoteResult()

    /** 页边两侧 / 地脚带均容不下：批注转页末脚注，不在页边排框。 */
    data class Footnoted(
        val notes: List<FootnoteEntry>,
        val reason: String,
    ) : MarginNoteResult()

    /** 数据不足 / 输入非法：批注为空、页边宽 ≤0、锚行越界、间距为负、尺度或上限非法；禁猜默认位置兜底。 */
    data class InsufficientData(val reason: String) : MarginNoteResult()
}
