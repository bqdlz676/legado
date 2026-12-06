package io.legado.app.core.index

import kotlin.text.CharCategory

/**
 * 正文全文索引分片构建与增量更新裁决纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么归 core：一本书首次打开、或正文发生增 / 改 / 删之后，「正文按章切成多大的片、
 * 每片装哪些词元与章内偏移、哪些旧片必须失效、是否应当全量重建、索引体积预估多少」
 * 全部是由「章正文 + 片大小上限 + 上次快照摘要 + 本次变更集」推出的规则判定；本件只出
 * 计划结构，不读文件、不读网络、不读时钟、不真正持久化，也不持有视图状态。接线层把
 * 现状归一成本件的入参后注入；本件不引用平台包与视觉层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔分工边界〕
 * - [TocFlattener] 服务「目录摊平与章标题检索」，记录单位是「章 / 目录行」；本件服务
 *   「正文全文检索」，记录单位是「词元（二字组）+ 章号 + 章内偏移」，两套结构由接线层
 *   各自挂载，互不持有对方状态。
 * - `core/search/QueryNormalizer` 规整用户手敲的检索词；本件规整被索引的正文，二者口径
 *   对齐（全半角归并、小写折叠），但本件不引用检索词链路的任何类型。
 * - `core/compute/VolumeIndexBuilder` 是词典驱动的人 / 地 / 名物词条索引；本件不依赖
 *   外部词典，对正文逐字组词元，不做别名并入、不做同名消歧。
 *
 * 〔索引口径，冻结在本件常量处〕
 * - 词元口径：二字组（bigram）。连续保留字相邻两字组一词元；单字章退回单字词元。口径
 *   常量 [TOKEN_MODE]，改口径只改本件与对应单测。
 * - 全半角：全角 ASCII（U+FF01–FF5E）→ 半角；全角空格 U+3000 剔除；与
 *   `core/search/QueryNormalizer.kt:19` 全半角归并同向。
 * - 大小写：ASCII 字母按 Unicode 简单小写映射折叠，不走区域性大小写规则，结果确定。
 * - 标点剔除：六类标点字符（连字符 / 开括号 / 闭括号 / 其他标点 / 开引号 / 闭引号）剔除；
 *   空白与换行（含 CRLF）剔除；CJK 生僻字、字母、数字、表情符号保留入词。
 * - 不跨章成片：每片只归属一章；单章超出片上限时在章内切成多片，片内偏移一律回算到
 *   章内原始字符绝对偏移（0 起），不记剔除后的序列位置。
 *
 * 〔边界裁决〕sealed 五态互斥，禁 `null`、禁静默降级、禁空白态：空书 / 快照与现书不一致
 * 且无变更集 → [BodyIndexVerdict.InsufficientData]；上限非法 / 章号越界 / 变更集互相
 * 冲突 → [BodyIndexVerdict.Unacceptable]；无变更且快照覆盖现书 → [BodyIndexVerdict.UpToDate]；
 * 修改章占比超过 [REBUILD_MODIFIED_RATIO] → [BodyIndexVerdict.RebuildRequired]（仍给出
 * 全量重建计划与全部旧片失效集）；其余正常增量或首建 → [BodyIndexVerdict.Normal]。
 */
object BodyIndexPlanner {

    /** 词元口径标签：二字组（bigram）。规格切片未指定分词口径，此为本件冻结兜底档位。 */
    const val TOKEN_MODE: String = "BIGRAM"

    /**
     * 单片字符上限（保留字个数）：片内累积保留字符超过此值即闭片开新片。
     * 规格未给片大小；4096 字符为推演兜底档位（约一章正文可容 2–4 片），B 段可按真实
     * 章节样本复核。
     */
    const val DEFAULT_SHARD_CHAR_LIMIT: Int = 4096

