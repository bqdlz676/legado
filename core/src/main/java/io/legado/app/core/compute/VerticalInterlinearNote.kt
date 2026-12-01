package io.legado.app.core.compute

import kotlin.math.ceil

/**
 * 竖排正文双行夹注（小字注）排布纯 JVM 内核（零 Android / ui 依赖，只出栅格决策，不绘制像素）。
 *
 * 〔为什么归 core〕夹注在竖排正文中以半字小注双行并排压入正文留下的字格：注文拆成左右两个
 * 半格宽子列（左行先排、奇偶交替归属），小注字高为正文一半；注文超长时下一注文格块继续排，
 * 双行配对连续不断档。这些是给定注文文本、字格宽与双行容量后的栅格规则判定，不触碰平台
 * `Paint` / `View`、不读皮肤字号谱系；实际列序（右起左行）、半字字形缩放、墨色与辉光归后置
 * 接线层另单消费。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [IndentHierarchy] / [VerticalPunctuationPolicy] 同口径，
 * 不做 px / dp / sp 换算；决策序列与注文逐字对齐，不静默丢字符。
 *
 * 〔分工划界〕
 *  - 与 W143 [IndentHierarchy]：该件定段落首行缩进、引文嵌套层级缩进与对齐方式；本件不定段、
 *    不缩进，只在正文内嵌的注文位上排双行小字；注文随正文段落位后的缩进层级由该件给出。
 *  - 与 W61 [VerticalPunctuationHang] / W126 [VerticalPunctuationCompress]：该两件逐字判标点
 *    悬挂、避头避尾与连排占位压缩；本件不判标点禁则、不做悬挂偏移，注文内标点占位在接线层交
 *    该两件逐字复核；本件只算注文双行分块与子列归属。
 *  - 注音（ruby）横向争位归注音带契约件；本件不排注音、不预留音带宽。
 *
 * 〔边界口径〕注文为空 / 纯空白、字格宽 ≤ 0、双行上限 ≤ 0、单侧容量 ≤ 0、嵌套深度为负或越界、
 * 注文超双行容量，全部落 [InterlinearNoteResult.InsufficientData]；起止标记单边开口落
 * [InterlinearNoteResult.Split]；注文含嵌套括注落 [InterlinearNoteResult.Degraded] 降级单行。
 * 禁 `null` 兜底、禁静默降级、禁空白态。
 */
object VerticalInterlinearNote {

    /** 每个半行子列宽占一个字格的比例：双行并排左右各半格，两半格合占一正文格宽。 */
    const val HALF_LANE_WIDTH_RATIO: Float = 0.5f

    /** 小注字高相对正文的比例：传统夹注小字半字高，两半字高叠放合占一正文格高。 */
    const val HALF_GLYPH_HEIGHT_RATIO: Float = 0.5f

    /** 每个注文格块单侧（左行 / 右行）默认可容小字数：半字高竖排堆叠，一块内每侧一字。 */
    const val DEFAULT_SIDE_CHARS_PER_BLOCK: Int = 1

    /** 嵌套深度默认上限：外层夹注加内层括注两层已足覆盖常见套写，三层以上罕见。 */
    const val DEFAULT_MAX_NEST_LEVEL: Int = 3

    /** 开括注集：嵌套深度扫描用；与 W126 压缩件同字形集，本件只数层数不判占位。 */
    private val OPEN_BRACKETS: Set<Char> = setOf(
        '（', '【', '「', '『', '《', '〈', '〔', '［',
    )

    /** 闭括注 → 对应开括注：配平扫描用；缺配平的闭括号只压深度计数，不吞字符。 */
    private val CLOSE_TO_OPEN: Map<Char, Char> = mapOf(
        '）' to '（', '】' to '【', '」' to '「', '』' to '『', '》' to '《',
        '〉' to '〈', '〕' to '〔', '］' to '［',
    )

