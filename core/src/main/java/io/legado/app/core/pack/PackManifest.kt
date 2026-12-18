package io.legado.app.core.pack

import io.legado.app.core.data.source.AssetSource
import java.nio.charset.StandardCharsets

/**
 * 一片数据包的清单登记：与契约第一节「内容寻址资源清单：sha256 + size + version + 依赖」一一对应。
 *
 * @param packId 片唯一标识；落盘目录与清单索引都以它为准。
 * @param tier 分层档位 P0–P3；调度策略归 [PackTier]。
 * @param bytes 包体字节数（压缩后 .part 口径）；校验先比字节再比摘要。
 * @param sha256 整片十六进制摘要（小写口径，校验侧归一化大小写）。
 * @param memberPaths 解包后落位的成员相对路径；缺一员即整片拒收。
 * @param minCoreVersion 可装载的最低内核版本；版本比对留待装配闸，本件只携带。
 * @param requires 前置片 packId 列表；前置未就绪则本片推迟。依赖口径以本字段为准，
 *        JSON 别名 dependsOn / depends_on 解析后合并进本表，不另立第二份依赖口径。
 * @param version 单片语义版本号（原始字符串口径，如 "1.0.0"）；旧清单缺该字段回落 [DEFAULT_VERSION]。
 *        为什么只携带不比较：语义版本大小比对属于装配闸职责，本件与 minCoreVersion 同口径，先把字段冻结落盘。
 * @param memberDigests 成员相对路径 → 成员字节 SHA-256 小写 hex（打包链逐件流式算）；
 *     旧清单缺该字段为空表，读侧按「未做成员摘要比对」处理，不崩、不把在场可读记成摘要完好。
 * @param schemaVersion 清单 schema 版本号；开放 JSON 口径，版本化并写废弃策略。旧清单缺省 [DEFAULT_SCHEMA_VERSION]。
 * @param deprecation 废弃策略声明（如 `supported` / `deprecated` + 日落说明）；未废弃为 null。
 * @param depVersions 依赖包 → 最低满足版本；空表表示只要求在场，不卡版本。
 */
data class PackSpec(
    val packId: String,
    val tier: PackTier,
    val bytes: Long,
    val sha256: String,
    val memberPaths: List<String>,
    val minCoreVersion: String,
    val requires: List<String>,
    val version: String = DEFAULT_VERSION,
    val memberDigests: Map<String, String> = emptyMap(),
    val schemaVersion: Int = DEFAULT_SCHEMA_VERSION,
    val deprecation: String? = null,
    val depVersions: Map<String, String> = emptyMap(),
) {
    companion object {
        /** 旧清单缺 version 时的基线版本号：语义版本比较前，全部按首版基线对待，不误判为缺失坏包。 */
        const val DEFAULT_VERSION: String = "1.0"

        /** 旧清单缺 schema_version 时的基线版本号：首版 schema，读侧按当前支持口径处理。 */
        const val DEFAULT_SCHEMA_VERSION: Int = 1
    }
}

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
                // 依赖口径：requires 为规范字段；dependsOn / depends_on 为兼容别名，
                // 合并去重后仍写回 requires，调度侧只读一份依赖表，避免两条口径漂移。
                val requires = (PackJson.arr(obj["requires"]) +
                    PackJson.arr(obj["depends_on"] ?: obj["dependsOn"]))
                    .mapNotNull { PackJson.str(it)?.trim()?.takeIf { id -> id.isNotEmpty() } }
                    .distinct()
                // 语义版本：字符串原样落盘；JSON 数字（旧清单风格的裸版本号）转字符串；
                // 缺字段 / 空白 / 畸形一律回落 [PackSpec.DEFAULT_VERSION]，旧清单不因此被跳过。
                val version = PackJson.str(obj["version"] ?: obj["semantic_version"] ?: obj["semanticVersion"])
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: PackJson.num(obj["version"])?.toString()
                    ?: PackSpec.DEFAULT_VERSION
                // schema 版本：数字字段缺省回落首版；废弃策略与依赖版本表为可选字段。
                val schemaVersion = PackJson.num(obj["schema_version"] ?: obj["schemaVersion"])
                    ?.toInt() ?: PackSpec.DEFAULT_SCHEMA_VERSION
                val deprecation = PackJson.str(obj["deprecation"])?.takeIf { it.isNotBlank() }
                val depVersions = PackJson.obj(obj["dep_versions"] ?: obj["depVersions"])
                    .mapNotNull { entry ->
                        val v = PackJson.str(entry.value)?.trim()?.takeIf { it.isNotEmpty() }
                        if (entry.key.isNotEmpty() && v != null) entry.key to v else null
                    }.toMap()
                specs.add(
                    PackSpec(
                        packId = packId,
                        tier = tier,
                        bytes = bytes,
                        sha256 = sha.lowercase(),
                        memberPaths = members,
                        minCoreVersion = PackJson.str(obj["min_core_version"] ?: obj["minCoreVersion"]).orEmpty(),
                        requires = requires,
                        version = version,
                        memberDigests = memberDigests,
                        schemaVersion = schemaVersion,
                        deprecation = deprecation,
                        depVersions = depVersions,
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
                        pos++
                        when (src[pos]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> out.append(readUnicode())
                            else -> throw IllegalStateException("未知转义")
                        }
                        pos++
                    }
                    else -> { out.append(c); pos++ }
                }
            }
            throw IllegalStateException("字符串未闭合")
        }

        /** 读 `\uXXXX` 码位；非法码位抛异常由入口返 null。 */
        private fun readUnicode(): Char {
            val hex = src.substring(pos + 1, pos + 5)
            return hex.toInt(16).toChar()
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
