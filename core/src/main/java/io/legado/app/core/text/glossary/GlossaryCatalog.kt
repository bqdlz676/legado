package io.legado.app.core.text.glossary

import io.legado.app.core.text.match.TermDictionary
import io.legado.app.core.text.match.TermIndex

/**
 * 五源词条目录：内置台账清单，按注入的 [LineReader] 流式装载并装配成引擎索引。
 *
 * 为什么归装配层：match 引擎只认折叠词形与类别，不管台账从哪来；本件把真实 TSV 列位、
 * 配额、最短词长登记成静态清单，上层（缓存、预热、扫描）只面对 [GlossaryBundle]，台账
 * 增减不改引擎。`kinds` 为空集表示全量装载；指定类别时只收对应源。
 *
 * 〔大表口径〕world_city 17.8 万行不整表入内存：流式逐行过，中文名列为空即跳过，达配额
 * 截断并在统计里留痕；配额上限随源登记，不在本件读运行时配置。
 */
object GlossaryCatalog {

    /** 内置源清单；列序逐项核对各台账文件头 `#` 行，不靠猜列。 */
    val sources: List<GlossarySource> = listOf(
        // 典故：lemma 为词条，lemma_id 为标识；前缀低置信行排在 exact 之后。
        GlossarySource(
            id = "allusion_lemma",
            kind = GlossaryKind.ALLUSION,
            relPath = "lexicon/allusion/allusion_lemma.tsv",
            termColumn = 2,
            idColumn = 3,
            quota = 12_000,
        ),
        // 人物：关系对两端都是人名，按两列各收一遍；id 用关系行号。
        GlossarySource(
            id = "person_relation_source",
            kind = GlossaryKind.PERSON,
            relPath = "people/person_relation.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 2_000,
        ),
        GlossarySource(
            id = "person_relation_target",
            kind = GlossaryKind.PERSON,
            relPath = "people/person_relation.tsv",
            termColumn = 2,
            idColumn = 0,
            quota = 2_000,
        ),
        GlossarySource(
            id = "person_alias",
            kind = GlossaryKind.PERSON,
            relPath = "person_alias.txt",
            termColumn = 0,
            idColumn = 1,
            quota = 2_000,
        ),
        // 神祇格位按人物类入索引（神格专名，参与人名级高亮与卡片）。
        GlossarySource(
            id = "deity",
            kind = GlossaryKind.PERSON,
            relPath = "astro/deity.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 500,
        ),
        // 名物：兵器 / 坐骑 / 佛寺 / 宫观 / 楼阁 / 乐器 / 礼器。
        GlossarySource(
            id = "entity_sword",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/sword.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 500,
        ),
        GlossarySource(
            id = "entity_horse",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/horse.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 500,
        ),
        GlossarySource(
            id = "entity_temple",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/temple.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 1_000,
        ),
        GlossarySource(
            id = "entity_taoist_temple",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/taoist_temple.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 1_000,
        ),
        GlossarySource(
            id = "entity_tower",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/tower.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 1_000,
        ),
        GlossarySource(
            id = "entity_zither",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/zither.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 500,
        ),
        GlossarySource(
            id = "entity_cauldron",
            kind = GlossaryKind.ENTITY,
            relPath = "entity/cauldron.tsv",
            termColumn = 1,
            idColumn = 0,
            quota = 500,
        ),
        // 地名：世界城市取中文名列（西语名不入古籍索引）；一级区与古坐标全量内配。
        GlossarySource(
            id = "world_city",
            kind = GlossaryKind.PLACE,
            relPath = "map/world/world_city.tsv",
            termColumn = 4,
            idColumn = 0,
            quota = 20_000,
        ),
        GlossarySource(
            id = "world_admin1",
            kind = GlossaryKind.PLACE,
            relPath = "map/world/world_admin1.tsv",
            termColumn = 4,
            idColumn = 0,
            quota = 4_000,
        ),
        GlossarySource(
            id = "ancient_coords",
            kind = GlossaryKind.PLACE,
            relPath = "map/ancient/ancient_coords.tsv",
            termColumn = 0,
            idColumn = null,
            quota = 8_000,
        ),
        // 度量：古今单位条目，无独立标识列，词条自身即 id。
        GlossarySource(
            id = "measure",
            kind = GlossaryKind.MEASURE,
            relPath = "entity/measure.tsv",
            termColumn = 0,
            idColumn = null,
            quota = 500,
        ),
    )

    /** 单类别装载汇报。 */
    data class KindStats(
        val kind: GlossaryKind,
        val entryCount: Int,
        val sourceCount: Int,
        val truncatedSources: List<String>,
    )

    /** 装载期留痕：坏行 / 空词条 / 被配额截断的源。 */
    data class CatalogErrors(
        val loadErrors: Int,
        val skippedEmpty: Int,
        val truncatedSources: List<String>,
    )

    /** 装配产物：引擎索引 + 规模汇报 + 装载留痕；索引构建后内部表只读。 */
    data class GlossaryBundle(
        val index: TermIndex,
        val stats: CatalogStats,
        val errors: CatalogErrors,
    )

    /** 目录规模汇报；[indexStats] 透传引擎节点数与最长折叠词长。 */
    data class CatalogStats(
        val totalEntries: Int,
        val kinds: List<KindStats>,
        val indexStats: TermIndex.Stats,
    )

    /**
     * 按类别清单装载；[kinds] 为空集等同全量。读取失败不在此兜，由预热 / 调用方分层处理。
     */
    fun load(reader: LineReader, kinds: Set<GlossaryKind> = emptySet()): GlossaryBundle {
        val wanted = if (kinds.isEmpty()) GlossaryKind.entries.toSet() else kinds
        val loader = GlossaryEntryLoader()
        val outcomes = sources
            .filter { it.kind in wanted }
            .map { loader.load(it, reader) }

        val resolved = outcomes.flatMap { outcome ->
            outcome.entries.map { entry ->
                TermDictionary.ResolvedTerm(
                    termId = entry.termId,
                    term = entry.term,
                    folded = TermDictionary.fold(entry.term),
                    kind = entry.kind.toTermKind(),
                )
            }
        }
        val index = TermIndex.build(resolved)

        val kindStats = GlossaryKind.entries
            .filter { it in wanted }
            .map { kind ->
                val kindOutcomes = outcomes.filter { sourceOf(it, kind) }
                val truncated = kindOutcomes
                    .filter { it.truncatedOut }
                    .map { it.sourceId }
                KindStats(
                    kind = kind,
                    entryCount = kindOutcomes.sumOf { it.entries.size },
                    sourceCount = kindOutcomes.size,
                    truncatedSources = truncated,
                )
            }

        val errors = CatalogErrors(
            loadErrors = outcomes.sumOf { it.loadErrors },
            skippedEmpty = outcomes.sumOf { it.skippedEmpty },
            truncatedSources = outcomes.filter { it.truncatedOut }.map { it.sourceId },
        )

        return GlossaryBundle(
            index = index,
            stats = CatalogStats(
                totalEntries = resolved.size,
                kinds = kindStats,
                indexStats = index.stats(),
            ),
            errors = errors,
        )
    }

    private fun sourceOf(outcome: GlossaryEntryLoader.SourceLoadOutcome, kind: GlossaryKind): Boolean =
        sources.firstOrNull { it.id == outcome.sourceId }?.kind == kind
}
