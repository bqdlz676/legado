package io.legado.app.core.compute

/**
 * 卷末落款与钤印序列编排内核（纯 JVM，零平台依赖，只出落位 / 字号档位 / 印章位序与避让间隙，
 * 不做绘制）。分工口径：[SealStampLayout]（W71）管单方印章自身章面内字格 / 字径 / 墨量 / 做旧，
 * 本件不管章面内排字，只管落款块与多方印章的**序列编排**：名章在下、闲章在上 / 侧，最多三枚，
 * 互不重叠且不压落款字；[BookPlateLayout]（W68）是**封面**题签版式，本件管**卷末内页**正文结束
 * 后的「跋」区（时间落款 + 署名落款两行）及其钤印序列，不碰书名题签。墨色 / 朱色 / 字形 / 位图与
 * Canvas 绘制归后置皮肤层另单，core 零 `android.*` / `io.legado.app.ui.*` import。
 *
 * 单位口径同 W68 / W71：栅格格，一字身 = 1 格；原点为版心左上角，x 向右、y 向下，0 起始。
 * 决策数据不可变；无法合法落位走 sealed 显式分支，禁 `null` 兜底、禁静默降级、禁空白态。
 * 阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object ColophonLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 常规字身宽（格）：一字占一格，字号自适应以该基准等比缩放（同 W68 口径）。 */
    const val GLYPH_BODY_CELLS: Float = 1.0f

    /** 落款行高（格，未缩号基准）：字身一格余上下气口，对齐 W68 题名行高口径。 */
    const val LINE_HEIGHT_CELLS: Float = 1.15f

    /** 时间行与署名行之间的气口（格，未缩号基准）：两行落款不相贴，留半档呼吸。 */
    const val DATE_NAME_GAP_CELLS: Float = 0.35f

    /** 字号微缩下限比例：低于此值判字号越下限，Clamped 而非继续缩号（同 W68 / W71 口径 0.8）。 */
    const val MIN_SHRINK_RATIO: Float = 0.8f

    /** 落款印章数量上限（枚）：卷末钤印序列至多名章一枚 + 闲章两枚，超上限先于几何推演拒入。 */
    const val MAX_SEALS: Int = 3

    /** 印章与落款字（以及印章互相之间）的最小避让间隙（格）：章不得压字，对齐 W68 / W71 清退口径。 */
    const val SEAL_TEXT_CLEARANCE_CELLS: Float = 0.5f

    /** 落款块距版心底下缘的留白（格）：跋区不贴页脚，留出装订与视觉余白。 */
    const val BOTTOM_PADDING_CELLS: Float = 1.0f

    /** 正文占版心高度比阈值：正文已占版心高度 ≥ 该比值判「满页」，进入另起新页分支推演。 */
    const val BODY_FILL_RATIO: Float = 0.92f

    /** 新页落款块纵向落位下移比例：另起新页后跋块不顶版心正中，落于下半版，比值为块中心相对版心中线的下移量占版心高之比。 */
    const val FRESH_PAGE_LOWER_SHIFT_RATIO: Float = 0.12f

    /**
     * 对一卷末页出版落款式样决策：两行落款落位 / 字号档位 / 双行行距 / 钤印序列位序与避让。
     * 校验顺序：页面框非法 → 落款皆空 → 印章超三枚 → 章边非法 → 正文块非法 → 满页不许新页；
     * 合法输入再算档位、判满 / 短页落位、排两行落款并编排印章避让。
     */
    fun plan(input: ColophonLayoutInput): ColophonLayoutResult {
        val frame = input.frame

        // ① 页面框宽高 ≤ 0、边距为负或非有限：无合法尺度可落格，显式数据不足分支，不按 0 宽兜底。
        if (!frame.widthCells.isFinite() || !frame.heightCells.isFinite() ||
            !frame.marginCells.isFinite() || frame.widthCells <= 0f ||
            frame.heightCells <= 0f || frame.marginCells < 0f
        ) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.PAGE_FRAME_NON_POSITIVE,
                "页面框非法：宽 ${frame.widthCells} 格、高 ${frame.heightCells} 格、" +
                    "边距 ${frame.marginCells} 格（宽高须 > 0 且有限，边距须 ≥ 0）",
            )
        }

        val innerW = frame.widthCells - 2f * frame.marginCells
        val innerH = frame.heightCells - 2f * frame.marginCells
        // 边距扣减后内版心为零：落款无落格空间，显式分支。
        if (innerW <= 0f || innerH <= 0f) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.PAGE_FRAME_NON_POSITIVE,
                "边距扣减后内版心为零：内宽 $innerW 格、内高 $innerH 格",
            )
        }

        val date = input.dateLine.trim()
        val name = input.nameLine.trim()

        // ② 时间行与署名行皆空：跋区无文字可排，不产出空落款块兜底。
        if (date.isEmpty() && name.isEmpty()) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.COLOPHON_TEXT_EMPTY,
                "落款两行皆为空：卷末跋区无文字，须上层回传时间落款或署名落款",
            )
        }

        // ③ 印章数超上限：序列只支持至多三枚，先于几何推演拒入，不猜第四枚排法。
        if (input.seals.size > MAX_SEALS) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.TOO_MANY_SEALS,
                "钤印 ${input.seals.size} 枚超上限 $MAX_SEALS 枚，本内核只编排名章一枚 + 闲章至多两枚",
            )
        }

        // ④ 印章边长 ≤ 0 或非有限：章面无合法尺度可落位，不按 0 边长兜底。
        input.seals.forEachIndexed { index, seal ->
            if (!seal.edgeCells.isFinite() || seal.edgeCells <= 0f) {
                return ColophonLayoutResult.InsufficientData(
                    ColophonInsufficientReason.SEAL_NON_POSITIVE,
                    "第 ${index + 1} 枚印章边长非法：${seal.edgeCells} 格（须 > 0 且有限）",
                )
            }
        }

        // ⑤ 正文块坐标非有限：占用区无从推演，显式分支；null 记本页无正文（空白卷末页）。
        val body = input.bodyRect
        if (body != null && (!body.xCells.isFinite() || !body.yCells.isFinite() ||
            !body.widthCells.isFinite() || !body.heightCells.isFinite())
        ) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.BODY_BLOCK_INVALID,
                "正文块坐标含非有限值（NaN / ±Infinity），无法推演落款避让区",
            )
        }

        // 正文字数上限 ≤ 0：落款字号「不长于正文」的基准缺失，不按 0 字兜底。
        if (input.bodyMaxChars <= 0) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.BODY_BLOCK_INVALID,
                "正文单行字数上限非法：${input.bodyMaxChars}（须 ≥ 1，作为落款字号不超正文档的基准）",
            )
        }

        // ⑥ 满页判定：正文占版心高度比达阈值即视为正文已占满整页。
        val bodyFillRatio = if (body != null && innerH > 0f) body.heightCells / innerH else 0f
        val bodyFull = bodyFillRatio >= BODY_FILL_RATIO

        if (bodyFull && !input.allowNewPage) {
            return ColophonLayoutResult.InsufficientData(
                ColophonInsufficientReason.PAGE_FULL_NO_NEW_PAGE,
                "正文已占满整页（占版心 ${"%.2f".format(bodyFillRatio)}）且不允许另起新页，" +
                    "本件不挪正文、不压字，落款须上层开放新页或回排正文",
            )
        }

        // ⑦ 字号档位：横向按版心宽、纵向按正文档双约束取最小；落款行字号不长于正文档位。
        val maxLineLen = maxOf(date.length, name.length)
        val ratioByWidth = if (maxLineLen > 0) innerW / (maxLineLen * GLYPH_BODY_CELLS) else 1f
        val ratioByBody = input.bodyMaxChars.toFloat() / maxLineLen
        val ratio = minOf(1f, ratioByWidth, ratioByBody)

        // ⑧ 字号下限越界：再缩影响可读，规则内无落字解，Clamped 上交，不截字、不静默降级。
        if (ratio < MIN_SHRINK_RATIO) {
            return ColophonLayoutResult.Clamped(
                colophon = null,
                reason = ColophonClampReason.FONT_FLOOR_VIOLATION,
                detail = "落款 ${maxLineLen} 字在版心宽 / 正文档位约束下微缩比例 " +
                    "${"%.2f".format(ratio)} 低于下限 $MIN_SHRINK_RATIO，" +
                    "须上层放宽版心、增加正文档位或减字",
            )
        }

        val placement = if (bodyFull) ColophonPlacement.FRESH_PAGE else ColophonPlacement.BOTTOM_ANCHORED

        // ⑨ 两行落款几何：时间行在上、署名行在下；行高与气口随档位等比缩放。
        val lineHeight = LINE_HEIGHT_CELLS * ratio
        val gap = DATE_NAME_GAP_CELLS * ratio
        val dateRect = date.takeIf { it.isNotEmpty() }?.let {
            val w = it.length * GLYPH_BODY_CELLS * ratio
            RectCells(0f, 0f, w, lineHeight)
        }
        val nameRect = name.takeIf { it.isNotEmpty() }?.let {
            val w = it.length * GLYPH_BODY_CELLS * ratio
            RectCells(0f, 0f, w, lineHeight)
        }
        val blockW = maxOf(dateRect?.widthCells ?: 0f, nameRect?.widthCells ?: 0f)
        val blockH = lineHeight + (if (dateRect != null && nameRect != null) gap + lineHeight else 0f)

        // ⑩ 纵向落位：短页贴版心下沿（居中偏下）；满页另起新页，跋块落下半版。
        // 二阶边界：短页落款块若与正文块相交（正文虽未占满高度但下沿压到跋区），
        // 允许新页则转新页落位；不允许则不压字、不挪正文，走满页拒绝分支。
        var resolvedPlacement = placement
        var anchoredY = innerH - BOTTOM_PADDING_CELLS - blockH
        val anchoredRect = RectCells((innerW - blockW) / 2f, anchoredY, blockW, blockH)
        if (body != null && body.intersects(anchoredRect)) {
            if (!input.allowNewPage) {
                return ColophonLayoutResult.InsufficientData(
                    ColophonInsufficientReason.PAGE_FULL_NO_NEW_PAGE,
                    "落款块与正文块相交且不允许另起新页，本件不压字、不挪正文，" +
                        "须上层开放新页或回排正文",
                )
            }
            resolvedPlacement = ColophonPlacement.FRESH_PAGE
        }
        val blockY = when (resolvedPlacement) {
            ColophonPlacement.BOTTOM_ANCHORED -> anchoredY
            ColophonPlacement.FRESH_PAGE -> {
                val lowerShift = innerH * FRESH_PAGE_LOWER_SHIFT_RATIO
                (innerH - blockH) / 2f + lowerShift
            }
        }
        val blockX = (innerW - blockW) / 2f
        val blockRect = RectCells(blockX, blockY, blockW, blockH)

        // ⑪ 两行矩形在块内归位：时间行顶格，署名行隔气口接下；水平随块居中。
        var cursorY = blockY
        val dateLine = dateRect?.let { rect ->
            val x = blockX + (blockW - rect.widthCells) / 2f
            val laid = ColophonLine(date, RectCells(x, cursorY, rect.widthCells, rect.heightCells), lineHeight, 0)
            cursorY += lineHeight + gap
            laid
        }
        val nameLine = nameRect?.let { rect ->
            val x = blockX + (blockW - rect.widthCells) / 2f
            ColophonLine(name, RectCells(x, cursorY, rect.widthCells, rect.heightCells), lineHeight, 1)
        }

        val colophon = ColophonLayoutSnapshot(
            placement = resolvedPlacement,
            dateLine = dateLine,
            nameLine = nameLine,
            blockRect = blockRect,
            dateNameGapCells = if (dateLine != null && nameLine != null) gap else 0f,
            fontRatio = ratio,
        )

        // ⑫ 满页允许新页：先出 Paged 态，印章序列由新页落位后再编排（本件不在旧页压字放章）。
        if (resolvedPlacement == ColophonPlacement.FRESH_PAGE) {
            return ColophonLayoutResult.Paged(
                colophon = colophon,
                reason = PageReason.BODY_FULL_NEW_PAGE,
                detail = "正文占版心 ${"%.2f".format(bodyFillRatio)}，落款另起新页落于下半版；" +
                    "印章序列在新页版心上由编排层复用本件规则落位",
            )
        }

        // ⑬ 钤印序列编排：闲章先落（在上 / 侧），名章后落（在下）；逐枚候选位试排避让。
        val textBlocks = listOfNotNull(dateLine?.rect, nameLine?.rect)
        val orderedSeals = orderSeals(input.seals)
        val placed = ArrayList<PlacedColophonSeal>(orderedSeals.size)

        for (seal in orderedSeals) {
            val candidates = sealCandidates(seal.role, seal.edgeCells, dateLine?.rect, nameLine?.rect, innerW, innerH)
            val fit = candidates.firstOrNull { rect ->
                clearOfText(rect, textBlocks) && clearOfSeals(rect, placed)
            }
            if (fit == null) {
                // 候选位全部与字区 / 已落印章相交或清退不足：本件不挪落款字、不删章，冲突上交 Clamped。
                return ColophonLayoutResult.Clamped(
                    colophon = colophon,
                    reason = ColophonClampReason.SEAL_TEXT_CONFLICT,
                    detail = "${seal.roleLabel()}章 ${seal.edgeCells} 格候选位均与落款字区或已落印章冲突，" +
                        "清退不足 $SEAL_TEXT_CLEARANCE_CELLS 格，须上层减章、放宽版心或回排落款",
                )
            }

            placed += PlacedColophonSeal(
                role = seal.role,
                edgeCells = seal.edgeCells,
                rect = fit,
                clearanceToTextCells = minClearanceToText(fit, textBlocks),
            )
        }

        return ColophonLayoutResult.Composed(colophon, placed)
    }

    // ---- 内部实现 ----

    /** 印章排序：闲章先落（上 / 侧位），名章后落（下位）；同角色内保持输入顺序，保证确定性。 */
    private fun orderSeals(seals: List<ColophonSealInput>): List<ColophonSealInput> {
        val leisure = seals.filter { it.role == SealRole.LEISURE }
        val name = seals.filter { it.role == SealRole.NAME }
        return leisure + name
    }

    /**
     * 按角色生成候选章位矩形（候选序固定，保证同输入同落位）：
     * 名章在下——先署名行右侧、再左侧、再署名行下方右对齐；闲章在上 / 侧——先时间行上方右对齐、
     * 再右侧、再左侧；两侧档位之后补落款整块的左 / 右侧旁位（与两行字区横向清退）。
     * 候选位均须落在版心内，越界矩形不进入避让比对。
     */
    private fun sealCandidates(
        role: SealRole,
        edge: Float,
        dateRect: RectCells?,
        nameRect: RectCells?,
        innerW: Float,
        innerH: Float,
    ): List<RectCells> {
        val clearance = SEAL_TEXT_CLEARANCE_CELLS
        val main = when (role) {
            SealRole.NAME -> nameRect ?: dateRect
            SealRole.LEISURE -> dateRect ?: nameRect
        }
        if (main == null) return emptyList()

        // 落款整块包络：补侧旁位时以整块为避让对象，避免章位伸入另一行字带。
        val rects = listOfNotNull(dateRect, nameRect)
        val blockLeft = rects.minOf { it.xCells }
        val blockRight = rects.maxOf { it.xCells + it.widthCells }

        val byRole: List<RectCells> = when (role) {
            SealRole.NAME -> listOf(
                RectCells(main.xCells + main.widthCells + clearance, main.yCells, edge, edge),
                RectCells(main.xCells - clearance - edge, main.yCells, edge, edge),
                RectCells(main.xCells + main.widthCells - edge, main.yCells + main.heightCells + clearance, edge, edge),
                RectCells(blockRight + clearance, main.yCells, edge, edge),
                RectCells(blockLeft - clearance - edge, main.yCells, edge, edge),
            )
            SealRole.LEISURE -> listOf(
                RectCells(main.xCells + main.widthCells - edge, main.yCells - clearance - edge, edge, edge),
                RectCells(main.xCells + main.widthCells + clearance, main.yCells, edge, edge),
                RectCells(main.xCells - clearance - edge, main.yCells, edge, edge),
                RectCells(blockRight + clearance, main.yCells, edge, edge),
                RectCells(blockLeft - clearance - edge, main.yCells, edge, edge),
            )
        }
        return byRole.filter { it.xCells >= 0f && it.yCells >= 0f &&
            it.xCells + edge <= innerW + 1e-6f && it.yCells + edge <= innerH + 1e-6f }
    }

    /** 章位与全部落款字区避让：不相交且最小清退间隙达标。 */
    private fun clearOfText(seal: RectCells, textBlocks: List<RectCells>): Boolean =
        textBlocks.all { block ->
            !block.intersects(seal) && block.clearanceTo(seal) >= SEAL_TEXT_CLEARANCE_CELLS
        }

    /** 章位与已落印章避让：互不相交且清退间隙达标（印章之间不留压印叠章）。 */
    private fun clearOfSeals(seal: RectCells, placed: List<PlacedColophonSeal>): Boolean =
        placed.all { other ->
            !other.rect.intersects(seal) && other.rect.clearanceTo(seal) >= SEAL_TEXT_CLEARANCE_CELLS
        }

    /** 章位到字区的最小清退间隙（格）；无字区时记 0，交上层按无避让对象处理。 */
    private fun minClearanceToText(seal: RectCells, textBlocks: List<RectCells>): Float =
        if (textBlocks.isEmpty()) 0f else textBlocks.minOf { it.clearanceTo(seal) }

    /** 角色中文标签（仅用于 detail 文案，不参与几何推演）。 */
    private fun ColophonSealInput.roleLabel(): String = when (role) {
        SealRole.NAME -> "名"
        SealRole.LEISURE -> "闲"
    }
}

