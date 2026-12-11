package io.legado.app.ui.main

import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.artifact.ArtifactRelationEntry
import io.legado.app.help.artifact.ArtifactRelationInference
import io.legado.app.help.artifact.ArtifactRelationResult
import io.legado.app.help.artifact.ArtifactSourceRef
import io.legado.app.help.artifact.ArtifactTaxonomy
import io.legado.app.help.artifact.RelationDirection
import io.legado.app.help.artifact.RelationEvidence
import io.legado.app.help.artifact.RelationKind
import io.legado.app.help.artifact.entry.ArtifactEntry

/**
 * X8 接线桥接：把 `help/artifact` 名物库的「关系推断 / 类目归属 / 出处标注」契约折成
 * 关系图（[RelationActivity]）与人物详情（[PersonDetailActivity]）可直接渲染的只读视图。
 *
 * 职责边界：
 * - 本桥只做「快照折形 + 契约调用收口」，不内置种子表、不扫库表、不联网、不打分定阈值；
 *   推断 / 消歧判定一律交内核公共入口 [ArtifactRelationInference]，本层不复制一套权重或句式。
 * - 纯 JVM：不 import Android / Compose 类型，异常全部收进 [ArtifactRelationView.emptyReason]，
 *   不外抛炸界面；空数据 / 同名消歧失败 / 内核异常都有对应兜底分支，不空白、不崩。
 *
 * 二阶影响：两张界面件原先只消费 `ArtifactSeedTable.entries` 做名单展示（X5）；本桥在其之上
 * 追加名物-名物关系边与类目 / 出处折形，不改写检索谓词口径，也不动人物侧 D2 档案链路。
 */
object ArtifactRelationBridge {

    /** 详情页 / 关系图同一轮最多展开的在册名物条数：与 X5 既有上限口径对齐，长清单不进档案区。 */
    const val MAX_ITEMS: Int = 5

    /** 一轮最多渲染的推断关系边数：防名物池内两两组合撑高界面；截断只影响展示，不丢报数口径。 */
    const val MAX_LINKS: Int = 8

    /**
     * 条目 → 推断层快照 [ArtifactRelationEntry]。
     * 类目走注册表 `byType` 反查十七类基线；种子条目子类型（star / river / wine 等）归入所属类目，
     * 注册表未登记的 type 退 null，推断层上下位分支按契约显式跳过，不猜默认类目。
     */
    fun relationEntryOf(entry: ArtifactEntry): ArtifactRelationEntry = runCatching {
        val taxonomy = taxonomyOf(entry)
        ArtifactRelationEntry(
            entryName = entry.name.trim(),
            aliases = entry.aliases.map { it.trim() }.filter { it.isNotEmpty() },
            taxonomy = taxonomy,
            categoryChain = taxonomy?.let { listOf(it) } ?: emptyList(),
            sources = sourceRefs(entry),
            // 种子快照无段落锚点：共现段落集留空，共现证据不凭正文猜测；引文重合另由出处分支承载。
            coParagraphs = emptyList(),
            // 种子条目未登记引证名清单：引证方向留空，待数据片补 referencedNames 后内核自动生效。
            referencedNames = emptyList(),
        )
    }.getOrElse {
        // 折形异常：仍给一条正名可立的残缺快照，推断层按 InsufficientData / Unrelated 收口，不抛穿透。
        ArtifactRelationEntry(entry.name, emptyList(), null, emptyList(), emptyList(), emptyList())
    }

    /** 条目归属十七类基线类目；注册表未覆盖（如 deity 扩项）返回 null，界面标「类目未载」。 */
    fun taxonomyOf(entry: ArtifactEntry): ArtifactTaxonomy? = runCatching {
        val registration = ArtifactRegistry.byType(entry.type) ?: return@runCatching null
        ArtifactTaxonomy.entries.firstOrNull { it.registryId == registration.id }
    }.getOrNull()

    /** 注册表类目展示名（中文 wire）；未登记返回 null，不猜类名。 */
    fun categoryWire(entry: ArtifactEntry): String? = runCatching {
        ArtifactRegistry.byType(entry.type)?.displayName
    }.getOrNull()

    /** 出处折形：按书名号分隔符切多条；每条只载书名 / 篇目，章节位留空串（种子未登记卷次锚点）。 */
    fun sourceRefs(entry: ArtifactEntry): List<ArtifactSourceRef> = runCatching {
        entry.source.split('；', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ArtifactSourceRef(it, "") }
    }.getOrElse { emptyList() }

    /** 种子 `relatedArtifactIds` 反查池内条目正名；id 未在册即丢弃，不造占位名；按声明顺序去重。 */
    fun relatedNamesOf(entry: ArtifactEntry, pool: List<ArtifactEntry>): List<String> {
        val byId = pool.associateBy { it.id }
        return entry.relatedArtifactIds.mapNotNull { byId[it]?.name }.distinct()
    }

    /** 同名消歧注记 / 诸说并存注记；皆空返回 null，界面不占行。 */
    fun cautionOf(entry: ArtifactEntry): String? {
        val note = entry.disambiguation?.takeIf { it.isNotBlank() }
            ?: entry.variantNote?.takeIf { it.isNotBlank() }
        return note?.trim()
    }

