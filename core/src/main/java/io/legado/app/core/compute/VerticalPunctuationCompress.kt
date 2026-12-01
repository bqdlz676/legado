package io.legado.app.core.compute

/**
 * 竖排连排标点占位压缩与朝向口径（纯 JVM 内核，零 Android / ui 依赖）。
 *
 * 为什么归 core：竖排一行内两个及以上标点连排（如「」。、」叠在同一纵列）时，占位如何
 * 收窄、成对括注是否全宽、半角标点是否躺倒，都是给定字符池与行宽容量后的栅格规则判定；
 * 本件不触碰平台 `Paint` / `View`、不读皮肤与字号谱系，只回填「逐字符占位格数 + 朝向 +
 * 行总宽 + 是否需要重排」的决策表，供分页引擎·竖排模式接线层逐槽消费。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [VerticalPunctuationPolicy] /
 * [VerticalPunctuationHang] 同口径，不做 px / dp / sp 换算。决策序列与原文逐字对齐，
 * 不静默丢字符：空行、行宽 ≤ 0、压缩下限越界、成对标点不配对都走显式 sealed 分支，
 * 禁 `null` 兜底、禁默认值静默降级、禁空白态。
 *
 * 〔分工口径——本件只压占位，不越界〕
 * - 与 W61 [VerticalPunctuationHang]：该件做行首避头 / 行尾避尾 / 悬挂突出版心外侧；
 *   本件**不悬挂、不出悬挂偏移量、不挪格位**，只在单行内收窄标点自身占位。
 * - 与 W88 [TypographicRhythm]：该件定行距倍数 / 字距 / 段间距；本件**不调行距、不调
 *   字距**，只回填每字符占位格数；行内节奏取值另由该件度量。
 * - 与 W14 [VerticalPunctuationPolicy]：该件逐字出悬挂 / 避头 / 合并决策；本件在单行
 *   尺度上收口连排标点宽度，不做跨行折行、不判避头避尾。
 *
 * 〔旋转口径〕竖排时全角 CJK 标点正立（[GlyphOrientation.Upright]）；半角 ASCII
 * 标点沿列向躺倒，记 [GlyphOrientation.Rotated]。本件只出朝向标记，实际旋转矩阵、
 * 字形替换与墨色取值归接线层 / 皮肤层另单。
 */
object VerticalPunctuationCompress {

    // ---- 占位常量（格；阈值集中此处，分支内不散落魔法数） ----

    /** 普通字符与成对标点占格数：CJK 等宽一字一格，成对括注两侧各取全宽。 */
    const val NORMAL_CELLS: Float = 1f

    /** 不成对单侧括注 / 点号连排首者压半宽：竖排标点字身不满格，半格留出内边距。 */
    const val HALF_CELLS: Float = 0.5f

    /** 连排三点及以上压到的最小占位下限：再小笔画叠压不可读，封到此值不再下压。 */
    const val MIN_PUNCT_CELLS: Float = 0.25f

    /** 行宽压缩下限（格）：单行容量低于此值，连压到下限也排不下，属几何越界。 */
    const val MIN_LINE_CELLS: Float = 0.5f

    /** 点号连排达到此个数即全体压到最小占位下限；两个连排只压前者。 */
    const val POINT_RUN_TO_FLOOR: Int = 3

    /** 浮点比较容差（格）：行宽 / 占格余量比较用，避免「恰好到限」被误判越限。 */
    const val EPSILON: Float = 1e-6f

    // ---- 标点表（私有判定集；上层只消费 sealed 结果，不共享可变状态） ----

