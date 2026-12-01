package io.legado.app.help.artifact

/**
 * W19 名物条目「图 / 词条 / 出处」三类资产索引纯函数（A 段写码期纯新增；W08 的
 * [ArtifactTaxonomy] 只读消费，不改既有类目表与注册表）。
 *
 * ## 职责边界（为什么本层只做索引，不造数据）
 *
 * 仓内当前没有可回读的真实资产库；按写码期口径，资产数据全部由调用方以**注入的只读快照**
 * [ArtifactAssetSnapshot] 传入，本层不内置种子表、不编造数据源、不扫文件系统。接线层后续
 * 接真实库（图集 / 词条表 / 出处台账）时，只需把库内容折成快照形状喂进 [lookup]，本层的
 * 合并、去重、分支判定不用改。
 *
 * ## 检索口径
 *
 * 入参为「taxonomy 类目 + 条目名」；条目名先 trim，主名逐字命中优先，未命中再比条目登记的
 * 别名；不做拼音 / 繁简归一 / 近义猜测（归一化归后续消歧片，本层只做 trim 与逐字匹配，与
 * [ArtifactTaxonomy.lookup] 同口径）。
 *
 * ## 结果分支（五类 sealed，禁 null 兜底、禁默认「无资产」）
 *
 * - [Found]：三类资产齐备（合并去重后三类均非空）；
 * - [Partial]：条目在册、至少一类有资产，缺哪类由 [Partial.missing] 逐条列出；**缺资产
 *   必须走本分支并列缺类**，不许用空列表冒充「无资产」；
 * - [NoAsset]：条目在册，且快照对该条目**显式标注**按口径不收录任何资产（带原因）；区别于
 *   记录残缺——残缺走 [InsufficientData]，不允许静默落成无资产；
 * - [UnknownEntry]：该类目快照里查无此名（主名 / 别名均未命中）；
 * - [InsufficientData]：快照不足以给出确定结论（类目未收录、条目名为空、资产记录字段残缺、
 *   资产列表为空且未标注无资产原因）。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造快照断言。
 */

/** 资产三类；wire 为对外展示名，与「图 / 词条 / 出处」逐字对齐。 */
enum class ArtifactAssetKind(
    /** 中文类别名，展示与缺类清单以此为准。 */
    val wire: String,
) {
    /** 配图（图集路径 / 图号）。 */
    IMAGE("图"),

    /** 词条（释义条目 / 半屏 Sheet 详文挂点）。 */
    ARTICLE("词条"),

    /** 出处（古籍篇目 / 库名 / 卷次锚点）。 */
    SOURCE("出处"),
    ;

    companion object {
        /** 三类固定顺序；缺类清单与分桶遍历按此序，避免各分支顺序漂移。 */
        val ORDERED: List<ArtifactAssetKind> = entries.toList()
    }
}

/**
 * 单条资产记录（注入快照中的一行；同一条目多来源由同名多条合并）。
 *
 * @param entryName 条目正名；别名挂在 [ArtifactAssetEntry.aliases]，不塞进本字段。
 * @param kind      资产三类之一。
 * @param source    来源标识（库名 / 篇目 / 图集名）；多出处并存时逐条保留，不取首条。
 * @param ref       资产引用（文件路径 / 条目号 / 篇目卷次）；与 [source] 共同构成去重键。
 * @param note      一句注记（如版本异文）；无可注记留空串，不造占位说明。
 */
data class ArtifactAssetRecord(
    val entryName: String,
    val kind: ArtifactAssetKind,
    val source: String,
    val ref: String,
    val note: String = "",
)

/**
 * 快照内单个条目的资产登记。
 *
 * @param entryName 正名；检索主名以此为准。
 * @param aliases   别名 / 异称 / 别称；与主名同权参与检索，别名之间不在本层做跨条目不歧义校验。
 * @param assets    该条目全部资产记录（多来源并存）；空列表配合 [noAssetReason] 表达显式无资产。
 * @param noAssetReason 显式无资产标注；非空时索引直接落 [ArtifactAssetLookup.NoAsset]。
 *                      为什么需要显式标注：空列表本身分不清「按口径不收」与「数据还没灌」，
 *                      后者必须走 [ArtifactAssetLookup.InsufficientData]，不能冒充无资产。
 */