    /**
     * 对一条夹注算双行小字排布决策。校验顺序：注文空闸 → 规格闸（字格宽 / 双行上限 / 单侧容量 /
     * 嵌套上限）→ 深度越界闸 → 起止标记配对闸 → 嵌套括注降级闸 → 容量超限闸 → 双行分块。
     * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认注文。
     *
     * @param note 待排注文（纯数据；原文不改写，字符逐字进入子列）。
     * @param config 字格宽 / 双行容量 / 嵌套上限规格；缺省走 [InterlinearNoteConfig.Default]。
     * @return 四态互斥结果：双行排定 / 标记开口未闭合 / 嵌套降级单行 / 数据不足。
     */
    fun plan(
        note: InterlinearNoteInput,
        config: InterlinearNoteConfig = InterlinearNoteConfig.Default,
    ): InterlinearNoteResult {
        // 注文空闸：连可排字符都没有，双行分块无从对齐；空串与全空白同属数据缺失。
        if (note.noteText.isBlank()) {
            return InterlinearNoteResult.InsufficientData(
                "注文为空或纯空白：双行小字缺少可排字符，须上层回传有效注文后再排",
            )
        }
        // 规格闸：字格宽非正，半格子列宽无从折算，属几何非法而非可回退项。
        if (config.cellWidthCells <= 0f) {
            return InterlinearNoteResult.InsufficientData(
                "字格宽为 ${config.cellWidthCells} 格（≤ 0），几何非法；须上层回传有效字格宽",
            )
        }
        // 规格闸：双行上限非正，注文块一块都落不下，属规格非法。
        if (config.maxDoubleLineCells <= 0) {
            return InterlinearNoteResult.InsufficientData(
                "双行上限为 ${config.maxDoubleLineCells} 格（≤ 0），规格非法；须上层回传正双行上限",
            )
        }
        // 规格闸：单侧容量非正，左 / 右子列均无位可容字，同属规格非法。
        if (config.sideCharsPerBlock <= 0) {
            return InterlinearNoteResult.InsufficientData(
                "单侧容量为 ${config.sideCharsPerBlock} 字（≤ 0），规格非法；须上层回传正单侧容量",
            )
        }
        // 规格闸：嵌套深度上限为负属口径错误；零表示不允许任何嵌套。
        if (config.maxNestLevel < 0) {
            return InterlinearNoteResult.InsufficientData(
                "嵌套深度上限为 ${config.maxNestLevel}（负），口径非法；须上层回传非负上限",
            )
        }
        // 深度越界闸：注文自带嵌套层级为负没有对应排版层级，入口即拒。
        if (note.nestLevel < 0) {
            return InterlinearNoteResult.InsufficientData(
                "注文嵌套层级为 ${note.nestLevel}（负，越界）；须上层回传非负层级",
            )
        }
        // 深度越界闸：自带层级超过上限，双行小字内再压一层会叠成乱码，交上层拆注后再排。
        if (note.nestLevel > config.maxNestLevel) {
            return InterlinearNoteResult.InsufficientData(
                "注文嵌套层级 ${note.nestLevel} 超过上限 ${config.maxNestLevel}，双行小字无法承载；" +
                    "须上层拆分嵌套注文后再排",
            )
        }

        // 起止标记配对闸：起 / 止标记只给一侧属开口未闭合，双行块无法整体落位，落 Split。
        val markerMismatch = when {
            note.openMarker != null && note.closeMarker == null ->
                "起止标记开口未闭合：起标记「${note.openMarker}」有开口而缺止标记，须上层补齐止标记"
            note.closeMarker != null && note.openMarker == null ->
                "起止标记闭合无开口：止标记「${note.closeMarker}」有闭合而缺起标记，须上层补起标记"
            else -> null
        }
        if (markerMismatch != null) {
            return InterlinearNoteResult.Split(note = note, reason = markerMismatch)
        }

        // 嵌套括注降级闸：注文文本内出现两层及以上括注，双行半字内层级不可辨，降级为单行小字。
        val innerDepth = bracketDepth(note.noteText)
        if (innerDepth >= NESTED_BRACKET_DEPTH) {
            return InterlinearNoteResult.Degraded(
                note = note,
                reason = "注文含嵌套括注（文本内最大深度 $innerDepth 层 ≥ $NESTED_BRACKET_DEPTH 层），" +
                    "双行小字排不下嵌套层级，降级为单行小字；单行排布坐标由接线层按降级标记落位",
            )
        }

        // 容量超限闸：注文字数超过双行块可容总量，不裁尾、不静默丢字，交上层减注文或加块数。
        val totalSlots = config.maxDoubleLineCells * config.sideCharsPerBlock * 2
        if (note.noteText.length > totalSlots) {
            return InterlinearNoteResult.InsufficientData(
                "注文 ${note.noteText.length} 字超过双行容量 $totalSlots 字" +
                    "（${config.maxDoubleLineCells} 格 × 每侧 ${config.sideCharsPerBlock} 字 × 双行）；" +
                    "须上层精简注文或放宽双行上限",
            )
        }

        return InterlinearNoteResult.Laid(
            note = note,
            cells = splitIntoBlocks(note.noteText, config),
        )
    }

