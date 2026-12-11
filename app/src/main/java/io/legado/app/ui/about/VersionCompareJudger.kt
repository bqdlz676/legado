package io.legado.app.ui.about

/**
 * 关于页版本串比较与更新提示判定的纯函数内核：解析版本串、逐段数值比较、预发布链裁决，
 * 收成 [VersionCompareState] 出口（纯 JVM，零平台 / 视图 / 配置依赖）。
 *
 * 为什么存在：把「版本串是否合法、谁高谁低、够不够提示更新」这套封闭规则抽成无状态纯函数：
 * 同一 `(本机版本串, 候选版本串)` 两次调用结论逐字段一致；不联网、不读时钟、不读 Prefs、
 * 不持有可变状态，可在单测里逐分支推演。校验未过显式拒绝（带原因），版本更低进降级嫌疑态，
 * 不抛异常、不静默出空。
 *
 * 〔比较口径〕
 * - 段式逐段数值比较：`1.10` 高于 `1.9`，不按字符串字典序；
 * - 段数不同时缺段按 0 补齐：`1.9` 与 `1.9.0` 相同，`2.0.0` 高于 `1.9`；
 * - 预发布后缀参与优先级：正式版高于同核心段预发布版；数字标识符比数值，字母标识符比
 *   ASCII 字典序，数字 < 字母，短链 < 长链；构建元数据不参与优先级；
 * - 前导零按数值归一：`1.01` 与 `1.1` 判相同；空串、非数字段、段数超上限、超长段、
 *   非 ASCII 后缀、空段、版本串超长一律进 [VersionCompareState.Rejected]。
 *
 * 〔分工〕本件只做版本串比较与「是否提示更新」的判定；不筛发布清单 ABI / 变体
 * （归 `help/update/AppUpdateSelector`），不接下载、忽略版本与弹窗渲染。
 */
object VersionCompareJudger {

    /** 纯非负十进制数字段。 */
    private val DIGIT_REGEX = Regex("^[0-9]+$")

    /** 预发布 / 构建标识符允许的 ASCII 字符：字母、数字、连字符。 */
    private val IDENTIFIER_REGEX = Regex("^[0-9A-Za-z-]+$")

    /**
     * 发起一轮新旧版本比对：先解析两侧版本串，再按核心段、预发布链顺序比较，最后裁决提示去向。
     *
     * @param currentRaw 本机已装版本串
     * @param candidateRaw 远端候选版本串
     * @return 比对结论 sealed 态；任一版本串非法落 [VersionCompareState.Rejected]
     */
    fun compare(currentRaw: String, candidateRaw: String): VersionCompareState {
        val current = parse(currentRaw, side = "本机")
        val candidate = parse(candidateRaw, side = "候选")

        val currentVersion = (current as? ParseOk)?.version
            ?: return rejected(current, currentRaw, candidateRaw)
        val candidateVersion = (candidate as? ParseOk)?.version
            ?: return rejected(candidate, currentRaw, candidateRaw)

        val comparison = compareVersions(currentVersion, candidateVersion)
        // comparison 为 compare(current, candidate) 符号：current 高于候选 → 候选更旧（OLDER）；
        // current 低于候选 → 候选更新（NEWER）。序口径见 [VersionCompareOrder]。
        val order = when {
            comparison > 0 -> VersionCompareOrder.OLDER
            comparison < 0 -> VersionCompareOrder.NEWER
            else -> VersionCompareOrder.SAME
        }
        val verdict = when (order) {
            VersionCompareOrder.NEWER -> VersionCompareVerdict.UPDATE_AVAILABLE
            VersionCompareOrder.SAME -> VersionCompareVerdict.UP_TO_DATE
            VersionCompareOrder.OLDER -> VersionCompareVerdict.DOWNGRADE_SUSPECT
        }
        return VersionCompareState.Adjudicated(
            current = currentVersion,
            candidate = candidateVersion,
            order = order,
            verdict = verdict,
            currentNormalized = currentVersion.normalized,
            candidateNormalized = candidateVersion.normalized,
        )
    }

    /**
     * 以事件形式发起比对：等价于 [compare]，供上层按事件归约持有状态。
     */
    fun compare(event: VersionCompareEvent.Compare): VersionCompareState =
        compare(event.currentRaw, event.candidateRaw)

    /** 解析出口：合法携带版本；非法携带拒绝原因与人读说明。 */
    private sealed interface ParseOutcome
    private data class ParseOk(val version: VersionCompareVersion) : ParseOutcome
    private data class ParseBad(
        val reason: VersionCompareRejectReason,
        val message: String,
    ) : ParseOutcome

