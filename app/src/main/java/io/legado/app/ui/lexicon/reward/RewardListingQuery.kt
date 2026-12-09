package io.legado.app.ui.lexicon.reward

import io.legado.app.core.lexicon.unresolved.TerminalState
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader


/**
 * 可悬赏条目查询层：在 reader 在池条目上做准入过滤与展示裁剪。
 *
 * 准入口径（方案 §1.3 / §4.5）：仅排除 [TerminalState.EXEMPT]（设计豁免红线）与
 * [TerminalState.NOISE]（登记噪声）；其余在池条目——[TerminalState.UNREACHABLE] 断点自愈候选、
 * [TerminalState.EXHAUSTED] 硬缺口、[TerminalState.RESOLVED] 候选待复核——均进悬赏列表，
 * 候选态不按已解展示。
 *
 * 本层纯 JVM：只依赖 reader 只读接口，不引入 Android 类型；单次查询异常按空序列回落，不抛穿透。
 */
class RewardListingQuery(
    private val reader: UnresolvedLedgerReader?,
) {

    /**
     * 列表查询。
     *
     * @param domain 为空串 / null 时不过滤域；否则按台账域精确匹配
     * @param keyword 命中 subject / domain / 缺口 / 备注任一即可，忽略大小写与首尾空白
     */
    fun list(domain: String? = null, keyword: String = ""): List<RewardItem> {
        val r = reader ?: return emptyList()
        val all = runCatching { r.snapshot() }.getOrElse { emptyList() }
        val targetDomain = domain?.trim().orEmpty()
        val kw = keyword.trim().lowercase()
        return all.mapNotNull { entry ->
            val state = runCatching { r.terminalState(entry.subject) }.getOrNull()
            if (state == TerminalState.EXEMPT || state == TerminalState.NOISE) return@mapNotNull null
            if (targetDomain.isNotEmpty() && entry.domain != targetDomain) return@mapNotNull null
            if (kw.isNotEmpty()) {
                val haystack = listOf(
                    entry.subject,
                    entry.domain,
                    entry.missingFields,
                    entry.note,
                ).joinToString("\u0000").lowercase()
                if (!haystack.contains(kw)) return@mapNotNull null
            }
            RewardItem.from(entry, state)
        }
    }

    /** 可选域清单：按首现序去重，供筛选 chips；reader 缺件返空表。 */
    fun domains(): List<String> {
        val r = reader ?: return emptyList()
        return runCatching { r.snapshot() }
            .getOrElse { emptyList() }
            .asSequence()
            .map { it.domain }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }
}
