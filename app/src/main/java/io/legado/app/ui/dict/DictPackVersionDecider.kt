package io.legado.app.ui.dict

/**
 * 词典包版本安装裁决纯函数内核：解析版本串、三段逐段数值比较、构建标记存在性裁决，
 * 收成 [DictPackVersionState] 出口。
 *
 * 为什么存在：把「版本串是否合法、谁高谁低、能否安装、是否同包重出」这套封闭规则从 ViewModel
 * 抽成无状态纯函数：同一 `(已装版本串, 候选版本串)` 两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态，可在单测里逐分支推演。校验未过显式拒绝（带原因），版本更低进降级拒绝态，
 * 不抛异常、不静默出空。
 *
 * 〔比较口径〕
 * - 三段逐段数值比较：`1.10` 大于 `1.9`（第二段 10 > 9），不按字符串字典序；
 * - 缺段按 0 补齐：`1.0` 落成主 1 / 次 0 / 修订 0；
 * - 构建标记不参与主序：`1.0.1-beta` 与 `1.0.2` 仍按主序升；主 / 次 / 修订一致时，
 *   仅按标记存在性裁决，标记内容（beta / rc 编号）不参与比较；
 * - 无标记正式版高于带标记预发版；两侧都有标记或都无标记，判同版本跳过；
 * - 同输入幂等、结果确定，比较只走显式段序，不依赖集合遍历序或 hash 序。
 *
 * 〔分工〕本件不扫词条集合、不管包启用顺序与查询缓存；包启用归 [DictPackSwitcher]，
 * 缓存归 core 侧 `DictCachePolicy`，索引构建归 core 侧 `core/index`。
 */
object DictPackVersionDecider {

    /** 单段合法字符：纯非负十进制数字；负号、字母、空段另判原因。 */
    private val DIGIT_REGEX = Regex("^[0-9]+$")

    /**
     * 裁决入口：纯函数，返回裁决状态；不修改入参，同输入必得同结论。
     *
     * @param installedRaw 已装包版本串
     * @param candidateRaw 待安装包版本串
     * @return [DictPackVersionState.Adjudicated] 已裁决，或 [DictPackVersionState.Rejected] 拒绝态
     */
    fun decide(installedRaw: String, candidateRaw: String): DictPackVersionState {
        val installed = parse(installedRaw, side = "已装")
        val candidate = parse(candidateRaw, side = "候选")

        val installedVersion = (installed as? ParseOk)?.version
            ?: return rejected(installed, installedRaw, candidateRaw)
        val candidateVersion = (candidate as? ParseOk)?.version
            ?: return rejected(candidate, installedRaw, candidateRaw)

        return when (compareCore(installedVersion, candidateVersion)) {
            DictPackVersionOrder.NEWER -> adjudicated(
                installed = installedVersion,
                candidate = candidateVersion,
                verdict = DictPackVersionVerdict.INSTALLABLE,
                order = DictPackVersionOrder.NEWER,
            )
            DictPackVersionOrder.OLDER -> adjudicated(
                installed = installedVersion,
                candidate = candidateVersion,
                verdict = DictPackVersionVerdict.DOWNGRADE_REJECTED,
                order = DictPackVersionOrder.OLDER,
            )
            DictPackVersionOrder.SAME -> adjudicateMarker(installedVersion, candidateVersion)
        }
    }

    /**
     * 事件入口：等价于 [decide]，供上层按事件归约持有状态；同一事件重复裁决幂等。
     *
     * @param event 裁决事件；[DictPackVersionEvent.Reset] 回到待裁决态
     * @return 裁决状态
     */
    fun reduce(event: DictPackVersionEvent): DictPackVersionState = when (event) {
        is DictPackVersionEvent.Adjudicate -> decide(event.installedRaw, event.candidateRaw)
        DictPackVersionEvent.Reset -> DictPackVersionState.Idle
    }

    /** 解析出口：合法携带版本；非法携带拒绝原因与人读说明。 */
    private sealed interface ParseOutcome
    private data class ParseOk(val version: DictPackVersion) : ParseOutcome
    private data class ParseBad(
        val reason: DictPackVersionRejectReason,
        val message: String,
    ) : ParseOutcome

    /** 构建标记切分结果：核心段文本与标记文本（不含前导分隔符）。 */
    private data class MarkerSplit(val core: String, val marker: String?)

    private fun parse(raw: String, side: String): ParseOutcome {
        if (raw.length > DictPackVersionLimits.MAX_VERSION_LENGTH) {
            return ParseBad(
                reason = DictPackVersionRejectReason.VERSION_TOO_LONG,
                message = "$side 版本串长度 ${raw.length} 超过上限 " +
                    "${DictPackVersionLimits.MAX_VERSION_LENGTH}",
            )
        }

        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParseBad(
                reason = DictPackVersionRejectReason.FEWER_SEGMENTS,
                message = "$side 版本串去空白后为空，无主版本段",
            )
        }

        if (trimmed.startsWith("-")) {
            return ParseBad(
                reason = DictPackVersionRejectReason.NEGATIVE_MAJOR,
                message = "$side 主版本号「$trimmed」为负，版本域约定段值非负",
            )
        }

        val split = splitMarker(trimmed)
        val parts = split.core.split(".")

