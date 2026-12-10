package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.PersonProfile

/**
 * 同场人物 Provider（W06 新增；本单不注册进 [BubbleResolver]，接线留待 W06b 接线单）。
 *
 * 语义：点中当前场景的在场人物 X 时，回答「此刻与 X 同场的还有谁」。在场名册由阅读页壳
 * 在翻章 / 换场时经 [bindRoster] 注入；本 Provider 不自行从正文猜在场人物，也不回扫
 * 出场表替名册补人（名册是当下场景的事实源，出场表是历史共现，两者口径不同）。
 *
 * 边界全部走 [CoPresenceResult] 显式分支，禁 `null` 兜底、禁空列表冒充「无数据」：
 *  - [CoPresenceResult.Hit]：命中，`others` 为名册内排除本人（本名 / 别名）后的同场条目；
 *  - [CoPresenceResult.Ambiguous]：同名多人且锚点不足以消歧，候选全列交切换，不默认命中；
 *  - [CoPresenceResult.InsufficientRoster]：名册尚未注入（`null`）——数据不足，不是「同场无人」；
 *  - [CoPresenceResult.EmptyRoster]：名册已注入但为空——本章可辨人物为零，属显式空边界；
 *  - [CoPresenceResult.UnknownPerson]：token 归不到任何档案，交回优先级链下落。
 *
 * 异常口径同其他 Provider：查表一路 `runCatching` 兜住，不把异常抛进 Resolver。
 */
object CoPresenceProvider : BubbleProvider {

    /**
     * 当前场景在场人物名册（本名 / 称呼原样）。
     * `null` = 名册未注入（数据不足分支）；空列表 = 名册已加载但本章无人可辨（显式空边界）。
     * 为什么分成两态：「没数据」与「查到零人」是两种边界，气泡文案与后续回填策略都不同。
     */
    @Volatile
    private var presentRoster: List<String>? = null