/** 钤印角色：名章（署名章）落于署名行下方 / 旁侧；闲章（斋馆 / 吉语章）落于时间行上方 / 侧旁。 */
enum class SealRole {
    /** 名章：紧系署名，位序在下。 */ NAME,

    /** 闲章：斋馆 / 吉语 / 引首类，位序在上或侧旁。 */ LEISURE,
}

/** 落款块落位方式：短页贴下沿居中偏下；满页另起新页落下半版。 */
enum class ColophonPlacement {
    /** 正文短：落款块留在本页版心下沿，水平居中、纵向偏下。 */ BOTTOM_ANCHORED,

    /** 正文满：落款另起新页，跋块落新页下半版。 */ FRESH_PAGE,
}

/** 页面框输入（不可变纯数据）：宽高须 > 0 且有限，边距须 ≥ 0。 */
data class ColophonPageFrame(
    val widthCells: Float,
    val heightCells: Float,
    val marginCells: Float,
)

/** 钤印输入（不可变纯数据）：角色决定候选位序；章面内排字归 W71 [SealStampLayout]。 */
data class ColophonSealInput(
    val role: SealRole,
    val edgeCells: Float,
)

/**
 * 卷末落款版式输入（不可变纯数据）。
 * [bodyRect] 为正文在本页已占块，`null` 记无正文；[bodyMaxChars] 是落款字号不长于正文的基准；
 * 两行落款空串记无该行；[seals] 至多 [ColophonLayout.MAX_SEALS] 枚。
 */
