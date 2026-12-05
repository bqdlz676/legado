package io.legado.app.core.compute

/**
 * 竖排注音带与旁批栏位分配（纯函数内核，零 Android / ui 依赖）。
 *
 * 为什么归 core：竖排列从上到下、列从右向左；注音带挂每列正文右侧（字右旁注），旁批栏
 * 贴版心最外缘。注音带、旁批栏、正文列、插图四者横向争位，谁先让位、压到几档、何时整批
 * 转旁批，都是给定版心宽与自然宽后的几何规则判定；不触碰平台 `Paint` / `View`、不读
 * 皮肤谱系。带内坐标、墨色、边框与翻页归接线层，本件只出「哪列分多宽、旁批落不落本页、
 * 哪些注音转旁批、原因是什么」的决策数据。
 *
 * 〔争位优先级〕正文列 > 插图占位 > 注音带 > 旁批栏：正文列身不可压，插图块面先于附属
 * 注记，注音压字号仍须可读（下限 [MIN_RUBY_BAND_RATIO]），旁批最外缘空间紧时先让下页。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [AnnotationRubyLayout] / [VerticalPunctuationPolicy]
 * 同口径，不做 px / sp 换算；非法 / 缺失数据走 [VerticalRubyBandDecision.InsufficientData]，
 * 禁 `null` 兜底、禁静默降级、禁空白态。横排 / 单字落注归 [AnnotationRubyLayout]，本件
 * 只在列与栏横向层面分带宽；带内小字纵排、条目换行、让位回排归接线层另单。
 */
object VerticalRubyBandContract {

    // ---- 几何常量（格 / 比例；阈值集中此处，分支内不散落魔法数） ----

    /** 正文每列身宽（格）：一字一身整格预算；正文列不可压窄，压带 / 栏不从列身扣格（同 [VerticalPunctuationPolicy.NORMAL_GRID_CELLS]）。 */
    const val BODY_COLUMN_CELLS: Float = 1f

    /** 栏与栏之间气口（格）：四分之一格避免注记贴住正文笔画；气口计入横向争位预算，不藏视觉层（同 [AnnotationRubyLayout.NOTE_OUTER_GAP_CELLS] 量级）。 */
    const val BAND_GAP_CELLS: Float = 0.25f

    /** 注音带压缩可读下限比例：压到此比例仍超剩余格即不再压、整批转旁批；与 [AnnotationRubyLayout.MIN_RUBY_RATIO] 对齐，再低笔画粘连不可读。 */
    const val MIN_RUBY_BAND_RATIO: Float = 0.5f

    /** 旁批栏可读下限（格）：本页只余不足此宽的条带时不再硬压旁批，条目留待下一页边栏，不挤不可读窄边。 */
    const val MARGIN_BAR_MIN_CELLS: Float = 0.5f