    /**
     * 全量重建建议阈值：修改章数 / 总章数 严格大于此值即裁决需全量重建。
     * 规格未给变更比例阈值；0.30（30%）为推演兜底档位——增量失效面超过三成时，逐章补片
     * 的碎片代价高于一次全量重建。
     */
    const val REBUILD_MODIFIED_RATIO: Double = 0.30

    /** 单条词元索引条目骨架字节（偏移整型 + 开销）；词面字节另按 UTF-8 实算叠加。 */
    const val BYTES_PER_ENTRY: Long = 8L

    /** 单片骨架字节（片 id、章号、条目表头）；旧存活片条目数未知，只按骨架留估算。 */
    const val BYTES_PER_SHARD: Long = 32L

    /** 全角 ASCII 起点；减 [FULLWIDTH_OFFSET] 回到半角同形字符。 */
    private const val FULLWIDTH_FIRST: Int = 0xFF01

    /** 全角 ASCII 终点（不含全角空格 U+3000）。 */
    private const val FULLWIDTH_LAST: Int = 0xFF5E

    /** 全角空格码位；直接剔除，不并入半角空格。 */
    private const val FULLWIDTH_SPACE: Int = 0x3000

    /** 全半角偏移量：全角 ASCII 与半角同形码位之差。 */
    private const val FULLWIDTH_OFFSET: Int = 0xFEE0

    /** 一条保留字在词元序列中的位置与章内原始偏移。 */
    private data class KeptChar(val char: Char, val offset: Int)

    /** 被索引的一章正文：章号 + 原始文本。 */
    data class BodyChapter(val chapter: Int, val text: String)

    /** 一个词元：词面 + 章内绝对偏移（0 起，按原始文本字符计）。 */
    data class IndexToken(val token: String, val offset: Int)

    /** 一个索引片：片 id（确定性 `ch{章号}-s{章内片序}`）+ 归属章 + 词元条目。 */
    data class IndexShard(
        val id: String,
        val chapter: Int,
        val entries: List<IndexToken>,
    ) {
        /** 片内条目数；只读派生，不另存可变计数。 */
        val entryCount: Int get() = entries.size
    }

    /** 上次快照里的一片：片 id + 归属章，供增量裁决按章失效。 */
    data class SnapshotShard(val id: String, val chapter: Int)

    /** 上次索引快照摘要：旧片清单 + 已覆盖章号集合；首建时传 `null`。 */
    data class IndexSnapshot(
        val shards: List<SnapshotShard>,
        val coveredChapters: Set<Int>,
    )

    /** 本次变更集：新增章 / 修改章 / 删除章；三类章号互不相交。 */
    data class ChapterChangeSet(
        val added: Set<Int>,
        val modified: Set<Int>,
        val deleted: Set<Int>,
    ) {
        /** 变更集是否为空：三类集合全空才算无变更。 */
        val isEmpty: Boolean get() = added.isEmpty() && modified.isEmpty() && deleted.isEmpty()
    }

    /** 一次裁决产出的索引计划：新片、失效旧片、存活旧片、总量与体积预估。 */
    data class IndexPlan(
        val newShards: List<IndexShard>,
        val invalidatedShardIds: Set<String>,
        val survivingShardIds: Set<String>,
        val totalShardCount: Int,
        val estimatedBytes: Long,
        val rebuildRecommended: Boolean,
        val totalChapters: Int,
        val modifiedChapterCount: Int,
        val modifiedRatio: Double,
    )

    /**
     * 裁决结论五态：正常 / 已最新 / 需全量重建 / 数据不足 / 不可受理。
     * 各态互斥，调用方按 sealed 分支收口，不允许落到默认兜底。
     */
    sealed interface BodyIndexVerdict {

        /** 正常首建或增量补片：计划可直接交给索引写入层。 */
        data class Normal(val plan: IndexPlan) : BodyIndexVerdict

        /** 已最新：快照覆盖现书且无变更，无需新建或失效任何片。 */
        data class UpToDate(val plan: IndexPlan) : BodyIndexVerdict

