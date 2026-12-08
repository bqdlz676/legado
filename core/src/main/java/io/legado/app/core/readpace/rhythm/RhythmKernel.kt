package io.legado.app.core.readpace.rhythm

/**
 * 阅读节奏纯函数内核：把动作流切成连续阅读段，再把同日同书的多段合并成日内块。
 *
 * 为什么是纯对象：不读系统时钟、不读默认时区、不持有可变状态；同一份输入两次调用结果
 * 完全一致。时刻全部由 [RhythmMark.atMs] 传入，日界偏移由入参给出，离线可重放。
 *
 * 与 `core.readingtime.session.SessionSplitter` 的职责差异：既有件按曝光页切会话并剔单页
 * 噪声；本件面向带字数的动作流，额外做「同日同书多段合并」，两套 FQN 隔离互不引用。
 */
object RhythmKernel {

    /** 相邻动作间隔下限：30 秒；低于此值一律视为同一段，不允许阈值取 0 制造碎段。 */
    const val MIN_GAP_MS: Long = 30_000L

    /** 相邻动作间隔上限：6 小时；超过再大的间隔也按上限断段，避免参数失控。 */
    const val MAX_GAP_MS: Long = 6L * 3_600_000L

    /** 默认相邻动作间隔阈值：5 分钟；调用方不传参时的兜底口径。 */
    const val DEFAULT_GAP_MS: Long = 5L * 60_000L

    /** 一日毫秒数；日界换算的固定常量，集中定义避免魔法数散落。 */
    const val DAY_MS: Long = 86_400_000L

    /** 默认日界偏移：东八区 8 小时；入参可覆盖，内核不读系统默认时区。 */
    const val DEFAULT_OFFSET_SECONDS: Long = 8L * 3_600L

    /** 留痕原因：动作时刻为负，脏数据不进段表。 */
    const val REASON_NEGATIVE_TIMESTAMP: String = "negative-timestamp"

    /** 留痕原因：间隔阈值越界，已钳到合法区间。 */
    const val REASON_GAP_CLAMPED: String = "gap-threshold-clamped"

    /** 留痕原因：日内多段已合并为一个日块。 */
    const val REASON_MERGED_SAME_DAY: String = "merged-same-day"

    /**
     * 切分 / 合并留痕载体；内嵌在内核里，保持本包四件结构不另起文件。
     *
     * @param reason 留痕原因常量，见 REASON_*
     * @param markId 相关动作标识；合并场景为最早段首动作标识
     * @param atMs 相关时刻（epoch 毫秒）；阈值钳制场景为 0
     * @param detail 人读补充说明，不含平台调用信息
     */
    data class RhythmTrace(
        val reason: String,
        val markId: String,
        val atMs: Long,
        val detail: String,
    )

    /**
     * 分析结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 空列表：空输入是显式分支，调用侧 `when` 穷尽检查后
     * 才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface RhythmResult {

        /** 空输入态：动作列表为空（或全部脏时刻被剔除），不产出段与日块。 */
        data object Empty : RhythmResult

