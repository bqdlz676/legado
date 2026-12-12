package io.legado.app.help.dict

import io.legado.app.help.data.DataAssets

/**
 * 模块 D1 · 旧扁平字典栈甄别桥接（X114）。
 *
 * 〔来历〕历史遗留的扁平字表 `assets/char_dict.txt`（47,862 行，七字段 Tab 分隔）此前未接浏览页。
 * 本件只做「甄别 + 合规映射」，不改动冻结门面 [ChineseDict] 的对外 API；合规子集由浏览页目录
 * 折平时并入，既有种子表原样保留。
 *
 * 〔旧栈行格式（逐字回源自 `assets/char_dict.txt`）〕
 *  `字头 \t 拼音 \t 部首 \t 笔画 \t 释义 \t 来源标签 \t 可靠度等级`
 *  - 来源标签首段 token：`kangxi`（公版《康熙字典》字书）/ `unihan`（Unicode 汉字库译释）/ `legacy-seed`；
 *  - 等级：`high` / `medium` / `low`。
 *
 * 〔甄别口径（与本模块既有种子契约对齐）〕逐条按下列首因分桶，互斥对账：
 *  1. 字头已在既有种子字典内 → [BUCKET_DUPLICATE]（重复键，不二次收录）；
 *  2. 释义为空或「待考」 → [BUCKET_INCOMPLETE]（无训释，格式残缺）；
 *  3. 释义含拉丁字母（英文译释） → [BUCKET_ENGLISH]（无法映射为中文白话义项）；
 *  4. 拼音 / 部首 / 笔画任一字段缺失 → [BUCKET_MISSING_FIELD]（未确考项按契约留 null，不猜）；
 *  5. 来源首段 token 非 `kangxi` → [BUCKET_NON_KANGXI]（非公版字书出处，source 无可映射口径）；
 *  6. 等级为 `low` → [BUCKET_LOW_TRUST]（低可信，不进浏览页）；
 *  7. 其余 → 合规子集，映射为 [CharEntry]。
 *
 * 〔内存口径〕大文件不整读进内存：经 [DataAssets.open] 取流式句柄，`lineSequence()` 逐行甄别，
 *  只保留合规条目对象；原始大表不做整段 `readText`。资产缺件 / 解析异常时回落空列表，不抛、不塞假数据。
 *
 * 〔来源标注〕合规子集来源如实标注为旧栈甄别子集 + 公版《康熙字典》；义项保留旧栈字书义训原文，
 *  不冒充本模块白话改写（[DictSource.LOCAL_GLOSS] 仅用于本模块据公版字书所作改写）。
 */
object DictLegacyBridge {

    /** 旧栈资产路径（相对 assets 根）。 */
    private const val LEGACY_TSV = "char_dict.txt"

    // ── 甄别分桶键（回执 / 未并入清单按此对账）──
    const val BUCKET_DUPLICATE = "duplicate"
    const val BUCKET_INCOMPLETE = "incomplete"
    const val BUCKET_ENGLISH = "english"
    const val BUCKET_MISSING_FIELD = "missingField"
    const val BUCKET_NON_KANGXI = "nonKangxi"
    const val BUCKET_LOW_TRUST = "lowTrust"
    const val BUCKET_ACCEPTED = "accepted"

    /** 每桶保留的诊断样例上限，避免桥接层常驻过量文本。 */
    private const val SAMPLE_CAP = 3

    /** 单条诊断样例：旧栈行号 + 字头 + 备注（回源用）。 */
    data class LegacySample(val line: Int, val key: String, val note: String)

    /** 甄别统计：总行数 + 各桶条数 + 各桶样例。 */
    data class LegacyCharStats(
        val total: Int,
        val buckets: Map<String, Int>,
        val samples: Map<String, List<LegacySample>>,
    )

    @Volatile
    private var cached: Pair<List<CharEntry>, LegacyCharStats>? = null