    /** 成对标点开侧：引号、括号、书名号、角括号、双 / 单引号。 */
    private val OPEN_PAIRS: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
        '（' to '）',
        '【' to '】',
        '《' to '》',
        '〈' to '〉',
        '“' to '”',
        '‘' to '’',
        '(' to ')',
        '[' to ']',
    )

    /** 成对标点闭侧：由 [OPEN_PAIRS] 反推，避免两张表漂移。 */
    private val CLOSE_PAIRS: Map<Char, Char> = OPEN_PAIRS.entries.associate { (o, c) -> c to o }

    /** 句读点号集：。，、；：？！；连排规则只作用于该集内字符。 */
    private val POINT_MARKS: Set<Char> = setOf(
        '。', '，', '、', '；', '：', '？', '！',
    )

    /** 半角 ASCII 标点集：竖排沿列向躺倒（旋转 90°），全角 CJK 标点保持正立。 */
    private val ROTATED_ASCII: Set<Char> = setOf(
        '.', ',', ';', ':', '!', '?', '(', ')', '[', ']',
        '{', '}', '/', '-', '\'', '"', '<', '>',
    )

    /**
     * 对一行文本出连排标点压缩决策表。
     *
     * 校验顺序：空行闸 → 行宽 ≤ 0 闸 → 压缩下限闸 → 逐槽分类 → 成对匹配 → 点号连排分组
     * 压宽 → 汇总行总宽与重排信号 → 收口四态。任一非法维度落封闭 sealed 分支，不按 0 /
     * 默认值静默兜底。
     *
     * @param text 待排单行文本；纯空白 / 空串走 [CompressResult.InsufficientData]。
     * @param lineCapacityCells 本行栅格容量（格）；非正数属占位非法，低于
     *   [MIN_LINE_CELLS] 属压缩下限越界，均走 [CompressResult.InsufficientData]。
     * @return 四态互斥结果：[CompressResult.Compressed] /
     *   [CompressResult.PartiallyCompressed] / [CompressResult.Unchanged] /
     *   [CompressResult.InsufficientData]。
     */
    fun compress(text: CharSequence, lineCapacityCells: Float): CompressResult {
        // 空行闸：折叠空白后无有效字符，属数据不足；不产出空行决策表。
        if (text.isBlank()) {
            return CompressResult.InsufficientData(
                "行内无字符：文本为空白或空串，无字符可压缩；须上层先补正文行",
            )
        }
        // 占位宽度闸：行宽 ≤ 0 时任何字符都无法落格，显式拒绝，不按 0 宽兜底。
        if (lineCapacityCells <= 0f) {
            return CompressResult.InsufficientData(
                "占位宽度 ≤ 0：行容量 $lineCapacityCells 格（非正），字符无法落格；" +
                    "须上层回传有效行宽",
            )
        }
        // 压缩下限闸：行宽低于最小占位下限，连压到 [MIN_PUNCT_CELLS] 也排不下，属几何越界。
        if (lineCapacityCells < MIN_LINE_CELLS - EPSILON) {
            return CompressResult.InsufficientData(
                "压缩下限越界：行宽 $lineCapacityCells 格低于最小占位下限 " +
                    "$MIN_LINE_CELLS 格；须上层回传不低于下限的行宽",
            )
        }

        val length = text.length
        val pairState = Array(length) { PairRole.None }
        val matched = BooleanArray(length)
        val orphanOpen = BooleanArray(length)
        val orphanClose = BooleanArray(length)

        // 成对匹配：栈上压开侧；闭侧命中同族栈顶即成对，否则记孤儿闭侧；
        // 行末残留栈项记孤儿开侧。不跨家族凑对（「 配 」，不配 』）。
        val openStack = ArrayDeque<Int>()
        for (index in 0 until length) {
            val ch = text[index]
            when {
                ch in OPEN_PAIRS -> {
                    pairState[index] = PairRole.Open
                    openStack.addLast(index)
                }
                ch in CLOSE_PAIRS -> {
                    pairState[index] = PairRole.Close
                    val top = openStack.lastOrNull()
                    if (top != null && OPEN_PAIRS[text[top]] == ch) {
                        matched[top] = true
                        matched[index] = true
                        openStack.removeLast()
                    } else {
                        orphanClose[index] = true
                        pairState[index] = PairRole.OrphanClose
                    }
                }
                else -> pairState[index] = PairRole.None
            }
        }
        while (openStack.isNotEmpty()) {
            val leftover = openStack.removeLast()
            orphanOpen[leftover] = true
            pairState[leftover] = PairRole.OrphanOpen
        }

        // 点号连排分组：连续点号成组；两个连排前者压半宽；达到 [POINT_RUN_TO_FLOOR]
        // 个全体压到最小占位下限。组内下标连续，不靠标点相邻字符推断组界。
        val pointWidth = FloatArray(length) { NORMAL_CELLS }
        var index = 0
        while (index < length) {
            if (text[index] !in POINT_MARKS) {
                index += 1
                continue
            }
            val runStart = index
            while (index < length && text[index] in POINT_MARKS) index += 1
            val runLength = index - runStart
            when {
                runLength == 2 -> pointWidth[runStart] = HALF_CELLS
                runLength >= POINT_RUN_TO_FLOOR -> {
                    for (k in runStart until index) pointWidth[k] = MIN_PUNCT_CELLS
                }
                else -> Unit
            }
        }

        // 逐槽回填占位宽度；成对全宽、孤儿单侧半宽、点号按连排规则，其余整格。
        var lowerBoundBreach = false
        val slots = ArrayList<CompressSlot>(length)
        var compressedWidth = 0f
        for (i in 0 until length) {
            val ch = text[i]
            val width = when {
                matched[i] -> NORMAL_CELLS
                orphanOpen[i] || orphanClose[i] -> HALF_CELLS
                ch in POINT_MARKS -> pointWidth[i]
                else -> NORMAL_CELLS
            }
            // 下限防护：任何槽位宽度不得跌破 [MIN_PUNCT_CELLS]；跌破先夹到下限并记越界。
            val clamped = if (width < MIN_PUNCT_CELLS - EPSILON) {
                lowerBoundBreach = true
                MIN_PUNCT_CELLS
            } else {
                width
            }
            val orientation = if (ch in ROTATED_ASCII) {
                GlyphOrientation.Rotated
            } else {
                GlyphOrientation.Upright
            }
            val compressed = clamped < NORMAL_CELLS - EPSILON
            slots += CompressSlot(
                index = i,
                char = ch,
                widthCells = clamped,
                orientation = orientation,
                pairRole = pairState[i],
                compressed = compressed,
            )
            compressedWidth += clamped
        }

        val originalWidth = length * NORMAL_CELLS
        val savedWidth = originalWidth - compressedWidth
        val orphanCount = orphanOpen.count { it } + orphanClose.count { it }
        val reflowRequired = compressedWidth > lineCapacityCells + EPSILON

        val line = CompressedLine(
            slots = slots.toList(),
            originalWidthCells = originalWidth,
            compressedWidthCells = compressedWidth,
            reflowRequired = reflowRequired,
        )

        // 收口优先级：越界 / 不配对 → 部分压缩；有压缩动作 → 压缩；否则原样。
        return when {
            orphanCount > 0 -> CompressResult.PartiallyCompressed(
                line = line,
                reason = "成对标点不配对：$orphanCount 侧开 / 闭括注未找到同族配对，" +
                    "单侧已压半宽；须上层回排补齐配对或确认残篇口径",
            )
            lowerBoundBreach -> CompressResult.PartiallyCompressed(
                line = line,
                reason = "压缩下限越界：有槽位占位跌破 $MIN_PUNCT_CELLS 格，已夹到下限；" +
                    "可读性下限内未继续下压",
            )
            line.slots.any { it.compressed } -> CompressResult.Compressed(
                line = line,
                savedWidthCells = savedWidth,
            )
            else -> CompressResult.Unchanged(
                line = line,
                reason = "行内无连排点号、无不成对括注，占位未触发压缩",
            )
        }
    }
}

