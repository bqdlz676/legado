package io.legado.app.core.compute

/**
 * 注音（每字上方小字）与夹注（行内小字括注）排版决策（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：注音字号、基线抬升、超宽压缩 / 换行、连续注音行高补偿、夹注括号内外
 * 字距、密排降级，都是给定正文单元与基准字号后的几何与规则判定；不触碰平台 `Paint` /
 * `View`、不读皮肤与字号谱系。字形墨色、实际坐标、注音槽位绕排整层后置，本件只出
 * 「注音挂在哪字、压到几档、是否换行、是否转后缀、行高补多少」的决策数据，供分页 /
 * 渲染接线层逐字消费。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [LineBreakPolicy] / [VerticalPaginationBudget]
 * 同口径，不做 px / sp 换算；基准字号由接线层把生产字号折算后传入。决策序列与原文
 * 下标逐字对齐，不静默丢读音：无法落位的注音走 [AnnotationDecision.Degraded] 转后缀
 * 标注并带非空原因；非法 / 缺失数据走 [AnnotationDecision.InsufficientData]，禁 `null`
 * 兜底、禁空白态。
 *
 * 〔衔接点〕
 * - 与 [LineBreakPolicy]：本件只给单段内逐字注音 / 夹注决策；断行、避头尾归横排断行件。
 * - 渲染接线：注音小字 x/y 坐标、第二注音行落点、后缀标注尾随位置、无衬线字体取号归
 *   接线层另单，本件不出坐标、不出视觉样式。
 */
object AnnotationRubyLayout {

    // ---- 字号与几何常量（格 / 比例；阈值集中此处，分支内不散落魔法数） ----

    /**
     * 基准正文字号（px）：栅格一格对应的字身尺寸锚点。
     *
     * 依据：规格切片-09《阅读页竖排》正文 18sp；与 [VerticalPaginationBudget.REF_BODY_FONT_SIZE_PX]
     * 同口径，内核不持有 sp→px 换算，接线层折算成 px 后传入。
     */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /**
     * 注音小字号（px）：规格切片-09 注音小字无衬线 10sp。
     *
     * 依据：注音只作辅助认读，层级低于正文；10sp 是规格给定值，压缩档只在本值向下微调，
     * 不上浮抢正文层级。
     */
    const val RUBY_FONT_SIZE_PX: Float = 10f

    /**
     * 注音字号相对基准字号比例（10 / 18）。
     *
     * 依据：注音字身与占宽都按此比例折算成格；压缩档在本比例向下取，可读性下限见
     * [MIN_RUBY_RATIO]。
     */
    const val RUBY_FONT_RATIO: Float = RUBY_FONT_SIZE_PX / REF_BODY_FONT_SIZE_PX

    /**
     * 注音压缩下限比例：压到此值仍超本字格即不再压，改走换行 / 后缀。
     *
     * 依据：注音压到正文一半以下时笔画粘连不可读；低于此值属于排版事故而非可接受避让，
     * 故截断并交换行档，不在本件内继续牺牲可读性。
     */
    const val MIN_RUBY_RATIO: Float = 0.5f

    /**
     * 注音内 CJK 字符在基准字身下的占格（格）：汉字等宽，一字一身。
     *
     * 依据：与 [LineBreakPolicy.CJK_CHAR_CELLS] 同口径；注音里夹注的汉字 / 反切字按整格估。
     */
    const val RUBY_CJK_CHAR_CELLS: Float = 1f

    /**
     * 注音内拉丁字母 / 数字在基准字身下的占格（格）：西文窄体按半格估。
     *
     * 依据：拼音拉丁小写字面窄于汉字，整格估会把常规拼音误判成超宽；半格是保守估算，
     * 精确字形宽度归度量端口，本件不读 `Paint` 测量。
     */
    const val RUBY_LATIN_CHAR_CELLS: Float = 0.5f

    /**
     * 注音基线抬升（格）：注音小字基线相对正文基线抬离的高度，取一个注音字身高。
     *
     * 依据：注音挂在正文上方，抬升不足会压到正文笔画；默认值由接线层可按版式覆盖，
     * 负值属非法几何（见 [plan] 数据闸）。
     */
    const val RUBY_LIFT_CELLS: Float = RUBY_FONT_RATIO

