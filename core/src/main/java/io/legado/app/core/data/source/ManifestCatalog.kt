package io.legado.app.core.data.source

import java.nio.charset.StandardCharsets

/** 清单一条登记：路径 → 行数 / 字节数 / 摘要 / 生成器 / 快照。 */
data class ManifestEntry(
    val path: String,
    val domain: String,
    val rows: Int,
    val bytes: Long,
    val sha256: String?,
    val generator: String?,
    val snapshot: String?,
)

/** 域汇总：清单 domains 段按域聚合的文件数 / 行数 / 字节数。 */
data class DomainStat(
    val domain: String,
    val label: String,
    val files: Int,
    val rows: Long,
    val bytes: Long,
)

/** 字节数核对结论：相符 / 不符（带期望与实测）/ 清单无登记。 */
sealed interface SizeCheck {

    /** 清单登记且字节数一致。 */
    object Match : SizeCheck

    /** 清单在登但字节数不符；[expected] 为清单口径，[actual] 为实测。 */
    data class Drifted(val expected: Long, val actual: Long) : SizeCheck

    /** 清单无此路径登记；调用方按未登记降级可读处理。 */
    object Unlisted : SizeCheck
}

/**
 * 清单目录：读 data_manifest.json，建 path → 条目索引。
 *
 * 为什么需要它：解析器 / Provider 只认契约（必填列 / 格式 / 行下限），版本与字节口径
 * 归清单；本件把清单机械核对收口到一处。缺清单时返回空目录且 [available]=false，
 * 不抛异常。边界：清单只索引元数据，不把 400 万行业务表读进内存；清单本体 564K
 * 一次性载入即可，大表读取仍走源层流式句柄。
 */
