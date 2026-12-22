package io.legado.app.help.license

/**
 * KNOW-LICENSE-01 · 逐表数据许可台账（纯 JVM，不引 Android / Compose）。
 *
 * 规格 §6.1 KNOW-LICENSE-01：逐表标许可（zh_ci 自有公版合成；星表 CC BY-SA 署名可点；
 * 地图 PD / 公版学术用途）；署名页链接可点（LocalUriHandler 落点由宿主 UI 装配）；
 * 许可不明条目不可上线。
 *
 * 与既有 [io.legado.app.help.credits.DataCredits] 的分工：
 * - DataCredits 收口人物 / 地名 / 高程 / 古籍 / 字典五域既有出处行（其既有守卫测试冻结五域规模）；
 * - 本台账补星表 / 地图 / 注音语料三域的许可登记与可点链接契约，两侧在出处页并列展示。
 */

/** 台账域：星表 / 历史地图 / 注音语料自有合成表。 */
enum class LicenseDomain(val wire: String, val displayName: String) {
    ASTRO("astro", "星表 · BSC5 / HYG"),
    MAP("map", "历史地图 · PD"),
    ZH_CI("zh_ci", "注音语料 · 自有公版合成");
}

/**
 * 单条许可登记。
 *
 * @param table       数据表 / 资产组名
 * @param sourceName  来源名（数据库 / 典籍 / 机构）
 * @param licenseId   许可标识：CC_BY_SA_40 / PD / OWN_PUBLIC_DOMAIN；空串 = 许可不明
 * @param licenseName 许可展示名
 * @param licenseUrl  署名 / 许可页链接；无可点外链（自有 / 公版）为 null
 * @param assetPath   本地资产锚点路径
 * @param offlineOk   是否可随包离线缓存
 * @param note        补充注记
 */
data class LicenseEntry(
    val domain: LicenseDomain,
    val table: String,
    val sourceName: String,
    val licenseId: String,
    val licenseName: String,
    val licenseUrl: String?,
    val assetPath: String,
    val offlineOk: Boolean,
    val note: String,
)

/** 可点署名链接描述符；宿主经 LocalUriHandler 打开 [url]。 */
data class AttributionLink(val url: String, val label: String)

object CreditsLedger {

    /** CC BY-SA 4.0 许可标识与官方页。 */
    const val LICENSE_CC_BY_SA_40: String = "CC_BY_SA_40"
    const val URL_CC_BY_SA_40: String = "https://creativecommons.org/licenses/by-sa/4.0/"

    /** 公有领域标识。 */
    const val LICENSE_PD: String = "PD"

    /** 自有数据 · 公版来源合成（无第三方署名义务）。 */
    const val LICENSE_OWN_PUBLIC: String = "OWN_PUBLIC_DOMAIN"

    /** 三域逐表许可登记；顺序即出处页展示序。 */
    val entries: List<LicenseEntry> = listOf(
        LicenseEntry(
            domain = LicenseDomain.ASTRO,
            table = "astro/star_catalog",
            sourceName = "BSC5（Yale Bright Star Catalogue, 5th Revised）/ HYG v44 汇编星表",
            licenseId = LICENSE_CC_BY_SA_40,
            licenseName = "Creative Commons BY-SA 4.0 署名-相同方式共享",
            licenseUrl = URL_CC_BY_SA_40,
            assetPath = "app/src/main/assets/astro/SOURCES.md",
            offlineOk = true,
            note = "亮星层公版研究数据；衍生星图同许可共享，署名链接可点。Tycho-2 NC 层不进包。",
        ),
        LicenseEntry(
            domain = LicenseDomain.MAP,
            table = "map/historical_atlas",
            sourceName = "谭其骧《中国历史地图集》/ CHGIS 历史地理考证层",
            licenseId = LICENSE_PD,
            licenseName = "公有领域 · 公版学术用途",
            licenseUrl = null,
            assetPath = "assets/place_entity.txt；assets/place_name.txt",
            offlineOk = true,
            note = "考证坐标按 Tier2 标注出处，不称作遗址实测；Tier3 文献推定只画色块。",
        ),
        LicenseEntry(
            domain = LicenseDomain.ZH_CI,
            table = "dict/zh_ci",
            sourceName = "注音 / 语料自有公版合成表（zh_ci / ci_pinyin）",
            licenseId = LICENSE_OWN_PUBLIC,
            licenseName = "自有数据 · 公版来源合成",
            licenseUrl = null,
            assetPath = "assets/zh_ci.bin；assets/ci_pinyin.bin",
            offlineOk = true,
            note = "由公版字书与规则读音合成，无第三方署名义务；缺音字保留原字不猜读。",
        ),
    )

    /** 取域条目；未登记返 null。 */
    fun entryFor(domain: LicenseDomain): LicenseEntry? =
        entries.firstOrNull { it.domain == domain }

    /**
     * 可点署名链接：有外链返 [AttributionLink]；自有 / 公版无外链返 null，
     * 宿主不挂点击热区，只展示静态许可名。
     */
    fun linkFor(entry: LicenseEntry): AttributionLink? =
        entry.licenseUrl?.takeIf { it.isNotBlank() }
            ?.let { AttributionLink(it, entry.licenseName) }

    /**
     * 上线门禁：许可标识为空（许可不明）的条目不可上线。
     * 与 SourceLicense 既有口径一致：未核实留 null、不进离线缓存。
     */
    fun canPublish(entry: LicenseEntry): Boolean = entry.licenseId.isNotBlank()
}