    /**
     * 第二注音行高补偿（格）：注音换行到下行后，追加一行注音的高度。
     *
     * 依据：连续注音整体行高补偿按「正文一行 + 抬升 + 注音行」累加；存在换行注音时再
     * 补第二行，避免上下两段注音相触。
     */
    const val RUBY_SECOND_ROW_CELLS: Float = RUBY_FONT_RATIO

    /**
     * 换行后注音最大占宽（格）：换行到下行仍超过此宽的注音转后缀标注。
     *
     * 依据：竖排 / 横排注音槽位只容两格宽左右；再宽说明读音本身过长（生僻连拼），
     * 挂在字上方会挤垮邻字，转后缀尾随更可读。
     */
    const val MAX_WRAPPED_RUBY_CELLS: Float = 2f

    /**
     * 夹注字号相对基准字号比例：夹注为行内括注小字，比注音略大一档但仍低于正文。
     *
     * 依据：夹注随正文行内流动，字号过大打断正文节奏；0.7 倍是古籍排印夹注的常例档位。
     */
    const val NOTE_FONT_RATIO: Float = 0.7f

    /** 括号外侧与正文之间字距（格）：四分之一格，避免括注贴住正文笔画。 */
    const val NOTE_OUTER_GAP_CELLS: Float = 0.25f

    /** 括号内侧与注文之间字距（格）：八分之一格，括注开合留气口。 */
    const val NOTE_INNER_GAP_CELLS: Float = 0.125f

    /**
     * 一段内允许挂注音的字数上限：超过即判密排，整体转后缀标注。
     *
     * 依据：注音槽位在正文一侧（规格切片-09 左侧 18%），连续满注会把槽位挤满；上限内
     * 走上方注音，超上限说明本段宜改随文后缀，避免槽位溢出压正文。
     */
    const val DEFAULT_DENSE_RUBY_COUNT: Int = 3