data class ColophonLayoutInput(
    val frame: ColophonPageFrame,
    val bodyRect: RectCells?,
    val bodyMaxChars: Int,
    val dateLine: String,
    val nameLine: String,
    val allowNewPage: Boolean,
    val seals: List<ColophonSealInput> = emptyList(),
)

/** 落款单行落位快照（不可变）：[order] 0 = 时间行（上），1 = 署名行（下）。 */
data class ColophonLine(
    val text: String,
    val rect: RectCells,
    val lineHeightCells: Float,
    val order: Int,
)

/** 钤印落位快照（不可变；章面内字格归 W71，渲染层按版心坐标系直接摆放）。 */
data class PlacedColophonSeal(
    val role: SealRole,
    val edgeCells: Float,
    val rect: RectCells,
    val clearanceToTextCells: Float,
)

/** 落款整块版式快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。 */
data class ColophonLayoutSnapshot(
    val placement: ColophonPlacement,
    val dateLine: ColophonLine?,
    val nameLine: ColophonLine?,
    val blockRect: RectCells,
    val dateNameGapCells: Float,
    val fontRatio: Float,
)

/**
 * 卷末落款版式决策（sealed 四态；每个分支携带版式快照或非空原因）。
 * 墨色、朱色、字体字形、印面位图与实际 Canvas 绘制归后置皮肤层 / 渲染层，不在本件。
 */
