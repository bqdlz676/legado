package io.legado.app.core.a2.topic2

/**
 * 同名消歧辅助件：把同名候选解析到唯一胜出者，或在并列 / 落空时退回夹取态。
 *
 * 为什么独立成件：归并解决「同主题放一起」，消歧解决「同名条目算谁」；两件问题的
 * 判据不同，分件后归并规则改动不会牵动消歧口径。本件不查远端、不读会话状态，
 * 候选顺序不影响最终结论。
 */
object AliasDisambiguator {

    /** 候选条目：名称、所属专题与外部引用标识。 */
    data class Candidate(
        val name: String,
        val topic: String,
        val ref: String,
    )

    /** 消歧回执三态。 */
    sealed interface DisambigOutcome {

        /** 唯一命中：胜出候选确定。 */
        data class Assumed(val winner: Candidate) : DisambigOutcome

        /** 并列多个候选或无匹配：无法唯一裁定，回执带上候选表供上层兜底。 */
        data class Clamped(
            val tied: List<Candidate>,
            val reason: String,
        ) : DisambigOutcome

        /** 请求非法：空名称或空候选表，不产生胜出者。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
        ) : DisambigOutcome
    }

    /**
     * 在候选表里按名称精确匹配；唯一命中返回胜出者，并列返回 Clamped，无匹配返回 Clamped 空表。
     *
     * 纯函数：不做模糊打分，名称完全相等才算命中；名称或候选表非法时返回 Invalid。
     */
    fun resolve(name: String, candidates: List<Candidate>): DisambigOutcome {
        if (name.isBlank()) {
            return DisambigOutcome.Invalid(field = "name", rawValue = name)
        }
        if (candidates.isEmpty()) {
            return DisambigOutcome.Invalid(field = "candidates", rawValue = name)
        }
        val exact = candidates.filter { it.name == name }
        return when {
            exact.isEmpty() -> DisambigOutcome.Clamped(tied = emptyList(), reason = "no-match")
            exact.size == 1 -> DisambigOutcome.Assumed(winner = exact.first())
            else -> DisambigOutcome.Clamped(tied = exact, reason = "same-name-tie")
        }
    }

    /**
     * 别名归一：去空白并转小写，作为比较前的规范化口径；空白输入归一为空串。
     * 为什么需要：别名表与候选表可能一侧全角、一侧混大小写，不归一会误判不重合。
     */
    fun normalizeAlias(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.trim().lowercase()
    }

    /**
     * 判两个候选是否指向同一实体：同名且同引用标识才算重合，避免主题相近误并。
     */
    fun sameEntity(a: Candidate, b: Candidate): Boolean {
        return a.name == b.name && a.ref == b.ref
    }

    /**
     * 在候选表中按引用标识反查；命中唯一返回胜出者，并列回 Clamped，空表回 Invalid。
     * 这是名称匹配之外的第二支路，供上层在别名缺失时兜底定位。
     */
    fun resolveByRef(ref: String, candidates: List<Candidate>): DisambigOutcome {
        if (ref.isBlank()) {
            return DisambigOutcome.Invalid(field = "ref", rawValue = ref)
        }
        if (candidates.isEmpty()) {
            return DisambigOutcome.Invalid(field = "candidates", rawValue = ref)
        }
        val matched = candidates.filter { it.ref == ref }
        return when {
            matched.isEmpty() -> DisambigOutcome.Clamped(tied = emptyList(), reason = "ref-no-match")
            matched.size == 1 -> DisambigOutcome.Assumed(winner = matched.first())
            else -> DisambigOutcome.Clamped(tied = matched, reason = "ref-tie")
        }
    }

    /**
     * 候选是否可接受：名称与引用标识均非空；脏候选不进匹配表。
     */
    fun isValidCandidate(candidate: Candidate): Boolean {
        if (candidate.name.isBlank()) return false
        if (candidate.ref.isBlank()) return false
        return true
    }
}
