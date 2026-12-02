package io.legado.app.ui.replace

import java.util.regex.Pattern

/**
 * 替换规则导入格式校验纯函数：逐行解析「匹配串｜替换串｜可选标志」文本行，做必填字段 / 正则可编译性 /
 * 标志位 / 重复去重校验，输出 [ReplaceImportState] 终端态。
 *
 * 为什么存在：把校验从 ViewModel 抽成无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、
 * 不持有可变状态、不回写入参文本；正则编译只做语法可编译性检查，本件不执行替换、不落库、不接视图。
 *
 * 解析口径：
 *  - 分隔符 `|`；各段去首尾空白；空段视为缺失必填字段；
 *  - 空白行、以 `#` 开头的注释行跳过，不计入失败清单，也不计入候选规则数；
 *  - 两段：`匹配串 | 替换串`；三段：`匹配串 | 替换串 | 标志`；标志仅接受 `regex`（正则，默认）/
 *    `literal`（字面），大小写不敏感；其余取值记 [ImportInvalidReason.INVALID_FLAG]；段数超过三段同样记非法标志；
 *  - 名称：本纯文本格式不单列名称段，展示名取匹配串（与既有 `rule.name.ifBlank { rule.pattern }` 口径一致）；
 *  - 缺匹配串 → [ImportInvalidReason.EMPTY_PATTERN]；缺 / 空白替换串 → [ImportInvalidReason.EMPTY_REPLACEMENT]；
 *  - 正则标志下匹配串不可编译 → [ImportInvalidReason.REGEX_SYNTAX]；
 *  - 同名同串（匹配串 + 替换串 + 是否正则）重复：保留先出现者，后续计入去重数，不进失败清单；
 *  - 空文件、行数超上限、规则数超上限 → [ReplaceImportState.Rejected]；
 *  - 有效规则按行号升序稳定输出；结论不依赖哈希遍历序。
 */
object ReplaceImportValidator {

    /** 正则标志位取值：按正则表达式匹配（默认）。 */
    private const val FLAG_REGEX = "regex"

    /** 正则标志位取值：按纯字串字面匹配，元字符不转义。 */
    private const val FLAG_LITERAL = "literal"

    /**
     * 校验入口：纯函数，输入导入纯文本，输出终端态；入参文本不被修改。
     *
     * @param text 待校验导入文本（只读）
     * @return 完成 / 部分失败 / 全失败 / 拒绝之一的终端态
     */
    fun validate(text: String): ReplaceImportState {
        if (text.isBlank()) {
            return ReplaceImportState.Rejected(
                reason = ImportRejectReason.EMPTY_FILE,
                message = "导入文本为空，无可校验规则",
                receivedCount = 0,
                limit = ReplaceImportLimits.MAX_LINES,
            )
        }

        val lines = text.split("\n").map { it.trimEnd('\r') }
        if (lines.size > ReplaceImportLimits.MAX_LINES) {
            return ReplaceImportState.Rejected(
                reason = ImportRejectReason.LINES_OVER_LIMIT,
                message = "导入行数 ${lines.size} 超过上限 ${ReplaceImportLimits.MAX_LINES}",
                receivedCount = lines.size,
                limit = ReplaceImportLimits.MAX_LINES,
            )
        }

        val candidates = lines.mapIndexedNotNull { index, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                null
            } else {
                CandidateLine(lineNumber = index + 1, raw = raw, trimmed = trimmed)
            }
        }
        if (candidates.isEmpty()) {
            return ReplaceImportState.Rejected(
                reason = ImportRejectReason.EMPTY_FILE,
                message = "剥去注释与空白后没有任何规则行",
                receivedCount = 0,
                limit = ReplaceImportLimits.MAX_RULES,
            )
        }
        if (candidates.size > ReplaceImportLimits.MAX_RULES) {
            return ReplaceImportState.Rejected(
                reason = ImportRejectReason.RULES_OVER_LIMIT,
                message = "候选规则 ${candidates.size} 条超过上限 ${ReplaceImportLimits.MAX_RULES}",
                receivedCount = candidates.size,
                limit = ReplaceImportLimits.MAX_RULES,
            )
        }

        val valid = mutableListOf<ReplaceImportRuleEntry>()
        val invalid = mutableListOf<ReplaceImportInvalidEntry>()
        val retained = mutableSetOf<DedupKey>()
        var dedupCount = 0

        for (candidate in candidates) {
            val parsed = parseLine(candidate)
            val entry = parsed.first
            val failure = parsed.second
            when {
                failure != null -> invalid.add(failure)
                entry != null && !retained.add(DedupKey(entry)) -> dedupCount += 1
                entry != null -> valid.add(entry)
            }
        }
        invalid.sortBy { it.lineNumber }