    /**
     * 嵌套括注深度扫描：遇开括注加层、遇闭括注回层，返回文本内出现过的最大深度。
     * 只数层数，不改写字符；配平不上的闭括号把深度压回零，不产生负层。
     */
    private fun bracketDepth(text: String): Int {
        var depth = 0
        var maxDepth = 0
        for (ch in text) {
            when {
                ch in OPEN_BRACKETS -> {
                    depth += 1
                    if (depth > maxDepth) maxDepth = depth
                }
                ch in CLOSE_TO_OPEN -> depth = (depth - 1).coerceAtLeast(0)
            }
        }
        return maxDepth
    }

    /**
     * 双行分块：奇偶交替归子列——偶数下标（0 起）进左行、奇数下标进右行；先左后右填满一块
     * 两侧后再开下一块。每块左右两列等宽半格、同高半字，块内注文与正文占位互不重叠：本块占满
     * 正文格位，锚点正文字符由接线层避让，不在注文子列内叠绘。
     */
    private fun splitIntoBlocks(
        text: String,
        config: InterlinearNoteConfig,
    ): List<NoteBlock> {
        val chars = text.toList()
        val leftLane = chars.filterIndexed { index, _ -> index % 2 == 0 }
        val rightLane = chars.filterIndexed { index, _ -> index % 2 == 1 }
        val blockCount = ceil(leftLane.size.toDouble() / config.sideCharsPerBlock).toInt()
        val blocks = mutableListOf<NoteBlock>()
        for (blockIndex in 0 until blockCount) {
            val from = blockIndex * config.sideCharsPerBlock
            val leftTo = (from + config.sideCharsPerBlock).coerceAtMost(leftLane.size)
            val rightTo = (from + config.sideCharsPerBlock).coerceAtMost(rightLane.size)
            blocks += NoteBlock(
                blockIndex = blockIndex,
                leftLane = leftLane.slice(from until leftTo),
                rightLane = rightLane.slice(from until rightTo),
                laneWidthCells = config.cellWidthCells * HALF_LANE_WIDTH_RATIO,
                glyphHeightRatio = HALF_GLYPH_HEIGHT_RATIO,
                bodyCharReserved = true,
            )
        }
        return blocks
    }

    /** 判定「嵌套括注」的深度门槛：外层一对 + 内层一对即两层，双行半字内不可辨层级。 */
    private const val NESTED_BRACKET_DEPTH: Int = 2
}

/**
 * 待排夹注（不可变纯数据；判定函数只读它）。
 *
 * @param noteText 注文原文；断行 / 避头尾归断行层与标点件，本件只按双行分块。
 * @param nestLevel 注文自带嵌套层级（0 = 顶层）；负值属越界，超过上限属越界。
 * @param openMarker 起止开标记（如 `〔`）；`null` 表示无标记夹注。
 * @param closeMarker 起止闭标记（如 `〕`）；与 [openMarker] 须同时给出或同时缺省。
 * @param anchorBodyChar 锚点正文单字（避让核对用）；只记录归属，不参与注文分块。
 */
data class InterlinearNoteInput(
    val noteText: String,
    val nestLevel: Int = 0,
    val openMarker: Char? = null,
    val closeMarker: Char? = null,
    val anchorBodyChar: Char? = null,
)

