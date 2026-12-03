package io.legado.app.core.compute

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 印章与封泥版式决策内核（纯 JVM，零平台依赖，只出字位 / 字径 / 墨量与压印参数，不做绘制）。
 *
 * 分工口径（与既有版式件各管一层，避免重叠）：[BookPlateLayout]（W68 书封题签）管书名
 * 题签框、作者 / 卷次小字行位与书脊脊签，本件不管书名版式；本件只管印章自身——印文二 / 三 /
 * 四字在正方形 / 圆形章面内的字格落位、字径档位、朱文 / 白文墨量占比、压印偏移与做旧残缺度
 * 参数、骑缝章跨页对称落位，以及与题签书名主体的避让锚定。[SilkTextureContract]（W45 绢帛
 * 底纹）管底纹平铺参数，本件不推演织物噪点；印章朱色取色、印面位图、字体字形与实际 Canvas
 * 绘制归后置皮肤层 / 渲染层另单，core 零 `android.*` / `io.legado.app.ui.*` import。
 *
 * 单位口径同 W68：栅格格，一字身 = 1 格；普通章原点为章面左上角，x 向右、y 向下，0 起始；
 * 骑缝章使用跨页坐标系，书沟为左右页对称轴。决策数据不可变；无法合法落位的输入走 sealed
 * 显式分支，禁 `null` 兜底、禁静默降级、禁空白态。阈值 / 系数集中在本对象常量区。
 */
object SealStampLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 章面内边距（相对边长比例）：字面块与章沿留透气余白，不贴边排字。 */
    const val FACE_PADDING_RATIO: Float = 0.10f

    /** 字身占字格比例：单字外接正方形与字格边长之比，余气口给笔画留呼吸。 */
    const val GLYPH_BODY_RATIO: Float = 0.82f

    /** 二字横排两格之间的气口（相对章面宽比例）。 */
    const val TWO_COLUMN_GUTTER_RATIO: Float = 0.12f

    /** 田字 / 回文 2×2 网格列间距与行间距（相对章面边长比例）。 */
    const val GRID_GUTTER_RATIO: Float = 0.10f

    /** 圆形章面内切正方形边长相对直径比例：1/√2，圆内排字按此内接方预算（非字面常量故用 val）。 */
    val CIRCLE_INSCRIBED_SQUARE_RATIO: Float = 1f / sqrt(2f)

    /** 朱文（阳文 · 减字）字面沾朱系数：墨量 = 字面占比 × 该系数，地留白。 */
    const val ZHUWEN_GLYPH_INK_FACTOR: Float = 0.62f

    /** 白文（阴文 · 减底）底朱基准：章底满朱剔字后，保留底墨的基准比例。 */
    const val BAIWEN_GROUND_INK_FACTOR: Float = 0.88f

    /** 白文字口剔白系数：字格范围内被剔去的底墨比例，剔白处不着朱。 */
    const val BAIWEN_CARVE_FACTOR: Float = 0.72f

    /** 做旧残缺度对墨量的侵蚀系数：残缺度每满 1 单位，留存墨量按此比例折损。 */
    const val WEAR_EROSION_FACTOR: Float = 0.55f

    /** 压印偏移预算：偏移分量不得超过章面边长 × 该比例，超出即「偏移出章面」拒入。 */
    const val OFFSET_BUDGET_RATIO: Float = 0.25f

    /** 字径档位微缩下限比例：低于此值判字径越下限，Clamped 而非继续缩号。 */
    const val MIN_GLYPH_RATIO: Float = 0.8f

    /** 残缺度合法区间下界：0 = 印面完好无残损。 */
    const val MIN_WEAR: Float = 0f

    /** 残缺度合法区间上界：1 = 重度残损，再高即不可辨字。 */
    const val MAX_WEAR: Float = 1f

    /** 墨量占比合法区间下界：章面不着朱。 */
    const val MIN_INK_RATIO: Float = 0f

    /** 墨量占比合法区间上界：章面满朱。 */
    const val MAX_INK_RATIO: Float = 1f

    /** 章面与书名主体的最小清退间隙（格）：章不得压字，对齐 W68 清退口径。 */
    const val TITLE_SEAL_CLEARANCE_CELLS: Float = 0.5f

    /** 骑缝章内缘到书沟的间隙（相对章面边长比例）：两半章不贴沟，留装订余白。 */
    const val FOLIO_GUTTER_GAP_RATIO: Float = 0.12f

    /** 做旧崩边数量上限（枚）：残缺度满档时沿章沿分布的崩边参数个数。 */
    const val MAX_EDGE_CHIPS: Int = 4

    /**
     * 对一方印章出版式决策：字位 / 字径 / 墨量 / 压印与做旧参数 / 骑缝对称 / 题签避让。
     * 校验顺序（任一不合法直接返回对应边界态，不进入几何推演）：印文空 → 字数不在 2–4 →
     * 章面边长 ≤ 0 或非有限 → 压印偏移超出章面 → 显式墨量比非法 → 骑缝跨页尺度非法 →
     * 残缺度越界夹取；合法输入再排字格、算墨量、做避让与骑缝装配。
     */
    fun plan(input: SealStampInput): SealStampLayoutResult {
        val text = input.text.trim()

        // ① 印文空：无字面可排，不产出空章兜底。
        if (text.isEmpty()) {
            return SealStampLayoutResult.InsufficientData(
                SealStampInsufficientReason.SEAL_TEXT_EMPTY,
                "印章印文为空：章面无字面，须上层回传有效印文或去掉印章层",
            )
        }

        // ② 字数不在 2–4：本内核只排二字横排 / 三字回文 / 四字田字三式，不猜其他排法。
        val charCount = text.length
        if (charCount !in 2..4) {
            return SealStampLayoutResult.InsufficientData(
                SealStampInsufficientReason.CHAR_COUNT_OUT_OF_RANGE,
                "印文 ${charCount} 字不在 2–4 字区间，本内核只支持二字 / 三字 / 四字章式，须上层换式或减字",
            )
        }

        // ③ 章面边长 ≤ 0 或非有限：无合法尺度可落格，不按 0 边长兜底。
        val edge = input.edgeCells
        if (!edge.isFinite() || edge <= 0f) {
            return SealStampLayoutResult.InsufficientData(
                SealStampInsufficientReason.FACE_NON_POSITIVE,
                "章面边长非法：$edge 格（方形为边长、圆形为直径，必须 > 0 且有限）",
            )
        }

        // ④ 压印偏移超出章面：偏移分量越过预算即章面会被推离自身承载区，拒入而非夹取。
        val offset = input.offset ?: ImpressionOffsetCells(0f, 0f)
        val offsetBudget = edge * OFFSET_BUDGET_RATIO
        if (!offset.dxCells.isFinite() || !offset.dyCells.isFinite() ||
            abs(offset.dxCells) > offsetBudget || abs(offset.dyCells) > offsetBudget
        ) {
            return SealStampLayoutResult.InsufficientData(
                SealStampInsufficientReason.IMPRESSION_OFFSET_OUT_OF_FACE,
                "压印偏移超出章面：dx ${offset.dxCells} 格、dy ${offset.dyCells} 格，" +
                    "预算 ±${"%.2f".format(offsetBudget)} 格（边长 $edge 格 × $OFFSET_BUDGET_RATIO）",
            )
        }

        // ⑤ 朱白比（显式墨量覆盖）非法：非 [0,1] 或非有限，不就近截断，交上层回补。
        val inkOverride = input.inkRatioOverride
        if (inkOverride != null &&
            (!inkOverride.isFinite() || inkOverride < MIN_INK_RATIO || inkOverride > MAX_INK_RATIO)
        ) {
            return SealStampLayoutResult.InsufficientData(
                SealStampInsufficientReason.INK_RATIO_INVALID,
                "显式墨量占比非法：$inkOverride（须在 [$MIN_INK_RATIO, $MAX_INK_RATIO] 闭区间内）",
            )
        }

        // ⑥ 骑缝跨页尺度非法：书沟 / 跨页宽 / 纵位非有限或越界，对称落位无从推演。
        val folioInput = input.folio
        if (folioInput != null) {
            val spread = folioInput.spreadWidthCells
            val gutter = folioInput.gutterXCells
            if (!spread.isFinite() || spread <= 0f || !gutter.isFinite() ||
                gutter < 0f || gutter > spread || !folioInput.yCells.isFinite() || folioInput.yCells < 0f
            ) {
                return SealStampLayoutResult.InsufficientData(
                    SealStampInsufficientReason.FOLIO_SPREAD_INVALID,
                    "骑缝跨页尺度非法：跨页宽 $spread 格、书沟 $gutter 格、纵位 ${folioInput.yCells} 格" +
                        "（跨页宽须 > 0，书沟须落在 [0, 跨页宽]，纵位须 ≥ 0）",
                )
            }
        }

        // ⑦ 残缺度：非有限按数据不足；越 [0,1] 夹取到端点并显式标 Clamped。
        val clampedReasons = mutableListOf<SealStampClampReason>()
        val wear = when {
            !input.wearLevel.isFinite() ->
                return SealStampLayoutResult.InsufficientData(
                    SealStampInsufficientReason.WEAR_NON_FINITE,
                    "残缺度含非有限值（NaN / ±Infinity），无法推演做旧参数",
                )
            input.wearLevel < MIN_WEAR || input.wearLevel > MAX_WEAR -> {
                clampedReasons += SealStampClampReason.WEAR_LEVEL_CLAMPED
                input.wearLevel.coerceIn(MIN_WEAR, MAX_WEAR)
            }
            else -> input.wearLevel
        }

        val pattern = patternFor(charCount)

        // ⑧ 避让锚定：无书名主体时章面落局部原点；有主体时四周选角，全冲突上交 Clamped。
        val titleBlock = input.titleBlock
        val anchor = if (titleBlock == null) {
            AnchorPlacement(RectCells(0f, 0f, edge, edge), 0f)
        } else {
            placeClearOfTitle(edge, titleBlock)
                ?: return SealStampLayoutResult.Clamped(
                    stamp = null,
                    reason = SealStampClampReason.TITLE_BLOCK_CONFLICT,
                    detail = "印章四角候选位均与书名主体相交或清退不足 $TITLE_SEAL_CLEARANCE_CELLS 格，" +
                        "本件不挪书名、不删字，冲突上交上层回排",
                )
        }

        // ⑨ 字格落位：方形按内边距方盒，圆形按内切正方形居中预算。
        val innerBox = innerBox(anchor.rect, input.face, edge)
        val glyphs = layoutGlyphs(text, pattern, innerBox)
        val body = glyphs.first().glyphBodyCells
        val glyphRatio = glyphRatio(pattern, innerBox, body)
        if (glyphRatio < MIN_GLYPH_RATIO) {
            return SealStampLayoutResult.Clamped(
                stamp = null,
                reason = SealStampClampReason.GLYPH_FLOOR_VIOLATION,
                detail = "字径档位 ${"%.2f".format(glyphRatio)} 低于下限 $MIN_GLYPH_RATIO，" +
                    "缩号已到边界仍排不下，须上层放宽章面或减字",
            )
        }

        // ⑩ 墨量占比：朱文算字面、白文算底地；做旧侵蚀留存墨量；越 [0,1] 夹取并标记。
        var inkRatio = computeInkRatio(input.script, charCount, body, edge, input.face, wear)
        if (inkRatio < MIN_INK_RATIO || inkRatio > MAX_INK_RATIO) {
            clampedReasons += SealStampClampReason.INK_RATIO_CLAMPED
            inkRatio = inkRatio.coerceIn(MIN_INK_RATIO, MAX_INK_RATIO)
        }
        val finalInkRatio = inkOverride ?: inkRatio

        // ⑪ 骑缝对称装配：左右两半以书沟为轴镜像，间隙两侧相等；骑缝章面矩形以书沟位为准。
        val folio = folioInput?.let { buildFolio(it, edge) }
        val faceRect = folio?.rect ?: anchor.rect

        val stamp = SealStampLayoutSnapshot(
            text = text,
            pattern = pattern,
            face = input.face,
            script = input.script,
            faceRect = faceRect,
            glyphs = glyphs,
            glyphRatio = glyphRatio,
            inkRatio = finalInkRatio,
            wearLevel = wear,
            offset = offset,
            folio = folio,
            titleClearanceCells = anchor.clearance,
            edgeChips = (wear * MAX_EDGE_CHIPS).roundToInt(),
        )

        // ⑫ 出口分流：有夹取项标 Clamped；圆形章面按内切方排字标 Approximated；余者 Laid。
        if (clampedReasons.isNotEmpty()) {
            return SealStampLayoutResult.Clamped(stamp, clampedReasons.first(), clampedReasons.joinDetail())
        }
        if (input.face == SealFaceShape.CIRCLE) {
            return SealStampLayoutResult.Approximated(
                stamp,
                ApproxReason.CIRCLE_INSCRIBED_SQUARE,
                "圆形章面按内切正方形（边长 = 直径 × ${"%.3f".format(CIRCLE_INSCRIBED_SQUARE_RATIO)}）预算字格，" +
                    "圆边局部余量未纳入字位推演",
            )
        }
        return SealStampLayoutResult.Laid(stamp, glyphRatio)
    }

    // ---- 内部实现 ----

    /** 避让落位快照：章面矩形与实际清退间隙。 */
    private data class AnchorPlacement(val rect: RectCells, val clearance: Float)

    /** 按字数取章式：二字横排、三字回文、四字田字；字数分支已在入口拒入，这里必然命中。 */
    private fun patternFor(charCount: Int): SealPattern = when (charCount) {
        2 -> SealPattern.TWO_HORIZONTAL
        3 -> SealPattern.THREE_PALINDROME
        else -> SealPattern.FOUR_FIELD
    }

    /** 章面内排版心：方形扣内边距；圆形取居中内切正方形，随章面矩形定位。 */
    private fun innerBox(faceRect: RectCells, face: SealFaceShape, edge: Float): RectCells {
        if (face == SealFaceShape.CIRCLE) {
            val q = edge * CIRCLE_INSCRIBED_SQUARE_RATIO
            return RectCells(faceRect.xCells + (edge - q) / 2f, faceRect.yCells + (edge - q) / 2f, q, q)
        }
        val pad = edge * FACE_PADDING_RATIO
        return RectCells(faceRect.xCells + pad, faceRect.yCells + pad, edge - 2f * pad, edge - 2f * pad)
    }

    /**
     * 按章式排字格。阅读序：二字横排右先于左；三字回文 右上 → 右下 → 左下；
     * 四字田字 右上 → 右下 → 左上 → 左下。字身在格内居中，字身边长 = 格短边 × 填充比例。
     */
    private fun layoutGlyphs(text: String, pattern: SealPattern, box: RectCells): List<SealGlyphSlot> {
        val slots: List<Pair<Int, RectCells>> = when (pattern) {
            SealPattern.TWO_HORIZONTAL -> {
                val gutter = box.widthCells * TWO_COLUMN_GUTTER_RATIO
                val slotW = (box.widthCells - gutter) / 2f
                val right = RectCells(box.xCells + slotW + gutter, box.yCells, slotW, box.heightCells)
                val left = RectCells(box.xCells, box.yCells, slotW, box.heightCells)
                listOf(0 to right, 1 to left)
            }
            SealPattern.THREE_PALINDROME -> gridSlots(box, listOf(0 to 0, 1 to 1, 2 to 3))
            SealPattern.FOUR_FIELD -> gridSlots(box, listOf(0 to 0, 1 to 1, 2 to 2, 3 to 3))
        }
        return slots.mapIndexed { order, (_, slot) ->
            val body = minOf(slot.widthCells, slot.heightCells) * GLYPH_BODY_RATIO
            val gx = slot.xCells + (slot.widthCells - body) / 2f
            val gy = slot.yCells + (slot.heightCells - body) / 2f
            SealGlyphSlot(text[order], order, RectCells(gx, gy, body, body), body)
        }
    }

    /**
     * 2×2 网格格位表：回文序编号 0 右上、1 右下、2 左上、3 左下。
     * @param occupied 字序 → 网格编号映射；三字章左上空位不排字。
     */
    private fun gridSlots(box: RectCells, occupied: List<Pair<Int, Int>>): List<Pair<Int, RectCells>> {
        val gutterW = box.widthCells * GRID_GUTTER_RATIO
        val gutterH = box.heightCells * GRID_GUTTER_RATIO
        val slotW = (box.widthCells - gutterW) / 2f
        val slotH = (box.heightCells - gutterH) / 2f
        val cells = mapOf(
            0 to RectCells(box.xCells + slotW + gutterW, box.yCells, slotW, slotH),
            1 to RectCells(box.xCells + slotW + gutterW, box.yCells + slotH + gutterH, slotW, slotH),
            2 to RectCells(box.xCells, box.yCells, slotW, slotH),
            3 to RectCells(box.xCells, box.yCells + slotH + gutterH, slotW, slotH),
        )
        return occupied.map { (order, cell) -> order to cells.getValue(cell) }
    }

    /** 字径档位：字身相对单格短边之比，封顶 1f；格内填充比例固定，常规章档位即字身填充率。 */
    private fun glyphRatio(pattern: SealPattern, box: RectCells, body: Float): Float {
        val slotShort = when (pattern) {
            SealPattern.TWO_HORIZONTAL -> {
                val gutter = box.widthCells * TWO_COLUMN_GUTTER_RATIO
                minOf((box.widthCells - gutter) / 2f, box.heightCells)
            }
            else -> {
                val gutterW = box.widthCells * GRID_GUTTER_RATIO
                val gutterH = box.heightCells * GRID_GUTTER_RATIO
                minOf((box.widthCells - gutterW) / 2f, (box.heightCells - gutterH) / 2f)
            }
        }
        return if (slotShort > 0f) (body / slotShort).coerceAtMost(1f) else 0f
    }

    /**
     * 墨量占比推演：朱文（减字）墨只沾字面，占比 = 字面覆盖率 × 字面系数 × 留存率；
     * 白文（减底）墨满章底剔字口，占比 = (1 − 字面剔白) × 底朱系数 × 留存率。
     * 留存率 = 1 − 残缺度 × 侵蚀系数，做旧越重着朱越少；圆形章面面积按 π/4·直径² 计。
     */
    private fun computeInkRatio(
        script: SealScript,
        charCount: Int,
        body: Float,
        edge: Float,
        face: SealFaceShape,
        wear: Float,
    ): Float {
        val faceArea = if (face == SealFaceShape.CIRCLE) (PI / 4.0 * edge * edge).toFloat() else edge * edge
        val glyphArea = charCount * body * body
        val coverage = if (faceArea > 0f) glyphArea / faceArea else 0f
        val retained = (1f - wear * WEAR_EROSION_FACTOR).coerceIn(0f, 1f)
        return when (script) {
            SealScript.ZHUWEN -> coverage * ZHUWEN_GLYPH_INK_FACTOR * retained
            SealScript.BAIWEN ->
                (1f - coverage * BAIWEN_CARVE_FACTOR) * BAIWEN_GROUND_INK_FACTOR * retained
        }
    }

    /**
     * 题签避让选角：书名主体四周四个候选位依次试排，取首个不相交且清退达标的角；
     * 候选序 右下 → 左下 → 右上 → 左上（落款章惯例先落书名右下）。全冲突返回 null，
     * 由上层 Clamped 上交，本件不挪书名主体。
     */
    private fun placeClearOfTitle(edge: Float, title: RectCells): AnchorPlacement? {
        val clearance = TITLE_SEAL_CLEARANCE_CELLS
        val candidates = listOf(
            RectCells(title.xCells + title.widthCells + clearance, title.yCells + title.heightCells - edge, edge, edge),
            RectCells(title.xCells - edge - clearance, title.yCells + title.heightCells - edge, edge, edge),
            RectCells(title.xCells + title.widthCells + clearance, title.yCells, edge, edge),
            RectCells(title.xCells - edge - clearance, title.yCells, edge, edge),
        )
        for (rect in candidates) {
            if (!title.intersects(rect) && title.clearanceTo(rect) >= clearance) {
                return AnchorPlacement(rect, title.clearanceTo(rect))
            }
        }
        return null
    }

    /** 骑缝章跨页对称装配：左页章贴右缘、右页章贴左缘，两半以书沟为轴镜像；镜像矩形由本件算出。 */
    private fun buildFolio(folio: FolioSealInput, edge: Float): FolioSealPlacement {
        val gap = edge * FOLIO_GUTTER_GAP_RATIO
        val gutter = folio.gutterXCells
        val onLeft = folio.side == FolioSide.LEFT_PAGE
        val local = if (onLeft) RectCells(gutter - gap - edge, folio.yCells, edge, edge)
        else RectCells(gutter + gap, folio.yCells, edge, edge)
        val mirror = if (onLeft) RectCells(gutter + gap, folio.yCells, edge, edge)
        else RectCells(gutter - gap - edge, folio.yCells, edge, edge)
        return FolioSealPlacement(folio.side, local, mirror, gap)
    }

    /** 夹取原因明细串接：多个夹取项只取首因入枚举，明细全量写入 detail。 */
    private fun List<SealStampClampReason>.joinDetail(): String = joinToString("；") { reason ->
        when (reason) {
            SealStampClampReason.WEAR_LEVEL_CLAMPED -> "残缺度越界已夹取到 [$MIN_WEAR, $MAX_WEAR]"
            SealStampClampReason.INK_RATIO_CLAMPED -> "墨量占比越界已夹取到 [$MIN_INK_RATIO, $MAX_INK_RATIO]"
            SealStampClampReason.TITLE_BLOCK_CONFLICT -> "与书名主体冲突，章位上交上层回排"
            SealStampClampReason.GLYPH_FLOOR_VIOLATION -> "字径档位低于下限 $MIN_GLYPH_RATIO"
        }
    }
}