    /** 注入当前场景在场名册；翻章 / 换场时调用。空白称呼剔除，不保留空串条目。 */
    fun bindRoster(names: List<String>) {
        presentRoster = names.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 清出名册：回到「数据不足」态，不残留上一场的人。 */
    fun clearRoster() {
        presentRoster = null
    }

    override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? {
        if (pos !in paragraph.indices) return null
        // 同场条目按人名称谓匹配，先取 2~5 字长词窗（与 PersonProvider 同一切词口径）。
        for (span in BubbleSupport.windows(paragraph, pos, 5)) {
            if (span.length < 2) continue
            query(span.token, anchor)?.let { return it }
        }
        return null
    }

    override fun query(token: String, anchor: ContextAnchor): BubbleContent? =
        when (val result = resolve(token, anchor)) {
            is CoPresenceResult.Hit -> hitContent(result)
            is CoPresenceResult.Ambiguous -> ambiguousContent(result)
            is CoPresenceResult.InsufficientRoster -> insufficientContent(
                token,
                "本章在场人物名册尚未载入，同场名单暂不可用；载入后再查。",
            )
            is CoPresenceResult.EmptyRoster -> insufficientContent(
                token,
                "本章可辨人物为零，同场名单为空。",
            )
            is CoPresenceResult.UnknownPerson -> null
        }

    /**
     * 密封结果解析入口；测试与后续接线单直接消费此返回值，不依赖 [BubbleContent] 拼串。
     * 返回值永不为 `null`：每一种边界都对应一个显式分支。
     */
    fun resolve(token: String, anchor: ContextAnchor): CoPresenceResult {
        val clean = BubbleSupport.cleanToken(token)
        if (clean.isEmpty()) return CoPresenceResult.UnknownPerson

        val all = runCatching { PersonProfile.candidatesOf(clean) }.getOrNull().orEmpty()
        if (all.isEmpty()) return CoPresenceResult.UnknownPerson

        // 名册未注入是独立于「查无此人」的边界：档案在，但当下场景数据不足。
        val roster = presentRoster ?: return CoPresenceResult.InsufficientRoster
        if (roster.isEmpty()) return CoPresenceResult.EmptyRoster

        val selected = selectDefault(all, anchor)
            ?: return CoPresenceResult.Ambiguous(all)

        // 本人剔除口径覆盖全部自称谓：本名 / 字 / 号 / 封号 / 别称；任一项出现在名册里都不算他人。
        val selfCallNames = selected.allCallNames
        val others = roster
            .filter { it !in selfCallNames }
            .map(::toCoPresent)
            .distinctBy { it.personId ?: it.query }

        return CoPresenceResult.Hit(selected, others)
    }

    // ---------- 内部 ----------

    /**
     * 同名分组选默认项：有 `preferred` 取优先者；锚定了年代 / 区间时取首位兜底；
     * 既无优先项又无锚点 → 交 [CoPresenceResult.Ambiguous]，不凭姓名猜身份。
     */
    private fun selectDefault(
        candidates: List<PersonProfile>,
        anchor: ContextAnchor,
    ): PersonProfile? {
        if (candidates.size == 1) return candidates.first()
        candidates.firstOrNull { it.preferred }?.let { return it }
        if (anchor.hasAnchor()) return candidates.first()
        return null
    }

    /** 名册条目 → 同场条目；查不到档案时保留原称呼、`personId` 为 null，不编身份。 */
    private fun toCoPresent(rosterName: String): CoPresentPerson {
        val profile = runCatching { PersonProfile.profileOf(rosterName) }.getOrNull()
        return if (profile != null) {
            CoPresentPerson(query = profile.name, display = profile.name, personId = profile.personId)
        } else {
            CoPresentPerson(query = rosterName, display = rosterName, personId = null)
        }
    }

    private fun hitContent(hit: CoPresenceResult.Hit): BubbleContent {
        val person = hit.person
        val others = hit.others
        val body = if (others.isEmpty()) {
            "名册内无其他可辨的同场人物。"
        } else {
            others.joinToString("\n") { "· ${it.display}" }
        }
        val detail = buildList {
            add("同场人物　共 ${others.size} 人")
            others.forEach { add("· ${it.display}") }
        }.joinToString("\n")

        return BubbleContent(
            kind = BubbleKind.PERSON,
            token = person.name,
            phonetic = runCatching { PersonProfile.pinyinOf(person.name) }.getOrNull(),
            headline = "${person.name} · 同场 ${others.size} 人",
            body = body,
            detail = detail,
            actions = listOf(
                Action.OpenPerson(person.name, person.personId),
                Action.OpenRelation(person.name),
            ),
            // 同场他人进候选：主键随档案透传，查不到档案的条目保留裸称呼（personId=null），
            // 不编身份、不伪造主键；点选切换优先按主键定位，主键空才退回按名检索。
            candidates = others.map { other ->
                BubbleCandidate(
                    query = other.query,
                    display = other.display,
                    personId = other.personId,
                )
            },
            source = person.source.label,
            coPresence = others,
        )
    }

    private fun ambiguousContent(ambiguous: CoPresenceResult.Ambiguous): BubbleContent {
        val candidates = ambiguous.candidates
        val lines = candidates.map { other ->
            val decor = listOfNotNull(other.dynasty, other.identity)
                .filter { it.isNotBlank() }
                .joinToString("·")
            other.name + if (decor.isBlank()) "" else "（$decor）"
        }
        return BubbleContent(
            kind = BubbleKind.PERSON,
            token = candidates.firstOrNull()?.name.orEmpty(),
            phonetic = null,
            headline = "同名 ${candidates.size} 人，无法按当前锚点消歧",
            body = "同名 ${candidates.size} 人\n" + lines.joinToString("\n"),
            detail = "同名条目：\n" + lines.joinToString("\n"),
            actions = emptyList(),
            candidates = candidates.map { other ->
                val decor = listOfNotNull(other.dynasty, other.identity)
                    .filter { it.isNotBlank() }
                    .joinToString("·")
                BubbleCandidate(
                    query = other.name,
                    display = if (decor.isBlank()) other.name else "${other.name}（$decor）",
                    personId = other.personId,
                )
            },
            source = "人名档案同名分组",
        )
    }

    /** 数据不足 / 显式空边界气泡：不开放联网与生字本入口，等场景数据载入后本地重查。 */
    private fun insufficientContent(token: String, message: String): BubbleContent {
        val t = token.ifBlank { "此处" }.trim()
        return BubbleContent(
            kind = BubbleKind.MISSING,
            token = t,
            phonetic = null,
            headline = t,
            body = message,
            detail = "同场人物依赖当前场景在场名册；名册未载入或为空时不凭出场历史补人，避免把历史共现误当当下同场。",
            actions = emptyList(),
            candidates = emptyList(),
            source = "在场数据未载入",
            allowWebSearch = false,
            allowNotebook = false,
        )
    }
}

/**
 * 同场解析密封结果（W06）。每种边界一个子类，`when` 穷尽分支，禁 `else` 兜底吞掉未显式处理的状态。
 */
sealed class CoPresenceResult {

    /** 命中：[person] 为本人档案，[others] 为名册内排除本人后的同场条目（可能为空列表——名册内确实无他人）。 */
    data class Hit(val person: PersonProfile, val others: List<CoPresentPerson>) : CoPresenceResult()

    /** 同名多人且锚点不足以消歧；[candidates] 全部交候选切换，不默认命中其中一位。 */
    data class Ambiguous(val candidates: List<PersonProfile>) : CoPresenceResult()

    /** 在场名册尚未注入：数据不足，与「名册为空」分开记。 */
    data object InsufficientRoster : CoPresenceResult()

    /** 名册已注入但为空：本章可辨人物为零，属显式空边界。 */
    data object EmptyRoster : CoPresenceResult()

    /** token 归不到任何人物档案；交回优先级链下落，本 Provider 不猜身份。 */
    data object UnknownPerson : CoPresenceResult()
}

/**
 * 名册内一名同场人物。[personId] 为 null 表示该名册称呼查不到档案：保留原称呼展示，不编身份。
 */
data class CoPresentPerson(
    val query: String,
    val display: String,
    val personId: String?,
)