data class ArtifactAssetEntry(
    val entryName: String,
    val aliases: List<String>,
    val assets: List<ArtifactAssetRecord>,
    val noAssetReason: String? = null,
)

/**
 * 注入的只读资产快照：类目 → 条目正名 → 条目资产登记。
 *
 * 为什么是 Map 嵌套而不是扁平列表：检索先按类目收窄再按条目名命中，两层索引在纯函数内
 * 现算即可，不需要可变缓存；调用方持有只读引用，本层不回写快照。
 */
data class ArtifactAssetSnapshot(
    val entries: Map<ArtifactTaxonomy, Map<String, ArtifactAssetEntry>>,
)

/**
 * 合并去重后的条目资产三件套；三类各持记录列表，缺类时列表为空（由外层分支判定缺哪类）。
 *
 * @param taxonomy 命中的基线类目。
 * @param entryName 实际命中的条目正名（别名命中时回读正名，不把别名冒充主名）。
 * @param images 配图记录；[ArtifactAssetKind.IMAGE] 分桶结果。
 * @param articles 词条记录；[ArtifactAssetKind.ARTICLE] 分桶结果。
 * @param sources 出处记录；[ArtifactAssetKind.SOURCE] 分桶结果。
 */
data class ArtifactAssetBundle(
    val taxonomy: ArtifactTaxonomy,
    val entryName: String,
    val images: List<ArtifactAssetRecord>,
    val articles: List<ArtifactAssetRecord>,
    val sources: List<ArtifactAssetRecord>,
) {

    /** 按三类固定顺序取分桶结果；缺类清单与齐备判定统一走本视图。 */
    fun bucket(kind: ArtifactAssetKind): List<ArtifactAssetRecord> = when (kind) {
        ArtifactAssetKind.IMAGE -> images
        ArtifactAssetKind.ARTICLE -> articles
        ArtifactAssetKind.SOURCE -> sources
    }
}

/**
 * 资产索引检索结果；五类边界各占一个分支，不返回 null、不静默降级。
 */
sealed interface ArtifactAssetLookup {

    /** 三类齐备：[bundle] 三类分桶均非空。 */
    data class Found(val bundle: ArtifactAssetBundle) : ArtifactAssetLookup

    /**
     * 部分齐备：[bundle] 中至少一类非空；[missing] 列出缺失的资产类（固定顺序）。
     * 为什么缺类必须显式列名：接线层要按缺类决定补采哪一类，空列表无法区分「三类都齐」与
     * 「缺类信息丢失」。
     */
    data class Partial(
        val bundle: ArtifactAssetBundle,
        val missing: List<ArtifactAssetKind>,
    ) : ArtifactAssetLookup

    /**
     * 显式无资产：条目在册，快照标注按口径不收资产；[reason] 记标注出处 / 口径。
     * 仅当快照带显式标注才落本分支；记录残缺或空列表未标注不得冒充本分支。
     */
    data class NoAsset(
        val taxonomy: ArtifactTaxonomy,
        val entryName: String,
        val reason: String,
    ) : ArtifactAssetLookup

    /** 查无此条目：[rawName] 为 trim 后的原始检索串；不猜近义、不降级到默认条目。 */
    data class UnknownEntry(
        val taxonomy: ArtifactTaxonomy,
        val rawName: String,
        val reason: String,
    ) : ArtifactAssetLookup

    /** 数据不足以下结论：[reason] 记缺什么（类目未收录 / 空名 / 记录字段残缺 / 空列表未标注）。 */
    data class InsufficientData(val reason: String) : ArtifactAssetLookup
}

/**
 * 名物资产索引纯函数入口；无状态、无 IO，全部判定基于注入快照。
 */
object ArtifactAssetIndex {

