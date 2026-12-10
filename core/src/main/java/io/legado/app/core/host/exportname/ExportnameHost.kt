package io.legado.app.core.host.exportname

/**
 * 导出文件名生成迁移器（纯 JVM，可单测；无 IO / 协程 / 日志 / 随机 / 平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - 书名段：非法字符与控制符替换为 `_`，去首尾空白；清洗后为空落 [FALLBACK_TITLE]；
 * - 超长书名段截到 [MAX_TITLE_LEN]；序号负值钳到 0，三位补零；后缀空白落默认后缀；
 * - 文件名口径：`书名段-yyyy-MM-dd-序号.后缀`；日期由 [nowMs] 纯算术反推，不走日历 API；
 * - 四态：Ready（规整出名）/ Degraded（经清洗 / 截断 / 兜底）/ Empty（未出名）/ Failed（数据源缺失）。
 */
class ExportnameHost {

    /** 当前命名结果快照（不可变，外部只读）。 */
    var result: NameResult = NameResult(
        fileName = "",
        sanitizedTitle = "",
        sequence = 0,
        truncated = false,
        fallback = false,
    )
        private set

    /** 宿主显式状态。 */
    var stage: NameStage = NameStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: NameVerdict = NameVerdict.INVALID
        private set

    /** 失败原因；常规态为空串，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExportnameStats = ExportnameStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么事件收口在这一个分派：字符清洗、截断兜底与日期序号装配只此一处改内部结果，
     * 外部不就地拼文件名，保证 Ready/Degraded/Empty/Failed 四态迁移与命名口径一致。
     */
    fun dispatch(event: NameEvent): NameResult {
        stats = stats.bumpEvent(1)
        when (event) {
            is NameEvent.Compose -> onCompose(event.request)
            is NameEvent.DataMissing -> onDataMissing(event.reason)
            NameEvent.Reset -> onReset()
        }
        return result
    }

    private fun onCompose(request: NameRequest) {
        val cleanedTitle = sanitize(request.bookTitle)
        val fallback = cleanedTitle.isEmpty()
        val titleBase = if (fallback) FALLBACK_TITLE else cleanedTitle
        val truncated = titleBase.length > MAX_TITLE_LEN
        val title = if (truncated) titleBase.substring(0, MAX_TITLE_LEN) else titleBase
        val sequence = if (request.sequence < 0) 0 else request.sequence
        val suffix = sanitizeSuffix(request.suffix)
        val date = dateStamp(request.nowMs)
        val fileName = title + "-" + date + "-" + "%03d".format(sequence) + "." + suffix
        result = NameResult(
            fileName = fileName,
            sanitizedTitle = title,
            sequence = sequence,
            truncated = truncated,
            fallback = fallback,
        )
        stats = stats.bumpComposed(1)
        if (cleanedTitle != request.bookTitle.trim()) stats = stats.bumpSanitized(1)
        if (truncated) stats = stats.bumpTruncated(1)
        if (fallback) stats = stats.bumpFallback(1)
        when {
            fallback || truncated || cleanedTitle != request.bookTitle.trim() -> {
                stage = NameStage.Degraded
                lastMark = when {
                    fallback -> NameVerdict.FALLBACK
                    truncated -> NameVerdict.TRUNCATED
                    else -> NameVerdict.SANITIZED
                }
            }
            else -> {
                stage = NameStage.Ready
                lastMark = NameVerdict.PLAIN
            }
        }
        reason = ""
    }

    /** 非法字符与控制符替换为下划线；去首尾空白。 */
    private fun sanitize(raw: String): String {
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            val bad = ILLEGAL_FILE_CHARS.indexOf(ch) >= 0 || ch.code <= 31
            out.append(if (bad) '_' else ch)
        }
        return out.toString().trim()
    }

    /** 后缀：清洗非法字符、去前导点；空白落默认后缀。 */
    private fun sanitizeSuffix(raw: String): String {
        val cleaned = sanitize(raw)
        val dotted = cleaned.removePrefix(".")
        return if (dotted.isEmpty()) DEFAULT_SUFFIX else dotted
    }

    /** epoch 毫秒 → UTC `yyyy-MM-dd`；纯整数算术，不读日历 API。 */
    private fun dateStamp(nowMs: Long): String {
        val days = Math.floorDiv(nowMs, DAY_MS)
        val yearMonthDay = civilFromDays(days)
        return "%04d-%02d-%02d".format(yearMonthDay.first, yearMonthDay.second, yearMonthDay.third)
    }

    /** 公历日序反推年月日（Hinnant 算法，UTC 口径）。 */
    private fun civilFromDays(z: Long): Triple<Int, Int, Int> {
        val h = z + 719468
        val era = Math.floorDiv(h, 146097L)
        val doe = h - era * 146097
        val yoe = Math.floorDiv(
            doe - Math.floorDiv(doe, 1460L) + Math.floorDiv(doe, 36524L) - Math.floorDiv(doe, 146096L),
            365L,
        )
        val yearUni = yoe + era * 400
        val doy = doe - (365 * yoe + Math.floorDiv(yoe, 4L) - Math.floorDiv(yoe, 100L))
        val mp = Math.floorDiv(5 * doy + 2L, 153L)
        val day = (doy - Math.floorDiv(153 * mp + 2L, 5L) + 1).toInt()
        val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val year = (if (month <= 2) yearUni + 1 else yearUni).toInt()
        return Triple(year, month, day)
    }

    private fun onReset() {
        result = NameResult(
            fileName = "",
            sanitizedTitle = "",
            sequence = 0,
            truncated = false,
            fallback = false,
        )
        stage = NameStage.Empty
        lastMark = NameVerdict.INVALID
        reason = ""
    }

    private fun onDataMissing(missing: String) {
        result = NameResult(
            fileName = "",
            sanitizedTitle = "",
            sequence = 0,
            truncated = false,
            fallback = false,
        )
        stage = NameStage.Failed
        lastMark = NameVerdict.INVALID
        reason = missing.ifEmpty { "source-missing" }
    }

    companion object {
        /** 一天的毫秒数，供日序换算。 */
        private const val DAY_MS: Long = 86_400_000L
    }
}
