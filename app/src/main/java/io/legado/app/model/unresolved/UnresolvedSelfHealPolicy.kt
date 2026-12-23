package io.legado.app.model.unresolved

import io.legado.app.core.lexicon.unresolved.UnresolvedEntry
import java.time.Instant

/**
 * 自愈重试策略枚举（对齐 `data_scripts/retry-unresolved.py` 的 `POLICY_ENUMS` 口径）。
 *
 * - [WEEKLY] 周更 CI 口径：按周冷却，连续多轮仍缺转人工；
 * - [ON_SOURCE_CHANGE] 源变更触发：冷却窗口较短；
 * - [MANUAL] 人工策略：只统计不探测，不进自动重试队列；
 * - [UNKNOWN] 策略枚举非法 / 空：按未知口径排除，不替上层猜测分档。
 */
enum class SelfHealPolicy {
    WEEKLY,
    ON_SOURCE_CHANGE,
    MANUAL,
    UNKNOWN;

    companion object {
        /** 取 `retryPolicy` 冒号前的枚举名；空串落 [UNKNOWN]。 */
        fun parse(raw: String): SelfHealPolicy {
            val enumName = raw.split(":", limit = 1).firstOrNull()?.trim()?.lowercase()
                .orEmpty()
            return when (enumName) {
                "weekly" -> WEEKLY
                "on-source-change" -> ON_SOURCE_CHANGE
                "manual" -> MANUAL
                else -> UNKNOWN
            }
        }
    }
}

/**
 * 自愈准入裁决结果：每条在池条目入队前的收口口径；原因供流水留痕与看板展示，不回写台账。
 */
sealed interface SelfHealAdmission {

    /** 准入本轮自愈队列。 */
    object Eligible : SelfHealAdmission

    /** 被悬赏出站箱认领中：暂停自愈，避免与人工考据双写（方案 §5.4）。 */
    object ClaimedPaused : SelfHealAdmission

    /** 熔断：已超策略轮次上限，退出自动队列，转人工 / 悬赏。 */
    object FusedManual : SelfHealAdmission

    /** 状态挂起：已在候选 / 复核 / 退役留痕等跳过态。 */
    object SkippedStatus : SelfHealAdmission

    /** 策略排除：manual 或非法策略枚举。 */
    object SkippedPolicy : SelfHealAdmission

    /** 冷却期未过：按 `lastAttemptUtc` 与策略冷却窗口判定。 */
    object Cooldown : SelfHealAdmission
}

/**
 * 自愈准入纯裁决件：只依赖台账条目只读字段，不引入 Android / UI 类型。
 *
 * 口径对齐方案 §5.2 入队判据与脚本 `plan_row`：
 * - 仅 B 档 `TerminalState.UNREACHABLE` 进入自愈队列；
 * - 认领（pending 出站箱）条目暂停自愈；
 * - 超 `retryPolicy` 轮次上限熔断退出自动队列；
 * - 冷却期按 `lastAttemptUtc` 与策略枚举窗口判定；
 * - 本件不写台账、不猜义、不补典。
 */
object UnresolvedSelfHealPolicy {

    /** 冷却窗口：周更策略 7 天；源变更策略 1 天。 */
    private const val WEEKLY_COOLDOWN_MS = 7L * 24 * 60 * 60 * 1_000
    private const val ON_SOURCE_CHANGE_COOLDOWN_MS = 24L * 60 * 60 * 1_000

    /** 轮次上限缺省值：对齐台账备注「连续三轮仍缺转人工核源」。 */
    internal const val DEFAULT_MAX_ATTEMPTS = 3

    /** 脚本侧 `SKIP_STATUSES` 同口径：已挂起 / 已入复核 / 退役留痕不进自动重试。 */
    private val SKIP_STATUSES = setOf(
        "SOURCE-DEAD",
        "SOLVED-CANDIDATE",
        "MANUAL",
        "RESOLVED-CENTER",
        "LEGACY-BACKLOG",
    )

    /** 策略冷却窗口；manual / unknown 不参与冷却判定。 */
    fun cooldownMs(policy: SelfHealPolicy): Long = when (policy) {
        SelfHealPolicy.WEEKLY -> WEEKLY_COOLDOWN_MS
        SelfHealPolicy.ON_SOURCE_CHANGE -> ON_SOURCE_CHANGE_COOLDOWN_MS
        SelfHealPolicy.MANUAL, SelfHealPolicy.UNKNOWN -> 0L
    }

    /**
     * 轮次上限：优先解析策略条件里的 `max=N`；缺省 [DEFAULT_MAX_ATTEMPTS]。
     * 条件文本形如 `weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源`。
     */
    fun maxAttempts(policyRaw: String): Int {
        val match = Regex("max\\s*=\\s*(\\d+)").find(policyRaw)
        val parsed = match?.groupValues?.get(1)?.toIntOrNull()
        return parsed?.takeIf { it > 0 } ?: DEFAULT_MAX_ATTEMPTS
    }

    /** 冷却期是否已过：`lastAttemptUtc` 为空视为首轮可跑；时间戳解析失败按可跑兜底，不阻塞队列。 */
    fun cooldownPassed(entry: UnresolvedEntry, nowMs: Long): Boolean {
        val lastAttempt = entry.lastAttemptUtc.trim()
        if (lastAttempt.isEmpty()) return true
        val lastMs = runCatching { Instant.parse(lastAttempt).toEpochMilli() }
            .getOrNull() ?: return true
        val cooldown = cooldownMs(SelfHealPolicy.parse(entry.retryPolicy))
        return nowMs - lastMs >= cooldown
    }

    /** 熔断判定：已尝试轮次达到 / 超过策略上限即退出自动队列。 */
    fun isFused(entry: UnresolvedEntry): Boolean =
        entry.attempts >= maxAttempts(entry.retryPolicy)

    /**
     * 单条准入裁决。
     *
     * @param claimedIds 悬赏出站箱 pending 认领集合（由调用方解析后注入）
     */
    fun admit(
        entry: UnresolvedEntry,
        claimedIds: Set<String>,
        nowMs: Long,
    ): SelfHealAdmission {
        if (entry.id in claimedIds) return SelfHealAdmission.ClaimedPaused
        if (entry.status.trim().uppercase() in SKIP_STATUSES) return SelfHealAdmission.SkippedStatus
        val policy = SelfHealPolicy.parse(entry.retryPolicy)
        if (policy == SelfHealPolicy.MANUAL || policy == SelfHealPolicy.UNKNOWN) {
            return SelfHealAdmission.SkippedPolicy
        }
        if (isFused(entry)) return SelfHealAdmission.FusedManual
        if (!cooldownPassed(entry, nowMs)) return SelfHealAdmission.Cooldown
        return SelfHealAdmission.Eligible
    }

    /** 熔断后的人工分流标记：仅留痕说明，App 侧不改台账状态。 */
    const val FUSED_NOTE = "熔断：超出重试轮次上限，退出自动队列，转人工 / 开放考据"

    /** 认领暂停留痕说明。 */
    const val CLAIMED_NOTE = "条目已被悬赏认领（出站箱 pending），自愈暂停避免双写"

    /** 冷却期留痕说明。 */
    const val COOLDOWN_NOTE = "冷却期未过，本轮跳过"
}