    /**
     * 按类目 + 条目名检索三类资产。
     *
     * @param snapshot 注入只读快照；仓内无真实资产库时由接线层折形传入。
     * @param taxonomy 基线类目（W08 十七类之一）。
     * @param entryName 条目正名或别名；trim 后逐字匹配。
     */
    fun lookup(
        snapshot: ArtifactAssetSnapshot,
        taxonomy: ArtifactTaxonomy,
        entryName: String,
    ): ArtifactAssetLookup {
        val normalized = entryName.trim()
        // 空名边界：没有可检索的串，不猜名、不查索引，走数据不足分支。
        if (normalized.isEmpty()) {
            return ArtifactAssetLookup.InsufficientData("条目名为空，无法在类目「${taxonomy.wire}」下检索资产")
        }

        val categoryEntries = snapshot.entries[taxonomy]
            ?: return ArtifactAssetLookup.InsufficientData(
                "快照未收录类目「${taxonomy.wire}」（${taxonomy.registryId}）的资产数据，无法检索",
            )

        val entry = resolveEntry(categoryEntries, normalized)
            ?: return ArtifactAssetLookup.UnknownEntry(
                taxonomy = taxonomy,
                rawName = normalized,
                reason = "类目「${taxonomy.wire}」下未检索到条目「$normalized」（主名与别名均未命中）",
            )

        // 显式无资产标注优先于资产列表判定；标注原因原样回读，不另造口径。
        entry.noAssetReason?.let { reason ->
            return ArtifactAssetLookup.NoAsset(
                taxonomy = taxonomy,
                entryName = entry.entryName,
                reason = reason,
            )
        }

        // 记录字段残缺：source / ref 为空无法构成可回源资产，走数据不足，不保留残缺行。
        val malformed = entry.assets.firstOrNull { it.source.isBlank() || it.ref.isBlank() }
        if (malformed != null) {
            return ArtifactAssetLookup.InsufficientData(
                "条目「${entry.entryName}」存在字段残缺的资产记录：source 与 ref 均不得为空",
            )
        }

        val merged = mergeAndDedup(entry.assets)
        val bundle = ArtifactAssetBundle(
            taxonomy = taxonomy,
            entryName = entry.entryName,
            images = merged[ArtifactAssetKind.IMAGE].orEmpty(),
            articles = merged[ArtifactAssetKind.ARTICLE].orEmpty(),
            sources = merged[ArtifactAssetKind.SOURCE].orEmpty(),
        )

        val missing = ArtifactAssetKind.ORDERED.filter { bundle.bucket(it).isEmpty() }

        // 空列表且未标注无资产：分不清「按口径不收」与「数据未灌」，按数据不足处理，
        // 禁止用空列表冒充 NoAsset（写码期硬约束：禁默认「无资产」）。
        if (missing.size == ArtifactAssetKind.ORDERED.size) {
            return ArtifactAssetLookup.InsufficientData(
                "条目「${entry.entryName}」在册但三类资产记录均为空，且快照未标注无资产原因，数据不足以下结论",
            )
        }

        return if (missing.isEmpty()) {
            ArtifactAssetLookup.Found(bundle)
        } else {
            ArtifactAssetLookup.Partial(bundle, missing)
        }
    }

    /**
     * 主名优先、别名次之的条目解析；别名命中时回读条目正名。
     * 抽出为内部纯函数，便于单测直接喂人造类目表打中别名命中与未命中分支。
     */
    internal fun resolveEntry(
        categoryEntries: Map<String, ArtifactAssetEntry>,
        normalized: String,
    ): ArtifactAssetEntry? {
        categoryEntries[normalized]?.let { return it }
        return categoryEntries.values.firstOrNull { entry ->
            entry.aliases.any { alias -> alias.trim() == normalized }
        }
    }

    /**
     * 多来源合并 + 去重：按 [ArtifactAssetKind] 分桶；同桶内去重键为 (source, ref)，
     * 完全重复的记录只保留首见；**来源冲突（同条目不同来源 / 同来源不同 ref）全部保留**，
     * 不取首条、不做来源取舍。
     *
     * 抽出为内部纯函数，便于单测直接喂人造记录打中去重与冲突保留分支。
     */
    internal fun mergeAndDedup(
        records: List<ArtifactAssetRecord>,
    ): Map<ArtifactAssetKind, List<ArtifactAssetRecord>> {
        val acc = LinkedHashMap<ArtifactAssetKind, MutableList<ArtifactAssetRecord>>()
        val seen = HashSet<Pair<ArtifactAssetKind, Pair<String, String>>>()

        ArtifactAssetKind.ORDERED.forEach { kind ->
            acc[kind] = mutableListOf()
        }

        records.forEach { record ->
            val dedupKey = record.kind to (record.source.trim() to record.ref.trim())
            if (!seen.add(dedupKey)) return@forEach
            acc.getValue(record.kind).add(record)
        }

        return acc
    }
}