/** 印文章式：二字横排 / 三字回文 / 四字田字；由字数在入口推演，不在输入侧手选。 */
enum class SealPattern {
    /** 二字横排：两格并排，阅读序右先于左。 */ TWO_HORIZONTAL,

    /** 三字回文：右上 → 右下 → 左下，左上留空。 */ THREE_PALINDROME,

    /** 四字田字：2×2 田字格，右上 → 右下 → 左上 → 左下。 */ FOUR_FIELD,
}

/** 章面外形：内接正方形 / 圆形；圆形直径即输入边长。 */
enum class SealFaceShape {
    /** 正方形章面。 */ SQUARE,

    /** 圆形章面，字格按内切正方形预算。 */ CIRCLE,
}

/** 朱白文两式：朱文减字（阳文）字面沾朱，白文减底（阴文）底地满朱剔字。 */
enum class SealScript {
    /** 朱文（阳文 · 减字）：文字着朱、地留白。 */ ZHUWEN,

    /** 白文（阴文 · 减底）：底地着朱、字口剔白。 */ BAIWEN,
}

/** 骑缝章所在页：左页右缘 / 右页左缘，两半以书沟镜像对称。 */
enum class FolioSide {
    /** 左页：章面贴左页右缘，邻书沟左侧。 */ LEFT_PAGE,