/**
 * 双行夹注规格（不可变纯数据；判定函数只读它）。
 *
 * @param cellWidthCells 单字格宽（格，一正文身宽）；非正数属几何非法。
 * @param maxDoubleLineCells 双行块可占正文格数上限；非正数属规格非法。
 * @param maxNestLevel 注文嵌套层级上限；负值属口径错误，零表示不允许嵌套。
 * @param sideCharsPerBlock 每个注文块单侧（左 / 右行）可容小字数；非正数属规格非法。
 */
data class InterlinearNoteConfig(
    val cellWidthCells: Float,
    val maxDoubleLineCells: Int,
    val maxNestLevel: Int,
    val sideCharsPerBlock: Int = VerticalInterlinearNote.DEFAULT_SIDE_CHARS_PER_BLOCK,
) {
    companion object {
        /** 基线规格：一格宽、二十格双行上限、三层嵌套上限、每侧一字。 */
        val Default: InterlinearNoteConfig = InterlinearNoteConfig(
            cellWidthCells = 1f,
            maxDoubleLineCells = 20,
            maxNestLevel = VerticalInterlinearNote.DEFAULT_MAX_NEST_LEVEL,
            sideCharsPerBlock = VerticalInterlinearNote.DEFAULT_SIDE_CHARS_PER_BLOCK,
        )
    }
}

/**
 * 单个注文格块的双行落位决策（不可变纯数据；块下标与分块顺序一致）。
 *
 * @param blockIndex 块下标（0 起），跨块折行时逐块递增，双行配对连续不断档。
 * @param leftLane 左行（偶位下标字符）；半格宽子列，竖排自上而下。
 * @param rightLane 右行（奇位下标字符）；与左行同块同高，末块可能单侧为空。
 * @param laneWidthCells 单侧子列宽（格）= 字格宽 × [VerticalInterlinearNote.HALF_LANE_WIDTH_RATIO]。
 * @param glyphHeightRatio 小注字高相对正文比例；实际字形缩放归接线层。
 * @param bodyCharReserved 本块是否已为正文避让：注文占满本格位，正文锚点不得叠入子列；
 *   实际避让坐标由接线层按此标记落位。
 */
data class NoteBlock(
    val blockIndex: Int,
    val leftLane: List<Char>,
    val rightLane: List<Char>,
    val laneWidthCells: Float,
    val glyphHeightRatio: Float,
    val bodyCharReserved: Boolean,
)

/**
 * 双行夹注封闭结果：双行排定 / 标记未闭合 / 嵌套降级单行 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：半字字形缩放、左右子列实际像素偏移、注文墨色与辉光由后置皮肤 / 接线层
 * 按决策类型取值。
 */
sealed class InterlinearNoteResult {

    /**
     * 双行排定：注文按左右双行分块落位，跨块折行保持双行连续。
     *
     * @param note 排定的注文（回源核对用，原文未改写）。
     * @param cells 逐块双行决策序列（顺序同注文流）。
     */
    data class Laid(
        val note: InterlinearNoteInput,
        val cells: List<NoteBlock>,
    ) : InterlinearNoteResult()

    /**
     * 起止标记未闭合：起 / 止标记只给一侧，双行块无法整体归属；上层须补齐标记后再排。
     *
     * @param note 未能落位的注文。
     * @param reason 缺哪一侧标记与处置要求（中文短句，含标记字，可直接展示核对）。
     */
    data class Split(
        val note: InterlinearNoteInput,
        val reason: String,
    ) : InterlinearNoteResult()

    /**
     * 嵌套降级单行：注文含嵌套括注，双行半字内层级不可辨，已降级为单行小字排布口径；
     * 单行落位坐标由接线层按降级标记另算。
     *
     * @param note 降级的注文。
     * @param reason 触发降级的括注深度与降级口径（中文短句，可直接展示核对）。
     */
    data class Degraded(
        val note: InterlinearNoteInput,
        val reason: String,
    ) : InterlinearNoteResult()

    /**
     * 数据不足 / 规格非法：注文空白、字格宽非正、双行上限非正、单侧容量非正、嵌套上限为负、
     * 深度越界、注文超双行容量；上层须先补数据 / 修规格再排，不得猜默认值兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : InterlinearNoteResult()
}
