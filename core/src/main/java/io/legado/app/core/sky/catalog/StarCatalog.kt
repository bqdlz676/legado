package io.legado.app.core.sky.catalog

import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.parse.CsvTable
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/**
 * 星空天象层 · 星表与专名内存目录（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * ## 职责
 *
 * 读取 `astro/stars.csv`（实测 8,921 行：id / tychoId / raDeg / decDeg / magVt / bayer /
 * flamsteed / hip / hd / colorBv / spectralType / distanceLy / constellation）与
 * `astro/star_names.csv`（实测 556 行：starId / name / lang / source / isPrimary），
 * 建成三份只读索引：Hipparcos 编号反查、专名反查、赤经扇区分桶就近检索。
 *
 * ## 边界口径
 *
 * - 文本由 [AstroTextSource] 注入：生产装配接注册表句柄，测试装配接内联样本；core 不直读文件。
 * - 缺件（供给返 null）：对应表落空集合、`starsPresent` / `namesPresent` 落 false，不抛异常、不造星点。
 * - 坏行（缺主键 / 坐标 / 星等非有限）计入 [skippedRows]，不进索引；专名挂不上星点计入 `namesUnmatched`。
 * - 赤经折回 [0,360)；赤纬越界不进索引；重复 id 保留首条，后写入重复计数留痕。
 * - 就近检索走赤经扇区粗筛 + 球面角距精筛，禁全表线性扫（规格 B 段性能口径）。
 */
fun interface AstroTextSource {
    /** 取 assets 相对路径下的 UTF-8 文本；缺件 / 未注入返回 null，不抛穿透。 */
    fun load(path: String): String?
}

/** 星点条目：坐标 / 星等 / 光谱 / 专名快照；字段只读，不携带平台类型。 */
data class StarEntry(
    /** stars.csv `id` 列；成员表 `starId` 按此列匹配。 */
    val id: String,
    /** Hipparcos 编号（`hip` 列）；空值落 null，[StarCatalog.byHip] 不命中。 */
    val hip: Int?,
    /** 赤经（度，J2000 历元，[0,360)）。 */
    val raDeg: Double,
    /** 赤纬（度，J2000 历元，[-90,90]）。 */
    val decDeg: Double,
    /** 视星等 magVt，越小越亮。 */
    val magnitude: Double,
    /** 拜耳字母（`bayer`）；缺考落 null。 */
    val bayer: String?,
    /** 佛氏编号（`flamsteed`）；缺考落 null。 */
    val flamsteed: String?,
    /** HD 编号（`hd`）；缺考落 null。 */
    val hd: String?,
    /** 色指数 B−V；缺考落 null。 */
    val colorBv: Double?,
    /** 光谱型；缺考落 null。 */
    val spectralType: String?,
    /** 距离（光年）；缺考落 null。 */
    val distanceLy: Double?,
    /** 所在拜耳星座缩写；缺考落 null。 */
    val constellation: String?,
    /** 挂得上本星的专名清单（star_names.csv 按 starId 关联）。 */
    val names: List<StarName>,
)

/** 专名快照：名 / 语种标记 / 是否主名；不重复查名字典。 */
data class StarName(
    /** 专名原文（en-iau / zh-modern / zh-xingguan）。 */
    val name: String,
    /** 语种列原样回显；缺考落 null。 */
    val lang: String?,
    /** `isPrimary` 列：1 → true，0 → false，其余落 null。 */
    val isPrimary: Boolean?,
)

/**
 * 星表内存目录：索引在构造期一次建成，之后只读；不就地修改入参文本。
 *
 * @param source 文本供给接缝；路径常量见伴生对象。
 */
class StarCatalog(private val source: AstroTextSource) {

    // ── 资产路径：与 DataAssetRegistry 契约登记逐字一致，改路径先改契约 ──

    /** stars.csv 相对 assets 根的路径（契约 ASTRO 必填列 id/raDeg/decDeg/magVt）。 */
    private val starsPath: String = "astro/stars.csv"

