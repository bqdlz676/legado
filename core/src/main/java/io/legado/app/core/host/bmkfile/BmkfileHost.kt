package io.legado.app.core.host.bmkfile

/** 最近一次事件的处置标记；私有封闭，不对外暴露动作。 */
enum class BmkfileMark {
    PLAIN,
    ACCEPTED,
    BATCH,
    EMPTY,
    FAIL,
}

/**
 * 文件名规划迁移器（纯 JVM，可单测）。
 *
 * 命名规则：`前缀-日期段[-批次号].扩展名`；日期段由 dayIndex（纪元日序）按整数
 * 历法推算为 yyyyMMdd，不读系统时钟、不使用 java.time。
 *
 * 判据对应：
 * - 判据①：规则合规时产出建议文件名，日期段固定八位；
 * - 判据②：行数超过单批上限判需分批，批数按整数向上取整；
 * - 判据③：分批边界按批大小切分，末位对齐总行数；
 * - 判据④：前缀含文件系统非法字符、扩展名白名单外、批大小非正均判非法规则；
 * - 判据⑤：空文本产出空规划，占位结论不做 null 兜底；
 * - 判据⑥：Ready / Degraded(需分批) / Empty(空文本) / Failed(非法规则)。
 */
class BmkfileHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: BmkfileHostState = BmkfileHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: BmkfileState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BmkfileStats = BmkfileStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: BmkfileMark = BmkfileMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<BmkfilePlan> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BmkfileEvent): BmkfileState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BmkfileEvent.Plan -> onPlan(event.text, event.rule, event.nowMs, event.dayIndex)
            BmkfileEvent.Reset -> onReset()
        }
    }

    private fun onPlan(text: String, rule: BmkfileRule, nowMs: Long, dayIndex: Int): BmkfileState {
        val ruleCheck = validateRule(rule)
        if (ruleCheck != null) {
            stats = stats.copy(invalidRuleCount = stats.invalidRuleCount + 1)
            val plan = invalidPlan(ruleCheck, nowMs)
            history.add(plan)
            lastMark = BmkfileMark.FAIL
            lastHint = ruleCheck
            refreshHostState()
            return snapshot()
        }
        val lineCount = countLines(text)
        if (lineCount == 0) {
            stats = stats.copy(emptyTextCount = stats.emptyTextCount + 1)
        }
        val ext = normalizeExtension(rule.extension)
        val dateSegment = dateSegmentOf(dayIndex)
        val batchSize = rule.maxLinesPerBatch
        val needBatch = lineCount > batchSize
        val batchCount = if (needBatch) ceilDiv(lineCount, batchSize) else 1
        val boundaries = boundariesOf(lineCount, batchSize, batchCount)
        val fileName = buildFileName(rule.prefix.trim(), dateSegment, ext, batchCount)
        val plan = BmkfilePlan(
            fileName = fileName,
            dateSegment = dateSegment,
            needBatch = needBatch,
            batchCount = batchCount,
            batchSize = batchSize,
            boundaries = boundaries,
            lineCount = lineCount,
            invalid = false,
            invalidReason = "",
            checkedAtMs = nowMs,
        )
        history.add(plan)
        stats = stats.copy(
            plannedCount = stats.plannedCount + 1,
            batchPlanCount = stats.batchPlanCount + if (needBatch) 1 else 0,
            singlePlanCount = stats.singlePlanCount + if (needBatch) 0 else 1,
        )
        lastMark = when {
            lineCount == 0 -> BmkfileMark.EMPTY
            needBatch -> BmkfileMark.BATCH
            else -> BmkfileMark.ACCEPTED
        }
        lastHint = when {
            lineCount == 0 -> "file.empty-text"
            needBatch -> "file.need-batch"
            else -> "file.ok"
        }
        refreshHostState()
        return snapshot()
    }

    /** 规则校验：返回原因键；合规返回 null。 */
    private fun validateRule(rule: BmkfileRule): String? {
        val prefix = rule.prefix.trim()
        if (prefix.isEmpty()) {
            return "file.rule.prefix-blank"
        }
        if (containsIllegalChar(prefix)) {
            return "file.rule.prefix-illegal"
        }
        if (rule.maxLinesPerBatch <= 0) {
            return "file.rule.batch-size"
        }
        val ext = rule.extension.trim().lowercase()
        if (ext.isNotEmpty() && ext !in ALLOWED_EXTENSIONS) {
            return "file.rule.ext-illegal"
        }
        return null
    }

    private fun containsIllegalChar(text: String): Boolean = text.any { it in ILLEGAL_CHARS }

    private fun normalizeExtension(raw: String): String {
        val ext = raw.trim().lowercase()
        return if (ext.isEmpty()) DEFAULT_EXTENSION else ext
    }

    /** 整数向上取整：批数不得为零。 */
    private fun ceilDiv(total: Int, size: Int): Int = (total + size - 1) / size

    /** 分批边界：每批末行序号；末位对齐总行数。 */
    private fun boundariesOf(lineCount: Int, batchSize: Int, batchCount: Int): List<Int> {
        if (batchCount <= 1) {
            return listOf(lineCount)
        }
        val out = mutableListOf<Int>()
        for (batch in 1 until batchCount) {
            out.add(batch * batchSize)
        }
        out.add(lineCount)
        return out
    }

    private fun buildFileName(prefix: String, dateSegment: String, ext: String, batchCount: Int): String {
        val base = StringBuilder().append(prefix).append('-').append(dateSegment)
        if (batchCount > 1) base.append("-1")
        return base.append('.').append(ext).toString()
    }

    /** 行数统计：字符遍历换行符；末尾换行不另计空行。 */
    private fun countLines(text: String): Int {
        if (text.isEmpty()) return 0
        var count = 0
        for (ch in text) if (ch == '\n') count += 1
        if (text[text.length - 1] != '\n') count += 1
        return count
    }

    /** dayIndex 纪元日序推 yyyyMMdd；负值钳到 0 日，不读系统时钟。 */
    private fun dateSegmentOf(dayIndex: Int): String {
        val clamped = if (dayIndex < 0) 0 else dayIndex
        var year = EPOCH_YEAR
        var rem = clamped
        while (rem >= yearLength(year)) {
            rem -= yearLength(year)
            year += 1
        }
        var month = 1
        while (rem >= monthLength(year, month)) {
            rem -= monthLength(year, month)
            month += 1
        }
        val day = rem + 1
        return year.toString() + pad2(month) + pad2(day)
    }

    private fun pad2(value: Int): String = if (value < 10) "0$value" else value.toString()

    private fun isLeap(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

    private fun yearLength(year: Int): Int = if (isLeap(year)) 366 else 365

    private fun monthLength(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeap(year)) 29 else 28
        else -> 28
    }

    private fun invalidPlan(reason: String, nowMs: Long): BmkfilePlan = BmkfilePlan(
        fileName = "",
        dateSegment = "",
        needBatch = false,
        batchCount = 0,
        batchSize = 0,
        boundaries = emptyList(),
        lineCount = 0,
        invalid = true,
        invalidReason = reason,
        checkedAtMs = nowMs,
    )

    private fun onReset(): BmkfileState {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = BmkfileMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：非法规则为 Failed；空文本为 Empty；需分批为 Degraded；单批合规为 Ready。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = BmkfileHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.invalid -> BmkfileHostState.Failed
            latest.lineCount == 0 -> BmkfileHostState.Empty
            latest.needBatch -> BmkfileHostState.Degraded
            else -> BmkfileHostState.Ready
        }
    }

    private fun snapshot(): BmkfileState {
        state = BmkfileState(
            latest = history.lastOrNull() ?: placeholderPlan(0L),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderPlan(nowMs: Long): BmkfilePlan = BmkfilePlan(
        fileName = "",
        dateSegment = "",
        needBatch = false,
        batchCount = 0,
        batchSize = 0,
        boundaries = emptyList(),
        lineCount = 0,
        invalid = false,
        invalidReason = "",
        checkedAtMs = nowMs,
    )

    private fun emptyState(): BmkfileState = BmkfileState(
        latest = placeholderPlan(0L),
        history = emptyList(),
    )

    companion object {
        /** 允许的导出扩展名白名单。 */
        val ALLOWED_EXTENSIONS: Set<String> = setOf("txt", "md", "json")

        /** 扩展名留空时的默认值。 */
        const val DEFAULT_EXTENSION: String = "txt"

        /** 历法纪元起始年；与 dayIndex 纪元口径一致。 */
        const val EPOCH_YEAR: Int = 1970

        private val ILLEGAL_CHARS: Set<Char> = setOf('/', '\\', ':', '|', '?', '*', '\u0022', '<', '>')
    }
}
