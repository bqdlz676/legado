package io.legado.app.ui.video

/**
 * 字幕文本按可用行宽「权重」断行的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕上屏前把一条字幕正文按字符宽度权重装进至多两行：全角字符记 2 权重、
 * 半角字符记 1 权重；断行切点优先取最近空白，其次取标点后，都没有才按字符硬断；行数达上限
 * 仍溢出时末行省略并显式标记。断行结果、实际行宽权重与拒绝原因全部收口在 [SubtitleLineWrapState]；
 * 切点选取与装字规则归 [SubtitleLineWrapper]。
 *
 * 〔边界〕纯 Kotlin、零平台依赖；度量口径为字符权重（非 UTF-16 代码单元、非实测字形墨宽），
 * 不读字号、字距、行距、衬托色，那些归后置样式层（同包 [SubtitleStyleState] / [SubtitlePresetState]）。
 *
 * 〔职责边界〕字幕文件结构解析归 [SubtitleCueState]，时序对齐归 [SubtitleSyncState]，
 * 轨选择归 [SubtitleTrackState]；本件只管「正文 × 行宽权重 × 行数上限 → 行集 / 拒绝」的几何断行，
 * 不消费字号 12–32sp、行数 1–5 等样式预设阈值（W22 分域见交接报告）。
 */

/**
 * 字幕断行集中阈值表；规格切片 01–27 与 `docs/落文-设计规格.md` 均无字幕行宽 / 行数 / 字数条文，
 * 下列数值除行数上限外均为兜底档位（理由写在各项 KDoc），B 段可用真实字幕样本复核后回改本表；
 * 调参只改本常量一处。
 */
object SubtitleLineWrapPolicy {

    /**
     * 行数下限（含）：请求传入的行数上限小于本值判 [SubtitleLineWrapRejectReason.IllegalLineCountLimit]。
     *
     * 兜底取值理由：规格无条文；单行是可显示的最小行数，0 行或负行没有可落字的版面。
     */
    const val MIN_LINES: Int = 1

    /**
     * 行数上限（含）：字幕上屏至多本值行；请求传入的行数上限大于本值判非法。
     *
     * 依据：本派单任务书明写「至多两行」为产品约束；与样式预设层 `SubtitlePresetPolicy.MAX_LINES_MAX = 5`
     * （设置项允许 1–5 行）口径不同——预设层是用户可选档位，本几何断行层按上屏硬约束收为两行。
     */
    const val MAX_LINES: Int = 2

    /**
     * 默认单行最大行宽权重（半角字身为 1 权重单位）。
     *
     * 兜底取值理由：规格切片与设计 token 均无字幕单行字数 / 宽度条文；银幕字幕单行通行约 12–16 字
     * （中文按字），全角记 2 权重，16 权重约合 8 个全角汉字或 16 个半角字符；行宽也允许接线层按
     * 字号档位注入更紧的值。B 段按真机字幕样本复核。
     */
    const val DEFAULT_MAX_LINE_WEIGHT: Int = 16

    /**
     * 文本硬上限（权重和，含）：整段字幕权重超过本值判 [SubtitleLineWrapRejectReason.TextOverHardLimit]，
     * 不在上屏前处理无限长串。
     *
     * 兜底取值理由：规格无条文；取「两行 × 默认行宽权重 16」再加 16 权重余量（48 ≈ 24 全角字 /
     * 48 半角字符），覆盖常规台词后仍可拦截异常超长串；是否收紧待 B 段按样本复核。
     */
    const val MAX_TEXT_WEIGHT: Int = 48

    /**
     * 全角字符权重：CJK 汉字、假名、谚文、全角标点、全角拉丁 / 数字、宽 emoji 记本值。
     *
     * 取值依据：等宽排版惯例，全角字占两个半角字身；本件以半角字身为 1 权重单位，全角记 2。
     * 非实测字形墨宽，窄体收窄、字距调整归接线层度量端口。
     */
    const val WEIGHT_FULL_WIDTH: Int = 2

    /**
     * 半角字符权重：拉丁字母、数字、半角标点、空格记本值。
     *
     * 取值依据：半角字身为本件权重单位 1；与 [WEIGHT_FULL_WIDTH] 成对出现，不混用代码单元口径。
     */
    const val WEIGHT_HALF_WIDTH: Int = 1

    /**
     * 末行省略标记：行数达上限仍溢出时，末行末尾追加本标记并置 `ellipsized = true`。
     *
     * 依据：中文通行省略号「…」；标记权重按全角处理（见 [SubtitleLineWrapper] 内省略号拟合）。
     */
    const val ELLIPSIS: String = "…"