    /** 浮点比较容差（格）：占宽与余量比较用，口径同 [AnnotationRubyLayout.SQUEEZE_EPSILON]；避免「恰好放下」被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一页竖排列位出注音带 / 旁批栏分配决策。
     *
     * 校验顺序：版心宽闸 → 正文列数闸 → 插图占宽闸 → 请求序列闸 → 注音总数闸 →
     * 插图占满页闸 → 逐列数据闸（下标非负、条数非负、有注必有宽、有批必有宽）→
     * 正文与插图占满闸 → 自然落位档 → 旁批让位 / 注音压缩档 → 转旁批降级档。任一非法
     * 维度落封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级。
     *
     * @param page 版心可用宽、正文列数、插图占宽与各列请求；空请求序列属缺失数据。
     * @return 四态互斥结果：[VerticalRubyBandDecision.Allocated] /
     *   [VerticalRubyBandDecision.Compressed] / [VerticalRubyBandDecision.Degraded] /
     *   [VerticalRubyBandDecision.InsufficientData]。
     */
    fun plan(page: BandLayoutPage): VerticalRubyBandDecision {
        // 列宽 0 闸：版心横向宽非正，任何带 / 栏都无从落位，不按 0 宽静默兜底。
        if (page.usableWidthCells <= 0f) {
            return VerticalRubyBandDecision.InsufficientData(
                "列宽为 ${page.usableWidthCells}（≤ 0）：注音带与旁批栏无横向可分空间，须上层回传有效版心宽",
            )
        }

        // 正文列数闸：列数非正时正文需求无从算起，属规格非法。
        if (page.bodyColumnCount <= 0) {
            return VerticalRubyBandDecision.InsufficientData(
                "正文列数为 ${page.bodyColumnCount}（≤ 0）：无正文列可挂注音带，须上层回传有效列数",
            )
        }

        // 插图占宽闸：负占宽几何非法；插图尺寸由上层度量端口回传，本件不猜正值。
        if (page.illustrationCells < 0f) {
            return VerticalRubyBandDecision.InsufficientData(
                "插图占宽为负：${page.illustrationCells} 格，几何非法，须上层回传非负插图占宽",
            )
        }

        // 请求序列闸：空表无列参与分配，属缺失数据，不产出空栏位计划。
        if (page.requests.isEmpty()) {
            return VerticalRubyBandDecision.InsufficientData(
                "列位请求为空：无正文列参与栏位分配，须上层回传列序列",
            )
        }

        // 注音数 0 闸：本页无任何注音条目时注音带无存在对象；纯旁批版式应由上层另走
        // 旁批专件，本件不把「无注音」当成正常落位空带。
        val totalRubyEntries = page.requests.fold(0) { acc, req -> acc + req.rubyEntries }
        if (totalRubyEntries == 0) {
            return VerticalRubyBandDecision.InsufficientData(
                "注音数为 0：本页无注音条目，注音带无存在对象；须上层确认走纯旁批版式或回传注音",
            )
        }

        // 插图占满页闸：插图吃掉整版横向宽，注音带与旁批栏均无剩余，不硬塞。
        if (page.illustrationCells >= page.usableWidthCells - SQUEEZE_EPSILON) {
            return VerticalRubyBandDecision.InsufficientData(
                "插图占满页：插图 ${page.illustrationCells} 格 ≥ 版心 ${page.usableWidthCells} 格，" +
                    "注音带与旁批栏均无横向空间",
            )
        }

        // 逐列数据闸：下标 / 条数非负；有注必有带宽、有批必有栏宽；宽值本身非负。
        page.requests.forEachIndexed { index, req ->
            if (req.columnIndex < 0) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 $index 个请求列下标为负：${req.columnIndex}，列下标须从 0 起",
                )
            }
            if (req.rubyEntries < 0) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 ${req.columnIndex} 列注音条数为负：${req.rubyEntries}，须上层回传非负条数",
                )
            }
            if (req.marginEntries < 0) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 ${req.columnIndex} 列旁批条数为负：${req.marginEntries}，须上层回传非负条数",
                )
            }
            if (req.rubyWidthCells < 0f || req.marginWidthCells < 0f) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 ${req.columnIndex} 列栏宽为负：注音 ${req.rubyWidthCells} 格 / " +
                        "旁批 ${req.marginWidthCells} 格，几何非法",
                )
            }
            if (req.rubyEntries > 0 && req.rubyWidthCells <= SQUEEZE_EPSILON) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 ${req.columnIndex} 列有 ${req.rubyEntries} 条注音但注音带零宽：" +
                        "注音带零宽无法落注，须上层回传注音自然宽",
                )
            }
            // 旁批栏零宽拒绝：有旁批条目却给不出栏宽，不压成一条不可读的窄边兜底。
            if (req.marginEntries > 0 && req.marginWidthCells <= SQUEEZE_EPSILON) {
                return VerticalRubyBandDecision.InsufficientData(
                    "第 ${req.columnIndex} 列有 ${req.marginEntries} 条旁批但旁批栏零宽：" +
                        "旁批栏零宽拒绝，须上层回传旁批自然宽或取消旁批",
                )
            }
        }

        // 正文 + 插图占位：正文列身不压，插图块面先扣；两者已占满则附属注记无位。
        val bodyNeed = page.bodyColumnCount * BODY_COLUMN_CELLS
        val reserved = bodyNeed + page.illustrationCells
        if (reserved >= page.usableWidthCells - SQUEEZE_EPSILON) {
            return VerticalRubyBandDecision.InsufficientData(
                "正文列与插图占满版心：正文 ${bodyNeed} 格 + 插图 ${page.illustrationCells} 格 ≥ " +
                    "可用 ${page.usableWidthCells} 格，注音带与旁批栏无剩余空间",
            )
        }
        val remain = page.usableWidthCells - reserved

        // 注音自然宽合计：只含有注音的列；无注音列不带注音带，不占横向格。
        val rubyNatural = page.requests.fold(0f) { acc, req ->
            acc + if (req.rubyEntries > 0) req.rubyWidthCells else 0f
        }
        val hasMargin = page.requests.any { it.marginEntries > 0 }
        val marginNatural = page.requests
            .filter { it.marginEntries > 0 }
            .maxOfOrNull { it.marginWidthCells } ?: 0f

        // 气口：注音带邻正文一道；旁批栏落本页再留一道。无对应栏时气口记 0，不白占格。
        val rubyGap = if (rubyNatural > SQUEEZE_EPSILON) BAND_GAP_CELLS else 0f
        val marginGap = if (hasMargin) BAND_GAP_CELLS else 0f

        // 第一档：注音自然宽 + 旁批自然宽 + 两道气口全放得下，原样落位不压缩。
        val naturalNeed = rubyNatural + rubyGap + marginNatural + marginGap
        if (remain >= naturalNeed - SQUEEZE_EPSILON) {
            val bands = page.requests.map { req ->
                ColumnBandAllocation(
                    columnIndex = req.columnIndex,
                    rubyBandCells = if (req.rubyEntries > 0) req.rubyWidthCells else 0f,
                    marginBarCells = if (req.marginEntries > 0) marginNatural else 0f,
                    rubyCompressed = false,
                )
            }
            val margin = if (hasMargin) {
                MarginBarAllocation(barCells = marginNatural, gapCells = marginGap, deferredEntries = 0)
            } else {
                null
            }
            return VerticalRubyBandDecision.Allocated(bands, margin)
        }

        // 争位回退：旁批栏优先级最低，先看旁批能否在剩余空间内保住可读下限；保不住
        // 就让出本页（条目留待下一页边栏），余量全给注音带。
        val marginFits = hasMargin &&
            marginNatural + marginGap <= remain + SQUEEZE_EPSILON &&
            marginNatural >= MARGIN_BAR_MIN_CELLS - SQUEEZE_EPSILON
        val marginTake = if (marginFits) marginNatural + marginGap else 0f
        val deferredMarginEntries = if (marginFits) {
            0
        } else {
            page.requests.fold(0) { acc, req -> acc + req.marginEntries }
        }
        val rubyBudget = remain - marginTake

        // 注音带无剩余横向空间：整批注音转旁批栏随文排列，读音不丢，不挤正文列。
        if (rubyBudget <= SQUEEZE_EPSILON) {
            val batches = page.requests.filter { it.rubyEntries > 0 }.map { req ->
                MarginRubyBatch(
                    columnIndex = req.columnIndex,
                    rubyEntries = req.rubyEntries,
                    naturalCells = req.rubyWidthCells,
                )
            }
            val holder = if (marginTake > SQUEEZE_EPSILON) "旁批栏" else "正文列与插图"
            return VerticalRubyBandDecision.Degraded(
                toMarginBatch = batches,
                reason = "注音带无剩余横向空间：版心剩余 ${remain} 格已被${holder}占满，" +
                    "注音整批转旁批栏随文排列，不挤正文",
            )
        }

        // 第二档：注音按可用预算 / 自然宽等比压缩；比例不低于可读下限即落位。
        val ratio = rubyBudget / rubyNatural
        if (ratio >= MIN_RUBY_BAND_RATIO - SQUEEZE_EPSILON) {
            val bands = page.requests.map { req ->
                // 只向下压缩：预算超出注音自然宽时不反向上浮加宽，余量留空。
                val rubyCells = if (req.rubyEntries > 0) req.rubyWidthCells * minOf(ratio, 1f) else 0f
                ColumnBandAllocation(
                    columnIndex = req.columnIndex,
                    rubyBandCells = rubyCells,
                    marginBarCells = if (req.marginEntries > 0 && marginFits) marginNatural else 0f,
                    rubyCompressed = req.rubyEntries > 0,
                )
            }
            val margin = if (hasMargin && marginFits) {
                MarginBarAllocation(
                    barCells = marginNatural,
                    gapCells = marginGap,
                    deferredEntries = deferredMarginEntries,
                )
            } else {
                null
            }
            val reason = buildString {
                append("注音带超宽：自然需 $rubyNatural 格，剩余 $rubyBudget 格，")
                append("按比例 ${formatRatio(ratio)} 压缩到可读下限 $MIN_RUBY_BAND_RATIO 以上")
                if (deferredMarginEntries > 0) {
                    append("；旁批栏本页让位 $deferredMarginEntries 条，留待下一页边栏")
                }
            }
            return VerticalRubyBandDecision.Compressed(bands, margin, reason)
        }

        // 第三档：注音压到下限比例仍超宽，带内笔画粘连不可读；整批转旁批栏排列。
        val batches = page.requests.filter { it.rubyEntries > 0 }.map { req ->
            MarginRubyBatch(
                columnIndex = req.columnIndex,
                rubyEntries = req.rubyEntries,
                naturalCells = req.rubyWidthCells,
            )
        }
        return VerticalRubyBandDecision.Degraded(
            toMarginBatch = batches,
            reason = "注音压缩后仍超宽：可用比例 ${formatRatio(ratio)} 低于可读下限 " +
                "$MIN_RUBY_BAND_RATIO，带内注音笔画粘连不可读；整批转旁批栏排列，读音不丢",
        )
    }

    /**
     * 压缩比例格式化：三位小数，供原因文案回源核对；不参与几何判定。
     */
    private fun formatRatio(ratio: Float): String =
        String.format("%.3f", ratio)
}