    /** star_names.csv 相对 assets 根的路径（契约 ASTRO 必填列 starId/name/lang/source）。 */
    private val namesPath: String = "astro/star_names.csv"

    /** 赤经扇区数：36 扇 × 10° 赤经宽；就近检索先落扇粗筛，半径极小也只扫邻扇。 */
    private val raSectors: Int = 36

    /** 待索引星点清单（构造期定序：按 id 升序，输出稳定不依赖哈希遍历序）。 */
    private val entries: List<StarEntry>

    /** id → 条目；重复 id 保留首条。 */
    private val byId: Map<String, StarEntry>

    /** Hipparcos 编号 → 条目；hip 为空不进此索引；同号多星取首条。 */
    private val byHip: Map<Int, StarEntry>

    /** 小写去空白专名 → 条目清单；同名跨星由清单逐条带出，不静默消歧。 */
    private val byName: Map<String, List<StarEntry>>

    /** 赤经扇区 → 星点清单；就近检索的粗筛桶，桶内按赤纬排序。 */
    private val raBuckets: Map<Int, List<StarEntry>>

    /** 坏行计数留痕：stars = 星表坏行，namesUnmatched = 专名挂不上星点，duplicateId = 重复主键。 */
    val skippedRows: Map<String, Int>

    /** 星表是否在场：供给取到非空文本即 true；缺件 false，查询全部落空集合。 */
    val starsPresent: Boolean

    /** 专名表是否在场；缺件不影响星点坐标检索。 */
    val namesPresent: Boolean

    init {
        val starsText = source.load(starsPath)
        val namesText = source.load(namesPath)
        starsPresent = starsText != null
        namesPresent = namesText != null

        val parsedStars = parseStars(starsText)
        val parsedNames = parseNames(namesText)

        // 专名回挂：star_names.starId 对齐 stars.id；挂不上的专名计入 unmatched。
        // 用 id 集合命中而非逐行扫描：8921 星 × 556 名，避免构造期 O(n·m) 全表比对。
        val starIdSet = parsedStars.rows.map { it.id }.toHashSet()
        val attached = LinkedHashMap<String, MutableList<StarName>>()
        var unmatched = parsedNames.unmatched
        for ((starId, names) in parsedNames.byStarId) {
            if (starIdSet.contains(starId)) {
                attached[starId] = names.toMutableList()
            } else {
                unmatched += names.size
            }
        }

        val seen = HashSet<String>()
        val unique = parsedStars.rows.filter { seen.add(it.id) }
        entries = unique.sortedBy { it.id }.map { star ->
            star.copy(names = attached[star.id].orEmpty())
        }
        byId = entries.associateBy { it.id }
        byHip = entries
            .mapNotNull { it.hip?.let { h -> h to it } }
            .associateBy({ it.first }, { it.second })
        byName = entries
            .flatMap { star -> star.names.map { it to star } }
            .groupBy({ keyOf(it.first.name) }, { it.second })
        raBuckets = entries.groupBy { sectorOf(it.raDeg) }
        skippedRows = mapOf(
            "stars" to parsedStars.skipped,
            "namesUnmatched" to unmatched,
            "duplicateId" to parsedStars.duplicates,
        )
    }

    /** 已装载星点数（不含坏行与重复主键）。 */
    val size: Int get() = entries.size

    /** 全量星点只读快照；无记录返回不可变空表。 */
    fun all(): List<StarEntry> = entries

    /** 按 Hipparcos 编号反查；未命中返回 null，不抛异常。 */
    fun byHip(hip: Int): StarEntry? = byHip[hip]

    /** 按主键 id 反查；成员表 starId 按此列匹配，未命中返回 null。 */
    fun byId(id: String): StarEntry? = byId[id.trim()]

    /**
     * 按专名反查：名按 trim + 小写归一；同名跨星返回清单，未命中返回空表。
     */
    fun byName(name: String): List<StarEntry> = byName[keyOf(name)].orEmpty()