class ManifestCatalog private constructor(
    val available: Boolean,
    private val byPath: Map<String, ManifestEntry>,
    private val byDomain: Map<String, DomainStat>,
) {

    /** 按路径取条目；未登记返回 null。 */
    fun entryOf(path: String): ManifestEntry? = byPath[path]

    /** 清单登记条目数；空目录为 0。 */
    fun size(): Int = byPath.size

    /** 域汇总；未登记域返回 null。 */
    fun domainStats(domain: String): DomainStat? = byDomain[domain]

    /**
     * 字节数比对：清单无登记 → [SizeCheck.Unlisted]；实测 -1（缺件）由调用方先判 Missing，
     * 本方法只做清单口径与实测字节数比对。
     */
    fun verifySize(path: String, source: AssetSource): SizeCheck {
        val entry = byPath[path] ?: return SizeCheck.Unlisted
        val actual = source.bytes(path)
        return if (actual == entry.bytes) SizeCheck.Match else SizeCheck.Drifted(entry.bytes, actual)
    }

    companion object {
        /** 清单在 assets 根下的固定文件名；与 data_manifest.py 生成口径一致。 */
        const val MANIFEST_PATH: String = "data_manifest.json"

        /** 空目录：清单缺失 / 解析失败占位；[available]=false，全部查询落空。 */
        fun empty(): ManifestCatalog = ManifestCatalog(available = false, emptyMap(), emptyMap())

        /** 从资产源读清单；缺件 / 畸形 JSON 一律回落空目录，不抛穿透。 */
        fun load(source: AssetSource): ManifestCatalog {
            val text = runCatching {
                source.open(MANIFEST_PATH)?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return empty()
            val root = ManifestJson.parse(text) as? Map<String, Any?> ?: return empty()

            val byPath = LinkedHashMap<String, ManifestEntry>()
            for (raw in ManifestJson.arr(root["entries"])) {
                val obj = raw as? Map<String, Any?> ?: continue
                val path = ManifestJson.str(obj["path"]) ?: continue
                byPath[path] = ManifestEntry(
                    path = path,
                    domain = ManifestJson.str(obj["domain"]) ?: "",
                    rows = ManifestJson.num(obj["rows"])?.toInt() ?: 0,
                    bytes = ManifestJson.num(obj["bytes"])?.toLong() ?: 0L,
                    sha256 = ManifestJson.str(obj["sha256"]),
                    generator = ManifestJson.str(obj["generator"]),
                    snapshot = ManifestJson.str(obj["snapshot"]),
                )
            }

            val byDomain = LinkedHashMap<String, DomainStat>()
            for ((key, raw) in ManifestJson.obj(root["domains"])) {
                val obj = raw as? Map<String, Any?> ?: continue
                byDomain[key] = DomainStat(
                    domain = key,
                    label = ManifestJson.str(obj["label"]) ?: key,
                    files = ManifestJson.num(obj["files"])?.toInt() ?: 0,
                    rows = ManifestJson.num(obj["rows"])?.toLong() ?: 0L,
                    bytes = ManifestJson.num(obj["bytes"])?.toLong() ?: 0L,
                )
            }
            return ManifestCatalog(available = true, byPath, byDomain)
        }
    }
}

/**
 * 最小 JSON 只读解析（纯 JDK）：只覆盖清单用到的对象 / 数组 / 字符串 / 数字 / 布尔 / null；
 * 任何畸形输入返 null，不抛异常穿透。与 core 内既有 JsonMini 同口径，独立实现不跨件复用。
 */
internal object ManifestJson {

    /** 解析入口：空白 / 缺失文本返 null；根节点为对象或数组。 */
    fun parse(text: String?): Any? {
        if (text.isNullOrBlank()) return null
        return runCatching { Parser(text).readValue() }.getOrNull()
    }

    /** 取对象视图：非对象返空表，调用侧不必先判类型。 */
    fun obj(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: emptyMap()

    /** 取数组视图：非数组返空表，调用侧不必先判类型。 */
    fun arr(value: Any?): List<Any?> = value as? List<Any?> ?: emptyList()

    /** 取字符串：非字符串返 null。 */
    fun str(value: Any?): String? = value as? String

    /** 取数值：兼容 Double / Int / Long 三种落法，非数值返 null。 */
    fun num(value: Any?): Double? = when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        else -> null
    }

    /** 递归下降解析器：游标就地推进，不复制原文。 */
    private class Parser(private val src: String) {
        private var pos: Int = 0

        /** 读一个 JSON 值；读完不强制收尾，供调用侧按需再查尾部。 */
        fun readValue(): Any? {
            skipWs()
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        /** 读对象：键值对按出现顺序入 LinkedHashMap，保清单原始排列。 */
        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            pos++ // 吞 '{'
            skipWs()
            if (src[pos] == '}') { pos++; return out }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                out[key] = readValue()
                skipWs()
                when (src[pos]) {
                    ',' -> { pos++; continue }
                    '}' -> { pos++; break }
                    else -> throw IllegalStateException("对象键值后期望 , 或 }")
                }
            }
            return out
        }

        /** 读数组：元素顺序保留；空数组返空表。 */
        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            pos++ // 吞 '['
            skipWs()
            if (src[pos] == ']') { pos++; return out }
            while (true) {
                out.add(readValue())
                skipWs()
                when (src[pos]) {
                    ',' -> { pos++; continue }
                    ']' -> { pos++; break }
                    else -> throw IllegalStateException("数组元素后期望 , 或 ]")
                }
            }
            return out
        }

        /** 读字符串：处理标准转义与 Unicode 码位；引号闭合失败抛异常由入口收口。 */
        private fun readString(): String {
            val out = StringBuilder()
            pos++ // 吞开引号
            while (pos < src.length) {
                val c = src[pos]
                when (c) {
                    '"' -> { pos++; return out.toString() }
                    '\\' -> {
                        pos++ // 吞反斜杠
                        when (src[pos]) {
                            '"' -> { out.append('"'); pos++ }
                            '\\' -> { out.append('\\'); pos++ }
                            '/' -> { out.append('/'); pos++ }
                            'b' -> { out.append('\b'); pos++ }
                            'f' -> { out.append('\u000C'); pos++ }
                            'n' -> { out.append('\n'); pos++ }
                            'r' -> { out.append('\r'); pos++ }
                            't' -> { out.append('\t'); pos++ }
                            'u' -> readUnicodeInto(out)
                            else -> throw IllegalStateException("未知转义 \\${src[pos]}")
                        }
                    }
                    else -> { out.append(c); pos++ }
                }
            }
            throw IllegalStateException("字符串未闭合")
        }

        /**
         * 读 `\uXXXX` 四位十六进制码位（大小写皆可）写入 [out]；入口 pos 指向 `u`。
         * 高位代理（D800–DBFF）紧跟 `\u` 低位代理（DC00–DFFF）时按 UTF-16 依次写入
         * 两个 Char；长度不足 / 非 hex / 失配代理对抛异常，由入口收口返 null。
         */
        private fun readUnicodeInto(out: StringBuilder) {
            if (!isHex4(pos + 1)) throw IllegalStateException("非法 \\uXXXX 转义")
            val high = src.substring(pos + 1, pos + 5).toInt(16)
            pos += 5
            if (high in 0xD800..0xDBFF) {
                // 代理对：紧随 `\u` 且四位 hex 落在低位代理区，否则为畸形串。
                if (pos + 6 <= src.length && src[pos] == '\\' && src[pos + 1] == 'u' &&
                    isHex4(pos + 2)
                ) {
                    val low = src.substring(pos + 2, pos + 6).toInt(16)
                    if (low in 0xDC00..0xDFFF) {
                        pos += 6
                        out.append(high.toChar())
                        out.append(low.toChar())
                        return
                    }
                }
                throw IllegalStateException("高位代理缺少低位代理")
            }
            out.append(high.toChar())
        }

        /** 四位十六进制校验：start 起满 4 位且字符均为 hex（大小写皆可）。 */
        private fun isHex4(start: Int): Boolean {
            if (start + 4 > src.length) return false
            for (i in start until start + 4) {
                if (src[i] !in '0'..'9' && src[i] !in 'a'..'f' && src[i] !in 'A'..'F') return false
            }
            return true
        }

        /** 读字面量：true / false / null；拼写不符抛异常由入口收口。 */
        private fun readLiteral(word: String, value: Any?): Any? {
            if (!src.startsWith(word, pos)) throw IllegalStateException("字面量拼写不符")
            pos += word.length
            return value
        }

        /** 读数字：覆盖整数 / 小数 / 科学计数；解析失败返 null 由调用侧落缺考。 */
        private fun readNumber(): Any? {
            val start = pos
            while (pos < src.length && src[pos] in "-+.eE0123456789") pos++
            return src.substring(start, pos).toDoubleOrNull()
        }

        /** 跳过空白：JSON 空白只含空格 / 制表 / 换行 / 回车。 */
        private fun skipWs() {
            while (pos < src.length && src[pos] in " \t\n\r") pos++
        }

        /** 期望冒号：缺位抛异常由入口收口，不静默跳过。 */
        private fun expect(ch: Char) {
            if (src[pos] != ch) throw IllegalStateException("期望 '$ch'")
            pos++
        }
    }
}