    /** 右页：章面贴右页左缘，邻书沟右侧。 */ RIGHT_PAGE,
}

/**
 * 压印偏移（格，章面局部坐标，不可变纯数据）。
 * @param dxCells 横向错位（格）；正向右、负向左，绝对值不得超章面边长 × [SealStampLayout.OFFSET_BUDGET_RATIO]。
 * @param dyCells 纵向错位（格）；正向下、负向上，预算同横向。
 */
data class ImpressionOffsetCells(
    val dxCells: Float,
    val dyCells: Float,
)

/**
 * 骑缝章跨页落位输入（不可变纯数据）。
 * @param side 本半章所在页（左页右缘 / 右页左缘）。
 * @param gutterXCells 书沟 x 坐标（跨页坐标系，格），左右两半的镜像轴。
 * @param spreadWidthCells 跨页总宽（格），用于校验章位不出跨页边界。
 * @param yCells 章面顶边纵位（格，跨页坐标系）；两半纵向同高。
 */
data class FolioSealInput(
    val side: FolioSide,
    val gutterXCells: Float,
    val spreadWidthCells: Float,
    val yCells: Float,
)

/**
 * 印章版式输入（不可变纯数据）。
 * @param text 印文；空串 / 纯空白走 [SealStampInsufficientReason.SEAL_TEXT_EMPTY]，字数须 2–4。
 * @param face 章面外形（方 / 圆）。
 * @param script 朱白文两式，决定墨量按字面还是底地推演。
 * @param edgeCells 章面边长（格）：方形为边长、圆形为直径，必须 > 0。
 * @param offset 压印偏移；`null` 记无偏移（dx=dy=0）。
 * @param wearLevel 残缺度（做旧）[0,1]；越界夹取到端点并标 Clamped。
 * @param folio 骑缝章落位；`null` 表示普通单页章。
 * @param titleBlock 书名主体矩形（避让锚定用）；`null` 表示无避让对象。
 * @param inkRatioOverride 显式墨量占比覆盖；`null` 按朱白文规则推演；非 [0,1] 走非法分支。
 */