    /**
     * 就近检索：中心赤经赤纬 + 半径（度）。先取相交赤经扇区（跨 0/360 折返两段）粗筛，
     * 再按球面角距精筛；返回稳定序（赤纬升序、id 升序）。
     *
     * @param radiusDeg 角半径（度）；合法 (0,180]；非法 / 非有限返回空表。
     */
    fun near(raDeg: Double, decDeg: Double, radiusDeg: Double): List<StarEntry> {
        if (!raDeg.isFinite() || !decDeg.isFinite() || !radiusDeg.isFinite()) return emptyList()
        if (decDeg < -90.0 || decDeg > 90.0 || radiusDeg <= 0.0 || radiusDeg > 180.0) return emptyList()
        val centerRa = wrapRa(raDeg)
        val sectors = sectorsOver(centerRa, radiusDeg)
        val candidate = sectors.flatMap { raBuckets[it].orEmpty() }
        return candidate
            .filter { angularDistanceDeg(centerRa, decDeg, it.raDeg, it.decDeg) <= radiusDeg }
            .sortedWith(compareBy({ it.decDeg }, { it.id }))
    }

    // ── 解析：坏行分流，不抛穿透；列名按表头取，列数不符行进坏行 ──

    /** 星表解析中间结果：有效行 + 坏行数 + 重复主键数。 */
    private data class ParsedStars(
        val rows: List<StarEntry>,
        val skipped: Int,
        val duplicates: Int,
    )

    /** 专名挂载中间结果：starId → 专名清单 + 表内坏行数（挂接对账在构造期完成）。 */
    private data class ParsedNames(
        val byStarId: Map<String, List<StarName>>,
        val unmatched: Int,
    )

    private fun parseStars(text: String?): ParsedStars {
        if (text == null) return ParsedStars(emptyList(), 0, 0)
        val table = CsvTable.parse(text)
        var skipped = 0
        var duplicates = 0
        val out = mutableListOf<StarEntry>()
        val seenIds = HashSet<String>()
        for (row in table.rows) {
            val id = row["id"]
            val ra = row["raDeg"]?.trim()?.toDoubleOrNull()
            val dec = row["decDeg"]?.trim()?.toDoubleOrNull()
            val mag = row["magVt"]?.trim()?.toDoubleOrNull()
            if (id == null || ra == null || dec == null || mag == null ||
                !ra.isFinite() || !dec.isFinite() || !mag.isFinite() ||
                dec < -90.0 || dec > 90.0
            ) {
                skipped++; continue
            }
            if (!seenIds.add(id)) {
                duplicates++; continue
            }
            out += StarEntry(
                id = id,
                hip = row["hip"]?.trim()?.toIntOrNull(),
                raDeg = wrapRa(ra),
                decDeg = dec.coerceIn(-90.0, 90.0),
                magnitude = mag,
                bayer = row["bayer"]?.takeIf { it.isNotEmpty() },
                flamsteed = row["flamsteed"]?.takeIf { it.isNotEmpty() },
                hd = row["hd"]?.takeIf { it.isNotEmpty() },
                colorBv = row["colorBv"]?.trim()?.toDoubleOrNull(),
                spectralType = row["spectralType"]?.takeIf { it.isNotEmpty() },
                distanceLy = row["distanceLy"]?.trim()?.toDoubleOrNull(),
                constellation = row["constellation"]?.takeIf { it.isNotEmpty() },
                names = emptyList(), // 专名构造期回挂，见 init
            )
        }
        return ParsedStars(out, skipped + table.malformed.size, duplicates)
    }

