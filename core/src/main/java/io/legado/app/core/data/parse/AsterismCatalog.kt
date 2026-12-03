package io.legado.app.core.data.parse

import io.legado.app.core.data.AssetReader
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver

/**
 * 星官目录与成员归属内核（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 职责边界：本件只做「星官目录 + 星官-成员关联」的读取与检索；星点坐标 / 星等
 * 归 core/sky 星表层，本件不复制星点坐标；成员星缺关联时星官名层仍可独立展示。
 *
 * 口径回源：
 *  - `astro/asterisms.csv`：code / name / parentGroup / source，实测 232 行；
 *  - `astro/asterism_members.csv`：asterismId / memberIndex / starId / linkToNext / source / confidence，实测 768 行。
 *
 * CSV 口径：逗号分隔，双引号包裹字段、引号内逗号不切列、双引号 doubled 转义；
 * 表头为首非空行；列数不符行进坏行统计，不抛异常穿透。
 * 边界：成员序号 / 链路标记可空；starId 为 Hipparcos 编号字符串，按原值匹配。
 */

/** 星官条目：编号 / 名 / 上属分组（三垣 / 二十八宿）/ 出处。 */
data class Asterism(
    val code: String,
    val name: String,
    val parentGroup: String?,
    val source: String?,
)

/** 成员条目：所属星官 / 位次 / 成员星编号 / 是否连下一颗 / 出处 / 置信度。 */
data class AsterismMember(
    val asterismId: String,
    val memberIndex: Int?,
    val starId: String,
    val linkToNext: Boolean?,
    val source: String?,
    val confidence: String?,
)

/**
 * 星官目录：目录与成员经构造注入；生产经 [fromRegistry] 接注册表句柄，
 * 测试经 [fromText] 注入内联样本，两条路径共用同一套解析与检索口径。
 */