data class SealStampInput(
    val text: String,
    val face: SealFaceShape,
    val script: SealScript,
    val edgeCells: Float,
    val offset: ImpressionOffsetCells? = null,
    val wearLevel: Float = 0.2f,
    val folio: FolioSealInput? = null,
    val titleBlock: RectCells? = null,
    val inkRatioOverride: Float? = null,
)

/**
 * 单字字位快照（不可变）。
 * @param char 印文该位字符。
 * @param index 阅读序字位（0 起；二字右先、三字 / 四字回文序见 [SealPattern]）。
 * @param rect 字身外接正方形矩形（章面局部坐标）。
 * @param glyphBodyCells 字身边长（格，已按章面档位缩号）。
 */
data class SealGlyphSlot(
    val char: Char,
    val index: Int,
    val rect: RectCells,
    val glyphBodyCells: Float,
)

/**
 * 骑缝章对称两半落位快照（不可变；渲染层按跨页坐标系直接摆放）。
 * @param side 本半章所在页。
 * @param rect 本页章面矩形（跨页坐标系）。
 * @param mirrorRect 对页镜像矩形；与 [rect] 以书沟为轴对称。
 * @param gutterGapCells 章面内缘到书沟的间隙（格），左右两侧相等。
 */
data class FolioSealPlacement(
    val side: FolioSide,
    val rect: RectCells,
    val mirrorRect: RectCells,
    val gutterGapCells: Float,
)

