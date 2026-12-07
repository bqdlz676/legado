package io.legado.app.core.text.glossary.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader
import io.legado.app.core.text.glossary.GlossaryCatalog
import io.legado.app.core.text.glossary.GlossaryKind
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.glossary.LineReader

/**
 * 词条索引装配接线：把真实 [AssetSource] 接到 [GlossaryCatalog] 装载层，出 [GlossaryScanner]。
 *
 * 为什么收口在本件：七件内核只认注入的行序列，不碰资产句柄；本件是生产侧唯一接线点，
 * 体检、剔除、行流适配在此串成一条链。体检不通过的源在读取层置空序列，其余合格源照常
 * 装配，整链不因单源漂移崩断。
 */
object GlossaryWiring {

    /** 人物事件分片索引：775 片按书拆分，装配只读本索引，不回读全量片。 */
    const val PERSON_EVENTS_INDEX_PATH: String = "people/events/_index.json"

    /** 旧人物事件单文件路径（已废弃；仅作接线校验对照，绝不作为读取目标）。 */
    const val LEGACY_PERSON_EVENTS_PATH: String = "people/person_events.json"

    /**
     * 「源 → 表头列位」常量表。
     *
     * 〔同步口径〕列位逐项核对各 assets 台账文件头 `#` 行（allusion_lemma / person_relation /
     * person_alias / deity / entity 七类 / world_city / world_admin1 / ancient_coords /
     * measure），不靠猜列。台账表头增删列时：先改本表列位，再同步
     * `GlossaryCatalog.sources` 登记的 termColumn / idColumn，两处必须同改，禁止各写一份列序。
     */
    val BINDINGS: List<SourceBinding> = listOf(
        SourceBinding("allusion_lemma", GlossaryKind.ALLUSION,
            "lexicon/allusion/allusion_lemma.tsv", termColumn = 2, idColumn = 3),
        SourceBinding("person_relation_source", GlossaryKind.PERSON,
            "people/person_relation.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("person_relation_target", GlossaryKind.PERSON,
            "people/person_relation.tsv", termColumn = 2, idColumn = 0),
        SourceBinding("person_alias", GlossaryKind.PERSON,
            "person_alias.txt", termColumn = 0, idColumn = 1),
        SourceBinding("deity", GlossaryKind.PERSON,
            "astro/deity.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_sword", GlossaryKind.ENTITY,
            "entity/sword.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_horse", GlossaryKind.ENTITY,
            "entity/horse.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_temple", GlossaryKind.ENTITY,
            "entity/temple.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_taoist_temple", GlossaryKind.ENTITY,
            "entity/taoist_temple.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_tower", GlossaryKind.ENTITY,
            "entity/tower.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_zither", GlossaryKind.ENTITY,
            "entity/zither.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("entity_cauldron", GlossaryKind.ENTITY,
            "entity/cauldron.tsv", termColumn = 1, idColumn = 0),
        SourceBinding("world_city", GlossaryKind.PLACE,
            "map/world/world_city.tsv", termColumn = 4, idColumn = 0),
        SourceBinding("world_admin1", GlossaryKind.PLACE,
            "map/world/world_admin1.tsv", termColumn = 4, idColumn = 0),
        SourceBinding("ancient_coords", GlossaryKind.PLACE,
            "map/ancient/ancient_coords.tsv", termColumn = 0, idColumn = null),
        SourceBinding("measure", GlossaryKind.MEASURE,
            "entity/measure.tsv", termColumn = 0, idColumn = null),
    )

    /**
     * 单源列位绑定：[termColumn] / [idColumn] 为零基下标；[idColumn] 为 null 表示无独立
     * 标识列，词条自身即 id。[minColumns] 为表头最少列数（两列下标取大者加一）。
     */
    data class SourceBinding(
        val sourceId: String,
        val kind: GlossaryKind,
        val relPath: String,
        val termColumn: Int,
        val idColumn: Int?,
    ) {
        val minColumns: Int get() = maxOf(termColumn, idColumn ?: termColumn) + 1
    }

    /**
     * 装配入口：体检 → 剔除不合格源 → 流式装载建索引 → 出扫描器。
     * [kinds] 为空集等同全量；[degradationLog] 由调用方注入复用，缺件 / 漂移留痕进同一缓冲。
     */
    fun build(
        source: AssetSource,
        kinds: Set<GlossaryKind> = emptySet(),
        degradationLog: DegradationLog = DegradationLog(),
    ): GlossaryScanner {
        val report = check(source, kinds, degradationLog)
        val lineReader = AssetLineReader(source, degradationLog)
        val reader: LineReader = { relPath ->
            if (relPath in report.excludedPaths) emptySequence() else lineReader(relPath)
        }
        val bundle = GlossaryCatalog.load(reader, kinds)
        return GlossaryScanner(bundle)
    }

    /** 独立体检入口：先看报告再决定是否 [build]；报告口径见 [GlossaryWiringCheck]。 */
    fun check(
        source: AssetSource,
        kinds: Set<GlossaryKind> = emptySet(),
        degradationLog: DegradationLog = DegradationLog(),
    ): GlossaryWiringCheck.WiringReport =
        GlossaryWiringCheck(source, degradationLog).verify(kinds)

    /**
     * 人物事件分片定位：索引在场返回索引路径；不在场返回 null。
     * 永不回退旧单文件——旧路径已废弃，读它会把全量事件拉进内存。
     */
    fun resolvePersonEventsIndex(source: AssetSource): String? =
        if (source.exists(PERSON_EVENTS_INDEX_PATH)) PERSON_EVENTS_INDEX_PATH else null

    /** 未解台账分片索引路径；域扁平表（`<domain>.tsv`）与分片表（`<domain>/part-000…tsv`）均由索引定位。 */
    const val UNRESOLVED_INDEX_PATH: String = UnresolvedLedgerReader.INDEX_PATH

    /**
     * 未解台账装配（与词条扫描平行的只读绑定）：读索引定位在池分片，建「待考词 → 台账条目」只读索引。
     *
     * 缺件口径：索引缺件 / 解析失败由 [UnresolvedLedgerReader.from] 返 null，此处记一条降级留痕，
     * 置空序列交上层走降级出口；不放假台账、不抛穿透。`_retired/` 退役留痕与 `aux` 派生视图不进在池。
     */
    fun buildUnresolved(
        source: AssetSource,
        degradationLog: DegradationLog = DegradationLog(),
    ): UnresolvedLedgerReader? {
        val reader = runCatching { UnresolvedLedgerReader.from(source) }.getOrNull()
        if (reader == null) {
            degradationLog.record(UNRESOLVED_INDEX_PATH, "missing: 未解台账缺件或解析失败，待考标注降级为空")
        }
        return reader
    }
}
