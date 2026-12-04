package io.legado.app.core.dict.char

import io.legado.app.core.data.source.DegradationLog

/**
 * 字 → 字书条目索引：吃 `dict/char_dict_cn.tsv`（音 + 义）与 `char_pinyin.txt`（补读音与来源），
 * 可选异体表；装载函数注入，core 不碰文件系统，纯 JVM 可测。
 *
 * 扩展名口径：规格称 `char_pinyin.tsv`，现盘资产扩展名实为 `.txt`（TSV 格式）；
 * relPath 由装配层注入，默认常量对齐现盘文件名，调用方可覆盖。
 *
 * 合并口径：同字多行不覆盖——读音按文件先后并入列表（去重保序）；释义先见先占，
 * 后见空释义不清空已有释义；来源标签并集。坏行不抛：列数不足、字头空 → 进 [skipped]；
 * 表缺失（装载返 null）→ 记 [degraded] 并写 [DegradationLog]，其余表照常入账；全缺返空索引。
 *
 * 边界：本件不做繁简 / 异体归正（归 normalize 层），只原样收录字形关联；
 * 不解析康熙 v3f 长条目正文，长释义回源走书证层。
 */
class CharDictIndex private constructor(
    private val entries: Map<String, CharEntry>,
    /** 解析期跳过的畸形行数；上层可据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 装载失败（缺失 / 不可读）的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 查单字；未收录返 null，不编造读音或释义。 */
    fun of(ch: String): CharEntry? = entries[ch]

    /** 已入账字数；对账用。 */
    fun size(): Int = entries.size

    /** 全量条目快照；上层改不动内部表。 */
    fun all(): Collection<CharEntry> = entries.values

    /** 装配期可变累加槽：最终落成不可变 [CharEntry] 快照。 */
    private class MutableEntry {
        val pinyin = LinkedHashSet<String>()
        val variants = LinkedHashSet<String>()
        var gloss: String? = null
        val sources = LinkedHashSet<String>()
    }

    companion object {
        /** 默认 relPath：装配层按此路径从 assets / 缓存供数；内核自身不拼接路径。 */
        const val DICT_CN_PATH = "dict/char_dict_cn.tsv"
        const val PINYIN_PATH = "char_pinyin.txt"
        const val VARIANTS_PATH = "char_variants.tsv"

        private const val CN_COLUMNS = 3
        private const val PINYIN_COLUMNS = 4
        private const val VARIANT_COLUMNS = 4

        /**
         * 批量装载：[load] 按 relPath 给文本行序列，返 null 表示该表缺失（降级留痕）；
         * [log] 可选，注入后缺表写入环形缓冲。[variantsPath] 传 null 表示本批不挂异体表。
         */
        fun build(
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
            dictCnPath: String = DICT_CN_PATH,
            pinyinPath: String = PINYIN_PATH,
            variantsPath: String? = VARIANTS_PATH,
        ): CharDictIndex {
            val grouped = LinkedHashMap<String, MutableEntry>()
            var skipped = 0
            val degraded = ArrayList<String>()

            // 主表：字 → 读音 + 释义
            loadTable(dictCnPath, load, log, degraded) { raw ->
                val fields = raw.split('\t')
                if (fields.size < CN_COLUMNS) {
                    skipped++
                    return@loadTable
                }
                val ch = fields[0].trim()
                if (ch.isEmpty()) {
                    skipped++
                    return@loadTable
                }
                val entry = grouped.getOrPut(ch) { MutableEntry() }
                splitReadings(fields[1]).forEach { entry.pinyin.add(it) }
                val mean = fields[2].trim()
                if (mean.isNotEmpty() && entry.gloss == null) entry.gloss = mean
                entry.sources.add(dictCnPath)
            }

            // 补音表：只补读音与行内来源，不动既有释义
            loadTable(pinyinPath, load, log, degraded) { raw ->
                val fields = raw.split('\t')
                if (fields.size < PINYIN_COLUMNS) {
                    skipped++
                    return@loadTable
                }
                val ch = fields[0].trim()
                if (ch.isEmpty()) {
                    skipped++
                    return@loadTable
                }
                val entry = grouped.getOrPut(ch) { MutableEntry() }
                splitReadings(fields[1]).forEach { entry.pinyin.add(it) }
                val tag = fields[2].trim()
                if (tag.isNotEmpty()) entry.sources.add(tag)
            }

            // 可选异体表：canonical → 关联字形（正向收录；反向归正归 normalize 层）
            if (variantsPath != null) {
                loadTable(variantsPath, load, log, degraded) { raw ->
                    val fields = raw.split('\t')
                    if (fields.size < VARIANT_COLUMNS) {
                        skipped++
                        return@loadTable
                    }
                    val canonical = fields[0].trim()
                    val variant = fields[1].trim()
                    if (canonical.isEmpty() || variant.isEmpty()) {
                        skipped++
                        return@loadTable
                    }
                    grouped.getOrPut(canonical) { MutableEntry() }.variants.add(variant)
                }
            }

            val immutable = grouped.mapValues { (key, m) ->
                CharEntry(
                    char = key,
                    pinyin = m.pinyin.toList(),
                    radical = null,
                    strokes = null,
                    gloss = m.gloss,
                    variants = m.variants.toList(),
                    sources = m.sources.toList(),
                )
            }
            return CharDictIndex(immutable, skipped, degraded.toList())
        }

        /** 读音单元格可能逗号 / 顿号并列多音；拆分后去空白、滤空。 */
        private fun splitReadings(cell: String): List<String> =
            cell.split(',', '，', ';', '；', '、')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

        /**
         * 逐行喂给 [handler]；首行表头（首列 `ch` 或以 `#` 起头）跳过不计。
         * 装载返 null 或读流抛错 → 记 degraded 与降级日志，不向调用方穿透异常。
         */
        private fun loadTable(
            relPath: String,
            load: (String) -> Sequence<String>?,
            log: DegradationLog?,
            degraded: MutableList<String>,
            handler: (String) -> Unit,
        ) {
            val lines = runCatching { load(relPath) }.getOrNull()
            if (lines == null) {
                degraded.add(relPath)
                log?.record(relPath, "字书表缺失或不可读，索引按空表兜底")
                return
            }
            var headerSkipped = false
            lines.forEach { raw ->
                val lineText = raw.trimEnd('\r')
                if (lineText.isBlank()) return@forEach
                if (!headerSkipped) {
                    headerSkipped = true
                    val first = lineText.split('\t').firstOrNull().orEmpty()
                    if (first == "ch" || first.startsWith("#")) return@forEach
                }
                handler(lineText)
            }
        }
    }
}