/**
 * 单列注音 / 旁批请求（不可变纯数据；列下标对齐竖排列序，从右向左 0 起）。
 *
 * @param columnIndex 正文列下标（回源定位用）；负值属非法数据。
 * @param rubyEntries 本列注音条数；0 = 本列无注音，[rubyWidthCells] 须记 0。
 * @param rubyWidthCells 注音带自然宽（格）；有注音条目时必须为正，零宽 / 负值属非法。
 * @param marginEntries 本列旁批条数；0 = 本列无旁批，[marginWidthCells] 须记 0。
 * @param marginWidthCells 旁批栏自然宽（格）；有旁批条目时必须为正，零宽属非法（拒绝兜底）。
 */
data class ColumnBandRequest(
    val columnIndex: Int,
    val rubyEntries: Int,
    val rubyWidthCells: Float,
    val marginEntries: Int,
    val marginWidthCells: Float,
)

/**
 * 一页竖排列位输入（不可变）。
 *
 * @param usableWidthCells 版心横向可用宽（格）；非正属非法几何。
 * @param bodyColumnCount 正文列数；非正属非法规格。
 * @param illustrationCells 插图占去的横向格数；非负；≥ 版心宽按插图占满页处置。
 * @param requests 各列请求序列；空表属缺失数据。
 */
