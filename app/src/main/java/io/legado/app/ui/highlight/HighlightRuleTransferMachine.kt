package io.legado.app.ui.highlight

import java.security.MessageDigest
import java.util.regex.Pattern

/**
 * 高亮规则导入导出校验状态机：纯函数、零平台依赖，只做模型校验与令牌摘要，不碰 JSON 解析器。
 *
 * 为什么存在：C2R3（导出口令未接）与 C2R4（导入 JSON 只能整份贴入）要求把「逐条校验 →
 * 合法集合导出 → 令牌与条目数复核」收敛到一处可单测的纯逻辑；本对象不持有可变状态，
 * 同一输入重复调用得到同一输出（幂等），解析、落库、UI 提示均由外层接线。
 *
 * 校验口径：
 *  - 规则名空白 → [TransferInvalidReason.EMPTY_NAME]；
 *  - 正则为空或编译失败 → [TransferInvalidReason.REGEX_SYNTAX]；
 *  - 档位下标越出五档范围 → [TransferInvalidReason.TIER_OUT_OF_RANGE]；
 *  - 重名按「先出现者保留、后续者记为重复」合并，后续条目带行号入非法明细。
 */
object HighlightRuleTransferMachine {

    /**
     * 单批导入 / 导出的条目数上限（兜底：规格切片未单列规则条数上限；取 200 条，
     * 覆盖常用分组量级，超出整批拒绝，避免贴入超大文本拖垮校验与导出载荷）。
     */
    const val MAX_ENTRIES = 200

    /**
     * 导出令牌长度，单位十六进制字符（兜底：规格未单列口令长度；16 位 = 64-bit
     * 摘要前缀，足以绑定条目集合与条目数，又不至于让令牌在分享口令里过长）。
     */
    const val TOKEN_LENGTH = 16

    /** 初始空闲态：状态机尚未接收任何批次。 */
    fun idle(): HighlightRuleTransferState.Idle = HighlightRuleTransferState.Idle

    /** 收到原始批次后的待导入态；只记录收到条数，不做校验。 */
    fun receiveRaw(raw: List<HighlightRuleTransferEntry>): HighlightRuleTransferState.PendingImport =
        HighlightRuleTransferState.PendingImport(raw.size)

    /** 进入逐条校验的过渡态；记录待校验总数。 */
    fun startValidation(raw: List<HighlightRuleTransferEntry>): HighlightRuleTransferState.Validating =
        HighlightRuleTransferState.Validating(raw.size)

    /**
     * 导入逐条校验：空输入 / 超量先拒绝；其余条目逐条核名、档位、正则，再按重名策略合并。
     *
     * @param raw 待校验条目批次，顺序即行号顺序（行号从 1 起）。
     * @return [HighlightRuleTransferState.PartialValid] / [HighlightRuleTransferState.AllInvalid] /
     * [HighlightRuleTransferState.ExportReady]（全合法直接可导出）/ 超量或失败态。
     */
    fun validateImport(
        raw: List<HighlightRuleTransferEntry>,
    ): HighlightRuleTransferState {
        if (raw.isEmpty()) {
            return HighlightRuleTransferState.Failed(
                TransferFailureReason.EMPTY_INPUT,
                "导入条目为空，无可校验规则"
            )
        }
        if (raw.size > MAX_ENTRIES) {
            return HighlightRuleTransferState.RejectedOverLimit(raw.size, MAX_ENTRIES)
        }

        val invalid = mutableListOf<HighlightRuleInvalidEntry>()
        val firstPass = mutableListOf<IndexedEntry>()
        raw.forEachIndexed { index, entry ->
            val lineNumber = index + 1
            entryError(entry)?.let { (reason, message) ->
                invalid.add(HighlightRuleInvalidEntry(lineNumber, reason, message, entry))
            } ?: firstPass.add(IndexedEntry(lineNumber, entry))
        }

        val keptNames = hashSetOf<String>()
        val valid = mutableListOf<HighlightRuleTransferEntry>()
        for (item in firstPass) {
            val key = item.entry.name.trim().lowercase()
            if (keptNames.add(key)) {
                valid.add(item.entry)
            } else {
                invalid.add(
                    HighlightRuleInvalidEntry(
                        lineNumber = item.lineNumber,
                        reason = TransferInvalidReason.DUPLICATE_NAME,
                        message = "规则名「${item.entry.name}」重复，保留先出现的条目",
                        raw = item.entry,
                    )
                )
            }
        }
        invalid.sortBy { it.lineNumber }

        return when {
            valid.isEmpty() -> HighlightRuleTransferState.AllInvalid(invalid, invalid.size)
            invalid.isEmpty() -> HighlightRuleTransferState.ExportReady(
                token = issueToken(valid),
                entryCount = valid.size,
                entries = valid,
            )

            else -> HighlightRuleTransferState.PartialValid(
                valid = valid,
                invalid = invalid,
                validCount = valid.size,
                invalidCount = invalid.size,
            )
        }
    }