    /**
     * 装配一轮名物关系视图。
     *
     * 流程：去截断池 → 条目折形（类目 / 出处 / 牵连名 / 存疑注记）→ 两两 [ArtifactRelationInference.infer]
     * 推断四类关系 → 逐条 [ArtifactRelationInference.disambiguate] 同名复核，消歧未决收成存疑注记。
     *
     * 兜底：内核抛异常 / 快照残缺时返回 [ArtifactRelationView.emptyReason] 非空、条目为空的视图，
     * 交界面件落固定兜底文案；不允许返回半残视图冒充成功。
     */
    fun build(entries: List<ArtifactEntry>): ArtifactRelationView = runCatching {
        val pool = entries.distinctBy { it.id }.take(MAX_ITEMS)
        if (pool.isEmpty()) {
            return ArtifactRelationView(
                items = emptyList(),
                links = emptyList(),
                ambiguousNotes = emptyList(),
                emptyReason = "暂无在册名物关联",
            )
        }

        val items = pool.map { entry ->
            ArtifactRelationItem(
                entry = entry,
                taxonomyWire = categoryWire(entry),
                sourceLine = entry.source.trim(),
                originCitation = entry.originCitation.trim(),
                systemWire = entry.system,
                reviewTag = entry.reviewTag?.trim(),
                relatedNames = relatedNamesOf(entry, pool),
                cautionNote = cautionOf(entry),
            )
        }

        val links = mutableListOf<ArtifactRelationLink>()
        val ambiguousNotes = mutableListOf<String>()

        // 两两关系推断：Inferred 按四类归桶成边；Ambiguous 留消歧理由；Unrelated / 数据不足不入边。
        for (i in pool.indices) {
            for (j in i + 1 until pool.size) {
                val a = pool[i]
                val b = pool[j]
                when (val result = ArtifactRelationInference.infer(relationEntryOf(a), relationEntryOf(b))) {
                    is ArtifactRelationResult.Inferred -> result.relations.forEach { relation ->
                        links += ArtifactRelationLink(
                            leftName = a.name,
                            rightName = b.name,
                            kind = relation.kind,
                            direction = relation.direction,
                            note = relation.evidence.firstOrNull()?.note ?: relation.kind.wire,
                            evidence = relation.evidence,
                        )
                    }
                    is ArtifactRelationResult.Ambiguous -> ambiguousNotes += result.reasons
                    ArtifactRelationResult.Unrelated -> Unit
                    is ArtifactRelationResult.InsufficientData -> ambiguousNotes += result.reason
                }
            }
        }

        // 同名消歧复核：锚点逐条比对池内其余条目；Inferred / Unrelated 不另出边，
        // Ambiguous / 数据不足把理由收成存疑注记，交界面如实展示消歧未决。
        val snapshots = pool.map { relationEntryOf(it) }
        pool.forEachIndexed { index, _ ->
            val candidates = snapshots.filterIndexed { idx, _ -> idx != index }
            when (val result = ArtifactRelationInference.disambiguate(snapshots[index], candidates)) {
                is ArtifactRelationResult.Ambiguous -> ambiguousNotes += result.reasons
                is ArtifactRelationResult.InsufficientData -> ambiguousNotes += result.reason
                else -> Unit
            }
        }

        val cappedLinks = links.distinctBy { "${it.leftName}::${it.rightName}::${it.kind}" }
            .take(MAX_LINKS)

        ArtifactRelationView(
            items = items,
            links = cappedLinks,
            ambiguousNotes = ambiguousNotes.distinct(),
            emptyReason = null,
        )
    }.getOrElse {
        ArtifactRelationView(
            items = emptyList(),
            links = emptyList(),
            ambiguousNotes = emptyList(),
            emptyReason = "名物关系推断暂不可用",
        )
    }
}

/** 单条在册名物在关系视图里的展示折形（只读，界面件不回写内核）。 */
data class ArtifactRelationItem(
    val entry: ArtifactEntry,
    /** 类目展示名；null = 注册表未登记类目，界面标「类目未载」。 */
    val taxonomyWire: String?,
    /** 出处原文（古籍篇目 / 库名）；空白由界面不占行。 */
    val sourceLine: String,
    /** 出处篇卷（deity `originCitation` 实录）；空白串 = 未登记，界面不占行。 */
    val originCitation: String,
    /** 神祇体系 wire（state_cult / myth / taoist / folk）；非 deity 条目为 null，界面不占行。 */
    val systemWire: String?,
    /** 三源展示标注（待校 / 待考·来源冲突）；null = 无标注。 */
    val reviewTag: String?,
    /** 种子声明的牵连名物正名清单；未在册引用已在桥内剔除。 */
    val relatedNames: List<String>,
    /** 同名消歧 / 异说存疑注记；null = 无注记。 */
    val cautionNote: String?,
)

/** 一条名物-名物推断关系（展示口径）；证据明细保留供详情回读强弱。 */
data class ArtifactRelationLink(
    val leftName: String,
    val rightName: String,
    val kind: RelationKind,
    val direction: RelationDirection,
    /** 首条证据注记（可回读依据）；缺证据时退关系类中文 wire。 */
    val note: String,
    val evidence: List<RelationEvidence>,
)

/**
 * 名物关系视图结论。[emptyReason] 非空时条目 / 边均为空，界面落兜底文案；
 * 有数据时 [emptyReason] 为 null，不用 null 兜底掩盖「有数据但判无关」的边界。
 */
data class ArtifactRelationView(
    val items: List<ArtifactRelationItem>,
    val links: List<ArtifactRelationLink>,
    val ambiguousNotes: List<String>,
    val emptyReason: String?,
)