sealed class ColophonLayoutResult {

    /** 正常编排：落款块落位 + 钤印序列避让完成，[seals] 为落位印章（可空列表）。 */
    data class Composed(
        val colophon: ColophonLayoutSnapshot,
        val seals: List<PlacedColophonSeal>,
    ) : ColophonLayoutResult()

    /** 正文占满整页，落款另起新页；[reason] 写明换页口径，印章序列在新页复用规则落位。 */
    data class Paged(
        val colophon: ColophonLayoutSnapshot,
        val reason: PageReason,
        val detail: String = "",
    ) : ColophonLayoutResult()

    /** 规则内压到边界：字号越下限、印章与字区冲突无法消解；[colophon] 可为空。 */
    data class Clamped(
        val colophon: ColophonLayoutSnapshot?,
        val reason: ColophonClampReason,
        val detail: String = "",
    ) : ColophonLayoutResult()

    /** 数据不足 / 输入非法：落款空、页面框非法、印章超三枚、章边非法、满页不许新页等；[detail] 非空说明回补要求。 */
    data class InsufficientData(val reason: ColophonInsufficientReason, val detail: String) : ColophonLayoutResult()
}

/** 换页原因枚举；每条对应一条独立推演分支。 */
enum class PageReason {
    /** 正文占版心达满页阈值，落款另起新页落下半版。 */ BODY_FULL_NEW_PAGE,
}

