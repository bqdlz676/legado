package io.legado.app.core.a2.person2

/**
 * 人物同名消歧辅助件：把姓名候选解析到唯一胜出者，并列或落空时退回对应回执态。
 *
 * 为什么独立成件：归并解决「同标识放一起」，消歧解决「同名条目算谁」；两件问题的
 * 判据不同，分件后归并规则改动不会牵动消歧口径。本件不查远端、不读会话状态，
 * 候选顺序不影响最终结论。
 */
object PersonNameResolver {

    /** 姓名候选：姓名、标识与所附别名。 */
    data class NamedPerson(
        val name: String,
        val id: String,
        val aliasOf: String,
    )

    /** 消歧回执三态。 */
    sealed interface ResolveOutcome {

        /** 唯一命中：胜出人物确定。 */
        data class Assumed(val winner: NamedPerson) : ResolveOutcome

        /** 并列多个候选：无法唯一裁定，回执带上候选表供上层兜底。 */
        data class Clamped(
            val tied: List<NamedPerson>,
            val reason: String,
        ) : ResolveOutcome

        /** 消歧失败：空名称、空候选表或无匹配，不产生胜出者。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
        ) : ResolveOutcome
    }

    /**
     * 在候选表里按姓名精确匹配；唯一命中返回胜出者，并列返回 Clamped，落空返回 Invalid。
     *
     * 纯函数：不做模糊打分，姓名完全相等才算命中；空名称 / 空候选表直接判失败态。
     */
    fun resolve(name: String, candidates: List<NamedPerson>): ResolveOutcome {
        if (name.isBlank()) {
            return ResolveOutcome.Invalid(field = "name", rawValue = name)
        }
        if (candidates.isEmpty()) {
            return ResolveOutcome.Invalid(field = "candidates", rawValue = name)
        }
        val exact = candidates.filter { it.name == name }
        return when {
            exact.isEmpty() -> ResolveOutcome.Invalid(field = "no-match", rawValue = name)
            exact.size == 1 -> ResolveOutcome.Assumed(winner = exact.first())
            else -> ResolveOutcome.Clamped(tied = exact, reason = "same-name-tie")
        }
    }

    /**
     * 姓名归一：去空白并转小写，作为比较前的规范化口径；空白输入归一为空串。
     * 为什么需要：候选表可能一侧混大小写、一侧带首尾空格，不归一会误判不重合。
     */
    fun normalizeName(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.trim().lowercase()
    }

    /**
     * 判两个候选是否指向同一人物：标识相等才算重合，避免同姓同名误并。
     */
    fun samePerson(a: NamedPerson, b: NamedPerson): Boolean {
        return a.id == b.id
    }

    /**
     * 在候选表中按标识反查；命中唯一返回胜出者，并列回 Clamped，空表 / 落空回 Invalid。
     * 这是姓名匹配之外的第二支路，供上层在别名缺失时兜底定位。
     */
    fun resolveById(id: String, candidates: List<NamedPerson>): ResolveOutcome {
        if (id.isBlank()) {
            return ResolveOutcome.Invalid(field = "id", rawValue = id)
        }
        if (candidates.isEmpty()) {
            return ResolveOutcome.Invalid(field = "candidates", rawValue = id)
        }
        val matched = candidates.filter { it.id == id }
        return when {
            matched.isEmpty() -> ResolveOutcome.Invalid(field = "id-no-match", rawValue = id)
            matched.size == 1 -> ResolveOutcome.Assumed(winner = matched.first())
            else -> ResolveOutcome.Clamped(tied = matched, reason = "id-tie")
        }
    }

    /**
     * 候选是否可接受：姓名与标识均非空；脏候选不进匹配表。
     */
    fun isValidCandidate(candidate: NamedPerson): Boolean {
        if (candidate.name.isBlank()) return false
        if (candidate.id.isBlank()) return false
        return true
    }
}
