package io.legado.app.core.dict.ci

import io.legado.app.core.data.source.DegradationLog
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/**
 * 词条查询内核的存储层：注入 `(relPath) -> ByteArray?` 供数，core 不碰文件系统、不绑平台类型。
 *
 * 装载三件源表：
 * - [ZH_CI_PATH] 主表 LDIC：词 → 释义\tsource\tconfidence；
 * - [PINYIN_PATH] 词级拼音 LDIC：词 → 拼音\tsource\tconfidence；
 * - [PREFIX_PATH] 前缀纯文本：首字 → 词1,词2…（构建期按首字预分桶，只收 2–3 字词、每桶 ≤40）。
 *
 * 读取口径：当前先做「整读字节数组 + 偏移表二分」的简单实现（与旧 CompactDict 同构，
 * 内存约等于源文件大小）；注释留痕，后续可换 mmap / 分块按需读，[CiLookup] 以上层接口为准
 * 不感知换底过程。缺件 / 格式不支持 / 解码畸形均不抛：落 [degraded] 与 [DegradationLog]，
 * 其余表照常入账；全缺返空库。
 *
 * 边界：本层只做「词 → 释义 / 拼音 / 前缀」；字级读音归 `core.dict.char`，本件不依赖、不改它。
 */
class CiStore private constructor(
    private val entries: List<CiEntry>,
    private val byWord: Map<String, CiEntry>,
    private val prefixBuckets: Map<String, List<String>>,
    private val pinyinByWord: Map<String, String>,
    /** 解析期跳过的畸形记录 / 坏行数；上层据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 装载失败（缺失 / 不可读 / 格式不支持）的表 relPath 清单。 */
    val degraded: List<String>,
    /** 前缀表是否在场；不在场时前缀查询路由退化为有序扫描。 */
    val prefixTablePresent: Boolean,
) {

    /** 查词条；未收录返 null，不编造释义或读音。 */
    fun entryOf(word: String): CiEntry? = byWord[word]

    /** 全量词条快照（LDIC 键序）；上层改不动内部表。 */
    fun all(): List<CiEntry> = entries

    /** 某首字桶的候选词；无前缀表或无此首字返空表。 */
    fun prefixBucket(headChar: String): List<String> = prefixBuckets[headChar].orEmpty()

    /** 某词词级拼音；未收录或无读音返 null。 */
    fun pinyinOf(word: String): String? = pinyinByWord[word]

    /** 前缀表首字桶数；无前缀表为 0。 */
    fun prefixBucketCount(): Int = prefixBuckets.size

    /** 已入账词条数；对账用。 */
    fun size(): Int = entries.size

    companion object {
        const val ZH_CI_PATH = "zh_ci.bin"
        const val PINYIN_PATH = "ci_pinyin.bin"
        const val PREFIX_PATH = "ci_prefix.txt"

        /**
         * 批量装载：[load] 按 relPath 给字节数组，返 null 表示该件缺失；[log] 可选，
         * 注入后缺件 / 格式不支持写入环形缓冲。路径常量可覆写，便于测试换夹具。
         */
        fun build(
            load: (String) -> ByteArray?,
            log: DegradationLog? = null,
            zhCiPath: String = ZH_CI_PATH,
            pinyinPath: String = PINYIN_PATH,
            prefixPath: String = PREFIX_PATH,
        ): CiStore {
            val degraded = ArrayList<String>()
            var skipped = 0

            // 主表缺失 / 畸形按空表兜底（与拼音表空表口径一致），不穿透 null 到装配层。
            val zhRecords = loadLdic(zhCiPath, load, log, degraded) ?: emptyList()

            val pinyinByWord = HashMap<String, String>()
            loadLdic(pinyinPath, load, log, degraded)?.forEach { record ->
                val reading = record.rest.substringBefore(CiFormat.FIELD_SEP).trim()
                if (reading.isNotEmpty()) pinyinByWord[record.key] = reading
            }

            val prefixBuckets = LinkedHashMap<String, List<String>>()
            var prefixPresent = false
            val prefixBlob = runCatching { load(prefixPath) }.getOrNull()
            if (prefixBlob == null) {
                degraded.add(prefixPath)
                log?.record(prefixPath, "前缀表缺失，前缀查询按有序扫描兜底")
            } else {
                prefixPresent = true
                skipped += parsePrefixText(prefixBlob, prefixBuckets)
            }

            val entries = ArrayList<CiEntry>(zhRecords.size)
            val byWord = LinkedHashMap<String, CiEntry>()
            for (record in zhRecords) {
                if (record.key.isEmpty()) {
                    skipped++
                    continue
                }
                val parts = record.rest.split(CiFormat.FIELD_SEP)
                val gloss = parts.getOrNull(0).orEmpty().trim().ifEmpty { null }
                val entry = CiEntry(
                    word = record.key,
                    pinyin = pinyinByWord[record.key],
                    gloss = gloss,
                    freq = null,
                    headChar = record.key.first().toString(),
                )
                entries.add(entry)
                byWord[record.key] = entry
            }

            return CiStore(
                entries = entries,
                byWord = byWord,
                prefixBuckets = prefixBuckets,
                pinyinByWord = pinyinByWord,
                skipped = skipped,
                degraded = degraded.toList(),
                prefixTablePresent = prefixPresent,
            )
        }

        /** 解码一件 LDIC；缺失 / 格式不支持 / 中途畸形返 null，并记降级留痕。 */
        private fun loadLdic(
            relPath: String,
            load: (String) -> ByteArray?,
            log: DegradationLog?,
            degraded: MutableList<String>,
        ): List<LdicRecord>? {
            val blob = runCatching { load(relPath) }.getOrNull()
            if (blob == null) {
                degraded.add(relPath)
                log?.record(relPath, "表缺失或不可读，按空表兜底")
                return null
            }
            val header = when (val check = CiFormat.check(blob)) {
                is CiFormat.HeaderCheck.Ok -> check.header
                is CiFormat.HeaderCheck.UnsupportedFormat -> {
                    degraded.add(relPath)
                    log?.record(relPath, "格式不支持（${check.reason}），按空表兜底")
                    return null
                }
            }
            val decoded = decodeLdic(blob, header)
            if (decoded == null) {
                degraded.add(relPath)
                log?.record(relPath, "索引 / 记录解码畸形，按空表兜底")
            }
            return decoded
        }

        /** 按偏移表逐条解码 LDIC；任一条目偏移越界或无字段分隔符即判畸形返 null。 */
        private fun decodeLdic(blob: ByteArray, header: CiFormat.Header): List<LdicRecord>? {
            val bb = ByteBuffer.wrap(blob)
            val out = ArrayList<LdicRecord>(header.count)
            for (i in 0 until header.count) {
                val rel = bb.getInt(header.idxOff + i * CiFormat.INT32_BYTES)
                val off = header.dataOff + rel
                if (off < 0 || off >= blob.size) return null
                val tab = scanSep(blob, off, CiFormat.FIELD_SEP)
                if (tab >= blob.size) return null
                val key = String(blob, off, tab - off, StandardCharsets.UTF_8)
                val end = scanSep(blob, tab + 1, CiFormat.RECORD_SEP)
                val rest = if (end > tab + 1) {
                    String(blob, tab + 1, end - tab - 1, StandardCharsets.UTF_8)
                } else {
                    ""
                }
                out.add(LdicRecord(key, rest))
            }
            return out
        }

        /** 扫描分隔符位置；扫到末尾返 blob.size（无分隔符信号由调用方判定）。 */
        private fun scanSep(blob: ByteArray, from: Int, sep: Char): Int {
            val marker = sep.code.toByte()
            var p = from
            while (p < blob.size && blob[p] != marker) p++
            return p
        }

        /** 解析前缀纯文本；返回坏行数。桶内词按原文逗号列表保序。 */
        private fun parsePrefixText(blob: ByteArray, buckets: MutableMap<String, List<String>>): Int {
            var bad = 0
            val text = String(blob, StandardCharsets.UTF_8)
            for (raw in text.split(CiFormat.RECORD_SEP)) {
                val line = raw.trimEnd('\r')
                if (line.isBlank()) continue
                val tab = line.indexOf(CiFormat.FIELD_SEP)
                if (tab <= 0) {
                    bad++
                    continue
                }
                val head = line.substring(0, tab)
                if (head.isEmpty()) {
                    bad++
                    continue
                }
                val words = line.substring(tab + 1)
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (words.isEmpty()) {
                    bad++
                    continue
                }
                buckets[head] = words
            }
            return bad
        }

        /** 一条解码后的 LDIC 记录：键 + rest 原文（槽位拆分留给各索引层）。 */
        private data class LdicRecord(val key: String, val rest: String)
    }
}
