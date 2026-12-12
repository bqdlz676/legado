package io.legado.app.ui.main.library

import io.legado.app.help.artifact.ArtifactGraphEdge
import io.legado.app.help.artifact.ArtifactGraphQuery
import io.legado.app.help.artifact.ArtifactGraphQueryResult
import io.legado.app.help.artifact.ArtifactNeighborResult
import io.legado.app.help.artifact.ArtifactTaxonomy
import io.legado.app.help.artifact.GraphRelation
import io.legado.app.help.artifact.RelationDirection
import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.artifact.registry.ArtifactRegistration
import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.artifact.seed.ArtifactSeedTable

/**
 * 名物图鉴目录收口（X78）。
 *
 * 数据口径（数据可信 = 命）：
 * - 类目：唯一单源 [ArtifactRegistry.REGISTRATIONS]（十八类登记，含 N-020 扩项 deity）；
 *   类名 / 注释回链 [ArtifactTaxonomy] 同 registryId 条目，不另造第二份类清单；
 * - 条目：[ArtifactSeedTable] 种子表全量枚举，字段逐字取自 [ArtifactEntry]，不补约数、不编数据；
 * - 关系：节点 = 条目正名，边 = 条目 `relatedArtifactIds` 互链，交内核
 *   [ArtifactGraphQuery.neighbors] 两跳 BFS 与 [ArtifactGraphQuery.findPath] 最短路；
 *   本层不打分、不消歧、不重推关系、不算坐标。
 *
 * 边界口径：人物 / 地名两类为既有槽（D2 / D3 原 Provider 路径），种子表不重复收录，
 * 计数为 0 属内核既定口径；检索未命中返回空清单，由页面空态兜底，不抛异常、不留白。
 *
 * 纯 JVM：不 import Android / Compose 类型；异常收成空视图，不外抛炸界面。
 */
object ArtifactCatalog {

    // ─────────────────────────── 类目 ───────────────────────────

    /** 十八类登记（顺序照抄注册表 F-07 名单 + deity 扩项），附种子在册条目数。 */
    fun categories(): List<ArtifactCategoryRef> =
        ArtifactRegistry.REGISTRATIONS.map { registration ->
            val taxonomy = ArtifactTaxonomy.entries.firstOrNull { it.registryId == registration.id }
            ArtifactCategoryRef(
                registrationId = registration.id,
                displayName = registration.displayName,
                note = taxonomy?.note ?: registration.basis,
                count = ArtifactSeedTable.forRegistration(registration.id).size,
                source = registration.source,
                registration = registration,
            )
        }

    /** 按登记 id 反查类目；未登记返回 null（未知类目走兜底分支，不静默取首条）。 */
    fun categoryOf(registrationId: String): ArtifactCategoryRef? =
        categories().firstOrNull { it.registrationId == registrationId.trim() }

    // ─────────────────────────── 条目枚举 + 检索 ───────────────────────────

