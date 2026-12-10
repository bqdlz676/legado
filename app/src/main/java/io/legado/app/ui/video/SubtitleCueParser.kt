package io.legado.app.ui.video

/**
 * 字幕文件结构解析的纯函数裁决器（不接播放器实例、不碰偏移对齐与 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「原文 → cue 列表 / 容错清单 / 整体拒绝」的裁决收口在 [parse]：识别 SRT
 * （`hh:mm:ss,mmm --> hh:mm:ss,mmm`）与 VTT（`hh:mm:ss.mmm`，首行为 `WEBVTT` 头，兼容 `mm:ss.mmm`
 * 短格式）；跳过空行与序号行；坏行逐条记入容错清单并带行号与原因；起止倒挂只剔除该条、继续其余；
 * 超条数上限截断并标 `capped`；全文件无可识别 cue 才整体拒绝。本件只做结构解析，偏移对齐归
 * [SubtitleSynchronizer]。
 *
 * 〔纯净度承诺〕纯函数：无 IO、无随机、无可变全局；同一原文多次解析必得同一结果，结果序按原文出现顺序，
 * 不依赖 hash 序。非法输入不抛异常，返回 [SubtitleParseState.Rejected] 或带容错的 [SubtitleParseState.Partial]。
 */
object SubtitleCueParser {

    /** 时间戳正则：可选小时 `hh:`，分钟 `mm`，秒 `ss`，分隔符逗号（SRT）或点（VTT），三位毫秒。 */
    private val TIMESTAMP_RE = Regex("^(\\d{1,2}:)?(\\d{1,2}):(\\d{2})[.,](\\d{3})$")

    /** 纯序号行：整行一个非负整数（SRT 块首序号）。 */
    private val SEQUENCE_RE = Regex("^\\d+$")

    /** VTT 头标记：首行以 `WEBVTT` 起始（忽略大小写与前导空白）。 */
    private const val VTT_HEADER_PREFIX = "WEBVTT"