        /** 需全量重建：修改占比超阈值；计划内新片为全量重建结果，旧片全部失效。 */
        data class RebuildRequired(val plan: IndexPlan, val reason: String) : BodyIndexVerdict

        /** 数据不足：空书、快照与现书不一致且无变更集等无法裁决的情形。 */
        data class InsufficientData(val reason: String, val detail: String) : BodyIndexVerdict

        /** 不可受理：上限非法、章号越界、变更集互相冲突等输入错误。 */
        data class Unacceptable(val reason: String) : BodyIndexVerdict
    }

    /**
     * 对一章书正文做索引分片规划，并结合上次快照与变更集出增量裁决。
     *
     * @param chapters 按章正文；章号须 ≥ 0 且互不重复。
     * @param shardCharLimit 单片字符上限（保留字个数）；必须 > 0。
     * @param snapshot 上次索引快照摘要；首建传 `null`。
     * @param changes 本次变更集；新增 / 修改章须存在于 [chapters]，删除章可不存于现书。
     * @return sealed 裁决结论；同一输入两次调用逐字段一致（确定性，不依赖哈希迭代序）。
     */
    fun plan(
        chapters: List<BodyChapter>,
        shardCharLimit: Int,
        snapshot: IndexSnapshot?,
        changes: ChapterChangeSet,
    ): BodyIndexVerdict {
        val chapterSet = chapters.map { it.chapter }.toSet()

        val unacceptable = validate(chapters, chapterSet, shardCharLimit, changes)
        if (unacceptable != null) return unacceptable

        if (chapters.isEmpty()) {
            return BodyIndexVerdict.InsufficientData(
                reason = "空书",
                detail = "chapters 为空，无正文可建索引；待正文入库后再裁决。",
            )
        }

        if (snapshot == null) {
            return buildFresh(chapters, shardCharLimit, changes)
        }

        if (changes.isEmpty) {
            if (snapshot.coveredChapters == chapterSet && snapshot.shards.isNotEmpty()) {
                val surviving = snapshot.shards.map { it.id }.toSet()
                val plan = IndexPlan(
                    newShards = emptyList(),
                    invalidatedShardIds = emptySet(),
                    survivingShardIds = surviving,
                    totalShardCount = surviving.size,
                    estimatedBytes = surviving.size.toLong() * BYTES_PER_SHARD,
                    rebuildRecommended = false,
                    totalChapters = chapters.size,
                    modifiedChapterCount = 0,
                    modifiedRatio = 0.0,
                )
                return BodyIndexVerdict.UpToDate(plan)
            }
            return BodyIndexVerdict.InsufficientData(
                reason = "快照与现书不一致且无变更集",
                detail = "快照覆盖 ${snapshot.coveredChapters.size} 章，现书 ${chapters.size} 章；" +
                    "无变更集可裁决增量，需接线层核对快照来源。",
            )
        }

        return planIncremental(chapters, chapterSet, shardCharLimit, snapshot, changes)
    }

    /** 输入合法性校验：返回不可受理结论；合法返回 `null`。 */
    private fun validate(
        chapters: List<BodyChapter>,
        chapterSet: Set<Int>,
        shardCharLimit: Int,
        changes: ChapterChangeSet,
    ): BodyIndexVerdict.Unacceptable? {
        if (shardCharLimit <= 0) {
            return BodyIndexVerdict.Unacceptable("片大小上限必须 > 0，收到 $shardCharLimit")
        }
        if (chapters.any { it.chapter < 0 }) {
            return BodyIndexVerdict.Unacceptable("存在章号 < 0 的章节，章号须 ≥ 0")
        }
        if (chapterSet.size != chapters.size) {
            return BodyIndexVerdict.Unacceptable("章号重复：同一章号不得出现两次")
        }
        val allChanged = changes.added + changes.modified + changes.deleted
        if (allChanged.any { it < 0 }) {
            return BodyIndexVerdict.Unacceptable("变更集存在章号 < 0 的条目")
        }
        if ((changes.added intersect changes.modified).isNotEmpty() ||
            (changes.added intersect changes.deleted).isNotEmpty() ||
            (changes.modified intersect changes.deleted).isNotEmpty()
        ) {
            return BodyIndexVerdict.Unacceptable("变更集三类章号互相相交，同一章不得同时属两类变更")
        }
        val missingInBook = (changes.added + changes.modified) - chapterSet
        if (missingInBook.isNotEmpty()) {
            return BodyIndexVerdict.Unacceptable(
                "新增 / 修改章不在现书内：${missingInBook.sorted().joinToString(",")}",
            )
        }
        return null
    }

