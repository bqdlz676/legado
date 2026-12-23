package io.legado.app.help.credits

/**
 * 数据来源出处汇总（规格：docs/落文-规格切片/落文-原文-05-缺项清单.md §七「数据来源页」：
 * 每一项数据的出处 —— CBDB / CHGIS / SRTM / ctext / 康熙字典）。
 *
 * 本层为纯 Kotlin 常量，不引 Android；来源名、许可口径、本地资产锚点逐字回源自基线既有
 * 资产与注释（PersonAssets / PlaceTimeDict / TextureKind / AppearanceSeed / DictSource），
 * 不臆造不存在的文件；缺出处的域落 [PENDING_SOURCE] 兜底行，页面不留空白态。
 */

/** 出处域：对齐规格五类（人物 CBDB / 地名 CHGIS / 高程 SRTM / 古籍 ctext / 字典康熙字典）。 */
enum class CreditDomain(val displayName: String) {
    PERSON("人物 · CBDB"),
    PLACE("地名 · CHGIS"),
    ELEVATION("高程 · SRTM"),
    CLASSIC_TEXT("古籍 · ctext"),
    DICT("字典 · 康熙字典");
}

/** 单条出处记录：来源名 + 许可口径 + 本地资产锚点 + 补充注记。 */
data class DataCreditEntry(
    val domain: CreditDomain,
    /** 来源名（数据库 / 典籍 / 机构）。 */
    val sourceName: String,
    /** 许可与使用口径。 */
    val licenseNote: String,
    /** 本地资产锚点路径；未随包内置时记兜底说明。 */
    val assetPath: String,
    /** 补充注记。 */
    val note: String,
)

/** 出处汇总数据源；宿主页面只读本对象装配分组。 */
object DataCredits {

    /** 缺出处域的兜底口径文案；页面不得留空白态。 */
    const val PENDING_SOURCE = "来源待补"

    /** 兜底资产路径占位：该域暂无随包本地资产。 */
    private const val PENDING_ASSET = "（暂无随包资产）"

    /** 五域分组出处，顺序对齐规格列举：人物 / 地名 / 高程 / 古籍 / 字典。 */
    val entries: List<DataCreditEntry> = listOf(
        DataCreditEntry(
            domain = CreditDomain.PERSON,
            sourceName = "Harvard CBDB（中国历代人物传记资料库）",
            licenseNote = "公版学术数据库；兜底行仅作候选索引，无收录号，不伪造 CBDB Person ID",
            assetPath = "assets/person.txt；核心库见 assets/people/",
            note = "L1 手校核心库与 CBDB 兜底全量互校；同名按朝代 / 生卒消歧。",
        ),
        DataCreditEntry(
            domain = CreditDomain.PLACE,
            sourceName = "CHGIS（中国历史地理信息系统）/ 谭其骧《中国历史地图集》",
            licenseNote = "历史地图集考证坐标；Tier2 考证点标注出处，不称作实测点；Tier3 文献推定只画色块。",
            assetPath = "assets/place_entity.txt；assets/place_name.txt",
            note = "实体与名称快照按锚点年代过滤；同名异地按上级政区分开。",
        ),
        DataCreditEntry(
            domain = CreditDomain.ELEVATION,
            sourceName = "SRTM30 全球高程（AWS Terrain Tiles）",
            licenseNote = "高程 PNG 未随包内置；无缓存时由程序化高程（fbm heightmap）逐级兜底，不空白。",
            assetPath = PENDING_ASSET,
            note = "战役注记见 assets/map/campaigns/gaixia.json；真实高程纹理就位后按高程带出等值线。",
        ),
        DataCreditEntry(
            domain = CreditDomain.CLASSIC_TEXT,
            sourceName = "中国哲学书电子化计划（ctext.org）",
            licenseNote = "公版典籍原文；人物传记篇页挂 ctext 对应篇页 URL，可回源核对。",
            assetPath = "assets/books/SOURCES.md",
            note = "内置古籍语料逐部出处与许可登记见 books/SOURCES.md；种子出场记录 URL 见 AppearanceSeed。",
        ),
        DataCreditEntry(
            domain = CreditDomain.DICT,
            sourceName = "《康熙字典》（清·张玉书等纂，公版）",
            licenseNote = "公版字书字头与释文；白话训释为本模块据公版字书义项改写，不冒充古人原文。",
            assetPath = "assets/dict/char_dict_cn.tsv",
            note = "字目另参《说文解字》大徐本；来源标签首段 token 对齐 DictLegacyBridge。",
        ),
    )

    /** 按枚举域取条目；枚举内五域必中，异常回落兜底行。 */
    fun entryFor(domain: CreditDomain): DataCreditEntry =
        entries.firstOrNull { it.domain == domain } ?: pendingForDomain(domain)

    /**
     * 按域 key（稳定枚举名）取条目；未知 key 回落兜底待补行，避免页面空态。
     */
    fun entryForKey(domainKey: String): DataCreditEntry {
        val matched = CreditDomain.values().firstOrNull { it.name == domainKey }
            ?: return pendingForKey(domainKey)
        return entryFor(matched)
    }

    /** 待补兜底行（已知枚举域但条目缺失）：来源 / 资产路径均落兜底口径。 */
    private fun pendingForDomain(domain: CreditDomain): DataCreditEntry =
        DataCreditEntry(
            domain = domain,
            sourceName = PENDING_SOURCE,
            licenseNote = "该域出处口径待补；不臆造来源与收录号。",
            assetPath = PENDING_ASSET,
            note = "待补域占位，保证页面无空白态。",
        )

    /** 未知域 key 兜底：key 原样记入注记，便于后续补录。 */
    private fun pendingForKey(unknownKey: String): DataCreditEntry =
        DataCreditEntry(
            domain = CreditDomain.PERSON,
            sourceName = PENDING_SOURCE,
            licenseNote = "未登记数据域，出处口径待补；不臆造来源与收录号。",
            assetPath = PENDING_ASSET,
            note = "未知域 key：$unknownKey",
        )
}