    /**
     * 纯函数入口：解析一份字幕原文，返回封闭解析状态。
     *
     * @param source 已解码的字幕文件原文；空 / 纯空白、超字节上限整体拒绝，不抛异常
     */
    fun parse(source: String): SubtitleParseState {
        if (source.isBlank()) {
            return SubtitleParseState.Rejected(
                SubtitleRejectReason.EmptyFile("原文为空或纯空白，无可解析内容"),
            )
        }
        val actualBytes = source.toByteArray(Charsets.UTF_8).size
        if (actualBytes > SubtitleParsePolicy.MAX_BYTES) {
            return SubtitleParseState.Rejected(
                SubtitleRejectReason.FileTooLarge(actualBytes, SubtitleParsePolicy.MAX_BYTES),
            )
        }

        val lines = normalizeLines(source)
        val isVttHeader = lines.firstOrNull { it.isNotBlank() }
            ?.trimStart()
            ?.startsWith(VTT_HEADER_PREFIX, ignoreCase = true) == true
        val hasAnyArrow = lines.any { it.contains("-->") }

        val cues = mutableListOf<SubtitleParsedCue>()
        val faults = mutableListOf<SubtitleFault>()
        var capped = false
        var autoIndex = 0

        var i = 0
        while (i < lines.size) {
            val lineNo = i + 1
            val raw = lines[i]
            if (raw.isBlank()) {
                i++
                continue
            }
            if (isVttHeader && lineNo == headerLineNo(lines)) {
                i++
                continue
            }
            if (raw.trim() == "NOTE") {
                i = skipNoteBlock(lines, i)
                continue
            }

            // 块首识别：序号行 / VTT 标识符行 → 取下一行作为时间轴行；其余按时间轴行处理。
            var timingIdx = i
            var declaredIndex: Int? = null
            when {
                raw.contains("-->") -> Unit
                SEQUENCE_RE.matches(raw.trim()) -> {
                    declaredIndex = raw.trim().toIntOrNull()
                    timingIdx = i + 1
                }
                else -> {
                    // 非序号、非时间轴：若下一行是时间轴行则视为 VTT 标识符行，否则记缺箭头坏行。
                    if (i + 1 < lines.size && lines[i + 1].contains("-->")) {
                        timingIdx = i + 1
                    } else {
                        faults += SubtitleFault(
                            lineNo = lineNo,
                            reason = SubtitleFaultReason.MissingArrow,
                            detail = "非时间轴行且下一行无箭头：${raw.trim()}",
                        )
                        i++
                        continue
                    }
                }
            }

            if (timingIdx >= lines.size) {
                faults += SubtitleFault(
                    lineNo = lineNo,
                    reason = SubtitleFaultReason.MissingArrow,
                    detail = "序号行后缺少时间轴行：${raw.trim()}",
                )
                break
            }

            val timingRaw = lines[timingIdx]
            val timingLineNo = timingIdx + 1
            if (!timingRaw.contains("-->")) {
                faults += SubtitleFault(
                    lineNo = timingLineNo,
                    reason = SubtitleFaultReason.MissingArrow,
                    detail = "时间轴行缺少 --> 箭头：${timingRaw.trim()}",
                )
                i = timingIdx + 1
                continue
            }

            val timestamp = splitTiming(timingRaw)
            if (timestamp == null) {
                faults += SubtitleFault(
                    lineNo = timingLineNo,
                    reason = SubtitleFaultReason.BadTimeFormat,
                    detail = "时间轴行无法切分出起止时间：${timingRaw.trim()}",
                )
                i = skipTextUntilBlank(lines, timingIdx)
                continue
            }
            val startMs = parseTimestamp(timestamp.first)
            val endMs = parseTimestamp(timestamp.second)
            if (startMs == null || endMs == null) {
                faults += SubtitleFault(
                    lineNo = timingLineNo,
                    reason = SubtitleFaultReason.BadTimeFormat,
                    detail = "时间戳格式错误（start=${timestamp.first.trim()}, end=${timestamp.second.trim()}）",
                )
                i = skipTextUntilBlank(lines, timingIdx)
                continue
            }
            if (endMs <= startMs) {
                faults += SubtitleFault(
                    lineNo = timingLineNo,
                    reason = SubtitleFaultReason.EndBeforeStart(startMs, endMs),
                    detail = "结束 ${endMs}ms 不晚于起始 ${startMs}ms，该条剔除",
                )
                i = skipTextUntilBlank(lines, timingIdx)
                continue
            }

            if (cues.size >= SubtitleParsePolicy.MAX_CUES) {
                capped = true
                break
            }

            val textLines = collectTextLines(lines, timingIdx)
            val cappedLines = capTextLines(textLines, timingLineNo, faults)
            autoIndex++
            cues += SubtitleParsedCue(
                index = declaredIndex ?: autoIndex,
                startMs = startMs,
                endMs = endMs,
                lines = cappedLines,
            )
            i = skipTextUntilBlank(lines, timingIdx)
        }

        return buildResult(cues, faults, capped, isVttHeader, hasAnyArrow)
    }

    /** 归一换行：CRLF / CR 统一为 LF，再按 LF 切分；保留原文物理行号口径。 */
    private fun normalizeLines(source: String): List<String> =
        source.replace("\r\n", "\n").replace("\r", "\n").split("\n")

    /** WEBVTT 头所在的 1 基行号；无空白干扰时即第一非空行。 */
    private fun headerLineNo(lines: List<String>): Int =
        lines.indexOfFirst { it.isNotBlank() } + 1

    /** 跳过 NOTE 注释块：从当前行起读到下一个空行为止，返回块后行下标。 */
    private fun skipNoteBlock(lines: List<String>, start: Int): Int {
        var j = start + 1
        while (j < lines.size && lines[j].isNotBlank()) j++
        return j
    }

    /** 按 `-->` 切分起止时间轴；左右两段都非空才返回，否则 null。 */
    private fun splitTiming(timingRaw: String): Pair<String, String>? {
        val parts = timingRaw.split("-->")
        if (parts.size != 2) return null
        val left = parts[0].trim()
        val right = parts[1].trim()
        if (left.isEmpty() || right.isEmpty()) return null
        // 右端可能带 VTT 位置设置（如 `align:start position:0%`），取首个空白分隔 token。
        val endToken = right.split(Regex("\\s+")).firstOrNull().orEmpty()
        return left to endToken
    }