    /**
     * 浮点比较容差（格）：占宽与上限比较用，口径同 [VerticalPaginationBudget.SQUEEZE_EPSILON]。
     *
     * 依据：格数由字号比例、读音长度相除得到，累计浮点误差约 1e-6 量级；留容差避免
     * 「恰好放下」被误判溢出。
     */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一段正文单元出注音 / 夹注排版决策。
     *
     * 校验顺序：空单元闸 → 基准字号闸 → 基线抬升闸 → 逐单元数据闸（正文空 / 注音空串 /
     * 夹注空串）→ 密排闸 → 逐字落注（自然落位 → 压缩 → 换行 → 后缀降级）。任一非法
     * 维度落封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级。
     *
     * @param units 待排版单元序列；空表返回 [AnnotationDecision.InsufficientData]。
     * @param baseFontSizePx 基准正文字号（px）；0 或负值属非法几何。
     * @param requestedLiftCells 上层建议的注音基线抬升（格）；负值属非法几何，默认
     *   [RUBY_LIFT_CELLS]。
     * @param denseRubyCeiling 本段允许挂注音的字数上限；小于 1 属规格非法。
     * @return 四态互斥结果：[AnnotationDecision.Laid] / [AnnotationDecision.Compressed] /
     *   [AnnotationDecision.Degraded] / [AnnotationDecision.InsufficientData]。
     */
    fun plan(
        units: List<RubyUnit>,
        baseFontSizePx: Float,
        requestedLiftCells: Float = RUBY_LIFT_CELLS,
        denseRubyCeiling: Int = DEFAULT_DENSE_RUBY_COUNT,
    ): AnnotationDecision {
        // 空单元闸：无正文可挂注音 / 夹注，信号整体缺失。
        if (units.isEmpty()) {
            return AnnotationDecision.InsufficientData(
                "无正文单元：注音 / 夹注排版缺少可排字符，须上层回传段落正文",
            )
        }

        // 基准字号闸：0 与负分值分述原因；字号无法折算字身占格时不按 0 宽静默兜底。
        if (baseFontSizePx <= 0f) {
            val reason = if (baseFontSizePx < 0f) {
                "基准字号为负：$baseFontSizePx px（< 0），字号几何非法，须上层回传有效正文字号"
            } else {
                "基准字号为 0：注音 / 夹注比例无从折算，须上层回传有效正文字号"
            }
            return AnnotationDecision.InsufficientData(reason)
        }

        // 负基线抬升闸：抬升只允许非负；负值意味着注音要压到正文基线之下，几何非法。
        if (requestedLiftCells < 0f) {
            return AnnotationDecision.InsufficientData(
                "负基线抬升：$requestedLiftCells 格（< 0），注音小字无法挂到基线之上；须上层回传非负抬升",
            )
        }

        // 密排上限闸：上限小于 1 时密排判定无意义，属规格数据非法。
        if (denseRubyCeiling < 1) {
            return AnnotationDecision.InsufficientData(
                "密排上限为 $denseRubyCeiling（< 1），规格非法；须上层回传不小于 1 的注音字数上限",
            )
        }

        // 逐单元数据闸：正文空、注音空串、夹注空串分别显式分支；空注音与「无注音」不同，
        // 属缺失数据，不静默当成无注音。
        units.forEachIndexed { index, unit ->
            if (unit.text.isEmpty()) {
                return AnnotationDecision.InsufficientData(
                    "第 $index 个单元正文为空：注音 / 夹注必须挂在正文单字上，须上层回传正文",
                )
            }
            if (unit.ruby.any { it.isEmpty() }) {
                return AnnotationDecision.InsufficientData(
                    "下标 ${unit.charIndex} 注音为空串：空注音与无注音不同，属缺失数据；" +
                        "须上层补读音或置空表",
                )
            }
            if (unit.note != null && unit.note.isEmpty()) {
                return AnnotationDecision.InsufficientData(
                    "下标 ${unit.charIndex} 夹注为空串：空夹注属缺失数据；须上层补注文或置 null",
                )
            }
        }

        // 密排闸：挂注音单元数超上限，整体转后缀标注；上方注音槽位不再逐字铺注。
        val rubyUnitCount = units.count { it.ruby.isNotEmpty() }
        if (rubyUnitCount > denseRubyCeiling) {
            val suffixForm = units.mapNotNull { unit ->
                if (unit.ruby.isEmpty()) null
                else "${unit.text}（${unit.ruby.first()}）"
            }.joinToString(" ")
            return AnnotationDecision.Degraded(
                suffixForm = suffixForm,
                reason = "注音过密：$rubyUnitCount 个注音超过本段上限 $denseRubyCeiling，" +
                    "密排会挤爆注音槽位；整体转随文后缀标注，读音不丢",
            )
        }

        val placements = mutableListOf<RubyPlacement>()
        val degradedPairs = mutableListOf<String>()
        var anyCompressed = false
        var anyWrapped = false

        for (unit in units) {
            val note = unit.note?.let { buildNotePlacement(it) }

            // 无注音单元：只排正文与夹注，注音字段留 null，不占注音格。
            if (unit.ruby.isEmpty()) {
                placements += RubyPlacement(
                    charIndex = unit.charIndex,
                    text = unit.text,
                    ruby = null,
                    fontRatio = 0f,
                    baselineLiftCells = requestedLiftCells,
                    occupiedCells = 0f,
                    compressed = false,
                    wrappedToNextLine = false,
                    alternatives = emptyList(),
                    note = note,
                )
                continue
            }

            // 单字多注分支：首注落上方，其余读音原样留存备选，不丢弃、不自行消歧。
            val primary = unit.ruby.first()
            val alternatives = unit.ruby.drop(1)
            val bodyWidth = rubyBodyWidth(primary)
            val naturalWidth = bodyWidth * RUBY_FONT_RATIO
            val fitRatio = 1f / bodyWidth

            when {
                // 第一档：自然宽度不超过本字格，原位落注。
                naturalWidth <= 1f + SQUEEZE_EPSILON -> {
                    placements += RubyPlacement(
                        charIndex = unit.charIndex,
                        text = unit.text,
                        ruby = primary,
                        fontRatio = RUBY_FONT_RATIO,
                        baselineLiftCells = requestedLiftCells,
                        occupiedCells = naturalWidth,
                        compressed = false,
                        wrappedToNextLine = false,
                        alternatives = alternatives,
                        note = note,
                    )
                }

                // 第二档：超本字格，先压字号到可容；比例不低于可读下限。
                naturalWidth > 1f + SQUEEZE_EPSILON && fitRatio >= MIN_RUBY_RATIO -> {
                    anyCompressed = true
                    placements += RubyPlacement(
                        charIndex = unit.charIndex,
                        text = unit.text,
                        ruby = primary,
                        fontRatio = fitRatio,
                        baselineLiftCells = requestedLiftCells,
                        occupiedCells = 1f,
                        compressed = true,
                        wrappedToNextLine = false,
                        alternatives = alternatives,
                        note = note,
                    )
                }

                // 第三档：压缩已低于下限，换行到下一注音行；宽度仍在两格以内可容。
                naturalWidth <= MAX_WRAPPED_RUBY_CELLS + SQUEEZE_EPSILON -> {
                    anyWrapped = true
                    placements += RubyPlacement(
                        charIndex = unit.charIndex,
                        text = unit.text,
                        ruby = primary,
                        fontRatio = RUBY_FONT_RATIO,
                        baselineLiftCells = requestedLiftCells,
                        occupiedCells = naturalWidth.coerceAtMost(MAX_WRAPPED_RUBY_CELLS),
                        compressed = false,
                        wrappedToNextLine = true,
                        alternatives = alternatives,
                        note = note,
                    )
                }

                // 第四档：换行后仍超两格宽，挂上方不可读，转后缀标注，读音随文尾随。
                else -> {
                    degradedPairs += "${unit.text}（$primary）"
                }
            }
        }

        // 存在无法落位的超长注音：整段转后缀，已落位决策一并交出供上层核对。
        if (degradedPairs.isNotEmpty()) {
            return AnnotationDecision.Degraded(
                suffixForm = degradedPairs.joinToString(" "),
                reason = "注音超长：${degradedPairs.size} 处读音压缩 / 换行后仍超 " +
                    "${MAX_WRAPPED_RUBY_CELLS} 格宽，转随文后缀标注；读音不丢",
            )
        }

        val lineHeightCells = computeLineHeight(placements, requestedLiftCells, anyWrapped)

        return if (anyCompressed) {
            AnnotationDecision.Compressed(
                placements = placements,
                reason = "部分注音超本字格，已按可读下限压缩到本字格内；压缩档位见各 placement",
            )
        } else {
            AnnotationDecision.Laid(
                placements = placements,
                lineHeightCells = lineHeightCells,
            )
        }
    }