/**
 * 字符在竖排中的成对角色（内部分类回填；上层按角色核对配对与孤儿标注）。
 */
enum class PairRole {
    /** 普通字符 / 空白 / 点号：不参与成对匹配。 */
    None,

    /** 成对匹配上的开侧标点。 */
    Open,

    /** 成对匹配上的闭侧标点。 */
    Close,

    /** 未找到同族闭侧的开侧标点（孤儿开侧，压半宽）。 */
    OrphanOpen,

    /** 未找到同族开侧的闭侧标点（孤儿闭侧，压半宽）。 */
    OrphanClose,
}

/**
 * 字符朝向口径：竖排正立 / 半角躺倒。实际旋转矩阵归接线层，本件只标记方向。
 */
enum class GlyphOrientation {
    /** 全角 CJK 字符与标点：竖排保持正立。 */
    Upright,

    /** 半角 ASCII 标点：竖排沿列向旋转 90° 躺倒。 */
    Rotated,
}

/**
 * 单行逐槽压缩决策（不可变；与原文逐字对齐，不漏字符、不跳下标）。
 *
 * @param slots 逐字符槽位序列（按下标顺序）；每槽含占位格数、朝向、成对角色、是否压缩。
 * @param originalWidthCells 未压缩基准总宽（每字符按整格计）。
 * @param compressedWidthCells 压缩后行总宽（各槽占位之和）。
 * @param reflowRequired 压缩后是否仍超本行容量；`true` 时上层须触发重排 / 折行回排。
 */
