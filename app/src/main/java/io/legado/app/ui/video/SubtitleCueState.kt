package io.legado.app.ui.video

/**
 * 字幕文件结构解析的纯状态集合（只做「文本 → cue 列表」的结构解析与坏行容错，不做偏移对齐）。
 *
 * 〔为什么需要本文件〕解析层把一份 SRT / VTT 原文翻译成有序的 [SubtitleParsedCue] 列表，格式无法识别、
 * 整轨倒挂、文件过大等整体障碍落到 [SubtitleParseState.Rejected]；单条坏行不静默丢弃，逐条登记到
 * [SubtitleFault]。时序对齐由同包 [SubtitleSynchronizer] 负责，本文件不持有偏移、不读时钟、不做 IO。
 *
 * 〔边界〕纯 Kotlin，无平台依赖；时间单位一律毫秒（Long）；cue 区间口径为半开区间 `[startMs, endMs)`。
 * 本件模型与对齐层的 `SubtitleCue`（startMs / endMs / textKey）不同：解析层保留原文序号与多行正文，
 * 不承担「按键取回正文」的接线职责。
 */

/**
 * 字幕解析的集中阈值表；规格切片 01–27 与落文-原文 03–09 均无字幕文件解析条文，下列数值为兜底档位
 * （理由写在各项 KDoc），B 段可用真实字幕样本复核后回改本表；调参只改本常量一处。
 */
object SubtitleParsePolicy {

    /**
     * 单轨允许解析的最大 cue 条数；超出后截断后续条目并在结果上标 [SubtitleParseState.capped]。
     *
     * 兜底取值理由：规格切片无字幕轨条数档位；常见长片字幕约 500–900 条，兜底取 1000 条覆盖长片，
     * 超出视为畸形 / 拼贴文件，截断保护解析内存与后续对轨扫描。B 段按真实样本复核。
     */
    const val MAX_CUES: Int = 1_000

    /**
     * 单轨原文允许的最大字节数（UTF-8 编码后）；超限整体拒绝为文件过大，不进入逐条解析。
     *
     * 兜底取值理由：规格切片无字幕文件大小档位；常规字幕文件多在几十 KB，兜底取 512 KiB 一档，
     * 超出视为非字幕文本 / 编码损坏文件。B 段按真实样本复核。
     */
    const val MAX_BYTES: Int = 512 * 1_024

    /**
     * 单条 cue 允许保留的最大文本行数；超出部分截断并记一条行数超限容错。
     *
     * 兜底取值理由：规格切片无字幕行数档位；银幕字幕单条一般 1–2 行，兜底取 4 行覆盖双语 / 换行台词，
     * 超出视为排版损坏的长段。B 段按真实样本复核。
     */
    const val MAX_TEXT_LINES: Int = 4

    /**
     * 兜底说明登记位：规格无字幕文件解析条文，以上三项为派单规则下的兜底档位，非产品规格原值。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底档位：规格无字幕文件解析条文，B 段按真实样本复核"
}

/**
 * 一条解析后的字幕 cue：原文序号、起止毫秒、正文行列表。
 *
 * @param index 原文序号行上的整数；原文缺序号行时取解析顺序号（从 1 起）
 * @param startMs 段起始毫秒（含于半开区间内）
 * @param endMs 段结束毫秒（不含于半开区间内）
 * @param lines 正文行，保留原文换行拆分后的顺序；空行不计入
 */
data class SubtitleParsedCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val lines: List<String>,
) {

    /** 正文合并文本：行之间以换行符连接，供上层直接上屏。 */
    val text: String get() = lines.joinToString("\n")
}

/**
 * 单条坏行的容错记录：行号（1 起，按原文物理行计）+ 原因码 + 可读细节；坏行必须进本清单，禁止静默丢弃。
 *
 * @param lineNo 坏行在原文中的 1 基行号
 * @param reason 容错原因码封闭集合
 * @param detail 可读细节（原文片段 / 起止毫秒等），禁止留空串
 */
data class SubtitleFault(
    val lineNo: Int,
    val reason: SubtitleFaultReason,
    val detail: String,
)

/**
 * 单条坏行原因码封闭集合；逐条带细节，不用 null / 默认值兜底。
 */