    /** 合规子集条目（去重键 = 字头；既有种子字头已在层内排除）。缺件返空列表。 */
    fun entries(): List<CharEntry> = resolve().first

    /** 甄别统计（分桶计数 + 样例），供回执与未并入清单对账。 */
    fun stats(): LegacyCharStats = resolve().second

    private fun resolve(): Pair<List<CharEntry>, LegacyCharStats> =
        cached ?: synchronized(this) {
            cached ?: runCatching { build() }.getOrElse { fallback() }.also { cached = it }
        }

    private fun fallback(): Pair<List<CharEntry>, LegacyCharStats> {
        val empty = emptyList<CharEntry>()
        val stats = LegacyCharStats(0, emptyMap(), emptyMap())
        return empty to stats
    }

    private fun build(): Pair<List<CharEntry>, LegacyCharStats> {
        // 既有种子字头集合：桥接层挡重复键，不在字典内二次收录。
        val existing = ChineseDict.seededEntries().map { it.char }.toHashSet()

        val accepted = ArrayList<CharEntry>()
        val counts = LinkedHashMap<String, Int>()
        val samples = LinkedHashMap<String, MutableList<LegacySample>>()
        val buckets = listOf(
            BUCKET_DUPLICATE, BUCKET_INCOMPLETE, BUCKET_ENGLISH, BUCKET_MISSING_FIELD,
            BUCKET_NON_KANGXI, BUCKET_LOW_TRUST, BUCKET_ACCEPTED,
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
                    bump(BUCKET_INCOMPLETE, index, "", "字段不足")
                    return@forEachIndexed
                }
                val char = p[0].trim()
                val pinyin = p.getOrElse(1) { "" }.trim()
                val radical = p.getOrElse(2) { "" }.trim()
                val strokesRaw = p.getOrElse(3) { "" }.trim()
                val gloss = p.getOrElse(4) { "" }.trim()
                val sourceTag = p.getOrElse(5) { "" }.trim()
                val grade = p.getOrElse(6) { "" }.trim()

                when {
                    char in existing -> bump(BUCKET_DUPLICATE, index, char, "既有种子已收")
                    gloss.isBlank() || gloss.contains("待考") ->
                        bump(BUCKET_INCOMPLETE, index, char, "释义为空 / 待考")
                    gloss.any { it.code in 0x41..0x5A || it.code in 0x61..0x7A } ->
                        bump(BUCKET_ENGLISH, index, char, "释义含拉丁字母英文译释")
                    pinyin.isBlank() || radical.isBlank() || strokesRaw.isBlank() ->
                        bump(BUCKET_MISSING_FIELD, index, char, "拼音 / 部首 / 笔画缺失")
                    sourceTag.substringBefore(';').trim() != "kangxi" ->
                        bump(BUCKET_NON_KANGXI, index, char, "来源非 kangxi 公版字书")
                    grade == "low" -> bump(BUCKET_LOW_TRUST, index, char, "低可信等级")
                    else -> {
                        val strokes = strokesRaw.toIntOrNull()
                        val senses = gloss.split('；').map { it.trim() }.filter { it.isNotEmpty() }
                        if (char.length != 1 || senses.isEmpty()) {
                            bump(BUCKET_INCOMPLETE, index, char, "字头非单字或义项为空")
                            return@forEachIndexed
                        }
                        val source = DictSource.join(DictSource.KANGXI, "旧扁平字典栈甄别子集")
                        accepted.add(
                            CharEntry(
                                char = char,
                                pinyin = pinyin.ifBlank { null },
                                radical = radical.ifBlank { null },
                                strokes = strokes,
                                senses = senses,
                                source = source,
                            ),
                        )
                        bump(BUCKET_ACCEPTED, index, char, "合规子集")
                    }
                }
            }
        }

        return accepted.toList() to stats(total, counts, samples)
    }

    private fun stats(
        total: Int,
        counts: Map<String, Int>,
        samples: Map<String, List<LegacySample>>,
    ): LegacyCharStats = LegacyCharStats(total, counts, samples)
}