    /**
     * 导出生成令牌：对合法条目集合做规范化摘要，令牌与条目数一并装入导出就绪态。
     *
     * @param entries 待导出条目；空批次与超量批次分别走失败 / 超量拒绝态。
     */
    fun issueExport(entries: List<HighlightRuleTransferEntry>): HighlightRuleTransferState {
        if (entries.isEmpty()) {
            return HighlightRuleTransferState.Failed(
                TransferFailureReason.EMPTY_INPUT,
                "导出条目为空，无法生成令牌"
            )
        }
        if (entries.size > MAX_ENTRIES) {
            return HighlightRuleTransferState.RejectedOverLimit(entries.size, MAX_ENTRIES)
        }
        return HighlightRuleTransferState.ExportReady(
            token = issueToken(entries),
            entryCount = entries.size,
            entries = entries,
        )
    }

    /**
     * 复核导出批次：先核对声明条目数与实际条数一致，再核对令牌摘要可重算复现；任一不符即拒绝。
     *
     * @param token 导出方给出的令牌。
     * @param expectedCount 导出方声明的条目数。
     * @param entries 待复核条目集合。
     */
    fun verifyExport(
        token: String,
        expectedCount: Int,
        entries: List<HighlightRuleTransferEntry>,
    ): HighlightRuleTransferState {
        if (entries.isEmpty()) {
            return HighlightRuleTransferState.Failed(
                TransferFailureReason.EMPTY_INPUT,
                "复核条目为空，无法校验令牌"
            )
        }
        if (entries.size > MAX_ENTRIES) {
            return HighlightRuleTransferState.RejectedOverLimit(entries.size, MAX_ENTRIES)
        }
        if (entries.size != expectedCount) {
            return HighlightRuleTransferState.Failed(
                TransferFailureReason.COUNT_MISMATCH,
                "条目数不一致：声明 $expectedCount，实际 ${entries.size}"
            )
        }
        val expectedToken = issueToken(entries)
        if (token != expectedToken) {
            return HighlightRuleTransferState.Failed(
                TransferFailureReason.TOKEN_MISMATCH,
                "令牌摘要不一致：给出 $token，重算 $expectedToken"
            )
        }
        return HighlightRuleTransferState.ExportReady(token, expectedCount, entries)
    }

    /** 单条目前置校验；通过返回 null，否则返回失败归类与人读明细。 */
    private fun entryError(
        entry: HighlightRuleTransferEntry,
    ): Pair<TransferInvalidReason, String>? {
        if (entry.name.isBlank()) {
            return TransferInvalidReason.EMPTY_NAME to "规则名为空或纯空白"
        }
        if (entry.markTier < 0 || entry.markTier >= HighlightMark.MARK_COUNT) {
            return TransferInvalidReason.TIER_OUT_OF_RANGE to
                "标记档位 ${entry.markTier} 超出 0..${HighlightMark.MARK_COUNT - 1}"
        }
        if (entry.pattern.isBlank()) {
            return TransferInvalidReason.REGEX_SYNTAX to "正则表达式为空"
        }
        val compileResult = runCatching { Pattern.compile(entry.pattern) }
        if (compileResult.isFailure) {
            return TransferInvalidReason.REGEX_SYNTAX to
                "正则编译失败：${compileResult.exceptionOrNull()?.message ?: "语法错误"}"
        }
        return null
    }

    /** 生成确定性摘要令牌：规范化排序后拼接，摘要内含条目数，同输入必得同令牌。 */
    private fun issueToken(entries: List<HighlightRuleTransferEntry>): String {
        val canonical = entries
            .sortedWith(
                compareBy(
                    { it.name.trim().lowercase() },
                    { it.pattern },
                    { it.markTier },
                    { it.enabled },
                )
            )
            .joinToString("\n") { "${it.name}|${it.pattern}|${it.markTier}|${it.enabled}" }
        val payload = "n=${entries.size};$canonical"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(TOKEN_LENGTH)
    }

    /** 保留行号的中间条目：首遍通过校验、等待重名合并裁决。 */
    private data class IndexedEntry(
        val lineNumber: Int,
        val entry: HighlightRuleTransferEntry,
    )
}
