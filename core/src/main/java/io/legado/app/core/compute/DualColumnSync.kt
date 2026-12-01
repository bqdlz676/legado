package io.legado.app.core.compute

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * 双栏阅读跨栏连续与对照阅读同步（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：单页内左右两栏的内容分配（栏高一致、栏宽相等、跨栏续行不断句）、
 * 翻页接力顺序（右栏底接下一页左栏顶）、对照模式下两本书按章进度百分比对齐，都是
 * 给定版心几何、字号、行距、断点序列后的算术与边界决策；本件不触碰平台 `Paint` /
 * `View`、不读皮肤谱系，只出「两栏各装到哪个下标、接力光标落在哪、两侧漂移多少」的
 * 决策数据，供接线层逐栏消费。
 *
 * 〔与 W33 / W55 分工〕
 * - W33 [VerticalPaginationBudget] 出竖排单栏页序（每页几列、切点落在哪格）；
 *   W55 [HorizontalPaginationBudget] 出横排单栏页序（每页几行、块切点落在哪段）。
 *   那两件解决「一页之内单栏怎么分页」；本件解决「一页摊开两栏时，内容怎么在左右
 *   两栏之间分配、翻页时两栏按什么顺序接力、两本书并排时进度怎么对齐」。页序仍由
 *   W33 / W55 供给，本件不重复判单行 / 单列容量，只在其结果之上做双栏拆分与对齐。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [VerticalPaginationBudget] /
 * [HorizontalPaginationBudget] 同口径，不做 px / dp / sp 换算；决策序列与原文
 * 逐字对齐，不静默丢字符。无法合法落位的内容落 [DualColumnResult.Detached] 或
 * [DualColumnResult.InsufficientData] 并带非空原因，由上层回排流程显式消费。
 */
object DualColumnSync {

    /**
     * 基准正文字号（px）：栅格一格对应的字身尺寸锚点，与 W33 / W55 同值。
     *
     * 依据：本内核不持 sp→px 换算，行高格数 = 字号 / 本基准 × 行距系数；基准集中此处
     * 定义，分支里不散落魔法字号。
     */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /** CJK 单字占格：横排等宽一字一格；西文窄体收窄归度量端口，本内核按整格估算。 */
    const val CJK_CHAR_CELLS: Float = 1f

    /** 浮点比较容差（格 / 百分比）：容量与漂移量累计误差约 1e-6 量级，留此容差避免「恰好相等」被误判越界。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /** 百分比合法闭区间下限：0f = 开篇。依据：归一化比例的下界即全书起点。 */
    const val PERCENT_MIN: Float = 0f

    /** 百分比合法闭区间上限：1f = 全书末尾。依据：归一化比例的上界即末章末页。 */
    const val PERCENT_MAX: Float = 1f

    /**
     * 对照同步默认容差（百分比差）：两侧进度差 ≤ 此值判 [Synced]，超出则记 [Resynced]
     * 并标漂移量。依据：并排阅读时用户对「两书相差不到 2% 章进度」可接受，超出须显式
     * 提示两侧不同步；容差集中此处，不在调用方散落魔法数。
     */
    const val DEFAULT_SYNC_TOLERANCE: Float = 0.02f

