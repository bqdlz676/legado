package io.legado.app.help.allusion

import io.legado.app.help.data.DataAssets

/**
 * 模块 D4 · 旧扁平典故栈甄别桥接（X119：表内锚点回书核验口径）。
 *
 * 〔来历〕历史遗留扁平典故表 `assets/allusion.txt`（31,725 行）此前未接浏览页。
 * X114 甄别时按 5/7 字段口径解析了本表，误判合规子集恒为 0 并入。X119 按真实列口径
 * 逐条核验：离线脚本 `data_scripts/build-allusion-reverse-lookup.py` 对出处列归一化
 * 书名，在准入内置古籍（`books/_catalog.tsv`，status=已核）内逐字命中词目，把核验通过
 * 的锚点（书名 / 文件 / 行号 / 引句 / 层级）回填为旧栈行第 6~10 列；本件逐条按既有
 * [AllusionEntry] 冻结契约甄别组装，不满足契约的条目一律不注册、不进索引，拒绝原因
 * 分桶落统计，供未并入清单与回填流水线对账。
 *
 * 〔旧栈行格式（逐字回源自 `assets/allusion.txt`）〕
 *  `词目 \t 注音 \t 释义(本事叙述) \t 出处 \t 可靠度档位`
 *  `\t 锚点书名 \t 锚点文件 \t 行号 \t 段内引句 \t 锚点层级`（X119 离线核验回填列，未过条目缺省）
 *
 * 〔契约对齐口径（同 [AllusionDict.validate]）〕
 *  - 词形 2~4 字；headline 须等于典故词；
 *  - body 一句话释义（取释义列）非空；detail 须含本事叙述 + 典籍原文引句 + 出处；
 *  - source 出处非空且含书名号《》；外部注册条目拼音允许暂缺。
 *
 * 〔边界口径（与离线核验脚本逐字对齐）〕
 *  - 一书多命中取书内最早行；引句只在命中行内截取，不跨段、不跨行拼接；
 *  - 出处书名号截断不配对的行跳过组装；
 *  - 超 2~4 字的长短语按契约词长越界拒收，记 `wordLength` 桶；
 *  - 锚点任一列缺失 / 引句不含词目 / 行号不可解析：离线核验未过，不组装。
 *
 * 〔内存口径〕经 [DataAssets.open] 流式逐行甄别，不整读大表；缺件 / 异常回落空列表，
 * 不抛、不塞假数据。
 */
object AllusionLegacyBridge {

    /** 旧栈资产路径（相对 assets 根）。 */
    private const val LEGACY_TSV = "allusion.txt"

    // ── 甄别分桶键（回执 / 未并入清单按此对账）──
    const val BUCKET_DUPLICATE = "duplicate"
    const val BUCKET_WORD_LENGTH = "wordLength"
    const val BUCKET_BODY_MISSING = "bodyMissing"
    const val BUCKET_MARK_UNPAIRED = "markUnpaired"
    const val BUCKET_NO_SOURCE = "noSource"
    const val BUCKET_NO_BOOK_FILE = "noBookFile"
    const val BUCKET_NO_HIT = "noHit"
    const val BUCKET_WEAK_QUOTE = "weakQuote"
    const val BUCKET_ACCEPTED = "accepted"

    /** 引句有效长度下限（含词目）；过短按引句不足拒收。 */
    private const val QUOTE_MIN = 4

    /** 单条诊断样例上限。 */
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

    /** 合规子集条目；锚点缺件 / 解析异常时回落空列表。 */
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
            BUCKET_MARK_UNPAIRED, BUCKET_NO_SOURCE, BUCKET_NO_BOOK_FILE,
            BUCKET_NO_HIT, BUCKET_WEAK_QUOTE, BUCKET_ACCEPTED,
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
                val phonetic = p.getOrElse(1) { "" }.trim()
                val mean = p.getOrElse(2) { "" }.trim()
                val legacySource = p.getOrElse(3) { "" }.trim()
                val anchorTitle = p.getOrElse(5) { "" }.trim()
                val anchorFile = p.getOrElse(6) { "" }.trim()
                val anchorLine = p.getOrElse(7) { "" }.trim()
                val anchorQuote = p.getOrElse(8) { "" }.trim()

                when {
                    word.isBlank() ->
                        bump(BUCKET_BODY_MISSING, index, word, "词目为空行")
                    word in existing ->
                        bump(BUCKET_DUPLICATE, index, word, "既有种子已收，挡重复键")
                    word.length !in 2..4 ->
                        bump(BUCKET_WORD_LENGTH, index, word, "词长非 2~4 字")
                    mean.isBlank() ->
                        bump(BUCKET_BODY_MISSING, index, word, "释义（本事叙述）为空")
                    legacySource.isBlank() || legacySource == "待考" ->
                        bump(BUCKET_NO_SOURCE, index, word, "出处为空或待考，无可核书目")
                    markUnpaired(legacySource) ->
                        bump(BUCKET_MARK_UNPAIRED, index, word, "出处书名号截断不配对")
                    anchorTitle.isBlank() || anchorFile.isBlank() ||
                        anchorLine.isBlank() || anchorQuote.isBlank() ->
                        bump(BUCKET_NO_HIT, index, word, "离线核验未过，无锚点列")
                    else -> {
                        val lineNo = anchorLine.toIntOrNull()
                        if (lineNo == null || anchorQuote.length < QUOTE_MIN ||
                            !anchorQuote.contains(word)
                        ) {
                            bump(BUCKET_WEAK_QUOTE, index, word, "引句不足或不含词目")
                            return@forEachIndexed
                        }
                        val entry = AllusionEntry(
                            id = "legacy:al%05d".format(index + 1),
                            word = word,
                            phonetic = phonetic.ifBlank { null },
                            headline = word,
                            body = mean,
                            detail = "本事叙述：$mean\n" +
                                "典籍原文引句：「$anchorQuote」\n" +
                                "出处：《$anchorTitle》（$anchorFile 第 $anchorLine 行，" +
                                "公版影印本；仓内原文逐字核验）",
                            source = "《$anchorTitle》（公版影印本；非现代点校本；" +
                                "仓内原文逐字核验；释义据旧栈白话释义，非古籍原文）",
                        )
                        accepted.add(entry)
                        bump(BUCKET_ACCEPTED, index, word, "离线锚定核验合规子集")
                    }
                }
            }
        }

        return accepted.toList() to stats(total, counts, samples)
    }

    /** 出处含书名号但不配对（数量不等 / 开闭顺序颠倒）→ true。 */
    private fun markUnpaired(source: String): Boolean {
        if (!source.contains("《")) return false
        if (source.count { it == '《' } != source.count { it == '》' }) return true
        return source.indexOf("《") > source.indexOf("》")
    }

    private fun stats(
        total: Int,
        counts: Map<String, Int>,
        samples: Map<String, List<LegacySample>>,
    ): LegacyAllusionStats = LegacyAllusionStats(total, counts, samples)
}