        return when {
            valid.isEmpty() -> ReplaceImportState.AllFailed(
                invalid = invalid,
                invalidCount = invalid.size,
            )

            invalid.isEmpty() -> ReplaceImportState.ImportedComplete(
                valid = valid,
                validCount = valid.size,
                dedupCount = dedupCount,
            )

            else -> ReplaceImportState.PartialFailed(
                valid = valid,
                invalid = invalid,
                validCount = valid.size,
                invalidCount = invalid.size,
                dedupCount = dedupCount,
            )
        }
    }

    /**
     * 事件迁移：纯函数；提交事件当场校验，重置事件回到空基线拒绝态，不保留上一批规则。
     *
     * @param state 当前状态（只读，不被修改）
     * @param event 待处理事件
     * @return 迁移后的状态
     */
    fun reduce(
        state: ReplaceImportState,
        event: ReplaceImportEvent,
    ): ReplaceImportState = when (event) {
        is ReplaceImportEvent.ImportSubmitted -> validate(event.text)
        ReplaceImportEvent.Reset -> ReplaceImportState.Rejected(
            reason = ImportRejectReason.EMPTY_FILE,
            message = "已重置，无待校验规则",
            receivedCount = 0,
            limit = ReplaceImportLimits.MAX_LINES,
        )
    }

    /** 逐行解析与单条校验；通过返回规则条目，否则返回带行号失败明细，二者互斥。 */
    private fun parseLine(
        candidate: CandidateLine,
    ): Pair<ReplaceImportRuleEntry?, ReplaceImportInvalidEntry?> {
        val segments = candidate.trimmed.split("|").map { it.trim() }
        val pattern = segments.getOrNull(0).orEmpty()
        val replacement = segments.getOrNull(1)
        val flagToken = segments.getOrNull(2)?.takeIf { it.isNotEmpty() }

        if (pattern.isBlank()) {
            return null to failure(
                candidate,
                ImportInvalidReason.EMPTY_PATTERN,
                "匹配串为空或纯空白",
            )
        }
        if (replacement == null || replacement.isBlank()) {
            return null to failure(
                candidate,
                ImportInvalidReason.EMPTY_REPLACEMENT,
                "替换串缺失或为纯空白",
            )
        }
        if (segments.size > 3) {
            return null to failure(
                candidate,
                ImportInvalidReason.INVALID_FLAG,
                "格式段数超过三段（匹配串 | 替换串 | 可选标志）",
            )
        }

        val isRegex = when (flagToken?.lowercase()) {
            null, FLAG_REGEX -> true
            FLAG_LITERAL -> false
            else -> return null to failure(
                candidate,
                ImportInvalidReason.INVALID_FLAG,
                "标志位「$flagToken」不可识别，仅接受 $FLAG_REGEX / $FLAG_LITERAL",
            )
        }

        if (isRegex) {
            val compile = runCatching { Pattern.compile(pattern) }
            if (compile.isFailure) {
                return null to failure(
                    candidate,
                    ImportInvalidReason.REGEX_SYNTAX,
                    "正则编译失败：${compile.exceptionOrNull()?.message ?: "语法错误"}",
                )
            }
        }

        val entry = ReplaceImportRuleEntry(
            name = pattern,
            pattern = pattern,
            replacement = replacement,
            isRegex = isRegex,
            lineNumber = candidate.lineNumber,
        )
        return entry to null
    }

    /** 组装单条失败明细：行号、原因、人读明细与原始行文本一并带回。 */
    private fun failure(
        candidate: CandidateLine,
        reason: ImportInvalidReason,
        message: String,
    ): ReplaceImportInvalidEntry = ReplaceImportInvalidEntry(
        lineNumber = candidate.lineNumber,
        reason = reason,
        message = message,
        raw = candidate.raw,
    )

    /** 候选行中间载体：保留原始行文本与从 1 起的行号，供失败明细回挂。 */
    private data class CandidateLine(
        val lineNumber: Int,
        val raw: String,
        val trimmed: String,
    )

    /** 去重键：同名同串口径 = 匹配串 + 替换串 + 是否正则；不依赖规则序号或哈希序。 */
    private data class DedupKey(
        val pattern: String,
        val replacement: String,
        val isRegex: Boolean,
    ) {
        constructor(entry: ReplaceImportRuleEntry) : this(
            pattern = entry.pattern,
            replacement = entry.replacement,
            isRegex = entry.isRegex,
        )
    }
}