    /**
     * 对一段正文出双栏分配与接力决策。
     *
     * 校验顺序：空正文闸 → 接力起点闸 → 几何闸（版心宽 / 高 / 页边距 / 栏间分隔）→
     * 字号行距闸 → 断句点越界闸 → 逐栏走格。任一非法维度落封闭 sealed 分支，禁 `null`
     * 兜底、禁默认值静默降级。
     *
     * @param text 待分配正文；空串返回 [DualColumnResult.InsufficientData]，不抛异常。
     * @param spec 版心宽高 / 栏间分隔 / 栏内页边距 / 字号 / 行距规格。
     * @param sentenceBreaks 跨栏合法断句点下标（句末位置，0 起始）；左栏末尾须落在其中
     *   最接近容量上限的一处，保证跨栏续行不断句。越界（< 0 或 > 正文长度）落
     *   [DualColumnResult.Detached]。
     * @param startOffset 本摊左栏首字符下标（0 起始，含）；上一摊右栏底的接力光标，
     *   即「右栏底接下一页左栏顶」的入口。
     * @return 四态互斥结果：已同步分配 / 重对齐（带漂移）/ 断裂不可排 / 数据不足。
     */
    fun allocateColumns(
        text: CharSequence,
        spec: DualColumnSpec,
        sentenceBreaks: List<Int>,
        startOffset: Int = 0,
    ): DualColumnResult {
        if (text.isEmpty()) {
            return DualColumnResult.InsufficientData(
                "正文为空：无字符可双栏分配，须上层先补章节正文后再排",
            )
        }
        if (startOffset < 0 || startOffset > text.length) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "接力起点 $startOffset 越界（正文长度 ${text.length}）；" +
                    "须上层回传上一摊右栏底光标，不许猜起点",
            )
        }
        if (startOffset == text.length) {
            return DualColumnResult.InsufficientData(
                "接力起点已在文末（下标 $startOffset = 正文长度 ${text.length}），本摊无剩余内容可排",
            )
        }
        if (spec.pageHeightCells <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "版心高为 ${spec.pageHeightCells} 格（≤ 0），栏高无可用格位；须上层回传有效版心高",
            )
        }
        if (spec.pageWidthCells <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "版心宽为 ${spec.pageWidthCells} 格（≤ 0），栏宽无可用格位；须上层回传有效版心宽",
            )
        }
        if (spec.innerMarginCells < 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "栏内页边距为 ${spec.innerMarginCells} 格（负），几何非法；页边距只允许非负",
            )
        }
        if (spec.gutterCells < 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "栏间分隔为 ${spec.gutterCells} 格（负），几何非法；栏间留白只允许非负",
            )
        }
        if (spec.fontSizePx <= 0f) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "字号为 ${spec.fontSizePx}px（≤ 0），无法折算字身行高；须上层回传有效字号",
            )
        }
        if (spec.lineSpacingRatio <= 0f) {
            return DualColumnResult.InsufficientData(
                "行距系数为 ${spec.lineSpacingRatio}（≤ 0），规格数据非法；须上层回传正行距系数",
            )
        }

        sentenceBreaks.forEachIndexed { index, breakPoint ->
            if (breakPoint < 0 || breakPoint > text.length) {
                return DualColumnResult.Detached(
                    columns = emptyList(),
                    reason = "第 $index 个跨栏断句点 $breakPoint 越界（正文长度 ${text.length}）；" +
                        "断句点须落在 [0, ${text.length}] 闭区间内，须上层回传合法断点序列",
                )
            }
        }

        val usableWidth = spec.pageWidthCells - spec.innerMarginCells * 2
        val usableHeight = spec.pageHeightCells - spec.innerMarginCells * 2
        if (usableWidth <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "版心宽扣栏内页边距后余 $usableWidth 格（≤ 0），栏宽无可用格位",
            )
        }
        if (usableHeight <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "版心高扣栏内页边距后余 $usableHeight 格（≤ 0），栏高无可用格位",
            )
        }

        val columnWidthCells = (usableWidth - spec.gutterCells) / 2
        val columnHeightCells = usableHeight
        if (columnWidthCells <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "栏宽为 $columnWidthCells 格（≤ 0）：版心宽 $usableWidth 扣栏间分隔 ${spec.gutterCells} 后" +
                    "不足两栏；须上层加宽版心 / 缩栏间分隔",
            )
        }
        if (columnHeightCells <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "栏高为 $columnHeightCells 格（≤ 0）：版心高 $usableHeight 扣除页边距后无可用行位",
            )
        }

        val lineHeightCells = (spec.fontSizePx / REF_BODY_FONT_SIZE_PX) * spec.lineSpacingRatio
        val linesPerColumn = floor(columnHeightCells / lineHeightCells).toInt()
        val charsPerLine = floor(columnWidthCells / CJK_CHAR_CELLS).toInt()
        if (linesPerColumn <= 0 || charsPerLine <= 0) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "单列可用 $linesPerColumn 行 × $charsPerLine 字 / 行，一栏放不下一个字；" +
                    "须上层缩字号 / 加栏高栏宽",
            )
        }
        val capacity = linesPerColumn * charsPerLine

        val naturalLeftEnd = min(startOffset + capacity, text.length)
        // 跨栏不断句：左栏末尾取区间 (startOffset, naturalLeftEnd] 内最接近容量上限的一处合法断句点；
        // 区间内无句末断点时退回自然容量末尾（行内断点归 W29 断行层复核，本件不另造句界）。
        val safeLeftEnd = sentenceBreaks
            .filter { it > startOffset && it <= naturalLeftEnd }
            .maxOrNull()
            ?: naturalLeftEnd
        val rightEnd = min(safeLeftEnd + capacity, text.length)

        val leftSlot = ColumnSlot(
            side = ColumnSide.Left,
            startOffset = startOffset,
            endOffset = safeLeftEnd,
            heightCells = columnHeightCells,
            widthCells = columnWidthCells,
        )
        val rightSlot = ColumnSlot(
            side = ColumnSide.Right,
            startOffset = safeLeftEnd,
            endOffset = rightEnd,
            heightCells = columnHeightCells,
            widthCells = columnWidthCells,
        )

        return DualColumnResult.Synced(
            columns = listOf(leftSlot, rightSlot),
            cursor = rightEnd,
        )
    }

    /**
     * 对照阅读：两本书按章进度百分比对齐。
     *
     * 校验顺序：章节数闸 → 百分比有限性闸 → 容差闸 → 越界夹取 → 漂移定级。一侧百分比 /
     * 章节序号越界时停在首末边界并标不同步量（漂移 = 两侧夹取后百分比差），不强行把两侧
     * 拉到同一章。任一非法维度落 sealed 分支，禁 `null` 兜底。
     *
     * @param left 左侧书籍进度快照。
     * @param right 右侧书籍进度快照。
     * @param tolerancePercent 同步容差（百分比差，非负）；缺省取 [DEFAULT_SYNC_TOLERANCE]。
     * @return 四态互斥结果：两侧同容差内 / 越界夹回边界或超容差（带漂移与原因）/ 不可对齐 / 数据不足。
     */
    fun alignComparative(
        left: BookProgress,
        right: BookProgress,
        tolerancePercent: Float = DEFAULT_SYNC_TOLERANCE,
    ): DualColumnResult {
        if (left.chapterCount <= 0 || right.chapterCount <= 0) {
            return DualColumnResult.InsufficientData(
                "两书章节数为 ${left.chapterCount} / ${right.chapterCount}（须均 ≥ 1）；" +
                    "对照对齐须先补齐目录拓扑，禁猜默认章节",
            )
        }
        if (!left.percent.isFinite() || !right.percent.isFinite()) {
            return DualColumnResult.InsufficientData(
                "进度百分比非有限值（左 ${left.percent} / 右 ${right.percent}）；须上层回传有限百分比",
            )
        }
        if (tolerancePercent < 0f) {
            return DualColumnResult.Detached(
                columns = emptyList(),
                reason = "同步容差为 $tolerancePercent（负），规格非法；容差只允许非负",
            )
        }

        val leftClamped = clampPercent(left.percent)
        val rightClamped = clampPercent(right.percent)
        val leftChapter = clampChapter(left.chapterIndex, left.chapterCount)
        val rightChapter = clampChapter(right.chapterIndex, right.chapterCount)

        val leftOutOfBound = left.percent < PERCENT_MIN - SQUEEZE_EPSILON ||
            left.percent > PERCENT_MAX + SQUEEZE_EPSILON ||
            left.chapterIndex < 0 || left.chapterIndex >= left.chapterCount
        val rightOutOfBound = right.percent < PERCENT_MIN - SQUEEZE_EPSILON ||
            right.percent > PERCENT_MAX + SQUEEZE_EPSILON ||
            right.chapterIndex < 0 || right.chapterIndex >= right.chapterCount

        val slots = listOf(
            ColumnSlot(
                side = ColumnSide.Left,
                startOffset = leftChapter,
                endOffset = leftChapter + 1,
                heightCells = 0,
                widthCells = 0,
                alignedPercent = leftClamped,
            ),
            ColumnSlot(
                side = ColumnSide.Right,
                startOffset = rightChapter,
                endOffset = rightChapter + 1,
                heightCells = 0,
                widthCells = 0,
                alignedPercent = rightClamped,
            ),
        )

        val drift = abs(leftClamped - rightClamped)

        if (leftOutOfBound || rightOutOfBound) {
            val sideName = if (leftOutOfBound && rightOutOfBound) "两侧" else if (leftOutOfBound) "左侧" else "右侧"
            return DualColumnResult.Resynced(
                columns = slots,
                drift = drift,
                reason = "${sideName}进度越界，已停在首末章边界（夹取后左 $leftClamped / 右 $rightClamped）；" +
                    "不同步量 $drift，须上层提示用户核对两书版本",
            )
        }

        if (drift > tolerancePercent + SQUEEZE_EPSILON) {
            return DualColumnResult.Resynced(
                columns = slots,
                drift = drift,
                reason = "两侧进度差 $drift 超过容差 $tolerancePercent，各自停在当前章边界，未强行对齐",
            )
        }

        return DualColumnResult.Synced(
            columns = slots,
            cursor = leftChapter,
        )
    }

    /** 百分比夹取到 [PERCENT_MIN, PERCENT_MAX] 闭区间；越界值不静默当合法值入账。 */
    private fun clampPercent(percent: Float): Float =
        percent.coerceIn(PERCENT_MIN, PERCENT_MAX)

    /** 章节序号夹取到 [0, chapterCount - 1] 闭区间；越界停在首章 / 末章边界。 */
    private fun clampChapter(index: Int, chapterCount: Int): Int =
        index.coerceIn(0, chapterCount - 1)
}