data class BandLayoutPage(
    val usableWidthCells: Float,
    val bodyColumnCount: Int,
    val illustrationCells: Float,
    val requests: List<ColumnBandRequest>,
)

/**
 * 单列栏位落位结果（不可变；与请求序列首尾相接、不漏列）。
 *
 * @param columnIndex 正文列下标。
 * @param rubyBandCells 实分配注音带宽（格）；无注音记 0。
 * @param marginBarCells 本列分到的旁批栏宽（格）；无旁批或旁批让位记 0。
 * @param rubyCompressed 注音带是否经压缩档收进剩余空间。
 */
data class ColumnBandAllocation(
    val columnIndex: Int,
    val rubyBandCells: Float,
    val marginBarCells: Float,
    val rubyCompressed: Boolean,
)

/**
 * 旁批栏落位（不可变；通栏一条，跨列共用）。
 *
 * @param barCells 旁批栏实宽（格）。
 * @param gapCells 旁批栏与相邻带之间气口（格）。
 * @param deferredEntries 本页让位、留待下一页边栏的旁批条数；落本页记 0。
 */
data class MarginBarAllocation(
    val barCells: Float,
    val gapCells: Float,
    val deferredEntries: Int,
)

/**
 * 转入旁批栏的注音批次（不可变；列下标与注音条数原样留存，不消歧、不丢读音）。
 *
 * @param columnIndex 原所属正文列下标。
 * @param rubyEntries 转入旁批栏的注音条数。
 * @param naturalCells 注音带自然宽（格），供旁批栏重排时估算条带宽。
 */
