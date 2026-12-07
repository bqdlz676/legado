package io.legado.app.core.host.quotecopy

/**
 * 摘录复制文案状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：摘录复制文案）：
 * - 引文块首行为摘录正文（「」包裹），其后按 书名 → 章节 → 页码 → 时间 顺序追加要素行；
 * - 缺项（null / 空白 / 时间入参为负）整行省略，不留空行；要素行格式确定性可断言；
 * - 时间由 `nowMs: Long` 入参带入，纯算术换算 UTC 日历，不读系统钟、不用 java.time；
 * - 四态：Ready（四要素齐全）/ Degraded（有缺省）/ Empty（无摘录正文）/ Failed；Reset 清空。
 */
class QuotecopyHost {

    /** 当前引文快照（不可变，外部只读）。 */
    var state: QuoteState = QuoteState(QuoteBlock(emptyList(), ""), 0)
        private set

    /** 宿主显式状态。 */
    var stage: QuoteStage = QuoteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: QuoteVerdict = QuoteVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: QuotecopyStats = QuotecopyStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: QuoteEvent): QuoteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is QuoteEvent.Compose -> onCompose(event.input)
            is QuoteEvent.DataMissing -> onDataMissing(event.reason)
            QuoteEvent.Reset -> onReset()
        }
        return state
    }

    private fun onCompose(input: QuoteInput) {
        val excerpt = input.excerpt.trim()
        if (excerpt.isEmpty()) {
            stats = stats.copy(composeCount = stats.composeCount + 1)
            stage = QuoteStage.Empty
            lastMark = QuoteVerdict.PLAIN
            reason = null
            publish(QuoteBlock(emptyList(), ""), 0)
            return
        }
        val lines = mutableListOf<String>()
        lines.add("「$excerpt」")
        var provided = 0
        var omitted = 0

        val book = normalize(input.bookTitle)
        if (book != null) {
            lines.add("《$book》")
            provided += 1
        } else {
            omitted += 1
        }

        val chapter = normalize(input.chapterTitle)
        if (chapter != null) {
            lines.add("章节：$chapter")
            provided += 1
        } else {
            omitted += 1
        }

        val page = normalize(input.pageLabel)
        if (page != null) {
            lines.add("页码：$page")
            provided += 1
        } else {
            omitted += 1
        }

        if (input.nowMs >= 0) {
            lines.add("摘录时间：${formatEpoch(input.nowMs)}")
            provided += 1
        } else {
            omitted += 1
        }

        stats = stats.copy(
            omittedCount = stats.omittedCount + omitted,
            composeCount = stats.composeCount + 1,
            lineCount = stats.lineCount + lines.size,
        )
        stage = if (omitted == 0) QuoteStage.Ready else QuoteStage.Degraded
        lastMark = if (omitted == 0) QuoteVerdict.PLAIN else QuoteVerdict.PARTIAL
        reason = null
        publish(QuoteBlock(lines = lines, text = lines.joinToString("\n")), provided)
    }

    private fun onReset() {
        stage = QuoteStage.Empty
        lastMark = QuoteVerdict.PLAIN
        reason = null
        publish(QuoteBlock(emptyList(), ""), 0)
    }

    private fun onDataMissing(reason: String) {
        stage = QuoteStage.Failed
        this.reason = reason
        lastMark = QuoteVerdict.INVALID
        publish(QuoteBlock(emptyList(), ""), 0)
    }

    /** 要素归一：null 与空白串等价为缺项。 */
    private fun normalize(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        return if (trimmed.isEmpty()) null else trimmed
    }

    /** epoch 毫秒 → UTC `yyyy-MM-dd HH:mm:ss`；纯算术，不走日历 API。 */
    private fun formatEpoch(nowMs: Long): String {
        val totalSeconds = nowMs / 1000
        val days = Math.floorDiv(totalSeconds, DAY_SECONDS)
        val timeOfDay = totalSeconds - days * DAY_SECONDS
        val hour = (timeOfDay / 3600).toInt()
        val minute = ((timeOfDay % 3600) / 60).toInt()
        val second = (timeOfDay % 60).toInt()
        val (year, month, day) = civilFromDays(days)
        return "%04d-%02d-%02d %02d:%02d:%02d".format(year, month, day, hour, minute, second)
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

    private fun publish(block: QuoteBlock, providedCount: Int) {
        state = QuoteState(block = block, providedCount = providedCount)
    }

    companion object {
        /** 一天的秒数，供日序换算。 */
        private const val DAY_SECONDS: Long = 86400L
    }
}
