package io.legado.app.ui.video

/**
 * 字幕单行文本折行的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕上屏前把一条字幕正文按最大行宽折行：中文按字断、西文优先按空格词界断、
 * 无空格西文强制逐字切；行首避头标点随上行拉回（简版避头尾禁则）。折行结果、溢出计数与拒绝原因
 * 全部收口在 [SubtitleWrapState]；切点选取与折行规则归 [SubtitleWrapper]。
 *
 * 〔边界〕纯 Kotlin，无平台依赖；度量口径为 UTF-16 代码单元数（普通 Char 计 1，代理对计 2），
 * 不读字形墨色、字距、行距，那些归后置样式层。产品约束：字幕上屏最多 [SubtitleWrapPolicy.MAX_LINES] 行。
 *
 * 〔职责边界〕字幕文件结构解析归同包 [SubtitleCueState]，时序对齐归 [SubtitleSyncState]，
 * 样式档位归 [SubtitleStyleState]；本件只管「单行文本 → 行集 / 拒绝」的折行决策，互不重叠。
 */

/**
 * 字幕折行集中阈值表；规格切片 01–27 与落文-原文 03–09 均无字幕行宽 / 行数条文，数值为兜底档位
 * （理由写在各项 KDoc），B 段可用真实字幕样本复核后回改本表；调参只改本常量一处。
 */
object SubtitleWrapPolicy {

    /**
     * 默认最大行宽（代码单元数）。
     *
     * 兜底取值理由：规格切片与设计 token 均无字幕单行字数条文；银幕字幕单行通行约 12–16 字（中文按字），
     * 兜底取 16 字覆盖常规台词；行宽也允许接线层按字号档位注入更紧的值。B 段按真机字幕样本复核。
     */
    const val DEFAULT_MAX_LINE_WIDTH: Int = 16

    /**
     * 产品约束：字幕上屏最多行数。
     *
     * 依据：本派单任务书明写「最多行数 = 2 为产品约束」；与解析层 [SubtitleParsePolicy.MAX_TEXT_LINES]
     * （保留原文最多 4 行）口径不同——解析层保真原文换行，本折行层只排上屏两行。
     */
    const val MAX_LINES: Int = 2

    /**
     * 行首避头集（简版禁则）：闭侧句读、闭括号、闭引号、省略号、破折号、百分号不得居行首；
     * 折行后落行首时随上行拉回。
     *
     * 依据：中文排版避头点通行口径；本件只做「不置行首」的简版禁则，不做行尾避尾推移与标点挤压。
     */
    val HEAD_FORBIDDEN: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '》', '」', '』', '】', '〉', '”', '’', '）',
        '…', '—', '%',
    )

    /**
     * 兜底说明登记位：规格无字幕行宽条文，默认行宽为派单规则下的兜底值，非产品规格原值；
     * 最多行数为产品约束。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无字幕单行字数条文；最多两行为本派单产品约束"
}

/**
 * 一行折行结果：行文本与行内字符数。
 *
 * @param text 该行文本；行首 / 行尾空白已裁掉，行内连续空白折叠为单空格
 */
data class SubtitleWrapLine(val text: String) {

    /** 行内字符数（UTF-16 代码单元数，与 [text.length] 同口径）。 */
    val charCount: Int get() = text.length
}

/**
 * 折行结果的封闭状态集合；四个分支覆盖「无需折行 / 已折两行 / 已折多行 / 拒绝」。
 *
 * 〔共同口径〕边界一律走显式分支，不用 null / 默认值静默兜底；溢出字符保留在结果行内并显式计数，
 * 不静默丢字。结果序只依赖原文顺序，不依赖 hash 序。
 */
sealed class SubtitleWrapState {

    /**
     * 无需折行：整段在一行行宽内可容。
     *
     * @param line 单行结果
     */
    data class NoWrapNeeded(val line: SubtitleWrapLine) : SubtitleWrapState()

    /**
     * 已折两行：[first] 为首行，[second] 为次行。
     *
     * @param first 首行文本
     * @param second 次行文本；超出行宽的字符仍保留在次行末尾，不静默丢弃
     * @param truncatedChars 次行超出行宽、未能按行宽安放的字符数；0 表示两行均在行宽内
     * @param overflow 是否存在次行溢出（[truncatedChars] > 0 时为 true）
     */
    data class WrappedTwoLines(
        val first: SubtitleWrapLine,
        val second: SubtitleWrapLine,
        val truncatedChars: Int,
        val overflow: Boolean,
    ) : SubtitleWrapState()

    /**
     * 已折多行：源文本自带换行且物理行数超过 [SubtitleWrapPolicy.MAX_LINES]。
     *
     * @param lines 保留行集（前 [SubtitleWrapPolicy.MAX_LINES] 行），按原文顺序
     * @param lineCount 源文本物理行数（含未保留行）
     * @param truncatedChars 未保留行的字符总数；显式计数，不静默丢字
     */
    data class WrappedMultiLines(
        val lines: List<SubtitleWrapLine>,
        val lineCount: Int,
        val truncatedChars: Int,
    ) : SubtitleWrapState()

    /**
     * 拒绝：空文本 / 行宽非正 / 单字超宽；[reason] 携带非空可读原因。
     */
    data class Rejected(val reason: SubtitleWrapRejectReason) : SubtitleWrapState()
}

/**
 * 折行拒绝原因码封闭集合；边界用显式分支带可读细节，不用 null 兜底。
 */
sealed class SubtitleWrapRejectReason {

    /** 空文本或纯空白：裁掉边缘空白后无字符可折；[detail] 为可读说明。 */
    data class EmptyText(val detail: String) : SubtitleWrapRejectReason()

    /** 行宽非正：[attempted] 为被拒行宽，[detail] 说明方向（0 或负值）。 */
    data class IllegalLineWidth(val attempted: Int, val detail: String) :
        SubtitleWrapRejectReason()

    /**
     * 不可拆单元宽度超行宽：[atomDesc] 为受阻单元描述（如代理对字符），
     * [attemptedWidth] 为被拒行宽，[detail] 为可读说明。
     */
    data class SingleCharTooWide(
        val atomDesc: String,
        val attemptedWidth: Int,
        val detail: String,
    ) : SubtitleWrapRejectReason()
}

/**
 * 折行迁移事件封闭集合；接线层只能把字幕正文与行宽翻译成这里的对象，折行规则全部归
 * [SubtitleWrapper]。
 */
sealed class SubtitleWrapEvent {

    /**
     * 折行请求。
     *
     * @param text 字幕正文（已解码为字符串，IO 由接线层完成）
     * @param maxLineWidth 单行最大代码单元数；非法值（≤0）由折行器判拒绝
     */
    data class WrapRequest(
        val text: String,
        val maxLineWidth: Int,
    ) : SubtitleWrapEvent()
}