    // ---- 内部实现 ----

    /**
     * 读音在基准字身下的占格：CJK 整格，拉丁字母 / 数字半格；空读音已被数据闸拦截。
     */
    private fun rubyBodyWidth(ruby: String): Float = ruby.fold(0f) { acc, ch ->
        acc + if (ch.code in 0x4E00..0x9FFF) RUBY_CJK_CHAR_CELLS else RUBY_LATIN_CHAR_CELLS
    }

    /**
     * 夹注落位：按夹注字号比例与括号内外字距算占格；括号本身不另占格，气口计入间隙。
     */
    private fun buildNotePlacement(noteText: String): NotePlacement {
        val occupiedCells = noteText.length * NOTE_FONT_RATIO +
            2 * NOTE_OUTER_GAP_CELLS +
            2 * NOTE_INNER_GAP_CELLS
        return NotePlacement(
            noteText = noteText,
            fontRatio = NOTE_FONT_RATIO,
            outerGapCells = NOTE_OUTER_GAP_CELLS,
            innerGapCells = NOTE_INNER_GAP_CELLS,
            occupiedCells = occupiedCells,
        )
    }

    /**
     * 连续注音整体行高补偿：正文一行 + 基线抬升 + 注音行高；存在换行注音时再补第二行。
     *
     * 行高只出格数决策，实际行距取值归皮肤 / 接线层；本件保证有注音的行不会把注音行
     * 压进下一行正文。
     */
    private fun computeLineHeight(
        placements: List<RubyPlacement>,
        liftCells: Float,
        anyWrapped: Boolean,
    ): Float {
        val rubyRowHeight = placements
            .filter { it.ruby != null }
            .maxOfOrNull { it.fontRatio }
            ?: 0f
        val secondRow = if (anyWrapped) RUBY_SECOND_ROW_CELLS else 0f
        return 1f + liftCells + rubyRowHeight + secondRow
    }
}