class AsterismCatalog(
    asterisms: List<Asterism>,
    members: List<AsterismMember>,
) {
    /** 星官编号 → 条目；重名后写覆盖。 */
    private val asterismByCode: Map<String, Asterism> = asterisms.associateBy { it.code }

    /** 星官编号 → 成员清单分组；查询时按位次排序输出。 */
    private val membersByAsterism: Map<String, List<AsterismMember>> =
        members.groupBy { it.asterismId }

    /** 星编号 → 成员条目索引；同编号多成员取首条。 */
    private val memberByStar: Map<String, AsterismMember> = members.associateBy { it.starId }

    /** 已装载条目数（表名 → 行数）；供接线层 / 测试对账契约 minRows。 */
    val loaded: Map<String, Int> = mapOf("asterisms" to asterisms.size, "members" to members.size)

    /** 坏行数（列数不符 / 必填空值 / 数值非法）；构造时快照。 */
    val skipped: Map<String, Int> = skippedCounts.toMap()

    /** 全部星官：按编号升序；无记录返空表。 */
    fun asterisms(): List<Asterism> = asterismByCode.values.sortedBy { it.code }

    /** 某星官成员：按位次升序（位次缺失排末位），星编号兜底；无记录返空表。 */
    fun membersOf(asterismId: String): List<AsterismMember> = membersByAsterism[asterismId]
        .orEmpty()
        .sortedWith(
            compareBy(
                { it.memberIndex == null },
                { it.memberIndex ?: Int.MAX_VALUE },
                { it.starId },
            ),
        )

    /** 按 Hipparcos 编号反查成员条目；未命中返回 null。 */
    fun starOf(hip: String): AsterismMember? = memberByStar[hip.trim()]

    companion object {
        /** 坏行计数暂存：解析期逐表累加，构造期快照带出。 */
        private val skippedCounts: MutableMap<String, Int> = mutableMapOf()

        /** 注册表工厂：两件契约均登记才开出目录；任一未登记返回 null。 */
        fun fromRegistry(): AsterismCatalog? {
            val catalog = DataAssetRegistry.open(DataDomain.ASTERISM, "astro/asterisms.csv") ?: return null
            val members = DataAssetRegistry.open(DataDomain.ASTERISM, "astro/asterism_members.csv") ?: return null
            return fromReaders(catalog, members)
        }

        /**
         * 资产源工厂：经 [AssetResolver] 按域定位 + 清单核对；任一资产 Missing（无句柄）
         * 返回 null，Unlisted / Drifted 降级可读，文本仍走既有 [fromText] 解析口径。
         */
        fun fromResolver(resolver: AssetResolver): AsterismCatalog? {
            val catalog = resolver.resolve(DataDomain.ASTERISM, "astro/asterisms.csv") ?: return null
            val members = resolver.resolve(DataDomain.ASTERISM, "astro/asterism_members.csv") ?: return null
            if (catalog.handle == null || members.handle == null) return null
            return fromText(catalog.handle?.text, members.handle?.text)
        }

        /** 句柄装配口径：文本由供给方注入；测试 / 生产互换实现不改解析件。 */
        fun fromReaders(catalog: AssetReader, members: AssetReader): AsterismCatalog =
            fromText(catalog.text, members.text)

        /** 文本装配口径：null 文本按空表处理；解析失败行进坏行统计。 */
        fun fromText(asterismsText: String?, membersText: String?): AsterismCatalog {
            skippedCounts.clear()
            val asterisms = parseAsterisms(asterismsText)
            val members = parseMembers(membersText)
            return AsterismCatalog(asterisms, members)
        }

        /** 星官目录表：code / name 必填；parentGroup / source 可空。 */
        private fun parseAsterisms(text: String?): List<Asterism> {
            if (text == null) return emptyList()
            val result = CsvTable.parse(text)
            var skipped = 0
            val out = result.rows.mapNotNull { row ->
                val code = row["code"]
                val name = row["name"]
                if (code == null || name == null) { skipped++; return@mapNotNull null }
                Asterism(code, name, row["parentGroup"], row["source"])
            }
            skippedCounts["asterisms"] = skipped + result.malformed.size
            return out
        }

        /** 成员表：asterismId / starId 必填；位次 / 链路标记 / 出处 / 置信度可空。 */
        private fun parseMembers(text: String?): List<AsterismMember> {
            if (text == null) return emptyList()
            val result = CsvTable.parse(text)
            var skipped = 0
            val out = result.rows.mapNotNull { row ->
                val asterismId = row["asterismId"]
                val starId = row["starId"]
                if (asterismId == null || starId == null) { skipped++; return@mapNotNull null }
                AsterismMember(
                    asterismId = asterismId,
                    memberIndex = row["memberIndex"].toIntOrNullSafe(),
                    starId = starId,
                    linkToNext = row["linkToNext"].toFlagOrNull(),
                    source = row["source"],
                    confidence = row["confidence"],
                )
            }
            skippedCounts["members"] = skipped + result.malformed.size
            return out
        }

        private fun String?.toIntOrNullSafe(): Int? = this?.trim()?.toIntOrNull()

        /** 链路标记：`1` → true，`0` → false，其余落 null。 */
        private fun String?.toFlagOrNull(): Boolean? = when (this?.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }
}

/**
 * 轻量 CSV 解析：表头 + 行映射 + 坏行清单；口径与 [TsvTable] 对齐，
 * 仅分隔符与引号规则不同。独立成内部件，供星官目录专用，不向其他目录扩散。
 */
internal object CsvTable {

    /** 解析结果：表头、行映射、坏行清单（口径同 [TsvTable]）。 */
    data class CsvResult(
        val header: List<String>,
        val rows: List<Map<String, String?>>,
        val malformed: List<TsvMalformed>,
    )

    fun parse(text: String): CsvResult {
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        var header: List<String> = emptyList()
        var headerSeen = false
        val rows = ArrayList<Map<String, String?>>()
        val malformed = ArrayList<TsvMalformed>()

        lines.forEachIndexed { index, raw ->
            val lineNo = index + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            if (!headerSeen) {
                header = split(trimmed).map { it ?: "" }
                headerSeen = true
                return@forEachIndexed
            }
            val fields = split(trimmed)
            if (fields.size != header.size) {
                malformed.add(TsvMalformed(lineNo, "列数不符：表头 ${header.size} 列，本行 ${fields.size} 列", trimmed))
                return@forEachIndexed
            }
            val map = LinkedHashMap<String, String?>()
            header.forEachIndexed { i, name -> map[name] = fields[i] }
            rows.add(map)
        }
        return CsvResult(header, rows, malformed)
    }

    /** 逗号拆分：双引号包裹字段内逗号不切列； doubled 双引号转义为单引号。 */
    internal fun split(line: String): List<String?> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"'); i += 2
                    } else {
                        inQuotes = !inQuotes; i += 1
                    }
                }
                c == ',' && !inQuotes -> {
                    out.add(cur.toString().trim()); cur.clear(); i += 1
                }
                else -> { cur.append(c); i += 1 }
            }
        }
        out.add(cur.toString().trim())
        return out.map { it.ifEmpty { null } }
    }
}