/** 压边界原因枚举；每条对应一条独立推演分支。 */
enum class ColophonClampReason {
    /** 落款微缩比例低于 [ColophonLayout.MIN_SHRINK_RATIO] 下限，缩号已到边界仍排不下。 */
    FONT_FLOOR_VIOLATION,

    /** 印章候选位全部与落款字区 / 已落印章冲突，清退不足，本件不挪字不删章，上交上层回排。 */
    SEAL_TEXT_CONFLICT,
}

/** 数据不足 / 拒入原因枚举；与压边界区分：输入合法但信息量 / 尺度撑不起版式。 */
enum class ColophonInsufficientReason {
    /** 页面框宽高 ≤ 0、边距为负、非有限或扣减边距后内版心为零。 */ PAGE_FRAME_NON_POSITIVE,

    /** 时间行与署名行皆为空串 / 纯空白。 */ COLOPHON_TEXT_EMPTY,

    /** 钤印枚数超 [ColophonLayout.MAX_SEALS] 上限。 */ TOO_MANY_SEALS,

    /** 印章边长 ≤ 0 或非有限。 */ SEAL_NON_POSITIVE,

    /** 正文块坐标含非有限值，或正文字数上限 ≤ 0。 */ BODY_BLOCK_INVALID,

    /** 正文已占满整页且不允许另起新页，本件不压字、不挪正文。 */ PAGE_FULL_NO_NEW_PAGE,
}