/** 栏位：左栏先排，右栏接力；翻页顺序为右栏底 → 下一摊左栏顶。 */
enum class ColumnSide {
    /** 左栏：本摊先排，承接上一摊右栏底的接力光标。 */
    Left,

    /** 右栏：本摊后排，其末尾下标即下一摊左栏顶的接力光标。 */
    Right,
}

/**
 * 双栏版面规格（不可变纯数据；判定函数只读它，不就地改任何字段）。
 *
 * @param pageWidthCells 版心宽（格，已扣页面外框）；≤ 0 属非法几何。
 * @param pageHeightCells 版心高（格，已扣页面外框）；≤ 0 属非法几何。
 * @param gutterCells 栏间分隔宽（格，左右两栏之间留白）；只允许非负。
 * @param innerMarginCells 栏内页边距（格，版心四周与栏内文字之间留白）；只允许非负。
 * @param fontSizePx 正文字号（px）；≤ 0 属非法几何。
 * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；≤ 0 属规格数据非法。
 */
data class DualColumnSpec(
    val pageWidthCells: Int,
    val pageHeightCells: Int,
    val gutterCells: Int,
    val innerMarginCells: Int,
    val fontSizePx: Float,
    val lineSpacingRatio: Float,
)

/**
 * 对照阅读一侧书籍的进度快照（不可变纯数据）。
 *
 * @param percent 章进度百分比，闭区间 [0f, 1f]；越界由对齐函数夹取并标漂移量。
 * @param chapterCount 章节总数；必须 ≥ 1，0 属数据不足。
 * @param chapterIndex 当前 0 起始章节序号；越界由对齐函数夹到首末章边界。
 */
