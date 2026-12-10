package io.legado.app.ui.dict

/**
 * 词典包版本段式比较纯函数内核：解析版本串、逐段数值比较、缺段补 0、阈值闸提示，收成 [DictUpdateState] 出口。
 *
 * 为什么存在：把「版本串是否合法、谁高谁低、差异够不够提示」这套封闭规则从 ViewModel 抽成无状态纯函数：
 * 同一 `(当前版本串, 新版本串, 差异计数)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态，
 * 可在单测里逐分支推演。校验未过显式拒绝（带原因），版本更低进降级留痕态，不抛异常、不静默出空。
 *
 * 〔比较口径〕
 * - 段式逐段数值比较：`1.10` 大于 `1.9`（第二段 10 > 9），不按字符串字典序；
 * - 段数不同时缺段按 0 补齐：`1.9` 与 `1.9.0` 相同，`2.0.0` 高于 `1.9`；
 * - 版本串空白、段数超 [DictUpdateLimits.MAX_SEGMENT_COUNT]、段值非数字一律拒绝；
 * - 差异合计低于 [DictUpdateLimits.PROMPT_DIFF_THRESHOLD] 时不提示，但计数原样回带；
 * - 同输入幂等、结果确定，比较只走显式段序，不依赖 hash 序。
 *
 * 〔分工〕本件不扫词条集合（差异计数由上游喂入），不管包启用顺序与查询缓存；
 * 包启用归 [DictPackSwitcher]，缓存归 core 侧 `DictCachePolicy`，索引构建归 core 侧 `core/index`。
 */
object DictVersionComparator {

    /** 单段合法字符：纯非负十进制数字；负号、字母、空段均判非数字。 */
    private val DIGIT_REGEX = Regex("^[0-9]+$")

    /**
     * 比较两个已解析段集：逐段数值比对，缺段按 0 补齐；返回 -1 / 0 / 1，不依赖集合序与 hash 序。
     *
     * @param a 左侧段集
     * @param b 右侧段集
     * @return -1 表示 a 低于 b，0 相同，1 表示 a 高于 b
     */
    fun compareSegments(a: List<Long>, b: List<Long>): Int {
        val length = maxOf(a.size, b.size)
        for (index in 0 until length) {
            val left = a.getOrElse(index) { 0L }
            val right = b.getOrElse(index) { 0L }
            when {
                left < right -> return -1
                left > right -> return 1
            }
        }
        return 0
    }

    /**
     * 发起一轮新旧版本比对：先解析两侧版本串，再按段序比较，最后按差异合计闸提示。
     *
     * @param currentRaw 当前已装包版本串
     * @param newerRaw 待比对新版本串
     * @param diff 上游扫描得到的词条差异计数
     * @return 比对结论 sealed 态；任一版本串非法落 [DictUpdateState.Rejected]
     */
    fun compare(currentRaw: String, newerRaw: String, diff: DictDiff): DictUpdateState {
        val current = parse(currentRaw, side = "当前")
        val newer = parse(newerRaw, side = "新版本")

        val currentVersion = (current as? ParseOk)?.version
            ?: return rejected(current, currentRaw, newerRaw)
        val newerVersion = (newer as? ParseOk)?.version
            ?: return rejected(newer, currentRaw, newerRaw)

        return when (compareSegments(currentVersion.segments, newerVersion.segments)) {
            1 -> downgrade(currentVersion, newerVersion)
            0 -> DictUpdateState.UpToDate(currentVersion)
            else -> {
                val prompt = diff.total >= DictUpdateLimits.PROMPT_DIFF_THRESHOLD
                DictUpdateState.UpdateAvailable(currentVersion, newerVersion, diff, prompt)
            }
        }
    }

    /**
     * 以事件形式发起比对：等价于 [compare]，供上层按事件归约持有状态。
     */
    fun compare(event: DictUpdateEvent.Compare): DictUpdateState =
        compare(event.currentRaw, event.newerRaw, event.diff)

    /** 解析出口：合法携带版本；非法携带拒绝原因与人读说明。 */
    private sealed interface ParseOutcome
    private data class ParseOk(val version: DictVersion) : ParseOutcome
    private data class ParseBad(val reason: DictRejectReason, val message: String) : ParseOutcome

    private fun parse(raw: String, side: String): ParseOutcome {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParseBad(
                reason = DictRejectReason.EMPTY_VERSION,
                message = "${side}版本串去空白后为空",
            )
        }

        val rawSegments = trimmed.split(".")
        if (rawSegments.size > DictUpdateLimits.MAX_SEGMENT_COUNT) {
            return ParseBad(
                reason = DictRejectReason.SEGMENT_OVER_CAP,
                message = "${side}版本段数 ${rawSegments.size} 超过上限 ${DictUpdateLimits.MAX_SEGMENT_COUNT}",
            )
        }

        val segments = ArrayList<Long>(rawSegments.size)
        for (index in rawSegments.indices) {
            val segment = rawSegments[index].trim()
            if (!DIGIT_REGEX.matches(segment)) {
                return ParseBad(
                    reason = DictRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "${side}版本第 ${index + 1} 段「$segment」不是纯非负数字",
                )
            }
            val value = segment.toLongOrNull()
                ?: return ParseBad(
                    reason = DictRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "${side}版本第 ${index + 1} 段「$segment」超出整数范围",
                )
            segments.add(value)
        }
        return ParseOk(DictVersion(segments))
    }

    private fun rejected(
        outcome: ParseOutcome,
        currentRaw: String,
        newerRaw: String,
    ): DictUpdateState.Rejected {
        val bad = outcome as ParseBad
        return DictUpdateState.Rejected(
            reason = bad.reason,
            message = bad.message,
            currentRaw = currentRaw,
            newerRaw = newerRaw,
        )
    }

    private fun downgrade(
        current: DictVersion,
        newer: DictVersion,
    ): DictUpdateState.DowngradeSuspect {
        val reasons = ArrayList<DictDowngradeReason>(2)
        reasons.add(DictDowngradeReason.LOWER_NUMERIC)
        if (newer.segmentCount < current.segmentCount) {
            reasons.add(DictDowngradeReason.FEWER_SEGMENTS)
        }
        return DictUpdateState.DowngradeSuspect(
            current = current,
            newer = newer,
            reasons = reasons,
        )
    }
}