/**
 * 印章版式快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。
 * @param text 印文原文（已 trim）。
 * @param pattern 章式（二字横排 / 三字回文 / 四字田字）。
 * @param face 章面外形。
 * @param script 朱白文两式。
 * @param faceRect 章面矩形；普通章为局部坐标，骑缝章为跨页坐标。
 * @param glyphs 字位列表，按阅读序排列。
 * @param glyphRatio 字径档位（常规 = 1f，<1f 为等比微缩）。
 * @param inkRatio 墨量占比 [0,1]：着朱面积 / 章面面积。
 * @param wearLevel 残缺度（做旧）参数 [0,1]：0 完好，1 重度残损。
 * @param offset 压印偏移；无偏移记 dx=dy=0。
 * @param folio 骑缝章落位；普通章为 `null`。
 * @param titleClearanceCells 与书名主体的最小清退间隙（格）；无避让对象记 0。
 * @param edgeChips 做旧崩边参数个数（枚），由残缺度确定性折算，不含位图素材。
 */
data class SealStampLayoutSnapshot(
    val text: String,
    val pattern: SealPattern,
    val face: SealFaceShape,
    val script: SealScript,
    val faceRect: RectCells,
    val glyphs: List<SealGlyphSlot>,
    val glyphRatio: Float,
    val inkRatio: Float,
    val wearLevel: Float,
    val offset: ImpressionOffsetCells,
    val folio: FolioSealPlacement?,
    val titleClearanceCells: Float,
    val edgeChips: Int,
)