data class BookProgress(
    val percent: Float,
    val chapterCount: Int,
    val chapterIndex: Int,
)

/**
 * 单栏内容槽位（不可变纯数据）。
 *
 * 分配模式下各字段口径：[startOffset] / [endOffset] 为原文下标（含首、不含尾），
 * [heightCells] / [widthCells] 为本栏几何格数；对照模式下 [startOffset] /
 * [endOffset] 记夹取后章节序号与其后一位，[alignedPercent] 记夹取后落点百分比，
 * 几何格数记 0（对照并排不占文字栏容量，归接线层另单）。
 *
 * @param side 栏位（左 / 右）。
 * @param startOffset 起点下标（分配：原文含首；对照：章节序号）。
 * @param endOffset 终点下标（分配：原文不含尾；对照：章节序号 + 1）。
 * @param heightCells 栏高（格；左右栏一致；对照模式记 0）。
 * @param widthCells 栏宽（格；左右栏相等；对照模式记 0）。
 * @param alignedPercent 对照模式夹取后落点百分比；分配模式记 0f。
 */
data class ColumnSlot(
    val side: ColumnSide,
    val startOffset: Int,
    val endOffset: Int,
    val heightCells: Int,
    val widthCells: Int,
    val alignedPercent: Float = 0f,
)

/**
 * 双栏 / 对照同步封闭结果：已同步 / 重对齐 / 断裂不可排 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：栏间分隔线绘制、栏内留白像素值、对照双栏并排框由后置皮肤 /
 * 接线层按决策类型取值；本件只出分配与对齐决策数据。
 */
sealed class DualColumnResult {

    /**
     * 已同步：双栏分配完成且接力连续，或对照两侧进度差在容差内。
     *
     * @param columns 左右两栏槽位（顺序：左、右）。
     * @param cursor 接力光标：分配模式 = 右栏末尾原文下标（下一摊左栏顶接此值）；
     *   对照模式 = 左侧夹取后章节序号。
     */
    data class Synced(
        val columns: List<ColumnSlot>,
        val cursor: Int,
    ) : DualColumnResult()

    /**
     * 重对齐：一侧越界被夹回首末边界，或两侧漂移超容差；已停在可渲染边界并带不同步量。
     *
     * @param columns 左右两栏槽位（越界侧已夹取到边界）。
     * @param drift 不同步量（夹取后两侧百分比差，非负）。
     * @param reason 重对齐成因与边界依据（中文短句，含数值，可直接展示核对）。
     */
    data class Resynced(
        val columns: List<ColumnSlot>,
        val drift: Float,
        val reason: String,
    ) : DualColumnResult()

    /**
     * 断裂不可排：几何非法、断句点越界、容差为负；双栏无法出合法槽位，上层必须走
     * 提示 / 人工回排分支，不得把本态解释为「已分配」。
     *
     * @param columns 断裂时为空列表；保留字段位供上层统一取栏位。
     * @param reason 不可排成因（中文短句，含数值与处置方向）。
     */
    data class Detached(
        val columns: List<ColumnSlot>,
        val reason: String,
    ) : DualColumnResult()

    /**
     * 数据不足 / 规格非法：空正文、章节数为 0、百分比非有限值、行距系数非正；
     * 上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : DualColumnResult()
}