    /** 解析单个时间戳为毫秒；格式非法 / 时分秒越界返回 null。 */
    private fun parseTimestamp(token: String): Long? {
        val match = TIMESTAMP_RE.matchEntire(token) ?: return null
        val hoursPart = match.groupValues[1]
        val hours = if (hoursPart.isEmpty()) 0L else hoursPart.removeSuffix(":").toLongOrNull() ?: return null
        val minutes = match.groupValues[2].toLongOrNull() ?: return null
        val seconds = match.groupValues[3].toLongOrNull() ?: return null
        val millis = match.groupValues[4].toLongOrNull() ?: return null
        if (hours > 99L || minutes > 59L || seconds > 59L || millis > 999L) return null
        return hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis
    }

    /** 收集时间轴行之后的正文行：读到空行或下一块首（序号行 / 时间轴行）为止。 */
    private fun collectTextLines(lines: List<String>, timingIdx: Int): List<String> {
        val text = mutableListOf<String>()
        var j = timingIdx + 1
        while (j < lines.size) {
            val candidate = lines[j]
            if (candidate.isBlank()) break
            if (candidate.contains("-->")) break
            if (SEQUENCE_RE.matches(candidate.trim()) && j + 1 < lines.size && lines[j + 1].contains("-->")) break
            text += candidate.trimEnd()
            j++
        }
        return text
    }

    /** 行数超限截断：超出 [SubtitleParsePolicy.MAX_TEXT_LINES] 的部分剔除并记容错；返回保留行。 */
    private fun capTextLines(
        textLines: List<String>,
        timingLineNo: Int,
        faults: MutableList<SubtitleFault>,
    ): List<String> {
        val limit = SubtitleParsePolicy.MAX_TEXT_LINES
        if (textLines.size <= limit) return textLines
        faults += SubtitleFault(
            lineNo = timingLineNo,
            reason = SubtitleFaultReason.OversizeTextLines(textLines.size, limit),
            detail = "正文 ${textLines.size} 行超过上限 $limit 行，截断保留前 $limit 行",
        )
        return textLines.take(limit)
    }

    /** 跳过当前 cue 的正文行，返回下一个空行后的下标；供坏行 / 倒挂条继续解析其余。 */
    private fun skipTextUntilBlank(lines: List<String>, timingIdx: Int): Int {
        var j = timingIdx + 1
        while (j < lines.size && lines[j].isNotBlank()) j++
        return j
    }

    /**
     * 归并最终状态：有合法 cue → 无容错落 [SubtitleParseState.Done]，有容错落 [SubtitleParseState.Partial]；
     * 无合法 cue 按整体障碍归类：整轨倒挂 / 不可识别 / 无可识别 cue。
     */
    private fun buildResult(
        cues: List<SubtitleParsedCue>,
        faults: List<SubtitleFault>,
        capped: Boolean,
        isVttHeader: Boolean,
        hasAnyArrow: Boolean,
    ): SubtitleParseState {
        if (cues.isNotEmpty()) {
            if (faults.isEmpty()) {
                val first = cues.first()
                val last = cues.last()
                return SubtitleParseState.Done(
                    cues = cues,
                    cueCount = cues.size,
                    firstStartMs = first.startMs,
                    lastEndMs = last.endMs,
                    capped = capped,
                )
            }
            return SubtitleParseState.Partial(
                cues = cues,
                faults = faults.sortedBy { it.lineNo },
                capped = capped,
            )
        }

        if (faults.isNotEmpty() && faults.all { it.reason is SubtitleFaultReason.EndBeforeStart }) {
            return SubtitleParseState.Rejected(
                SubtitleRejectReason.DurationInverted(
                    "全部 ${faults.size} 条均可解析但时长倒挂，整轨无法按时间顺序播放",
                ),
            )
        }
        if (!isVttHeader && !hasAnyArrow) {
            return SubtitleParseState.Rejected(
                SubtitleRejectReason.UnrecognizedFormat("首行非 WEBVTT 头，且全文无 SRT / VTT 时间轴"),
            )
        }
        return SubtitleParseState.Rejected(
            SubtitleRejectReason.NoCueRecognized("全文件没有一条合法 cue；容错 ${faults.size} 条已登记"),
        )
    }
}
