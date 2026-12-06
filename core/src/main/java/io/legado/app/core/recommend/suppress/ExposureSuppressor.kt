package io.legado.app.core.recommend.suppress

/**
 * 曝光与抑制器：已读 / 在读 / 已屏蔽 / 近期曝光过的条目要降权或剔除，本件用不可变内存状态 +
 * nowMs 冷却窗口给出封闭抑制决策，不读系统时钟、不碰存储。
 *
 * 为什么需要它：推荐位若反复推同一本刚读完、在读或用户屏蔽的书，是明显打扰；这类抑制与打分因子
 * 不同，它是「该不该再出现」的闸口，需要独立于口味排序。本件纯函数：状态以入参快照带入，曝光登记
 * 返回新快照而不是就地改表，天然可测试、可回放；不 import 平台与 ui 包。
 *
 * 〔口径〕
 * - 决策封闭三态：保留 / 降权 / 剔除；理由码穷尽，接线层按分支处理，禁 `null` 兜底。
 * - 冷却判定：`nowMs - lastExposed < cooldownMs` 仍在冷却内；恰好等于窗口长度视为已释放。
 *   `cooldownMs ≤0` 表示不启用曝光冷却。
 * - 确定性：同状态同入参两次决策一致；id 比较前做去空白归一。
 */
object ExposureSuppressor {

    /** 默认曝光冷却窗口（毫秒）：兜底 24 小时，同一天不再重复曝光同一本。 */
    const val DEFAULT_COOLDOWN_MS: Long = 24L * 3_600_000L

    /** 抑制理由码：剔除 / 降权各自的可回源原因。 */
    enum class SuppressReason {
        /** 用户主动屏蔽：任何场景不再进推荐序。 */
        BLOCKED,

        /** 在读条目：保留在候选但降权，避免续读位与发现位抢位。 */
        READING,

        /** 已读完：无续读价值，不进常规推荐序。 */
        FINISHED,

        /** 近期刚曝光：冷却窗口内避免重复出现。 */
        RECENTLY_EXPOSED,
    }

    /** 抑制状态快照（不可变）：屏蔽集 / 在读集 / 已读集 / 最近曝光时刻表。 */
    data class SuppressionState(
        val blockedIds: Set<String>,
        val readingIds: Set<String>,
        val finishedIds: Set<String>,
        val exposures: Map<String, Long>,
    ) {
        companion object {
            /** 空状态：无任何屏蔽 / 在读 / 已读 / 曝光记录，冷启动首屏用。 */
            val EMPTY: SuppressionState = SuppressionState(emptySet(), emptySet(), emptySet(), emptyMap())
        }
    }

    /** 抑制策略（不可变）。
     * @param cooldownMs 曝光冷却窗口；≤0 不冷却。
     * @param downrankRecent 冷却内命中时：true 降权保留，false 直接剔除。
     */
    data class SuppressionPolicy(
        val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        val downrankRecent: Boolean = false,
    )

    /** 决策封闭分支：[Keep] 保留；[Downrank] 降权保留；[Exclude] 剔除出推荐序。 */
    sealed class SuppressionDecision {
        data object Keep : SuppressionDecision()
        data class Downrank(val reason: SuppressReason) : SuppressionDecision()
        data class Exclude(val reason: SuppressReason) : SuppressionDecision()
    }

    /**
     * 对单个候选给出抑制决策。判定顺序：屏蔽 → 已读完 → 在读 → 冷却曝光 → 保留。
     *
     * @param id 候选稳定标识。
     * @param state 抑制状态快照。
     * @param policy 冷却与降权策略。
     * @param nowMs 当前时刻（毫秒 epoch）；冷却只从本入参推算。
     */
    fun decide(
        id: String,
        state: SuppressionState,
        policy: SuppressionPolicy,
        nowMs: Long,
    ): SuppressionDecision {
        val key = id.trim()
        if (key in state.blockedIds) return SuppressionDecision.Exclude(SuppressReason.BLOCKED)
        if (key in state.finishedIds) return SuppressionDecision.Exclude(SuppressReason.FINISHED)
        if (key in state.readingIds) return SuppressionDecision.Downrank(SuppressReason.READING)

        val cooldown = policy.cooldownMs
        if (cooldown > 0L) {
            val last = state.exposures[key]
            if (last != null && last > 0L && nowMs - last < cooldown) {
                return if (policy.downrankRecent) {
                    SuppressionDecision.Downrank(SuppressReason.RECENTLY_EXPOSED)
                } else {
                    SuppressionDecision.Exclude(SuppressReason.RECENTLY_EXPOSED)
                }
            }
        }
        return SuppressionDecision.Keep
    }

    /**
     * 登记一次曝光：返回追加最新时刻的新快照，原状态不改写（纯函数更新）。
     *
     * @param state 原快照。
     * @param id 曝光候选标识。
     * @param nowMs 曝光时刻（毫秒 epoch）。
     */
    fun recordExposure(state: SuppressionState, id: String, nowMs: Long): SuppressionState {
        val key = id.trim()
        if (key.isEmpty()) return state
        return state.copy(exposures = state.exposures + (key to nowMs))
    }
}