sealed class SubtitleFaultReason {

    /** 时间戳格式无法识别（既不匹配 SRT `hh:mm:ss,mmm`，也不匹配 VTT `hh:mm:ss.mmm` / `mm:ss.mmm`）。 */
    object BadTimeFormat : SubtitleFaultReason()

    /** 时间轴行缺少 `-->` 箭头分隔符，无法切出起止时间。 */
    object MissingArrow : SubtitleFaultReason()

    /** 结束毫秒早于或等于起始毫秒（时长倒挂 / 零时长）；该条被剔除，其余条目继续解析。 */
    data class EndBeforeStart(val startMs: Long, val endMs: Long) : SubtitleFaultReason()

    /** 单条正文行数超过 [SubtitleParsePolicy.MAX_TEXT_LINES]；超出行被截断，保留上限内行。 */
    data class OversizeTextLines(val actualLines: Int, val limitLines: Int) : SubtitleFaultReason()
}

/**
 * 整体拒绝原因码封闭集合；整体障碍下不出 cue 列表，原因显式带细节。
 */
sealed class SubtitleRejectReason {

    /** 格式无法识别：首行不是 `WEBVTT` 头，全文件也找不到任何可解析的 SRT / VTT 时间轴。 */
    data class UnrecognizedFormat(val detail: String) : SubtitleRejectReason()

    /** 原文为空或纯空白：没有任何可解析内容。 */
    data class EmptyFile(val detail: String) : SubtitleRejectReason()

    /** 全文件无可识别 cue：存在文本行但没有一条合法时间轴。 */
    data class NoCueRecognized(val detail: String) : SubtitleRejectReason()

    /** 整轨时长倒挂：所有可解析条目均结束早于开始，整轨无法按时间顺序播放。 */
    data class DurationInverted(val detail: String) : SubtitleRejectReason()

    /** 原文字节数超过 [SubtitleParsePolicy.MAX_BYTES]；`actualBytes` 为实测字节数，`limitBytes` 为上限。 */
    data class FileTooLarge(val actualBytes: Int, val limitBytes: Int) : SubtitleRejectReason()
}

/**
 * 解析结果的封闭状态集合。
 *
 * 〔共同口径〕`cues` 为通过校验、按原文出现顺序保存的段表；`capped` 表示已达
 * [SubtitleParsePolicy.MAX_CUES] 上限并截断后续条目。结果序只依赖原文顺序，不依赖 hash 序。
 */
sealed class SubtitleParseState {

    /**
     * 解析完成：无坏行容错（行数超限等已并入容错清单的情形走 [Partial]）。
     *
     * @param cues 合法 cue 列表，按原文顺序
     * @param cueCount cue 条数（等于 `cues.size`，便于上层不取表直接计数）
     * @param firstStartMs 首条起始毫秒；表非空时可用
     * @param lastEndMs 末条结束毫秒；表非空时可用
     * @param capped 是否因条数上限截断
     */
    data class Done(
        val cues: List<SubtitleParsedCue>,
        val cueCount: Int,
        val firstStartMs: Long,
        val lastEndMs: Long,
        val capped: Boolean,
    ) : SubtitleParseState()

    /**
     * 部分容错：存在合法 cue，同时携带逐条登记的坏行清单；坏行不静默丢弃。
     *
     * @param cues 合法 cue 列表，按原文顺序
     * @param faults 坏行容错清单，按行号升序
     * @param capped 是否因条数上限截断
     */
    data class Partial(
        val cues: List<SubtitleParsedCue>,
        val faults: List<SubtitleFault>,
        val capped: Boolean,
    ) : SubtitleParseState()

    /** 整体拒绝：格式无法识别 / 空文件 / 无 cue / 整轨倒挂 / 文件过大；不出 cue 列表。 */
    data class Rejected(val reason: SubtitleRejectReason) : SubtitleParseState()
}

/**
 * 解析迁移事件封闭集合；接线层只能把字幕轨原文翻译成这里的对象，解析规则全部归 [SubtitleCueParser]。
 */
sealed class SubtitleParseEvent {

    /** 解析请求：`source` 为字幕文件原文（已解码为字符串，IO 由接线层完成）。 */
    data class Request(val source: String) : SubtitleParseEvent()
}
