package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.contract.PERSON_LINK_PREFIX
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.AppearanceTable
import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.NameVariantKey
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonSource
import io.legado.app.help.person.graph.CoPresent
import kotlin.math.abs

/**
 * 人名 Provider（优先级链第 3 层）。
 *
 * 钩子对齐规格 §6：PersonProfile.profileOf / canonical；生卒取选中档案自身字段。
 * - 一人十几种称呼（本名 / 字 / 号 / 谥号 / 爵号 / 邦称 / 排行）归并到本名；
 * - 同名人物按 [anchor] 锚定年代与上下文印证消歧，其余同名收进 candidates 一键切换；
 * - 命中后填 kind=人名，headline=本名+身份，body=生卒+国籍+一句话小传+别名+谱系，
 *   actions=OpenPerson / OpenRelation，source=Harvard CBDB 收录号等权威出处。
 * - 不凭姓名猜身份、不编生卒；生卒无载如实写「生卒无载」。
 *
 * 年代消歧（验收 4.1-3）：
 * - 本 Provider 在初始化时把自身查询入口注册进 [ContextAnchor.personProvider]，
 *   供全 app 唯一消歧入口 [ContextAnchor.resolve] 按锚点年 / 区间做时空过滤；
 * - [query] 内部不再走「年份盲查」：先取 [PersonProfile.candidatesOf] 全部同名档案，
 *   再按锚点年（精确年优先）/ 锚点区间在气泡层做生卒区间覆盖 → 中点就近 → preferred 排序，
 *   选中默认项，其余同名进候选。D2 facade 未暴露 year 形参，故排序口径复刻
 *   PersonDirectory.disambiguate，档案生卒字段本身就是消歧依据，不另造派生数据。
 */
object PersonProvider : BubbleProvider {

    /** 同场人物清单上限：口径同人物 Sheet 同场段（前 8 名共现者）。 */
    private const val CAST_LIMIT = 8

    init {
        bindAnchorProvider()
    }

    /**
     * 注册到共享消歧总线：称呼 → 人物候选列表。可重复调用（幂等覆盖为本 Provider 入口）。
     * 单独暴露成函数，便于 Resolver.preload 预热后显式重绑，不依赖对象初始化时序。
     */
    fun bindAnchorProvider() {
        ContextAnchor.personProvider = { name -> anchorCandidates(name) }
    }

    override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? {
        if (pos !in paragraph.indices) return null
        // 先按 2~5 字长词窗口查称谓 / 全名（谥号、爵称、排行称谓在别名库归并）。
        for (span in BubbleSupport.windows(paragraph, pos, 5)) {
            if (span.length < 2) continue
            query(span.token, anchor)?.let { return it }
        }
        return null
    }