    /**
     * 兜底说明登记位：规格无字幕行宽 / 字数条文，默认行宽权重与硬上限为派单规则下的兜底值，
     * 非产品规格原值；至多两行为本派单产品约束。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无字幕单行宽度 / 字数条文；至多两行为本派单产品约束"
}

/**
 * 一行断行结果：行文本与该行实际宽度权重。
 *
 * @param text 该行文本；行首 / 行尾空白已裁掉，行内连续空白折叠为单空格
 * @param weight 该行字符权重和（全角 2、半角 1，与 [SubtitleLineWrapPolicy] 口径一致）
 */
data class SubtitleLineWrapLine(val text: String, val weight: Int)

/**
 * 断行结果的封闭状态集合；两个分支覆盖「已断行 / 拒绝」，边界一律走显式分支，不用 null 兜底。
 *
 * 〔共同口径〕结果序只依赖原文顺序，不依赖 hash 序；同一输入多次裁决必得同一结果（幂等、确定）。
 */
sealed class SubtitleLineWrapState {

    /**
     * 已断行：正文按行宽权重装入 [lines]（1 或 2 行）。
     *
     * @param lines 行集，按原文顺序；行数 ≤ 请求的行数上限
     * @param totalWeight 保留文本的权重和（省略时不含被截掉的溢出字符）
     * @param ellipsized 末行是否已追加省略标记；true 表示仍有未上屏的溢出字符
     * @param overflowWeight 未上屏溢出部分的权重；0 表示全部落入行集
     */
    data class Wrapped(
        val lines: List<SubtitleLineWrapLine>,
        val totalWeight: Int,
        val ellipsized: Boolean,
        val overflowWeight: Int,
    ) : SubtitleLineWrapState()

    /**
     * 拒绝：非法输入或超硬边界；[reason] 携带非空可读原因与受阻细节。
     */
    data class Rejected(val reason: SubtitleLineWrapRejectReason) : SubtitleLineWrapState()
}

/**
 * 断行拒绝原因码封闭集合；每个分支带可读细节，不用 null / 默认值静默降级。
 */
sealed class SubtitleLineWrapRejectReason {

    /** 空文本或纯空白：裁掉边缘空白后无字符可断；[detail] 为可读说明。 */
    data class EmptyText(val detail: String) : SubtitleLineWrapRejectReason()

    /** 行宽权重非正：[attempted] 为被拒行宽，[detail] 说明方向（0 或负值）。 */
    data class IllegalLineWidth(val attempted: Int, val detail: String) :
        SubtitleLineWrapRejectReason()

    /** 行数上限非法：[attempted] 为被拒行数，[detail] 说明越出 [SubtitleLineWrapPolicy.MIN_LINES]…[SubtitleLineWrapPolicy.MAX_LINES] 的方向。 */
    data class IllegalLineCountLimit(val attempted: Int, val detail: String) :
        SubtitleLineWrapRejectReason()

    /** 文本超硬上限：[weight] 为实测权重和，[limit] 为 [SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT]，[detail] 为可读说明。 */
    data class TextOverHardLimit(
        val weight: Int,
        val limit: Int,
        val detail: String,
    ) : SubtitleLineWrapRejectReason()

    /** 不可拆单元权重超行宽：[atomDesc] 为受阻单元描述（如全角字 / 代理对字符），[attemptedWidth] 为被拒行宽，[detail] 为可读说明。 */
    data class SingleCharTooWide(
        val atomDesc: String,
        val attemptedWidth: Int,
        val detail: String,
    ) : SubtitleLineWrapRejectReason()
}

/**
 * 断行迁移事件封闭集合；接线层只能把字幕正文与约束翻译成这里的对象，断行规则全部归
 * [SubtitleLineWrapper]。
 */
sealed class SubtitleLineWrapEvent {

    /**
     * 断行请求。
     *
     * @param text 字幕正文（已解码为字符串，IO 由接线层完成）
     * @param maxLineWeight 单行最大权重；非法值（≤0）由断行器判拒绝
     * @param maxLines 行数上限；越出 [SubtitleLineWrapPolicy.MIN_LINES]…[SubtitleLineWrapPolicy.MAX_LINES] 判非法
     * @param allowEllipsis 行数达上限仍溢出时是否在末行追加省略标记；false 时溢出字符保留在末行并显式计溢出权重
     */
    data class WrapRequest(
        val text: String,
        val maxLineWeight: Int,
        val maxLines: Int = SubtitleLineWrapPolicy.MAX_LINES,
        val allowEllipsis: Boolean = true,
    ) : SubtitleLineWrapEvent()
}