/**
 * 待排版正文单元（不可变纯数据；下标对齐原文）。
 *
 * @param charIndex 正文单字在原文中的下标（回源定位用）。
 * @param text 正文单字；空串属非法数据，走 [AnnotationDecision.InsufficientData]。
 * @param ruby 注音读音表；空表 = 无注音；单元素 = 一注；多元素 = 单字多注，首注落上方、
 *   其余留存备选。表内出现空串属缺失数据。
 * @param note 行内夹注（括注）；null = 无夹注；空串属缺失数据。
 */
data class RubyUnit(
    val charIndex: Int,
    val text: String,
    val ruby: List<String> = emptyList(),
    val note: String? = null,
)

/**
 * 单字夹注落位（不可变）。
 *
 * @param noteText 夹注注文原文。
 * @param fontRatio 夹注字号相对基准字号比例。
 * @param outerGapCells 括号外侧与正文之间字距（格）。
 * @param innerGapCells 括号内侧与注文之间字距（格）。
 * @param occupiedCells 夹注整段实占格（注文 + 两侧气口）。
 */
data class NotePlacement(
    val noteText: String,
    val fontRatio: Float,
    val outerGapCells: Float,
    val innerGapCells: Float,
    val occupiedCells: Float,
)

/**
 * 单字注音 / 夹注落位（不可变；与原文下标对齐）。
 *
 * @param charIndex 正文单字下标。
 * @param text 正文单字。
 * @param ruby 实际落上方的读音；null 表示本字无注音。
 * @param fontRatio 注音字号相对基准字号比例；无注音为 0。
 * @param baselineLiftCells 注音基线抬升（格，非负）。
 * @param occupiedCells 注音实占格；无注音为 0。
 * @param compressed 是否经压缩档收进本字格。
 * @param wrappedToNextLine 是否换行到下一注音行。
 * @param alternatives 单字多注中未落上方的其余读音（原样留存，不消歧）。
 * @param note 夹注落位；null 表示本字无夹注。
 */
data class RubyPlacement(
    val charIndex: Int,
    val text: String,
    val ruby: String?,
    val fontRatio: Float,
    val baselineLiftCells: Float,
    val occupiedCells: Float,
    val compressed: Boolean,
    val wrappedToNextLine: Boolean,
    val alternatives: List<String>,
    val note: NotePlacement?,
)

/**
 * 注音 / 夹注排版决策封闭结果：落位 / 压缩 / 降级后缀 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：注音实际字号、墨色、坐标、后缀尾随位置由后置皮肤 / 接线层按决策
 * 类型取值。
 */
sealed class AnnotationDecision {

    /**
     * 自然落位：全部注音在本字格内排下，未压缩、未换行。
     *
     * @param placements 逐字落位序列（与单元序列首尾相接、不漏字）。
     * @param lineHeightCells 含注音行补偿后的整行高度（格）。
     */
    data class Laid(
        val placements: List<RubyPlacement>,
        val lineHeightCells: Float,
    ) : AnnotationDecision()

    /**
     * 压缩落位：部分注音超本字格，已按可读下限收进格内；可读性逼近下限，上层应记录
     * 压缩档位。
     *
     * @param placements 逐字落位序列。
     * @param reason 压缩触发原因与处置方向（中文短句，可直接核对）。
     */
    data class Compressed(
        val placements: List<RubyPlacement>,
        val reason: String,
    ) : AnnotationDecision()

    /**
     * 降级后缀：密排或超长注音无法挂在字上方，转随文后缀标注；读音不丢，由接线层尾随
     * 正文渲染。
     *
     * @param suffixForm 后缀标注形式（「字（读音）」对，空格分隔）。
     * @param reason 降级原因（密排 / 超长）与处置方向。
     */
    data class Degraded(
        val suffixForm: String,
        val reason: String,
    ) : AnnotationDecision()

    /**
     * 数据不足 / 规格非法：空单元、基准字号非正、负抬升、密排上限非法、正文 / 注音 /
     * 夹注空串；上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : AnnotationDecision()
}