    override fun query(token: String, anchor: ContextAnchor): BubbleContent? {
        val clean = BubbleSupport.cleanToken(token)
        if (clean.length < 2) return null

        // 全部同名档案（含默认命中项）；锚点年代透传后在本地排序选默认。
        val all = runCatching { PersonProfile.candidatesOf(clean) }.getOrNull().orEmpty()
        val selected = selectByAnchor(all, anchor)
            ?: runCatching { PersonProfile.profileOf(clean) }.getOrNull()
            ?: return null

        val others = all.filter { it.personId != selected.personId }
        val canonical = selected.name.ifBlank {
            runCatching { PersonProfile.canonical(clean) }.getOrNull().orEmpty()
        }

        // 生卒取选中档案自身字段，避免再走一次年份盲查的 lifeSpan。
        val birth = selected.birthYear
        val death = selected.deathYear

        // 归一键只做比对去重：同键变体（繁简 / 全半角 / 首尾空白 / 零宽）只留首现原文，显示文本不改写、不换简体。
        val callNames = NameVariantKey.distinctByKey(buildList {
            selected.courtesyName?.let { add("字 $it") }
            selected.styleName?.let { add("号 $it") }
            addAll(selected.titles.map { "爵谥 $it" })
            addAll(selected.aliases)
        })

        val bodyParts = ArrayList<String>(4)
        bodyParts += BubbleSupport.lifeSpanText(birth, death)
        if (selected.nationality.isNotBlank()) bodyParts += selected.nationality
        if (selected.identity.isNotBlank()) bodyParts += selected.identity
        if (selected.biography.isNotBlank()) bodyParts += selected.biography
        if (callNames.isNotEmpty()) bodyParts += "称谓　" + NameVariantKey.distinctByKey(callNames).joinToString(NameVariantKey.ALIAS_JOINER)

        val detailParts = ArrayList<String>(6)
        detailParts += "本名　${selected.name}"
        if (callNames.isNotEmpty()) detailParts += "字 / 号 / 别称　" + NameVariantKey.distinctByKey(callNames).joinToString(NameVariantKey.ALIAS_JOINER)
        detailParts += "生卒　" + BubbleSupport.lifeSpanText(birth, death)
        if (selected.identity.isNotBlank()) detailParts += "身份　${selected.nationality}·${selected.identity}"
        if (selected.biography.isNotBlank()) detailParts += "小传　${selected.biography}"
        if (selected.notableEvent.isNotBlank()) detailParts += "事迹　${selected.notableEvent}"
        if (selected.lineage.isNotEmpty()) detailParts += "谱系　" + NameVariantKey.distinctByKey(selected.lineage).joinToString(NameVariantKey.ALIAS_JOINER)

        // D8 · 同场人物：复用 D14 共现边同源的章级共现管道（AppearanceTable 同章同现聚合，
        // 与关系图边 / 人物 Sheet 同场段同一数据来源，不另造抽取管道）；空共现不出段。
        val cast = coPresentEntries(selected.personId)
        if (cast.isNotEmpty()) {
            detailParts += "【同场人物】"
            detailParts += cast.map { "· ${it.name}（共 ${it.hits} 章）" }
        }

        // D8 · 首末次出场：复用 W06 密封解析结果；仅 Hit 分支落段，其余边界（未索引 / 位置缺失 /
        // 跨作品歧义 / 查无此人）不往人物档案气泡挂首末行，边界态不伪装成有载。
        appearIndexLines(canonical.ifBlank { selected.name }, anchor, selected.personId)?.let { lines ->
            detailParts += "【首末出场】"
            detailParts += lines
        }

        // 同名候选：query 为可查裸名，展示带朝代 / 身份装饰。
        val doubletCandidates = others.map { other ->
            val decor = listOfNotNull(other.dynasty, other.identity)
                .filter { it.isNotBlank() }
                .joinToString("·")
            BubbleCandidate(
                query = other.name,
                display = if (decor.isBlank()) other.name else "${other.name}（$decor）",
            )
        }
        // 同场人物行：personId 经候选行通道携带，query 编码 `person:<主键>` 交覆盖层分派人物
        // 详情；空主键该行 query 为空串，沿用「空串表示不可点」既有契约，不编身份。
        val castCandidates = cast.map { entry ->
            BubbleCandidate(
                query = entry.personId.takeIf { it.isNotBlank() }
                    ?.let { PERSON_LINK_PREFIX + it }
                    .orEmpty(),
                display = entry.name,
            )
        }
        val candidates = doubletCandidates + castCandidates

        // 注音走人名专用异读门面（档案读音 > 注册整词覆盖 > 内置异读表）；
        // 专用读音未命中保持 null，交上层字库兜底，本层不猜读音。
        val phonetic = runCatching {
            PersonProfile.pinyinOf(canonical.ifBlank { selected.name })
        }.getOrNull()?.takeIf { it.isNotBlank() }

        return BubbleContent(
            kind = BubbleKind.PERSON,
            token = canonical,
            phonetic = phonetic,
            headline = buildString {
                append(canonical)
                if (selected.identity.isNotBlank()) append(" · ").append(selected.identity)
            },
            body = bodyParts.joinToString("\n"),
            detail = detailParts.joinToString("\n"),
            actions = listOf(
                Action.OpenPerson(canonical, selected.personId),
                Action.OpenRelation(canonical),
            ),
            candidates = candidates,
            source = selected.source.label,
        )
    }

    // ---------- 锚点消歧 ----------

    /** 称呼 → 注册给 [ContextAnchor.personProvider] 的候选列表；查无此人返回空列表，不塞假数据。 */
    private fun anchorCandidates(name: String): List<ContextAnchor.Candidate> {
        val clean = BubbleSupport.cleanToken(name)
        if (clean.length < 2) return emptyList()
        return runCatching { PersonProfile.candidatesOf(clean) }
            .getOrNull()
            .orEmpty()
            .map(::toAnchorCandidate)
    }

    private fun toAnchorCandidate(p: PersonProfile): ContextAnchor.Candidate =
        ContextAnchor.Candidate(
            id = p.personId,
            name = p.name,
            type = ContextAnchor.Type.PERSON,
            tier = if (p.preferred) 1 else 0,
            start = p.birthYear,
            end = p.deathYear,
            aliases = p.allCallNames,
            confidence = when (p.source) {
                // CBDB 学术库收录按 HIGH；公版典籍单源按 MEDIUM；low 不进默认命中。
                is PersonSource.Cbdb -> ContextAnchor.Confidence.HIGH
                is PersonSource.Classic -> ContextAnchor.Confidence.MEDIUM
            },
            source = p.source.label,
            note = listOfNotNull(p.identity, p.biography).filter { it.isNotBlank() }.joinToString(" · "),
        )

    /**
     * 同名消歧排序（对齐 PersonDirectory.disambiguate 口径）：
     * 0. 分层过滤：L3 孤证（[ConfidenceTier.canDefault] = false）不进默认命中；
     *    全部为孤证时才回退孤证池；其余同名者仍留在候选清单，不丢弃；
     * 1. 锚点精确年被生卒区间覆盖者优先；
     * 2. 锚点区间与生卒区间相交者优先；
     * 3. 生卒中点距锚点（精确年 / 区间中点）最近者；
     * 4. 锚点书非空时，取在当前书有出场记录者（年代口径都分不出时的兜底偏向）；
     * 5. 仍无法区分取 [PersonProfile.preferred]，否则首位。
     */
    private fun selectByAnchor(
        candidates: List<PersonProfile>,
        anchor: ContextAnchor,
    ): PersonProfile? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first()