    /** 首建：为现书全部章建片；变更集只留痕，不做旧片失效。 */
    private fun buildFresh(
        chapters: List<BodyChapter>,
        shardCharLimit: Int,
        changes: ChapterChangeSet,
    ): BodyIndexVerdict {
        val newShards = chapters.flatMap { shardChapter(it, shardCharLimit) }
        val modifiedRatio = ratio(changes.modified.size, chapters.size)
        val plan = IndexPlan(
            newShards = newShards,
            invalidatedShardIds = emptySet(),
            survivingShardIds = emptySet(),
            totalShardCount = newShards.size,
            estimatedBytes = estimateNew(newShards),
            rebuildRecommended = false,
            totalChapters = chapters.size,
            modifiedChapterCount = changes.modified.size,
            modifiedRatio = modifiedRatio,
        )
        return BodyIndexVerdict.Normal(plan)
    }

    /** 增量裁决：新增 / 修改章重建片；修改 / 删除章旧片失效；其余旧片存活。 */
    private fun planIncremental(
        chapters: List<BodyChapter>,
        chapterSet: Set<Int>,
        shardCharLimit: Int,
        snapshot: IndexSnapshot,
        changes: ChapterChangeSet,
    ): BodyIndexVerdict {
        val modifiedRatio = ratio(changes.modified.size, chapters.size)
        val rebuildAll = modifiedRatio > REBUILD_MODIFIED_RATIO

        val rebuildTargets = if (rebuildAll) {
            chapterSet
        } else {
            (changes.added + changes.modified).intersect(chapterSet)
        }

        val newShards = chapters
            .filter { it.chapter in rebuildTargets }
            .flatMap { shardChapter(it, shardCharLimit) }

        val invalidatedChapters = changes.modified + changes.deleted
        val invalidated = if (rebuildAll) {
            snapshot.shards.map { it.id }.toSet()
        } else {
            snapshot.shards
                .filter { it.chapter in invalidatedChapters }
                .map { it.id }
                .toSet()
        }
        val surviving = if (rebuildAll) {
            emptySet()
        } else {
            snapshot.shards
                .filter { it.chapter !in invalidatedChapters }
                .map { it.id }
                .toSet()
        }

        val plan = IndexPlan(
            newShards = newShards,
            invalidatedShardIds = invalidated,
            survivingShardIds = surviving,
            totalShardCount = newShards.size + surviving.size,
            estimatedBytes = estimateNew(newShards) + surviving.size.toLong() * BYTES_PER_SHARD,
            rebuildRecommended = rebuildAll,
            totalChapters = chapters.size,
            modifiedChapterCount = changes.modified.size,
            modifiedRatio = modifiedRatio,
        )

        return if (rebuildAll) {
            BodyIndexVerdict.RebuildRequired(
                plan = plan,
                reason = "修改章占比 ${"%.2f".format(modifiedRatio)} 超过阈值 " +
                    "${"%.2f".format(REBUILD_MODIFIED_RATIO)}，增量碎片代价高于全量重建。",
            )
        } else {
            BodyIndexVerdict.Normal(plan)
        }
    }

