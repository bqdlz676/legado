package io.legado.app.core.readingtime.session

/**
 * 会话切分纯函数内核：把曝光流切成连续阅读会话，剔除单页点击噪声，阈值越界先钳制。
 *
 * 为什么是纯对象：不读系统时钟、不读默认时区、不持有可变状态；同一份输入两次调用结果
 * 完全一致。时间全部由曝光页自带的 `seenAtMs` 传入，离线可重放、测试可固定断言。
 */
object SessionSplitter {

    /** 相邻页间隔下限：30 秒；低于此值一律视为同一会话，不允许阈值取 0 制造碎会话。 */
    const val MIN_GAP_MS: Long = 30_000L

    /** 相邻页间隔上限：6 小时；超过再大的间隔也按上限断会话，避免参数失控。 */
    const val MAX_GAP_MS: Long = 6L * 3_600_000L

    /** 默认相邻页间隔阈值：5 分钟；调用方不传参时的兜底口径。 */
    const val DEFAULT_GAP_MS: Long = 5L * 60_000L

    /** 噪声时长下限：0 毫秒；噪声阈值不允许为负。 */
    const val MIN_NOISE_MS: Long = 0L

    /** 噪声时长上限：60 秒；单页会话跨度超过该值仍不判噪声，避免误杀长读页。 */
    const val MAX_NOISE_MS: Long = 60_000L

    /** 默认噪声阈值：3 秒；单页且跨度不足 3 秒按点击噪声剔除。 */
    const val DEFAULT_NOISE_MS: Long = 3_000L

    /** 剔除原因：相邻间隔阈值越界，已钳到合法区间。 */
    const val REASON_GAP_CLAMPED: String = "间隔阈值越界已钳制"

    /** 剔除原因：噪声时长阈值越界，已钳到合法区间。 */
    const val REASON_NOISE_FLOOR_CLAMPED: String = "噪声阈值越界已钳制"

    /** 剔除原因：曝光时刻为负，脏数据不进会话表。 */
    const val REASON_NEGATIVE_TIMESTAMP: String = "曝光时刻为负"

    /** 剔除原因：单页点击噪声；整段会话被剔除，不进输出序列。 */
    const val REASON_NOISE_SINGLE_PAGE: String = "单页点击噪声剔除"

    /**
     * 切分结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 返回 null：空输入、干净切分各自是显式分支；
     * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface SessionSplitResult {

        /** 空输入态：曝光列表为空（或全部脏时刻被剔除），不产出任何会话切片。 */
        data object NoPages : SessionSplitResult

        /** 切分成功态：干净会话序列 + 剔除 / 钳制留痕。 */
        data class Split(
            val slices: List<SessionSlice>,
            val traces: List<SessionTrace>,
        ) : SessionSplitResult
    }

    /**
     * 把曝光页流切分为会话切片。
     *
     * 规则：相邻页间隔 ≤ 阈值且同书 → 同会话；间隔超阈值或换书 → 断会话另起一段；
     * 阈值先钳到合法区间；单页且跨度不足噪声阈值的会话按点击噪声剔除；空输入返回空会话表。
     *
     * @param pages 曝光页列表；顺序不要求，内部按时刻稳定排序
     * @param gapThresholdMs 相邻页断会话间隔阈值（毫秒），越界钳到 [MIN_GAP_MS, MAX_GAP_MS]
     * @param noiseFloorMs 单页噪声跨度阈值（毫秒），越界钳到 [MIN_NOISE_MS, MAX_NOISE_MS]
     */
    fun split(
        pages: List<SessionPage>,
        gapThresholdMs: Long = DEFAULT_GAP_MS,
        noiseFloorMs: Long = DEFAULT_NOISE_MS,
    ): SessionSplitResult {
        val traces = mutableListOf<SessionTrace>()

        // 阈值钳制先于切分：越界参数不允许击穿「碎会话」与「误杀长读」两条边界，钳制动作留痕可回查。
        val gap = gapThresholdMs.coerceIn(MIN_GAP_MS, MAX_GAP_MS)
        if (gap != gapThresholdMs) {
            traces += SessionTrace(
                reason = REASON_GAP_CLAMPED,
                pageId = "",
                seenAtMs = 0L,
                detail = "输入 $gapThresholdMs ms 钳到 $gap ms",
            )
        }
        val noise = noiseFloorMs.coerceIn(MIN_NOISE_MS, MAX_NOISE_MS)
        if (noise != noiseFloorMs) {
            traces += SessionTrace(
                reason = REASON_NOISE_FLOOR_CLAMPED,
                pageId = "",
                seenAtMs = 0L,
                detail = "输入 $noiseFloorMs ms 钳到 $noise ms",
            )
        }

        // 脏时刻不进排序也不进会话；负时刻无法构成可信时序，先剔除留痕。
        val clean = pages.filter { page ->
            if (page.seenAtMs < 0) {
                traces += SessionTrace(
                    reason = REASON_NEGATIVE_TIMESTAMP,
                    pageId = page.pageId,
                    seenAtMs = page.seenAtMs,
                    detail = "曝光时刻为负，跳过",
                )
                false
            } else {
                true
            }
        }

        if (clean.isEmpty()) {
            // 空输入（含全脏）给空会话表：不抛异常、不补假会话，上层显式判 NoPages。
            return SessionSplitResult.NoPages
        }

        val ordered = clean.sortedBy { it.seenAtMs }
        // 整条流仅一页时才判点击噪声；被间隔 / 换书拆开的单页会话有相邻页为证，不按噪声剔除。
        val loneWholeStream = clean.size == 1
        val rawGroups = mutableListOf<MutableList<SessionPage>>()
        var current = mutableListOf(ordered.first())
        for (index in 1 until ordered.size) {
            val prev = ordered[index - 1]
            val cur = ordered[index]
            val gapMs = cur.seenAtMs - prev.seenAtMs
            // 换书必断；同书且间隔不超阈值才并入上一段。
            val sameSession = cur.bookId == prev.bookId && gapMs <= gap
            if (sameSession) {
                current += cur
            } else {
                rawGroups += current
                current = mutableListOf(cur)
            }
        }
        rawGroups += current

        val slices = mutableListOf<SessionSlice>()
        var seq = 0
        for (group in rawGroups) {
            val start = group.first().seenAtMs
            val end = group.last().seenAtMs
            val active = end - start
            // 单页会话跨度天然为 0；跨度不足噪声阈值视为误触点击，整段剔除留痕。
            val isNoise = group.size == 1 && active < noise && loneWholeStream
            if (isNoise) {
                traces += SessionTrace(
                    reason = REASON_NOISE_SINGLE_PAGE,
                    pageId = group.first().pageId,
                    seenAtMs = start,
                    detail = "单页会话跨度 ${active}ms 不足噪声阈值 ${noise}ms",
                )
                continue
            }
            slices += SessionSlice(
                sessionSeq = seq,
                bookId = group.first().bookId,
                startMs = start,
                endMs = end,
                pageCount = group.size,
                activeMs = active,
                pageIds = group.map { it.pageId },
            )
            seq += 1
        }

        return SessionSplitResult.Split(slices = slices, traces = traces)
    }
}
