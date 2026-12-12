package io.legado.app.help.allusion

import io.legado.app.help.data.DataAssets

/**
 * 模块 D4 · 旧扁平典故栈甄别桥接（X114）。
 *
 * 〔来历〕历史遗留扁平典故表 `assets/allusion.txt`（31,725 行，五字段 Tab 分隔）此前未接浏览页。
 * 本件逐条按既有 [AllusionEntry] 冻结契约甄别；不满足契约的条目一律不注册、不进索引，拒绝原因
 * 分桶落统计，供未并入清单与后续回填流水线对账。
 *
 * 〔旧栈行格式（逐字回源自 `assets/allusion.txt`）〕
 *  `典故词 \t 拼音 \t 白话释义 \t 出处 \t 可靠度等级`
 *
 * 〔契约对齐口径（同 [AllusionDict.validate]）〕
 *  - 词形 2~4 字；headline 须等于典故词；
 *  - body 一句话释义非空；detail 须含本事叙述 + 典籍原文引句 + 出处；
 *  - source 出处非空且含书名号《》；外部注册条目拼音允许暂缺。
 *
 * 〔结构性缺口（旧栈无对应字段可映射）〕
 *  - 旧栈只有白话释义与出处，**没有 detail 本事叙述与典籍原文引句**字段，无法补出契约要求的 detail；
 *  - 出处字段为书名篇名裸录，多数不含《》，且部分书名号截断不配对；
 *  - 超 2~4 字的长短语直接词长越界。
 * 因此本桥接在当前契约下合规子集恒为空：旧栈条目已登记的待考项由既有 backlog 回填流水线消化，
 * 本件不把残缺条目硬塞进浏览页。
 *
 * 〔内存口径〕经 [DataAssets.open] 流式逐行甄别，不整读大表；缺件 / 异常回落空列表，不抛、不塞假数据。
 */
object AllusionLegacyBridge {

    /** 旧栈资产路径（相对 assets 根）。 */
    private const val LEGACY_TSV = "allusion.txt"

    // ── 甄别分桶键（回执 / 未并入清单按此对账）──
    const val BUCKET_DUPLICATE = "duplicate"
    const val BUCKET_WORD_LENGTH = "wordLength"
    const val BUCKET_BODY_MISSING = "bodyMissing"
    const val BUCKET_SOURCE_NO_BOOKMARK = "sourceNoBookmark"
    const val BUCKET_DETAIL_INCOMPLETE = "detailIncomplete"
    const val BUCKET_ACCEPTED = "accepted"

    /** 每桶诊断样例上限。 */
    private const val SAMPLE_CAP = 3

    /** 单条诊断样例：旧栈行号 + 词目 + 备注。 */
    data class LegacySample(val line: Int, val key: String, val note: String)

    /** 甄别统计：总行数 + 各桶条数 + 各桶样例。 */
    data class LegacyAllusionStats(
        val total: Int,
        val buckets: Map<String, Int>,
        val samples: Map<String, List<LegacySample>>,
    )

    @Volatile
    private var cached: Pair<List<AllusionEntry>, LegacyAllusionStats>? = null

    /** 合规子集条目；当前契约下恒为空列表（拒绝明细见 [stats]）。 */
    fun entries(): List<AllusionEntry> = resolve().first

    /** 甄别统计（分桶计数 + 样例），供回执与未并入清单对账。 */
    fun stats(): LegacyAllusionStats = resolve().second

    private fun resolve(): Pair<List<AllusionEntry>, LegacyAllusionStats> =
        cached ?: synchronized(this) {
            cached ?: runCatching { build() }.getOrElse { fallback() }.also { cached = it }
        }

    private fun fallback(): Pair<List<AllusionEntry>, LegacyAllusionStats> {
        val stats = LegacyAllusionStats(0, emptyMap(), emptyMap())
        return emptyList<AllusionEntry>() to stats
    }

    private fun build(): Pair<List<AllusionEntry>, LegacyAllusionStats> {
        // 既有种子典故词集合：层内挡重复键。
        val existing = AllusionSeed.entries.map { it.word }.toHashSet()

        val accepted = ArrayList<AllusionEntry>()
        val counts = LinkedHashMap<String, Int>()
        val samples = LinkedHashMap<String, MutableList<LegacySample>>()
        val buckets = listOf(
            BUCKET_DUPLICATE, BUCKET_WORD_LENGTH, BUCKET_BODY_MISSING,
            BUCKET_SOURCE_NO_BOOKMARK, BUCKET_DETAIL_INCOMPLETE, BUCKET_ACCEPTED,
        )
        buckets.forEach { counts[it] = 0 }

        fun bump(bucket: String, line: Int, key: String, note: String) {
            counts[bucket] = (counts[bucket] ?: 0) + 1
            val list = samples.getOrPut(bucket) { mutableListOf() }
            if (list.size < SAMPLE_CAP) list.add(LegacySample(line + 1, key, note))
        }

        var total = 0
        val stream = DataAssets.open(LEGACY_TSV) ?: return accepted.toList() to stats(
            total, counts, samples,
        )

        stream.use { input ->
            input.bufferedReader().lineSequence().forEachIndexed { index, raw ->
                val line = raw.trimEnd()
                if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
                total++

                val p = line.split('\t')
                if (p.isEmpty()) {
                    bump(BUCKET_BODY_MISSING, index, "", "字段不足")
                    return@forEachIndexed
                }
                val word = p[0].trim()
                val body = p.getOrElse(2) { "" }.trim()
                val source = p.getOrElse(3) { "" }.trim()

                when {
                    word in existing -> bump(BUCKET_DUPLICATE, index, word, "既有种子已收")
                    word.length !in 2..4 ->
                        bump(BUCKET_WORD_LENGTH, index, word, "词长非 2~4 字")
                    body.isBlank() -> bump(BUCKET_BODY_MISSING, index, word, "一句话释义为空")
                    source.isBlank() || !source.contains("《") ->
                        bump(BUCKET_SOURCE_NO_BOOKMARK, index, word, "出处缺书名号《》 / 为空")
                    else ->
                        // 旧栈无 detail 本事叙述与典籍原文引句字段，结构性无法补全契约 detail。
                        bump(BUCKET_DETAIL_INCOMPLETE, index, word, "缺本事叙述 / 原文引句字段")
                }
                // 注：phonetic 外部注册允许暂缺，不单列拒绝桶；旧栈无 detail 字段，故不构造任何条目。
            }
        }

        return accepted.toList() to stats(total, counts, samples)
    }

    private fun stats(
        total: Int,
        counts: Map<String, Int>,
        samples: Map<String, List<LegacySample>>,
    ): LegacyAllusionStats = LegacyAllusionStats(total, counts, samples)
}