    /**
     * 浏览条目：先按类目过滤，再按关键字在正名 / 标题 / 别称 / 本事内做包含匹配。
     *
     * @param registrationId 空串表示不限类目；
     * @param query 空串表示不检索；归一化 trim + 小写后逐字包含，不做拼音 / 繁简放宽。
     */
    fun entries(registrationId: String = "", query: String = ""): List<ArtifactItemRef> {
        val all = seedEntries()
        val byCategory = if (registrationId.isBlank()) {
            all
        } else {
            all.filter { it.registrationId == registrationId.trim() }
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return byCategory
        return byCategory.filter { item ->
            item.name.lowercase().contains(q) ||
                item.headline.lowercase().contains(q) ||
                item.body.lowercase().contains(q) ||
                item.aliases.any { it.lowercase().contains(q) }
        }
    }

    /** 按条目主键取种子条目；查无返回 null（详情深链未命中走兜底，不编条目）。 */
    fun byId(id: String): ArtifactItemRef? =
        seedEntries().firstOrNull { it.id == id.trim() }

    // ─────────────────────────── 关系 / 路径 ───────────────────────────

    /** 锚点两跳内邻居：按首跳关系类型分桶；快照残缺 / 孤立 / 未登记落空桶，不抛穿透。 */
    fun neighborsOf(item: ArtifactItemRef): List<ArtifactNeighborView> {
        val snapshot = buildSnapshot()
        val result = ArtifactGraphQuery.neighbors(
            snapshot.nodes,
            snapshot.edges,
            item.name,
            ArtifactGraphQuery.DEFAULT_NEIGHBOR_HOPS,
        )
        return when (result) {
            is ArtifactNeighborResult.Grouped -> result.groups.map { bucket ->
                ArtifactNeighborView(
                    relationKey = bucket.relation,
                    neighbors = bucket.neighbors.map { NeighborNode(it.name, it.hops) },
                )
            }
            else -> emptyList()
        }
    }

    /** 锚点出发的逐级可达路径：对池内其余在册名物逐条交内核最短路 BFS；不可达不落行。 */
    fun pathsFrom(item: ArtifactItemRef): List<ArtifactPathView> {
        val snapshot = buildSnapshot()
        val start = item.name.trim()
        return snapshot.nodes.filter { it != start }.mapNotNull { target ->
            when (val result = ArtifactGraphQuery.findPath(snapshot.nodes, snapshot.edges, start, target)) {
                is ArtifactGraphQueryResult.Path -> ArtifactPathView(
                    target = result.steps.lastOrNull()?.to ?: target,
                    sentence = result.sentence,
                    length = result.steps.size,
                )
                is ArtifactGraphQueryResult.Paths -> {
                    val primary = result.candidates.firstOrNull()
                    ArtifactPathView(
                        target = primary?.steps?.lastOrNull()?.to ?: target,
                        sentence = primary?.sentence ?: "",
                        length = primary?.length ?: 0,
                    )
                }
                else -> null
            }
        }
    }

    /** 邻居条目正名 → 种子条目；跳邻条目未登记返回 null（跳转不落空壳）。 */
    fun resolveName(name: String): ArtifactItemRef? =
        seedEntries().firstOrNull { it.name == name.trim() }

    // ─────────────────────────── 内核折形 ───────────────────────────

    /** 种子条目全量折形：注册表逐类取种子表，挂登记 id 回链类目。 */
    private fun seedEntries(): List<ArtifactItemRef> =
        ArtifactRegistry.REGISTRATIONS.flatMap { registration ->
            ArtifactSeedTable.forRegistration(registration.id).map { entry ->
                entry.toRef(registration.id)
            }
        }

    /** 条目 → 只读视图；空字段由页面件兜底，不在这里补占位文案。 */
    private fun ArtifactEntry.toRef(registrationId: String): ArtifactItemRef =
        ArtifactItemRef(
            id = id,
            name = name,
            type = type,
            headline = headline,
            body = body,
            detail = detail,
            aliases = aliases,
            source = source,
            registrationId = registrationId,
            relatedPlaceId = relatedPlaceId,
            relatedArtifactIds = relatedArtifactIds,
            system = system,
            duty = duty,
            originCitation = originCitation,
            sourceAnchor = sourceAnchor,
            reviewTag = reviewTag,
            wuxing = wuxing,
            direction = direction,
            yueLingMonth = yueLingMonth,
            disambiguation = disambiguation,
            variantNote = variantNote,
            tierLabel = tier.label,
        )

    /**
     * 装配图谱快照：节点 = 种子条目正名（trim 去空、首见顺序去重）；
     * 边 = `relatedArtifactIds` 互链，关系取共现句式 [GraphRelation.CO_OCCUR]，
     * 方向 [RelationDirection.MUTUAL] 双向可达；端点解析不到的挂点丢弃，不造占位边。
     */
    private fun buildSnapshot(): ArtifactGraphSnapshot {
        val entries = seedEntries()
        val byId = entries.associateBy { it.id }
        val nodes = entries.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
        val edges = entries.flatMap { entry ->
            entry.relatedArtifactIds.mapNotNull { targetId ->
                val target = byId[targetId.trim()] ?: return@mapNotNull null
                ArtifactGraphEdge(
                    from = entry.name.trim(),
                    to = target.name.trim(),
                    relation = GraphRelation.CO_OCCUR.name,
                    direction = RelationDirection.MUTUAL,
                )
            }
        }
        return ArtifactGraphSnapshot(nodes, edges)
    }
}

/** 类目只读视图：登记 id、中文类名、注释、种子在册数、来源与登记原件。 */
data class ArtifactCategoryRef(
    val registrationId: String,
    val displayName: String,
    val note: String,
    val count: Int,
    val source: String,
    val registration: ArtifactRegistration?,
)

/**
 * 名物条目只读视图；字段逐字取自 [ArtifactEntry]，缺载为 null / 空串，由页面件兜底。
 *
 * @param registrationId 回链注册表登记 id（类目键）
 * @param relatedPlaceId 相关地名挂点（主键归 D3 地名库回填）；无载为 null
 * @param relatedArtifactIds 互链条目主键清单
 * @param system 神谱系统（deity 条目）；其余条目为 null
 * @param duty 职司 / 归属说明；无载为空串
 * @param originCitation 史源篇目；无载为空串
 * @param sourceAnchor 史源锚点（文件行号 / 台账编号）；无载为 null
 * @param reviewTag 待校 / 待考标注；无标注为 null
 * @param wuxing 五行（五帝五神条目）；无载为 null
 * @param direction 方位（五帝五神条目）；无载为 null
 * @param yueLingMonth 月令（五帝五神条目）；无载为 null
 * @param disambiguation 同名异轨说明；无载为 null
 * @param variantNote 异文 / 诸说并存说明；无载为 null
 * @param tierLabel 置信分层展示名（[ConfidenceTier.label]）
 */
data class ArtifactItemRef(
    val id: String,
    val name: String,
    val type: String,
    val headline: String,
    val body: String,
    val detail: String,
    val aliases: List<String>,
    val source: String,
    val registrationId: String,
    val relatedPlaceId: String?,
    val relatedArtifactIds: List<String>,
    val system: String?,
    val duty: String,
    val originCitation: String,
    val sourceAnchor: String?,
    val reviewTag: String?,
    val wuxing: String?,
    val direction: String?,
    val yueLingMonth: String?,
    val disambiguation: String?,
    val variantNote: String?,
    val tierLabel: String,
)

/** 图谱快照：节点正名清单 + 已登记边；只读，页面件不回写内核。 */
private data class ArtifactGraphSnapshot(
    val nodes: List<String>,
    val edges: List<ArtifactGraphEdge>,
)

/** 邻居桶：关系登记键 + 桶内邻居（正名 + 跳数）。 */
data class ArtifactNeighborView(
    val relationKey: String,
    val neighbors: List<NeighborNode>,
)

/** 邻居条目：名物正名 + 距锚点跳数。 */
data class NeighborNode(val name: String, val hops: Int)

/** 一条可达路径：终点 + 成句 + 长度（边数）。 */
data class ArtifactPathView(
    val target: String,
    val sentence: String,
    val length: Int,
)
