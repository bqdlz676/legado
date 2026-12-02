package io.legado.app.ui.code

/**
 * 代码段种类：离线分词器给每一段连续文本打的语法类别。
 *
 * 为什么存在：渲染 / 补全层按种类取色或选词，本枚举只负责分类口径，不接触颜色值、
 * 不接触编辑器控件；种类集合冻结，新增类别必须同步分段器与单测。
 */
enum class CodeSegmentKind {
    /** 普通文本：标识符、空白、标点等未归入其他类别的内容。 */
    NORMAL,

    /** 语言关键字：与关键字表整词命中的保留字。 */
    KEYWORD,

    /** 字符串字面量：双引号或单引号包裹的文本（含转义引号）。 */
    STRING,

    /** 注释：行注释或块注释。 */
    COMMENT,

    /** 数字字面量：十进制整数或小数。 */
    NUMBER,

    /** 运算符 / 分隔符：固定运算符字符集合中的单个符号。 */
    OPERATOR,
}

/**
 * 一段连续文本的语法分类结果。
 *
 * 偏移口径：半开区间 [start, end)，`text` 为输入原文在该区间上的切片，分段器保证
 * 各段首尾相接、无空洞、无重叠；偏移以 UTF-16 代码单元计，与 Kotlin `String` 下标一致。
 */
data class CodeSegment(
    /** 本段语法种类。 */
    val kind: CodeSegmentKind,
    /** 段起始偏移（含）。 */
    val start: Int,
    /** 段结束偏移（不含）。 */
    val end: Int,
    /** 原文切片，与输入区间一一对应。 */
    val text: String,
) {
    /** 段长度（代码单元数），恒等于 `end - start`。 */
    val length: Int get() = end - start

    init {
        require(start >= 0) { "段起始偏移不能为负：$start" }
        require(end >= start) { "段结束偏移不能小于起始偏移：[$start, $end)" }
    }
}

/**
 * 分段失败原因枚举：纯分词器遇到无法继续切分的畸形输入时显式落分支，
 * 禁止把未闭合串 / 注释静默吞到行尾或文末。
 */
enum class SegmentFailureReason {
    /** 字符串字面量未闭合：引号扫描到文末仍未找到配对引号。 */
    UNCLOSED_STRING,

    /** 块注释未闭合：斜杠星号开场，扫描到文末仍未找到星号斜杠收尾。 */
    UNCLOSED_BLOCK_COMMENT,

    /** 内部不变量被破坏：分段区间与输入长度对账不一致，属防御性兜底分支。 */
    INTERNAL_INCONSISTENCY,
}

/**
 * 分段结果 sealed 接口：完成 / 语言未知回落 / 输入超长拒绝 / 失败，四个分支各自带原因。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方不能拿到 `null` 或默认空段兜底；
 * 每个分支都携带可读原因，便于接线层定位是哪一类输入被退回。
 */
sealed interface SegmentResult {

    /**
     * 分段完成：`segments` 覆盖整段输入，首尾相接无空洞。
     *
     * @property language 归一化后的语言标识（小写别名）。
     * @property segments 有序段序列。
     */
    data class Completed(
        val language: String,
        val segments: List<CodeSegment>,
    ) : SegmentResult

    /**
     * 语言未知回落：语言标识不在支持集内，整段按普通文本切段并在结果里标出，
     * 不抛异常、不静默当成已知语言。
     *
     * @property language 原始语言标识（可能为 null）。
     * @property segments 全部为 [CodeSegmentKind.NORMAL] 的回落段。
     * @property reason 回落原因与支持集口径。
     */
    data class UnknownLanguage(
        val language: String?,
        val segments: List<CodeSegment>,
        val reason: String,
    ) : SegmentResult

    /**
     * 输入超长拒绝：文本长度超过分段器上限，不做分段，直接退回并给出口径。
     *
     * @property length 实际输入长度。
     * @property limit 分段器上限。
     * @property reason 拒绝原因与上限口径。
     */
    data class RejectedTooLong(
        val length: Int,
        val limit: Int,
        val reason: String,
    ) : SegmentResult

    /**
     * 分段失败：畸形输入（未闭合串 / 未闭合块注释等）无法继续切分。
     *
     * @property reason 失败类别。
     * @property detail 可读细节（触发位置或片段），供接线层报错展示。
     */
    data class Failed(
        val reason: SegmentFailureReason,
        val detail: String,
    ) : SegmentResult
}