        // L3 孤证不进默认命中；全是孤证时才回退孤证池，避免一上来抛脏数据。
        val defaultable = candidates.filter { it.tier.canDefault }
        val pool = defaultable.ifEmpty { candidates }

        val year = anchor.getYear()
        if (year != null) {
            pool.firstOrNull { inSpan(it, year) }?.let { return it }
            nearestMidpoint(pool, year)?.let { return it }
        }

        val range = anchor.getRange() ?: anchor.candidateYears.firstOrNull()
        if (range != null) {
            pool.firstOrNull { overlaps(it, range) }?.let { return it }
            nearestMidpoint(pool, (range.first + range.last) / 2)?.let { return it }
        }

        // 锚点书非空：优先在当前书有出场记录的候选（口径同 AppearIndexProvider.selectDefault）。
        // 同名碰撞且无年代 / 区间可辨时，避免被先注册、本书无记录的旧档案顶掉，错配到空出场人物。
        val book = anchor.bookId
        if (book.isNotBlank()) {
            pool.firstOrNull { candidateHasRecordInBook(it, book) }?.let { return it }
        }

        return pool.firstOrNull { it.preferred } ?: pool.first()
    }

    private fun inSpan(p: PersonProfile, year: Int): Boolean =
        p.birthYear != null && p.deathYear != null && year in p.birthYear!!..p.deathYear!!

    /** 该候选在锚点书是否有出场记录；按主键直查出场表，不走称呼归并，避免同名二次错配。 */
    private fun candidateHasRecordInBook(p: PersonProfile, bookId: String): Boolean =
        runCatching { PersonDirectory.appearancesOf(p.personId) }
            .getOrNull()
            .orEmpty()
            .any { it.bookId == bookId }

    private fun overlaps(p: PersonProfile, range: IntRange): Boolean =
        p.birthYear != null && p.deathYear != null &&
            p.birthYear!! <= range.last && p.deathYear!! >= range.first

    private fun nearestMidpoint(candidates: List<PersonProfile>, target: Int): PersonProfile? {
        val withMid = candidates.mapNotNull { p ->
            val b = p.birthYear ?: return@mapNotNull null
            val d = p.deathYear ?: return@mapNotNull null
            p to (b + d) / 2
        }
        if (withMid.isEmpty()) return null
        return withMid.minByOrNull { abs(it.second - target) }!!.first
    }

    // ---------- D8 · 同场人物 / 首末次出场 ----------

    /**
     * 同场人物快照：共现章数降序取前 [CAST_LIMIT]。主键 → 展示名口径同人物 Sheet
     * （档案查不到兜底「人物#尾6」）；行模型复用 D14 关系图包 [CoPresent]，不另建气泡侧 DTO；
     * [CoPresent.personId] 透传共现对方主键，供候选行跳转通道携带。
     * 数据源为出场表同章同现聚合（D14 共现边的持久化对应管道），不重复抽取段落共现。
     */
    private fun coPresentEntries(personId: String): List<CoPresent> {
        if (personId.isBlank()) return emptyList()
        val co = runCatching { PersonDirectory.coAppearedPersonIds(personId, CAST_LIMIT) }
            .getOrElse { emptyList() }
        return co.map { (otherId, chapters) ->
            val name = runCatching { PersonProfile.profileOf("", otherId)?.name }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "人物#${otherId.takeLast(6)}"
            CoPresent(name = name, hits = chapters, sample = "", label = "", personId = otherId)
        }
    }

    /**
     * 首末出场行：仅 [AppearIndexResult.Hit] 返回「首次 / 末次」成对行；其余边界返回 null
     * （不出段、不降级既有档案气泡）。解析一路 [runCatching] 兜住，异常不抛进 Resolver。
     */
    private fun appearIndexLines(
        name: String,
        anchor: ContextAnchor,
        personId: String,
    ): List<String>? {
        val result = runCatching {
            AppearIndexProvider.resolve(name, anchor, preferredPersonId = personId)
        }.getOrNull() ?: return null
        val hit = result as? AppearIndexResult.Hit ?: return null
        return listOf(
            "首次　${appearLabel(hit.first)}",
            "末次　${appearLabel(hit.last)}",
        )
    }

    /** 出场行标签口径同 [AppearIndexProvider]：章名（书号）+ ≤46 字行摘要；行摘要空只留章名。 */
    private fun appearLabel(r: AppearanceRecord): String {
        val title = AppearanceTable.chapterTitleOf(r)
        val label = if (r.bookId.isNotBlank()) "$title（${r.bookId}）" else title
        val one = r.line.replace('\n', ' ')
        val line = if (one.length <= 46) one else one.take(45) + "…"
        return if (line.isBlank()) label else "$label　$line"
    }
}