data class CompressedLine(
    val slots: List<CompressSlot>,
    val originalWidthCells: Float,
    val compressedWidthCells: Float,
    val reflowRequired: Boolean,
)

/**
 * 单字符压缩槽位（不可纯数据；回源定位用）。
 *
 * @param index 原文字符下标（回源定位用，禁重排跳号）。
 * @param char 被决策的原字符（回源核对用，不做字符改写）。
 * @param widthCells 本槽占位格数；整格 / 半格 / 最小下限三档。
 * @param orientation 竖排朝向（正立 / 躺倒）；实际旋转取值归接线层。
 * @param pairRole 成对角色；孤儿角色供上层核对不配对分支。
 * @param compressed 本槽是否被收窄（占位小于整格）。
 */
data class CompressSlot(
    val index: Int,
    val char: Char,
    val widthCells: Float,
    val orientation: GlyphOrientation,
    val pairRole: PairRole,
    val compressed: Boolean,
)

/**
 * 竖排压缩封闭结果：压缩 / 部分压缩 / 原样 / 数据不足 四态互斥，禁 `null`。
 *
 * 悬挂偏移、行距字距、墨色与字体谱系不在本件；本件只回传占位决策表与档位信号。
 */
sealed class CompressResult {

    /**
     * 压缩落位：存在收窄槽位，且无孤儿配对、无下限越界。
     *
     * @param line 单行决策表。
     * @param savedWidthCells 相对基准总宽省下的格数（整格基准 − 压缩后总宽）。
     */
    data class Compressed(
        val line: CompressedLine,
        val savedWidthCells: Float,
    ) : CompressResult()

    /**
     * 部分压缩：成对标点不配对，或槽位跌破压缩下限已夹取；行可用但须上层核对残篇 / 下限。
     *
     * @param line 单行决策表（孤儿单侧已按半宽回填，下限越界槽已夹到最小占位）。
     * @param reason 部分压缩原因（中文短句，含计数与处置方向，可直接核对）。
     */
    data class PartiallyCompressed(
        val line: CompressedLine,
        val reason: String,
    ) : CompressResult()

    /**
     * 原样：行内无连排点号、无不成对括注，占位未触发任何收窄。
     *
     * @param line 单行决策表（各槽整格回填）。
     * @param reason 未触发压缩的依据（中文短句）。
     */
    data class Unchanged(
        val line: CompressedLine,
        val reason: String,
    ) : CompressResult()

    /**
     * 数据不足 / 规格非法：空行、行宽 ≤ 0、行宽低于压缩下限；上层须先补数据或核对行宽，
     * 不得猜默认值兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : CompressResult()
}