    private fun parseNames(text: String?): ParsedNames {
        if (text == null) return ParsedNames(emptyMap(), 0)
        val table = CsvTable.parse(text)
        var skipped = 0
        val out = LinkedHashMap<String, MutableList<StarName>>()
        for (row in table.rows) {
            val starId = row["starId"]
            val name = row["name"]?.takeIf { it.isNotBlank() }
            if (starId == null || name == null) {
                skipped++; continue
            }
            val entry = StarName(
                name = name,
                lang = row["lang"]?.takeIf { it.isNotEmpty() },
                isPrimary = row["isPrimary"].toFlagOrNull(),
            )
            out.getOrPut(starId) { mutableListOf() } += entry
        }
        return ParsedNames(out, skipped + table.malformed.size)
    }

    // ── 几何小工具：角度归一 / 扇区落桶 / 球面角距 ──

    /** 赤经折回 [0,360)；非有限值原样返回交上层闸门。 */
    private fun wrapRa(raDeg: Double): Double {
        if (!raDeg.isFinite()) return raDeg
        val wrapped = raDeg % 360.0
        return if (wrapped < 0.0) wrapped + 360.0 else wrapped
    }

    /** 赤经扇区号：[0,360) 等分 [raSectors] 扇；360.0 钳回末扇。 */
    private fun sectorOf(raDeg: Double): Int =
        (wrapRa(raDeg) / 360.0 * raSectors).toInt().coerceIn(0, raSectors - 1)

    /** 窗口覆盖的赤经扇区序列；跨 0/360 返回两段连续编号，不依赖哈希序。 */
    private fun sectorsOver(centerRa: Double, radiusDeg: Double): List<Int> {
        if (radiusDeg >= 180.0) return (0 until raSectors).toList()
        val sLo = sectorOf(centerRa - radiusDeg)
        val sHi = sectorOf(centerRa + radiusDeg)
        val noWrap = centerRa - radiusDeg >= 0.0 && centerRa + radiusDeg < 360.0
        return if (noWrap && sLo <= sHi) (sLo..sHi).toList()
        else (sLo until raSectors).toList() + (0..sHi).toList()
    }

    /** 球面角距（度）：余弦定理；近邻点坐标钳回 [-1,1] 防 acos 出域。 */
    private fun angularDistanceDeg(ra1: Double, dec1: Double, ra2: Double, dec2: Double): Double {
        val phi1 = Math.toRadians(dec1)
        val phi2 = Math.toRadians(dec2)
        val dRa = Math.toRadians(wrapRa(ra2) - wrapRa(ra1))
        val cosD = (sin(phi1) * sin(phi2) + cos(phi1) * cos(phi2) * cos(dRa)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosD))
    }

    /** 专名归一键：trim + 小写；空名不进索引。 */
    private fun keyOf(name: String): String = name.trim().lowercase()

    /** 链路 / 主名标记：`1` → true，`0` → false，其余落 null。 */
    private fun String?.toFlagOrNull(): Boolean? = when (this?.trim()) {
        "1" -> true
        "0" -> false
        else -> null
    }

    companion object {
        /** 注册表工厂：两表契约均登记才开出目录；供给未注入时句柄仍在、文本落空降级态。 */
        fun fromRegistry(): StarCatalog {
            val stars = DataAssetRegistry.open(DataDomain.ASTRO, "astro/stars.csv")
            val names = DataAssetRegistry.open(DataDomain.ASTRO, "astro/star_names.csv")
            return StarCatalog(AstroTextSource { path ->
                when (path) {
                    "astro/stars.csv" -> stars?.text
                    "astro/star_names.csv" -> names?.text
                    else -> null
                }
            })
        }

        /** 文本装配口径：null 文本按缺件处理；测试 / 生产互换实现不改解析件。 */
        fun fromText(starsText: String?, namesText: String?): StarCatalog =
            StarCatalog(AstroTextSource { path ->
                when (path) {
                    "astro/stars.csv" -> starsText
                    "astro/star_names.csv" -> namesText
                    else -> null
                }
            })

        /** 空供给口径：两表均缺件，查询全部落空集合，不崩（装配缺失占位）。 */
        fun empty(): StarCatalog = StarCatalog(AstroTextSource { null })
    }
}