        /** 分析成功态：连续段序列 + 日内块序列 + 留痕。 */
        data class Built(
            val segments: List<RhythmSegment>,
            val blocks: List<RhythmDayBlock>,
            val traces: List<RhythmTrace>,
        ) : RhythmResult
    }

    /**
     * 动作流分析：先切段，再按「书 + 本地自然日」合并。
     *
     * 规则：相邻动作同书且间隔 ≤ 阈值并入一段；换书或超阈值另起一段；阈值先钳到
     * [MIN_GAP_MS, MAX_GAP_MS]；负时刻剔除留痕；同日同书多段合并为一块，间隙不计入
     * activeMs；日键走纯算术公历换算，不引 java.time。
     *
     * @param marks 动作列表；顺序不要求，内部按时刻稳定排序
     * @param gapThresholdMs 断段间隔阈值（毫秒），越界钳到合法区间
     * @param offsetSeconds 本地日界相对 UTC 的偏移秒数（如东八区 28800）
     */
    fun analyze(
        marks: List<RhythmMark>,
        gapThresholdMs: Long = DEFAULT_GAP_MS,
        offsetSeconds: Long = DEFAULT_OFFSET_SECONDS,
    ): RhythmResult {
        val traces = mutableListOf<RhythmTrace>()

        // 阈值钳制先于切分：越界参数不允许击穿「碎段」与「误杀长读」两条边界，钳制留痕可回查。
        val gap = gapThresholdMs.coerceIn(MIN_GAP_MS, MAX_GAP_MS)
        if (gap != gapThresholdMs) {
            traces += RhythmTrace(
                reason = REASON_GAP_CLAMPED,
                markId = "",
                atMs = 0L,
                detail = "输入 $gapThresholdMs ms 钳到 $gap ms",
            )
        }

        // 脏时刻不进排序也不进段；负时刻无法构成可信时序，先剔除留痕。
        val clean = mutableListOf<RhythmMark>()
        for (mark in marks) {
            if (mark.atMs < 0L) {
                traces += RhythmTrace(
                    reason = REASON_NEGATIVE_TIMESTAMP,
                    markId = mark.markId,
                    atMs = mark.atMs,
                    detail = "动作时刻为负，跳过",
                )
            } else {
                clean += mark
            }
        }

        if (clean.isEmpty()) {
            // 空输入（含全脏）给空结果：不抛异常、不补假段，上层显式判 Empty。
            return RhythmResult.Empty
        }

        val ordered = clean.sortedBy { it.atMs }
        val segments = mutableListOf<RhythmSegment>()
        var current = mutableListOf(ordered.first())
        for (index in 1 until ordered.size) {
            val prev = ordered[index - 1]
            val cur = ordered[index]
            // 换书必断；同书且间隔不超阈值才并入上一段。
            val sameSegment = cur.bookId == prev.bookId && (cur.atMs - prev.atMs) <= gap
            if (sameSegment) {
                current += cur
            } else {
                segments += buildSegment(segments.size, current)
                current = mutableListOf(cur)
            }
        }
        segments += buildSegment(segments.size, current)

        // 按「书 + 日键」分组合并；日键由 epoch 毫秒加偏移后纯算术取日序号换算。
        val offsetMs = offsetSeconds * 1_000L
        val blockMap = linkedMapOf<String, MutableList<RhythmSegment>>()
        for (segment in segments) {
            val dayIndex = (segment.startMs + offsetMs).floorDiv(DAY_MS)
            val key = segment.bookId + "|" + dayKeyOf(dayIndex)
            blockMap.getOrPut(key) { mutableListOf() } += segment
        }

        val blocks = mutableListOf<RhythmDayBlock>()
        for ((key, group) in blockMap) {
            val bookId = group.first().bookId
            val dayKey = key.substringAfter('|')
            val startMs = group.minOf { it.startMs }
            val endMs = group.maxOf { it.endMs }
            val activeMs = group.sumOf { it.activeMs }
            val wordCount = group.sumOf { it.wordCount }
            if (group.size > 1) {
                // 多段合并：留痕记录合并段数与日块范围，供日内节奏复盘回查。
                traces += RhythmTrace(
                    reason = REASON_MERGED_SAME_DAY,
                    markId = group.first().let { "seg-${it.segmentSeq}" },
                    atMs = startMs,
                    detail = "同日同书 ${group.size} 段合并为 $dayKey 日块",
                )
            }
            blocks += RhythmDayBlock(
                bookId = bookId,
                dayKey = dayKey,
                segmentCount = group.size,
                startMs = startMs,
                endMs = endMs,
                activeMs = activeMs,
                wordCount = wordCount,
            )
        }

        return RhythmResult.Built(segments = segments, blocks = blocks, traces = traces)
    }

    /** 由动作组构造一段；负字数在汇总时钳 0，不允许负字数进节奏统计。 */
    private fun buildSegment(seq: Int, group: List<RhythmMark>): RhythmSegment {
        val start = group.first().atMs
        val end = group.last().atMs
        return RhythmSegment(
            segmentSeq = seq,
            bookId = group.first().bookId,
            startMs = start,
            endMs = end,
            activeMs = end - start,
            wordCount = group.sumOf { it.words.coerceAtLeast(0L) },
            markCount = group.size,
        )
    }

    /**
     * 日序号转 yyyy-MM-dd：纯算术公历换算（civil-date 算法），正负日序号都由
     * floorDiv / floorMod 兜住，不依赖默认时区，也不引 java.time。
     */
    internal fun dayKeyOf(dayIndex: Long): String {
        val z = dayIndex + 719468L
        val era = (if (z >= 0L) z else z - 146096L).floorDiv(146097L)
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val year = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val day = doy - (153L * mp + 2L) / 5L + 1L
        val month = if (mp < 10L) mp + 3L else mp - 9L
        val displayYear = if (month <= 2L) year + 1L else year
        return pad4(displayYear) + "-" + pad2(month) + "-" + pad2(day)
    }

    /** 两位补零；公历月 / 日恒在 1–12 / 1–31，直接按位拆。 */
    private fun pad2(v: Long): String {
        val hi = v / 10L
        val lo = v % 10L
        return "$hi$lo"
    }

    /** 四位补零；年份按位拆，不依赖格式化库。 */
    private fun pad4(v: Long): String {
        val a = v % 10L
        val b = (v / 10L) % 10L
        val c = (v / 100L) % 10L
        val d = v / 1000L
        return "$d$c$b$a"
    }
}