data class MarginRubyBatch(
    val columnIndex: Int,
    val rubyEntries: Int,
    val naturalCells: Float,
)

/**
 * 注音带 / 旁批栏分配封闭结果：落位 / 压缩 / 转旁批降级 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：注音小字纵排坐标、旁批栏边框与条目换行、让位条目下一页回排
 * 由后置皮肤 / 接线层按决策类型取值。
 */
sealed class VerticalRubyBandDecision {

    /**
     * 自然落位：注音带与旁批栏均在自然宽内排下，未压缩、未让位。
     *
     * @param bands 逐列落位序列（与请求序列首尾相接）。
     * @param margin 旁批栏落位；null = 本页无旁批请求。
     */
    data class Allocated(
        val bands: List<ColumnBandAllocation>,
        val margin: MarginBarAllocation?,
    ) : VerticalRubyBandDecision()

    /**
     * 压缩落位：注音带按可读下限以上比例收进剩余空间；可能伴随旁批栏本页让位。
     *
     * @param bands 逐列落位序列。
     * @param margin 旁批栏落位；null = 旁批让位本页不落栏。
     * @param reason 压缩 / 让位触发原因与处置方向（中文短句，可直接核对）。
     */
    data class Compressed(
        val bands: List<ColumnBandAllocation>,
        val margin: MarginBarAllocation?,
        val reason: String,
    ) : VerticalRubyBandDecision()

    /**
     * 降级转旁批：注音带无位或压缩到下限仍超宽，整批注音转入旁批栏随文排列；
     * 读音不丢，由接线层在页边栏重排。
     *
     * @param toMarginBatch 转旁批栏的注音批次（按列归集，下标对齐原文列）。
     * @param reason 降级原因（无位 / 压缩仍超宽）与处置方向。
     */
    data class Degraded(
        val toMarginBatch: List<MarginRubyBatch>,
        val reason: String,
    ) : VerticalRubyBandDecision()

    /**
     * 数据不足 / 规格非法：列宽 0、列数非法、插图负宽、请求空、注音数 0、插图占满页、
     * 栏宽零 / 负、正文与插图占满版心；上层须先补数据再排，不得猜默认栏宽兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : VerticalRubyBandDecision()
}