        if (parts.size > DictPackVersionLimits.MAX_SEGMENT_COUNT) {
            return ParseBad(
                reason = DictPackVersionRejectReason.SEGMENT_COUNT_OVER_CAP,
                message = "$side 版本段数 ${parts.size} 超过上限 " +
                    "${DictPackVersionLimits.MAX_SEGMENT_COUNT}",
            )
        }

        val numbers = ArrayList<Long>(parts.size)
        parts.forEachIndexed { index, part ->
            when {
                part.isEmpty() -> return ParseBad(
                    reason = DictPackVersionRejectReason.EMPTY_SEGMENT,
                    message = "$side 版本第 ${index + 1} 段为空（连续点号或首尾点号）",
                )
                !DIGIT_REGEX.matches(part) -> return ParseBad(
                    reason = DictPackVersionRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "$side 版本第 ${index + 1} 段「$part」不是纯非负数字",
                )
            }
            val value = part.toLongOrNull()
                ?: return ParseBad(
                    reason = DictPackVersionRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "$side 版本第 ${index + 1} 段「$part」超出整数范围",
                )
            if (value > DictPackVersionLimits.MAX_SEGMENT_VALUE) {
                return ParseBad(
                    reason = DictPackVersionRejectReason.SEGMENT_OVER_CAP,
                    message = "$side 版本第 ${index + 1} 段数值 $value 超过上限 " +
                        "${DictPackVersionLimits.MAX_SEGMENT_VALUE}",
                )
            }
            numbers.add(value)
        }

        val major = numbers[0].toInt()
        val minor = numbers.getOrElse(1) { 0L }.toInt()
        val patch = numbers.getOrElse(2) { 0L }.toInt()
        val normalized = buildString {
            append(major).append('.').append(minor).append('.').append(patch)
            if (split.marker != null) {
                append('-').append(split.marker)
            }
        }
        return ParseOk(
            DictPackVersion(
                major = major,
                minor = minor,
                patch = patch,
                marker = split.marker,
                normalized = normalized,
            ),
        )
    }

    /** 按首个 `-` 或 `+` 切出构建标记；无标记时 [MarkerSplit.marker] 为 null。 */
    private fun splitMarker(text: String): MarkerSplit {
        val markerIndex = text.indexOfAny(charArrayOf('-', '+'))
        if (markerIndex < 0) {
            return MarkerSplit(core = text, marker = null)
        }
        return MarkerSplit(
            core = text.substring(0, markerIndex),
            marker = text.substring(markerIndex + 1),
        )
    }

    /**
     * 逐段数值比较主序：主 → 次 → 修订，缺段按 0 补齐；返回概念序，不依赖集合序与 hash 序。
     */
    private fun compareCore(a: DictPackVersion, b: DictPackVersion): DictPackVersionOrder {
        val aParts = intArrayOf(a.major, a.minor, a.patch)
        val bParts = intArrayOf(b.major, b.minor, b.patch)
        for (index in 0..2) {
            when {
                // a=已装、b=候选：已装低于候选 → 候选更新（NEWER）；已装高于候选 → 降级拒绝（OLDER）。
                aParts[index] < bParts[index] -> return DictPackVersionOrder.NEWER
                aParts[index] > bParts[index] -> return DictPackVersionOrder.OLDER
            }
        }
        return DictPackVersionOrder.SAME
    }

    /** 主序一致后的标记存在性裁决：存在性一致跳过；不一致按正式版高于预发版裁概念序。 */
    private fun adjudicateMarker(
        installed: DictPackVersion,
        candidate: DictPackVersion,
    ): DictPackVersionState {
        val installedHasMarker = installed.marker != null
        val candidateHasMarker = candidate.marker != null

        if (installedHasMarker == candidateHasMarker) {
            return adjudicated(
                installed = installed,
                candidate = candidate,
                verdict = DictPackVersionVerdict.SAME_VERSION_SKIP,
                order = DictPackVersionOrder.SAME,
            )
        }

        // 候选无标记、已装有标记：候选是更新的正式版，概念序 NEWER；反之 OLDER。
        val order = if (!candidateHasMarker && installedHasMarker) {
            DictPackVersionOrder.NEWER
        } else {
            DictPackVersionOrder.OLDER
        }
        return adjudicated(
            installed = installed,
            candidate = candidate,
            verdict = DictPackVersionVerdict.CONCEPTUAL_ASCENDING,
            order = order,
        )
    }

    /** 组装已裁决态：两端规范化串随版本原样回带。 */
    private fun adjudicated(
        installed: DictPackVersion,
        candidate: DictPackVersion,
        verdict: DictPackVersionVerdict,
        order: DictPackVersionOrder,
    ): DictPackVersionState.Adjudicated = DictPackVersionState.Adjudicated(
        installed = installed,
        candidate = candidate,
        verdict = verdict,
        order = order,
        installedNormalized = installed.normalized,
        candidateNormalized = candidate.normalized,
    )

    /** 组装拒绝态：原因码与两侧原始串原样回带，不抛异常、不静默兜底。 */
    private fun rejected(
        outcome: ParseOutcome,
        installedRaw: String,
        candidateRaw: String,
    ): DictPackVersionState.Rejected {
        val bad = outcome as ParseBad
        return DictPackVersionState.Rejected(
            reason = bad.reason,
            message = bad.message,
            installedRaw = installedRaw,
            candidateRaw = candidateRaw,
        )
    }
}
