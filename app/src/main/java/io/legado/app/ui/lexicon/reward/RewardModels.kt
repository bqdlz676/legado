package io.legado.app.ui.lexicon.reward

import io.legado.app.core.lexicon.unresolved.TerminalState
import io.legado.app.core.lexicon.unresolved.UnresolvedEntry

/**
 * 开放考据（悬赏）列表展示模型：台账在池条目的只读镜像。
 *
 * 纯数据层：不持 Android / UI 类型，字段口径回源 [UnresolvedEntry] 11 列；终态角标按
 * [TerminalState] 收口，候选待复核态（reader 映射为 [TerminalState.RESOLVED]）不在列表上按已解展示。
 */
data class RewardItem(
    val ledgerId: String,
    val subject: String,
    val domain: String,
    val missingFields: String,
    val status: String,
    val attempts: Int,
    val note: String,
    val triedSources: String,
    val nextSources: String,
    val terminal: TerminalState?,
) {

    /** 终态角标文案；候选 / 未裁决态不得标成「已解」。 */
    val badgeText: String
        get() = when (terminal) {
            TerminalState.EXHAUSTED -> "源尽待人工 · 需人工定锚"
            TerminalState.UNREACHABLE -> "待外部源复核"
            TerminalState.RESOLVED -> "候选待复核"
            TerminalState.EXEMPT -> "豁免留痕"
            TerminalState.NOISE -> "噪声留痕"
            null -> "在池待考"
        }

    /** 已试源数量（`;` 分段计数，空串记 0）。 */
    val triedSourceCount: Int = countSegments(triedSources)

    /** 候选源数量（`;` 分段计数，空串记 0）。 */
    val nextSourceCount: Int = countSegments(nextSources)

    private fun countSegments(raw: String): Int =
        raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }.size

    companion object {
        /** 台账条目 → 展示模型；终态由查询层按 reader 只读接口取定后注入。 */
        fun from(entry: UnresolvedEntry, terminal: TerminalState?): RewardItem =
            RewardItem(
                ledgerId = entry.id,
                subject = entry.subject,
                domain = entry.domain,
                missingFields = entry.missingFields,
                status = entry.status,
                attempts = entry.attempts,
                note = entry.note,
                triedSources = entry.triedSources,
                nextSources = entry.nextSources,
                terminal = terminal,
            )
    }
}

/**
 * 出站箱条目状态：当前仅 [PENDING]（已认领 / 待审）。
 * 采纳 / 驳回由数据流水线 L1 机核 + 人工终审回写；App 侧不改台账、不置已解。
 */
enum class RewardSubmissionStatus { PENDING }

/**
 * 开放考据出站箱记录（应用私有目录暂存，非 assets、不回写主表 / manifest）。
 *
 * schema：
 * - [submissionId] 提交回执主键（本地 UUID）；
 * - [ledgerId] 锚定台账条目；[subject] / [domain] 冗余快照，供离线回显；
 * - [claimant] 贡献者本地别名（可空，不采集实名）；
 * - [sourceLocation] 定位出处（必填：书名 + 卷篇章回 / 页码行号，或可复核 URL）；
 * - [excerpt] 逐字摘录原文（必填，不许只填摘要）；
 * - [submittedAtUtc] 提交时间（UTC ISO 串）；
 * - [status] 固定 [RewardSubmissionStatus.PENDING]。
 */
data class RewardSubmission(
    val submissionId: String,
    val ledgerId: String,
    val subject: String,
    val domain: String,
    val claimant: String,
    val sourceLocation: String,
    val excerpt: String,
    val submittedAtUtc: String,
    val status: RewardSubmissionStatus = RewardSubmissionStatus.PENDING,
) {

    /**
     * 出处必填校验：定位出处与逐字摘录任一为空白即不满足入库条件。
     * 无出处拒绝进入出站箱（方案 §4.5「无出处提交」拦阻口径）。
     */
    val hasRequiredSource: Boolean
        get() = sourceLocation.isNotBlank() && excerpt.isNotBlank()
}