    /** 一章正文 → 片列表；无保留字时返回空列表（不出空片）。 */
    private fun shardChapter(chapter: BodyChapter, shardCharLimit: Int): List<IndexShard> {
        val kept = keep(chapter.text)
        val tokens = tokenize(kept)
        if (tokens.isEmpty()) return emptyList()

        val buckets = mutableListOf<MutableList<IndexToken>>()
        var current = mutableListOf<IndexToken>()
        var currentChars = 0
        for (token in tokens) {
            val tokenChars = token.token.length
            if (current.isNotEmpty() && currentChars + tokenChars > shardCharLimit) {
                buckets.add(current)
                current = mutableListOf()
                currentChars = 0
            }
            current.add(token)
            currentChars += tokenChars
        }
        if (current.isNotEmpty()) buckets.add(current)

        return buckets.mapIndexed { index, entries ->
            IndexShard(
                id = "ch${chapter.chapter}-s$index",
                chapter = chapter.chapter,
                entries = entries,
            )
        }
    }

    /** 正文逐字规整：保留字 + 章内原始偏移；剔除空白、标点、全角空格。 */
    private fun keep(text: String): List<KeptChar> {
        val out = mutableListOf<KeptChar>()
        text.forEachIndexed { rawOffset, raw ->
            val normalized = normalize(raw)
            if (normalized != null) out.add(KeptChar(normalized, rawOffset))
        }
        return out
    }

    /** 单字规整：返回 `null` 表示剔除；全角先归半角、折叠小写，再按折叠后字符剔空白 / 标点。 */
    private fun normalize(raw: Char): Char? {
        val code = raw.code
        if (code == FULLWIDTH_SPACE) return null
        val folded = if (code in FULLWIDTH_FIRST..FULLWIDTH_LAST) {
            (code - FULLWIDTH_OFFSET).toChar().lowercaseChar()
        } else {
            raw.lowercaseChar()
        }
        if (folded.isWhitespace()) return null
        if (isPunctuation(folded)) return null
        return folded
    }

    /** 六类标点字符判据；符号、表情、生僻字不在剔除面内。 */
    private fun isPunctuation(ch: Char): Boolean = when (ch.category) {
        CharCategory.DASH_PUNCTUATION,
        CharCategory.START_PUNCTUATION,
        CharCategory.END_PUNCTUATION,
        CharCategory.OTHER_PUNCTUATION,
        CharCategory.INITIAL_QUOTE_PUNCTUATION,
        CharCategory.FINAL_QUOTE_PUNCTUATION,
        -> true
        else -> false
    }

    /** 二字组切词元；单字章退回单字词元；空序列返回空列表。 */
    private fun tokenize(kept: List<KeptChar>): List<IndexToken> {
        if (kept.isEmpty()) return emptyList()
        if (kept.size == 1) {
            return listOf(IndexToken(kept[0].char.toString(), kept[0].offset))
        }
        val out = mutableListOf<IndexToken>()
        for (i in 0 until kept.size - 1) {
            val a = kept[i]
            val b = kept[i + 1]
            out.add(IndexToken(a.char.toString() + b.char, a.offset))
        }
        return out
    }

    /** 修改占比：总章数为 0 时记 0.0，不做除零。 */
    private fun ratio(modified: Int, total: Int): Double =
        if (total <= 0) 0.0 else modified.toDouble() / total

    /** 新片体积预估：词面按 UTF-8 实算（ASCII 1B、其余 3B）+ 条目骨架 + 片骨架。 */
    private fun estimateNew(shards: List<IndexShard>): Long {
        var bytes = 0L
        for (shard in shards) {
            bytes += BYTES_PER_SHARD
            for (entry in shard.entries) {
                bytes += BYTES_PER_ENTRY
                bytes += entry.token.sumOf { if (it.code < 128) 1L else 3L }
            }
        }
        return bytes
    }
}