/**
 * 印章版式决策（sealed 四态；每个分支携带版式快照或非空原因）。
 * 墨色、朱色取值、字体字形、印面位图与实际 Canvas 绘制归后置皮肤层 / 渲染层，不在本件。
 */
sealed class SealStampLayoutResult {

    /** 正常安放：字格容入章面，[scale] 为字径档位（1f = 未缩）。 */
    data class Laid(val stamp: SealStampLayoutSnapshot, val scale: Float) : SealStampLayoutResult()

    /** 规则内几何近似：圆形章面按内切正方形排字等；[reason] 写明近似口径，渲染层不得把近似当作精确满圆。 */
    data class Approximated(
        val stamp: SealStampLayoutSnapshot,
        val reason: ApproxReason,
        val detail: String = "",
    ) : SealStampLayoutResult()

    /** 规则内压到边界：残缺度 / 墨量越端点被夹取、字径越下限、书名主体冲突；[stamp] 可为空。 */
    data class Clamped(
        val stamp: SealStampLayoutSnapshot?,
        val reason: SealStampClampReason,
        val detail: String = "",
    ) : SealStampLayoutResult()

    /** 数据不足 / 输入非法：印文空、字数越界、章面非法、偏移出章面、墨比非法等；[detail] 非空说明回补要求。 */
    data class InsufficientData(val reason: SealStampInsufficientReason, val detail: String) : SealStampLayoutResult()
}

