package io.legado.app.ui.code

/**
 * 行分类封闭集：代码行 / 注释行 / 空白行；无法归入三类的行不落本枚举，直接进拒绝分支。
 *
 * 为什么用封闭枚举：分类口径必须固定为三值，避免调用方把「认不出」的行默认算成代码行
 * 或注释行而悄悄抬高 / 压低密度。
 */
enum class CommentLineCategory {

    /** 代码行：除去行首行尾空白后含可执行代码内容（含字符串字面量行）。 */
    CODE,

    /** 注释行：行注释、块注释整行或跨行块注释内的续行。 */
    COMMENT,

    /** 空白行：整行只含空格 / Tab / 回车等空白字符。 */
    BLANK,
}

/**
 * 注释密度统计拒绝原因枚举：四类边界各进一个 sealed 分支，不抛裸异常、不补默认密度。
 *
 * 为什么用枚举：拒绝类别必须供 `when` 穷尽判定；接线层按类别分别展示提示或剔除，
 * 可读细节另由 [CommentDensityState.Rejected.detail] 携带。
 */
enum class DensityRejectReason {

    /** 行集为空：入参 `lines` 长度为 0，没有可统计对象。 */
    EMPTY_SET,

    /** 行类型未知：行内出现不可信字符（NUL 或其他控制字符），无法判为代码 / 注释 / 空白。 */
    UNKNOWN_LINE_TYPE,

    /** 非空白行为 0：整批全空白行，密度分母为 0，禁止除零兜底出 0 密度。 */
    ZERO_NON_BLANK,

    /** 行数超上限：入参行数超过 [CommentDensityConfig.maxLines]，拒绝整批统计。 */
    OVER_LIMIT,
}

/**
 * 注释密度统计记录：三类行数与派生口径，不可变纯数据。
 *
 * 为什么单独成记录：分母（非空白行）与总行数由三类计数派生，集中在一处计算，
 * 避免状态分支里各写一份加法口径。
 *
 * @property codeLines 代码行数。
 * @property commentLines 注释行数（密度分子）。
 * @property blankLines 空白行数；不计入密度分母。
 */
data class CommentDensityStats(
    val codeLines: Int,
    val commentLines: Int,
    val blankLines: Int,
) {

    /** 非空白行：代码行 + 注释行；注释密度的分母。 */
    val nonBlankLines: Int
        get() = codeLines + commentLines

    /** 总行数：代码 + 注释 + 空白三类之和。 */
    val totalLines: Int
        get() = codeLines + commentLines + blankLines
}

/**
 * 注释密度统计 sealed 状态：达标 / 偏低 / 拒绝，外加分析前脚手架态 [Idle]。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认密度兜底；
 * 偏低态必须携带阈值，禁止静默不报阈值。本件只做「逐行分类 → 三类计数 → 千分比密度」
 * 的决策数据，不碰编辑器绘制、不碰词法高亮。
 */
sealed interface CommentDensityState {

    /** 尚未分析：初始态或 [CommentDensityEvent.Reset] 之后，不携带统计结果。 */
    object Idle : CommentDensityState

    /**
     * 配置已应用：[CommentDensityEvent.ApplyConfig] 后的脚手架态，携带生效配置，
     * 供后续 [CommentDensityEvent.AnalyzeLines] 复用，不在此入口产生统计结果。
     *
     * @property config 已生效的密度配置。
     */
    data class ConfigApplied(
        val config: CommentDensityConfig,
    ) : CommentDensityState

    /**
     * 达标：密度 ≥ 阈值，携带千分比密度与总行数。
     *
     * @property densityPerMille 注释密度千分比（注释行 × 1000 ÷ 非空白行，四舍五入）。
     * @property totalLines 总行数（含空白行）。
     * @property stats 三类行数记录。
     */
    data class MeetsThreshold(
        val densityPerMille: Int,
        val totalLines: Int,
        val stats: CommentDensityStats,
    ) : CommentDensityState

    /**
     * 偏低：密度 < 阈值；必须同时携带实际密度与所用阈值，禁止静默降级为达标。
     *
     * @property densityPerMille 实际注释密度千分比（四舍五入）。
     * @property thresholdPerMille 触发偏低判定的阈值千分比（来自配置）。
     * @property stats 三类行数记录。
     */
    data class LowComment(
        val densityPerMille: Int,
        val thresholdPerMille: Int,
        val stats: CommentDensityStats,
    ) : CommentDensityState

    /**
     * 拒绝：行集空 / 行类型未知 / 非空白行为 0 / 行数超上限；不折算密度，交接线层报错。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际行数 / 越界行数 / 非法字符码元 / 成因），供展示核对。
     * @property stats 已累计到拒绝前的三类行数；无法累计时为 null。
     */
    data class Rejected(
        val reason: DensityRejectReason,
        val detail: String,
        val stats: CommentDensityStats? = null,
    ) : CommentDensityState
}

/**
 * 注释密度统计状态机事件：驱动 [CommentDensityCounter]
 * 在 [CommentDensityState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道逐行分类规则细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface CommentDensityEvent {

    /**
     * 统计一批行：按当前配置（无配置态时取默认配置）逐行分类累计并落达标 / 偏低 / 拒绝态。
     *
     * @property lines 待统计行序列；顺序只影响逐行细节记录，不影响三类合计。
     */
    data class AnalyzeLines(
        val lines: List<String>,
    ) : CommentDensityEvent

    /**
     * 应用配置：替换后续统计所用的阈值千分比与行数上限。
     *
     * @property config 待生效的密度配置。
     */
    data class ApplyConfig(
        val config: CommentDensityConfig,
    ) : CommentDensityEvent

    /** 复位：回到 [CommentDensityState.Idle]，清空上一轮统计结果与已应用配置。 */
    object Reset : CommentDensityEvent
}

/**
 * 注释密度配置（不可变纯数据；统计函数只读它）。
 *
 * 为什么存在：密度阈值千分比与行数上限两处口径集中一处，散落在统计器里的魔法数一律视为
 * 缺陷；兜底默认值挂在伴生对象，校验与测试共用同一口径。
 *
 * @property thresholdPerMille 达标阈值千分比：实际密度 ≥ 该值为达标，低于为偏低。
 * @property maxLines 单批行数上限；超过即拒绝，不逐行继续累计。
 */
data class CommentDensityConfig(
    val thresholdPerMille: Int,
    val maxLines: Int,
) {

    companion object {

        /**
         * 默认阈值千分比：100‰（每 10 行非空白行至少 1 行注释）。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与
         * `docs/落文-原文-04-八项新功能.md`，关键词「注释密度 / 注释行 / 千分比 /
         * commentDensity」零命中；既有「密度」命中均为 3D 标签密度与星等密度，与代码
         * 注释无关。100‰ 取通行代码评审注释率参考档（约 10%）；规格后续给出编辑器注释口径
         * 时，本默认值须同步一处。
         */
        const val DEFAULT_THRESHOLD_PER_MILLE: Int = 100

        /**
         * 默认单批行数上限：5000 行。
         *
         * 兜底理由（W21）：规格未登记源码批量统计上限；5000 行覆盖单文件与小型片段，
         * 超界即拒绝以防止超长输入把逐行分类成本顶满；取值可在配置层按场景调整。
         */
        const val DEFAULT_MAX_LINES: Int = 5000

        /** 默认配置：阈值 100‰、上限 5000 行。 */
        val default: CommentDensityConfig = CommentDensityConfig(
            thresholdPerMille = DEFAULT_THRESHOLD_PER_MILLE,
            maxLines = DEFAULT_MAX_LINES,
        )
    }
}
