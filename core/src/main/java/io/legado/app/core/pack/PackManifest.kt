package io.legado.app.core.pack

import io.legado.app.core.data.source.AssetSource
import java.nio.charset.StandardCharsets

/**
 * 一片数据包的清单登记：与契约第四节「每片必备字段」一一对应。
 *
 * @param packId 片唯一标识；落盘目录与清单索引都以它为准。
 * @param tier 分层档位 P0–P3；调度策略归 [PackTier]。
 * @param bytes 包体字节数（压缩后 .part 口径）；校验先比字节再比摘要。
 * @param sha256 整片十六进制摘要（小写口径，校验侧归一化大小写）。
 * @param memberPaths 解包后落位的成员相对路径；缺一员即整片拒收。
 * @param minCoreVersion 可装载的最低内核版本；版本比对留待装配闸，本件只携带。
 * @param requires 前置片 packId 列表；前置未就绪则本片推迟。
 * @param memberDigests 成员相对路径 → 成员字节 SHA-256 小写 hex（打包链逐件流式算）；
 *     旧清单缺该字段为空表，读侧按「未做成员摘要比对」处理，不崩、不把在场可读记成摘要完好。
 */
data class PackSpec(
    val packId: String,
    val tier: PackTier,
    val bytes: Long,
    val sha256: String,
    val memberPaths: List<String>,
    val minCoreVersion: String,
    val requires: List<String>,
    val memberDigests: Map<String, String> = emptyMap(),
)

/**
 * 数据包清单载入结果。
 *
 * 为什么保留 [parseError] 而不是失败抛异常：清单在首启可能尚未下发 / 被截断，
 * 此时内核必须落空清单继续开机，把「清单解析失败」留痕给体检页，而不是崩在启动链上。
 */
data class PackManifest(
    val specs: List<PackSpec>,
    val parseError: String?,
) {
    /** 清单可读且解析完成；false 表示缺失 / 畸形，全部查询落空。 */
    val available: Boolean get() = parseError == null

    /** 按 packId 取登记；未登记返回 null。 */
    fun specOf(packId: String): PackSpec? = specs.firstOrNull { it.packId == packId }

    companion object {
        /** 清单在资产根下的固定路径；与打包链发布台账口径一致。 */
        const val MANIFEST_PATH: String = "data_packs/manifest.json"

        /** 空清单占位：[available]=false，所有规划落空。 */
        fun empty(parseError: String?): PackManifest = PackManifest(emptyList(), parseError)

        /**
         * 从资产源读清单；缺件 / 畸形 JSON 一律回落空清单并置 [parseError]，不抛穿透。
         *
         * 条目级畸形（缺 packId / 认不出档位 / 缺摘要）跳过该条，不连坐整份清单；
         * 根节点不是对象或整体解析失败才回落空清单。
         */
        fun load(source: AssetSource): PackManifest {
            val text = runCatching {
                source.open(MANIFEST_PATH)?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return empty("清单文件缺失：$MANIFEST_PATH")

            val root = PackJson.parse(text) as? Map<String, Any?>
                ?: return empty("清单根节点不是 JSON 对象")

            val rawEntries = PackJson.arr(root["packs"].takeIf { it != null } ?: root["entries"])
            val specs = ArrayList<PackSpec>()
            for (raw in rawEntries) {
                val obj = raw as? Map<String, Any?> ?: continue
                val packId = PackJson.str(obj["pack_id"] ?: obj["packId"])?.trim().orEmpty()
                val tier = PackTier.fromWire(PackJson.str(obj["tier"]))
                val sha = PackJson.str(obj["sha256"])?.trim().orEmpty()
                if (packId.isEmpty() || tier == null || sha.isEmpty()) continue
                val bytes = PackJson.num(obj["bytes"])?.toLong() ?: continue
                val members = PackJson.arr(obj["member_paths"] ?: obj["memberPaths"])
                    .mapNotNull { PackJson.str(it) }
                // 成员摘要表为可选字段：旧清单 / 缺字段 / 畸形条目一律落空表，读侧回落未校验口径。
                val memberDigests = PackJson.obj(obj["member_digests"] ?: obj["memberDigests"])
                    .mapNotNull { entry ->
                        val rel = entry.key
                        val hex = PackJson.str(entry.value)?.trim().orEmpty().lowercase()
                        if (rel.isNotEmpty() && hex.isNotEmpty()) rel to hex else null
                    }.toMap()
                val requires = PackJson.arr(obj["requires"])
                    .mapNotNull { PackJson.str(it)?.trim()?.takeIf { id -> id.isNotEmpty() } }
                specs.add(
                    PackSpec(
                        packId = packId,
                        tier = tier,
                        bytes = bytes,
                        sha256 = sha.lowercase(),
                        memberPaths = members,
                        minCoreVersion = PackJson.str(obj["min_core_version"] ?: obj["minCoreVersion"]).orEmpty(),
                        requires = requires,
                        memberDigests = memberDigests,
                    ),
                )
            }
            return PackManifest(specs, null)
        }
    }
}

/**
 * 最小 JSON 只读解析（纯 JDK），只覆盖清单用到的对象 / 数组 / 字符串 / 数字 / 布尔 / null。
 *
 * 为什么本件独立实现：core/data/source 的同型解析器是该包 internal 细节，
 * 数据包层不跨件绑死它的可见性；任何畸形输入返 null，不抛异常穿透。
 */
internal object PackJson {

    /** 解析入口：空白 / 缺失文本返 null。 */
    fun parse(text: String?): Any? {
        if (text.isNullOrBlank()) return null
        return runCatching { Parser(text).readValue() }.getOrNull()
    }

    /** 取对象视图：非对象返空表。 */
    fun obj(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: emptyMap()

    /** 取数组视图：非数组返空表。 */
    fun arr(value: Any?): List<Any?> = value as? List<Any?> ?: emptyList()

    /** 取字符串：非字符串返 null。 */
    fun str(value: Any?): String? = value as? String

    /** 取数值：兼容 Double / Int / Long，非数值返 null。 */
    fun num(value: Any?): Double? = when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        else -> null
    }

    /** 递归下降解析器：游标就地推进，不复制原文。 */
    private class Parser(private val src: String) {
        private var pos: Int = 0

        /** 读一个 JSON 值。 */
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

        /** 读对象：键值按出现顺序入 LinkedHashMap，保清单原始排列。 */
        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            pos++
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

        /** 读数组：元素顺序保留。 */
        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            pos++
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

        /** 读字符串：处理标准转义与 Unicode 码位；未闭合抛异常由入口收口。 */
        private fun readString(): String {
            val out = StringBuilder()
            pos++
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
                            else -> throw IllegalStateException("未知转义")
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

        /** 读字面量 true / false / null；拼写不符抛异常由入口收口。 */
        private fun readLiteral(word: String, value: Any?): Any? {
            if (!src.startsWith(word, pos)) throw IllegalStateException("字面量拼写不符")
            pos += word.length
            return value
        }

        /** 读数字：覆盖整数 / 小数 / 科学计数；失败返 null 由调用侧落缺考。 */
        private fun readNumber(): Any? {
            val start = pos
            while (pos < src.length && src[pos] in "-+.eE0123456789") pos++
            return src.substring(start, pos).toDoubleOrNull()
        }

        /** 跳过 JSON 空白。 */
        private fun skipWs() {
            while (pos < src.length && src[pos] in " \t\n\r") pos++
        }

        /** 期望冒号：缺位抛异常由入口收口。 */
        private fun expect(ch: Char) {
            if (src[pos] != ch) throw IllegalStateException("期望 $ch")
            pos++
        }
    }
}