    private fun parse(raw: String, side: String): ParseOutcome {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParseBad(
                reason = VersionCompareRejectReason.EMPTY_VERSION,
                message = "${side}版本串去空白后为空",
            )
        }
        if (trimmed.length > VersionCompareLimits.MAX_VERSION_LENGTH) {
            return ParseBad(
                reason = VersionCompareRejectReason.VERSION_TOO_LONG,
                message = "${side}版本串长度 ${trimmed.length} 超过上限 ${VersionCompareLimits.MAX_VERSION_LENGTH}",
            )
        }

        val coreAndPre: String
        val buildMetadata: String?
        val plusIndex = trimmed.indexOf('+')
        if (plusIndex >= 0) {
            coreAndPre = trimmed.substring(0, plusIndex)
            val metadata = trimmed.substring(plusIndex + 1)
            val metadataBad = validateSuffixIdentifiers(metadata, side, "构建元数据")
            if (metadataBad != null) return metadataBad
            buildMetadata = metadata
        } else {
            coreAndPre = trimmed
            buildMetadata = null
        }

        val coreText: String
        val preText: String?
        val dashIndex = coreAndPre.indexOf('-')
        if (dashIndex >= 0) {
            coreText = coreAndPre.substring(0, dashIndex)
            preText = coreAndPre.substring(dashIndex + 1)
        } else {
            coreText = coreAndPre
            preText = null
        }

        val coreSegments = coreText.split('.')
        if (coreSegments.any { it.isEmpty() }) {
            return ParseBad(
                reason = VersionCompareRejectReason.EMPTY_SEGMENT,
                message = "${side}版本核心段存在空段（连续点号或首尾点号）",
            )
        }
        if (coreSegments.size > VersionCompareLimits.MAX_SEGMENT_COUNT) {
            return ParseBad(
                reason = VersionCompareRejectReason.SEGMENT_COUNT_OVER_CAP,
                message = "${side}版本段数 ${coreSegments.size} 超过上限 ${VersionCompareLimits.MAX_SEGMENT_COUNT}",
            )
        }

        val segments = ArrayList<Long>(coreSegments.size)
        coreSegments.forEachIndexed { index, segment ->
            when {
                !DIGIT_REGEX.matches(segment) -> return ParseBad(
                    reason = VersionCompareRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "${side}版本第 ${index + 1} 段「$segment」不是纯非负数字",
                )
                segment.length > VersionCompareLimits.MAX_SEGMENT_DIGITS -> return ParseBad(
                    reason = VersionCompareRejectReason.SEGMENT_OVERFLOW,
                    message = "${side}版本第 ${index + 1} 段「$segment」数字位宽 ${segment.length} 超过上限 " +
                        "${VersionCompareLimits.MAX_SEGMENT_DIGITS}",
                )
                else -> segments.add(segment.toLong())
            }
        }

        val preRelease = when (preText) {
            null -> null
            else -> when (val preOutcome = parsePreReleaseChain(preText, side)) {
                is PreOk -> preOutcome.ids
                is PreBad -> return ParseBad(preOutcome.reason, preOutcome.message)
            }
        }