/** 近似原因枚举；每条对应一条独立推演分支。 */
enum class ApproxReason {
    /** 圆形章面按内切正方形预算字格，圆边余量未纳入字位推演。 */ CIRCLE_INSCRIBED_SQUARE,
}

/** 压边界原因枚举；每条对应一条独立推演分支。 */
enum class SealStampClampReason {
    /** 残缺度越 [0,1] 被夹取到端点。 */ WEAR_LEVEL_CLAMPED,

    /** 推演墨量占比越 [0,1] 被夹取到端点。 */ INK_RATIO_CLAMPED,

    /** 印章四角候选位均与书名主体冲突，章位上交上层回排，本件不挪书名。 */ TITLE_BLOCK_CONFLICT,

    /** 字径档位低于 [SealStampLayout.MIN_GLYPH_RATIO] 下限，缩号已到边界仍排不下。 */ GLYPH_FLOOR_VIOLATION,
}

/** 数据不足 / 拒入原因枚举；与压边界区分：输入合法但信息量 / 尺度撑不起版式。 */
enum class SealStampInsufficientReason {
    /** 印文空串 / 纯空白。 */ SEAL_TEXT_EMPTY,

    /** 印文字数不在 2–4 区间，本内核无对应章式。 */ CHAR_COUNT_OUT_OF_RANGE,

    /** 章面边长 ≤ 0 或非有限（NaN / ±Infinity）。 */ FACE_NON_POSITIVE,

    /** 压印偏移分量超出章面偏移预算。 */ IMPRESSION_OFFSET_OUT_OF_FACE,

    /** 显式墨量占比不在 [0,1] 闭区间或非有限。 */ INK_RATIO_INVALID,

    /** 骑缝跨页尺度非法：跨页宽 ≤ 0、书沟越界或纵位非法。 */ FOLIO_SPREAD_INVALID,

    /** 残缺度含非有限值（NaN / ±Infinity），无法推演做旧参数。 */ WEAR_NON_FINITE,
}
