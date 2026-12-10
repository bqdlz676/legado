package io.legado.app.core.a2.provider2

/**
 * 书源能力位判定核心件：搜索 / 详情 / 目录 / 正文四类能力与优先级分值都在这里裁定。
 *
 * 为什么存在：书源是否可接某个阅读动作，必须由功能侧纯函数给出统一结论，避免各
 * 入口自己拼能力位导致同一源在不同页面判出不同可用性。本件不发请求、不读会话状态，
 * 同一输入两次判定逐字段一致。
 */
object SourceCapability {

    /** 书源画像（不可变纯数据）：能力位开关与存活标记。 */
    data class SourceProfile(
        val sourceId: String,
        val hasSearch: Boolean,
        val hasDetail: Boolean,
        val hasToc: Boolean,
        val hasContent: Boolean,
        val priority: Int,
        val alive: Boolean,
    )

    /** 能力评分（不可变纯数据）：四类能力位合计与加权总分。 */
    data class AbilityScore(
        val canSearch: Boolean,
        val canDetail: Boolean,
        val canToc: Boolean,
        val canContent: Boolean,
        val score: Int,
    )

    /** 判定回执三态。 */
    sealed interface CapabilityOutcome {

        /** 字段齐备且能力位可判定：给出能力评分。 */
        data class Assumed(val score: AbilityScore) : CapabilityOutcome

        /** 非关键字段缺失或缺省，按兜底能力位出评分，回执带说明。 */
        data class Clamped(
            val score: AbilityScore,
            val reason: String,
        ) : CapabilityOutcome

        /** 关键字段非法：没有可判定的能力位，兜底评分随回执返回。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
            val fallback: AbilityScore,
        ) : CapabilityOutcome
    }

    /** 全零兜底评分：非法输入出账时返回。 */
    private val FALLBACK_SCORE = AbilityScore(
        canSearch = false,
        canDetail = false,
        canToc = false,
        canContent = false,
        score = 0,
    )

    /**
     * 判定一个书源画像的能力位与分值。
     *
     * 纯函数：源标识为空判 Invalid；其余能力位缺省按 false 兜底并标 Clamped；
     * 优先级为负时按 0 计入，不影响能力位合法性。
     */
    fun evaluate(profile: SourceProfile): CapabilityOutcome {
        if (profile.sourceId.isBlank()) {
            return CapabilityOutcome.Invalid(
                field = "sourceId",
                rawValue = "",
                fallback = FALLBACK_SCORE,
            )
        }
        val flagCount = listOf(
            profile.hasSearch,
            profile.hasDetail,
            profile.hasToc,
            profile.hasContent,
        ).count { it }
        val safePriority = if (profile.priority < 0) 0 else profile.priority
        val score = flagCount * 10 + safePriority
        val ability = AbilityScore(
            canSearch = profile.hasSearch,
            canDetail = profile.hasDetail,
            canToc = profile.hasToc,
            canContent = profile.hasContent,
            score = score,
        )
        val missingNonCritical = !profile.alive
        return if (missingNonCritical) {
            CapabilityOutcome.Clamped(score = ability, reason = "source-not-alive")
        } else {
            CapabilityOutcome.Assumed(score = ability)
        }
    }

    /**
     * 判断能力评分是否至少支持一项阅读动作；全 false 返回 false，不把死源当可用。
     */
    fun supportsAny(score: AbilityScore): Boolean {
        return score.canSearch || score.canDetail || score.canToc || score.canContent
    }

    /**
     * 两项能力位是否互补：一方缺的另一方具备，合并后覆盖更全。
     */
    fun complements(left: AbilityScore, right: AbilityScore): Boolean {
        val leftGaps = listOf(!left.canSearch, !left.canDetail, !left.canToc, !left.canContent)
        val leftFill = listOf(left.canSearch, left.canDetail, left.canToc, left.canContent)
        val rightGaps = listOf(!right.canSearch, !right.canDetail, !right.canToc, !right.canContent)
        val rightFill = listOf(right.canSearch, right.canDetail, right.canToc, right.canContent)
        // 双向缺口都被对方补齐才算互补：任一方仍有未填缺口即不成立。
        return leftGaps.zip(rightFill).all { (gap, fill) -> !gap || fill } &&
            rightGaps.zip(leftFill).all { (gap, fill) -> !gap || fill }
    }

    /** 能力位齐备度：可用能力数 / 四类能力总数；空画像返回 0。 */
    fun coverage(score: AbilityScore): Double {
        val used = listOf(score.canSearch, score.canDetail, score.canToc, score.canContent).count { it }
        return used / 4.0
    }
}