        val normalized = buildNormalized(segments, preRelease, buildMetadata)
        return ParseOk(VersionCompareVersion(segments, preRelease, buildMetadata, normalized))
    }

    /** 预发布链解析出口；与核心段解析分开，避免把链级原因混进段级原因码。 */
    private sealed interface PreOutcome
    private data class PreOk(val ids: List<VersionComparePreReleaseId>) : PreOutcome
    private data class PreBad(
        val reason: VersionCompareRejectReason,
        val message: String,
    ) : PreOutcome

    private fun parsePreReleaseChain(text: String, side: String): PreOutcome {
        if (!isAscii(text)) {
            return PreBad(
                reason = VersionCompareRejectReason.NON_ASCII_SUFFIX,
                message = "${side}预发布后缀含 ASCII 之外的字符",
            )
        }
        val identifiers = text.split('.')
        if (identifiers.any { it.isEmpty() }) {
            return PreBad(
                reason = VersionCompareRejectReason.SEGMENT_NOT_NUMERIC,
                message = "${side}预发布标识符链存在空段",
            )
        }
        val ids = ArrayList<VersionComparePreReleaseId>(identifiers.size)
        identifiers.forEachIndexed { index, identifier ->
            if (!IDENTIFIER_REGEX.matches(identifier)) {
                return PreBad(
                    reason = VersionCompareRejectReason.SEGMENT_NOT_NUMERIC,
                    message = "${side}预发布第 ${index + 1} 个标识符「$identifier」含非法字符",
                )
            }
            ids += when {
                DIGIT_REGEX.matches(identifier) -> {
                    if (identifier.length > VersionCompareLimits.MAX_SEGMENT_DIGITS) {
                        return PreBad(
                            reason = VersionCompareRejectReason.SEGMENT_OVERFLOW,
                            message = "${side}预发布第 ${index + 1} 个标识符「$identifier」数字位宽超过上限 " +
                                "${VersionCompareLimits.MAX_SEGMENT_DIGITS}",
                        )
                    }
                    VersionComparePreReleaseId.Numeric(identifier.toLong())
                }
                else -> VersionComparePreReleaseId.Alphanumeric(identifier)
            }
        }
        return PreOk(ids)
    }

    /** 构建元数据标识符校验：非 ASCII 走 [VersionCompareRejectReason.NON_ASCII_SUFFIX]，空段 / 非法字符走非数字。 */
    private fun validateSuffixIdentifiers(metadata: String, side: String, label: String): ParseBad? {
        if (metadata.isEmpty()) {
            return ParseBad(
                reason = VersionCompareRejectReason.SEGMENT_NOT_NUMERIC,
                message = "${side}$label 为空",
            )
        }
        if (!isAscii(metadata)) {
            return ParseBad(
                reason = VersionCompareRejectReason.NON_ASCII_SUFFIX,
                message = "${side}$label 含 ASCII 之外的字符",
            )
        }
        val identifiers = metadata.split('.')
        if (identifiers.any { it.isEmpty() || !IDENTIFIER_REGEX.matches(it) }) {
            return ParseBad(
                reason = VersionCompareRejectReason.SEGMENT_NOT_NUMERIC,
                message = "${side}$label 含非法标识符「$metadata」",
            )
        }
        return null
    }

    private fun compareVersions(a: VersionCompareVersion, b: VersionCompareVersion): Int {
        val core = compareCore(a.segments, b.segments)
        if (core != 0) return core
        return comparePreRelease(a.preRelease, b.preRelease)
    }

    private fun compareCore(a: List<Long>, b: List<Long>): Int {
        val length = maxOf(a.size, b.size)
        for (index in 0 until length) {
            val left = a.getOrElse(index) { 0L }
            val right = b.getOrElse(index) { 0L }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    private fun comparePreRelease(
        a: List<VersionComparePreReleaseId>?,
        b: List<VersionComparePreReleaseId>?,
    ): Int {
        if (a == null && b == null) return 0
        if (a == null) return 1
        if (b == null) return -1
        val length = maxOf(a.size, b.size)
        for (index in 0 until length) {
            if (index >= a.size) return -1
            if (index >= b.size) return 1
            val comparison = compareIdentifier(a[index], b[index])
            if (comparison != 0) return comparison
        }
        return 0
    }

    private fun compareIdentifier(
        left: VersionComparePreReleaseId,
        right: VersionComparePreReleaseId,
    ): Int = when (left) {
        is VersionComparePreReleaseId.Numeric -> when (right) {
            is VersionComparePreReleaseId.Numeric -> left.value.compareTo(right.value)
            is VersionComparePreReleaseId.Alphanumeric -> -1
        }
        is VersionComparePreReleaseId.Alphanumeric -> when (right) {
            is VersionComparePreReleaseId.Numeric -> 1
            is VersionComparePreReleaseId.Alphanumeric -> left.text.compareTo(right.text)
        }
    }

    private fun rejected(
        outcome: ParseOutcome,
        currentRaw: String,
        candidateRaw: String,
    ): VersionCompareState.Rejected {
        val bad = outcome as ParseBad
        return VersionCompareState.Rejected(
            reason = bad.reason,
            message = bad.message,
            currentRaw = currentRaw,
            candidateRaw = candidateRaw,
        )
    }

    private fun buildNormalized(
        segments: List<Long>,
        preRelease: List<VersionComparePreReleaseId>?,
        buildMetadata: String?,
    ): String {
        var base = segments.joinToString(".")
        if (preRelease != null) {
            val chain = preRelease.joinToString(".") { id ->
                when (id) {
                    is VersionComparePreReleaseId.Numeric -> id.value.toString()
                    is VersionComparePreReleaseId.Alphanumeric -> id.text
                }
            }
            base += "-$chain"
        }
        if (buildMetadata != null) base += "+$buildMetadata"
        return base
    }

    private fun isAscii(text: String): Boolean = text.all { it.code <= 0x7F }
}
