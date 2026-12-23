package io.legado.app.core.data

/**
 * 数据资产总账与 core 装载契约（纯 JVM，零平台依赖，不读盘、不联网、不取时钟随机）。
 *
 * 为什么需要它：core 近四十件新内核全部靠上层注入候选数据，此前没有任何一件真正核对过
 * assets 侧是否有对应表、字段是否齐。本件把「每个数据域有哪些资产、什么格式、必填 /
 * 可选字段、缺了落到什么降级态、哪个 core 件在消费」一次性钉死，并出一道准入闸：
 * 域被消费前必须先过本注册表判定，判定不过不进装配。
 *
 * 职责边界：本件只出契约声明与校验结论，不实现文件读取（读盘归接线层 / Provider）；
 * 不内置任何星表、地名、人名条目；不引用 Android / ui 包，可被纯 JVM 测试直接装配。
 *
 * 口径回源：盘点脚本 `data_scripts/inventory-data-assets.py` 扫出的真实文件与表头；
 * 消费件字段回源 `core/globe/`、`core/bubble/ContextAnchorResolver.kt`、
 * `core/anomaly/AnomalySourceIndex.kt`、`core/sky/StarCatalogIndex.kt`。
 */

/**
 * 数据域：与 assets 盘点域一一对应；[wire] 为对外稳定文案，[consumer] 标注接线去向。
 * 顺序即接线参考顺序（基础域先接，派生域后接）。
 */
enum class DataDomain(val wire: String, val consumer: String) {
    /** 疆域势力面 + 地名同名异地消歧。 */
    GEO("地理", "core/globe 疆域势力层；core/bubble/ContextAnchorResolver 地名消歧"),

    /** 人名同名区分 + 人物卡生卒 / 著作。 */
    PERSON("人物", "core/bubble 人名同名区分；人物卡生卒 / 著作接线"),

    /** 单字槽字义 / 拼音 / 字形。 */
    DICT("词典", "core/dict 字义 / 拼音 / 字形；单字槽"),

    /** 典故整词锁定。 */
    ALLUSION("典故", "core/bubble 典故整词锁定；core/anomaly 异象词表"),

    /** 星表索引与星官归属。 */
    ASTRO("天文", "core/sky 星表索引；二十八宿 / 星官归属"),

    /** 天象异象出处史源索引（外部补源表，与内置 REGISTRY 兜底并存）。 */
    ANOMALY("异象", "core/anomaly/AnomalySourceIndex 史源索引；异象出处双向检索"),

    /** 年代锚换算。 */
    ERA("纪年", "core/chronicle 纪年换算；ContextAnchorResolver 年代锚"),

    /** 干支日 / 年柱 / 节气 / 朔望 / 术数五表查询。 */
    CALENDAR("历法", "core/data/parse CalendarTables；干支日 / 年柱 / 节气 / 朔望 / 术数查询"),

    /** 古今度量衡条目与基准单位换算。 */
    MEASURE("度量衡", "core/data/parse MeasureCurrencyTables；古今度量衡换算"),

    /** 历代钱币条目与文 / 贯 / 铢进位。 */
    CURRENCY("货币", "core/data/parse MeasureCurrencyTables；历代钱币条目与文 / 贯 / 铢进位"),

    /** 星官目录与星官-成员归属。 */
    ASTERISM("星官", "core/data/parse AsterismCatalog；星官目录与成员归属"),

    /** 古地名经纬度与就近检索。 */
    ANCIENT_COORD("古地名坐标", "core/data/parse AncientCoords；古地名经纬度与就近检索"),

    /** 排版引擎正文。 */
    BOOK("书籍", "排版引擎正文；章节文本注入"),

    /** 封面 / 背景 / 角标资源。 */
    ICON("图标", "封面 / 背景 / 角标资源"),

    /** 正文 / 等宽 / 数字字体子集。 */
    FONT("字体", "正文 / 等宽 / 数字字体子集"),

    /** 阅读器自身规则脚本，不属业务数据域。 */
    INFRA("基础设施", "阅读器自身规则脚本；不属业务数据域"),
}

object DataAssetRegistry {

    /** 契约版本：探测件带回的资产版本须 ≥ 此版本；分段数字比较，缺段补 0。 */
    const val CONTRACT_VERSION: String = "1.0"

    /** 全量资产契约声明：顺序即接线参考顺序（基础域先接，派生域后接）。 */
    val contracts: List<AssetContract> = listOf(
        // ---- 地理：疆域势力面 + 地名同名异地消歧 ----
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "place.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("地名", "释义", "今地"),
            optionalFields = emptyList(),
            fallback = "地名释义降级为仅词面展示，不挂今地参考层。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "place_entity.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("实体id", "类型", "正名", "经度", "纬度", "起年", "止年", "朝代", "source"),
            optionalFields = listOf("tier", "说明", "别名", "geometry", "上级", "seat", "confidence"),
            fallback = "无坐标实体不进疆域层，仅作文字条目；年代区间缺失者不参与年代硬排斥。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "place_name.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("名称", "实体id", "起年", "止年", "朝代", "类型", "source"),
            optionalFields = listOf("上级", "confidence"),
            fallback = "别名 / 改名快照缺失时，消歧只认正名，别名命中不加分。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "place_geo.json",
            format = AssetFormat.JSON,
            requiredFields = listOf("lat", "lng", "modern"),
            optionalFields = listOf("zoom"),
            fallback = "缺坐标条目在地图上不打点，仅出文字释义。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "map/powers_poly.js",
            format = AssetFormat.JS_BUNDLE,
            requiredFields = listOf("name", "era", "poly"),
            optionalFields = listOf("color"),
            fallback = "势力多边形缺失时疆域层不描边，退回点层标注。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "map/routes/routes.json",
            format = AssetFormat.JSON,
            requiredFields = listOf("id", "名称", "年代", "路径"),
            optionalFields = emptyList(),
            fallback = "行军路线缺失时地图不绘路线折线，不影响疆域底图。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "map/campaigns/*.json",
            format = AssetFormat.JSON,
            requiredFields = listOf("id", "名称", "年代", "点位"),
            optionalFields = listOf("兵力", "主帅", "结果"),
            fallback = "战役条目缺失时战役标记层留空，不弹空白卡片。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.GEO,
            assetName = "map/geojson/<era>.geojson",
            format = AssetFormat.JSON,
            requiredFields = listOf("features", "geometry"),
            optionalFields = listOf("properties.era", "properties.name"),
            fallback = "断代疆域面未进 assets 时，疆域层退回 powers_poly 平面多边形，不报错。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 人物：同名区分 + 人物卡生卒 / 著作 ----
        AssetContract(
            domain = DataDomain.PERSON,
            assetName = "person_core.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("id", "canonical", "dynasty", "identity", "source"),
            optionalFields = listOf("birth", "death", "feat", "state", "confidence", "proofread", "zi", "hao", "fief"),
            fallback = "生卒缺失时人物卡不挂生卒年区间；字 / 号 / 封地缺项不影响身份条展示。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.PERSON,
            assetName = "person.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("姓名", "生年", "卒年", "朝代"),
            optionalFields = listOf("字号", "身份"),
            fallback = "生卒空缺者不参与年代相合打分，仅按词面基线核对身份。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.PERSON,
            assetName = "person_alias.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("canonical", "alias"),
            optionalFields = listOf("source"),
            fallback = "别名组缺失时不做异写归并，词面不等正名即不命中。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.PERSON,
            assetName = "person_confidence.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("person_ref", "name", "confidence", "source_ref"),
            optionalFields = listOf("reason"),
            fallback = "置信度缺失时人物条不标高 / 中 / 低，按待校处理。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.PERSON,
            assetName = "person_dup_groups.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("group_id", "name", "member_count", "member_refs"),
            optionalFields = listOf("key_conflict", "dynasty_set", "birth_set", "death_set", "identity_set", "resolution_note"),
            fallback = "同名归并组缺失时同名人物只出单候选，不做跨键合并。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 词典：单字槽字义 / 拼音 / 字形 ----
        AssetContract(
            domain = DataDomain.DICT,
            assetName = "char_dict.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("字", "释义", "来源"),
            optionalFields = listOf("拼音", "部首", "笔画", "置信度"),
            fallback = "缺释义字落单字槽空白态，不造义项；拼音缺项不注音。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.DICT,
            assetName = "char_pinyin.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("字", "拼音"),
            optionalFields = emptyList(),
            fallback = "拼音表缺失时正文不标音，字义层不受影响。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.DICT,
            assetName = "char_usage.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("字", "用例"),
            optionalFields = listOf("出处"),
            fallback = "用例缺失时只出义项，不补书证。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 典故：整词锁定 ----
        AssetContract(
            domain = DataDomain.ALLUSION,
            assetName = "allusion.txt",
            format = AssetFormat.TSV,
            requiredFields = listOf("词目", "释义", "出处"),
            optionalFields = listOf("拼音"),
            fallback = "典故未命中时整词放行拆字，交单字槽承接；不弹空白典故卡。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 天文：星表索引与星官归属 ----
        AssetContract(
            domain = DataDomain.ASTRO,
            assetName = "astro/stars.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("id", "raDeg", "decDeg", "magVt"),
            optionalFields = listOf("tychoId", "bayer", "flamsteed", "hip", "hd", "colorBv", "spectralType", "distanceLy", "constellation"),
            fallback = "坐标 / 星等非法行进 invalidStars 剔除；色指数缺失不着色温。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.ASTRO,
            assetName = "astro/star_names.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("starId", "name", "lang", "source"),
            optionalFields = listOf("isPrimary"),
            fallback = "星名缺失时星点只出编号，不挂中文名 / 专名。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.ASTRO,
            assetName = "astro/asterisms.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("code", "name", "source"),
            optionalFields = listOf("parentGroup"),
            fallback = "星官表缺失时二十八宿 / 三垣归属层不分组，星点按坐标直出。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.ASTRO,
            assetName = "astro/asterism_members.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("asterismId", "starId"),
            optionalFields = listOf("role"),
            fallback = "成员关联缺失时星官不标星成员，仅保留星官名层。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 异象：天象异象史源表（外部补源，C-20 与内置 REGISTRY 兜底并存）----
        AssetContract(
            domain = DataDomain.ANOMALY,
            assetName = "anomaly/sources.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("anomalyId", "bookName", "sectionName", "lineNo", "quote", "sourceResolved"),
            optionalFields = listOf("fallbackReason"),
            fallback = "史源表未随包注入时 AnomalySourceIndex 空转，只出内置兜底 / 待补条目；不弹空白史源卡、不造出处锚点。",
            minVersion = CONTRACT_VERSION,
            minRows = 34,
        ),
        // ---- 纪年：年代锚换算 ----
        AssetContract(
            domain = DataDomain.ERA,
            assetName = "era.json",
            format = AssetFormat.JSON,
            requiredFields = listOf("n", "d", "a", "b"),
            optionalFields = emptyList(),
            fallback = "年号条目缺失时纪年换算回退为书本标注朝代，锚年置空不硬推。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 历法：干支日 / 年柱 / 节气 / 朔望 / 术数 ----
        AssetContract(
            domain = DataDomain.CALENDAR,
            assetName = "calendar/ganzhi_days.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("date", "ganzhi_day", "weekday", "julian_day"),
            optionalFields = emptyList(),
            fallback = "干支日表缺失时日干支查询返回 null，不按干支周期硬推；星期与儒略日不回填。",
            minVersion = CONTRACT_VERSION,
            minRows = 73414,
        ),
        AssetContract(
            domain = DataDomain.CALENDAR,
            assetName = "calendar/ganzhi_years.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("year", "ganzhi_year", "zodiac"),
            optionalFields = listOf("era_ref"),
            fallback = "年柱表缺失时年干支 / 生肖查询返回 null，不按元年推算。",
            minVersion = CONTRACT_VERSION,
            minRows = 2941,
        ),
        AssetContract(
            domain = DataDomain.CALENDAR,
            assetName = "calendar/solar_terms.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("year", "term", "datetime_local", "lon_sun"),
            optionalFields = emptyList(),
            fallback = "节气表缺失时节气定位返回空表，不按黄经均分硬排时刻。",
            minVersion = CONTRACT_VERSION,
            minRows = 4824,
        ),
        AssetContract(
            domain = DataDomain.CALENDAR,
            assetName = "calendar/new_moons.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("datetime_local", "lunation_index", "synodic_month_len"),
            optionalFields = emptyList(),
            fallback = "朔望表缺失时近朔查询返回 null，不按朔望月周期外推。",
            minVersion = CONTRACT_VERSION,
            minRows = 2487,
        ),
        AssetContract(
            domain = DataDomain.CALENDAR,
            assetName = "calendar/shushu_tables.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("kind", "key", "value", "note"),
            optionalFields = emptyList(),
            fallback = "术数表缺失时干支纳音 / 五行 / 建除等查表返回 null，不现编释义。",
            minVersion = CONTRACT_VERSION,
            minRows = 130,
        ),
        // ---- 度量衡：古今单位基准值换算 ----
        AssetContract(
            domain = DataDomain.MEASURE,
            assetName = "entity/measure.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("name", "kind", "dynasty", "value_in_base", "base_unit"),
            optionalFields = listOf("note", "confidence"),
            fallback = "度量衡表缺失时单位换算返回 null；跨基准量纲（如长度对面积）不硬折算。",
            minVersion = CONTRACT_VERSION,
            minRows = 270,
        ),
        // ---- 货币：历代钱币条目与进位 ----
        AssetContract(
            domain = DataDomain.CURRENCY,
            assetName = "entity/currency.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("name", "dynasty", "start_year", "end_year", "material", "unit"),
            optionalFields = listOf("ratio_note", "confidence"),
            fallback = "钱币条目缺失时朝代钱名查询返回空表；贯 / 文、两 / 铢进位常量不受表缺失影响。",
            minVersion = CONTRACT_VERSION,
            minRows = 170,
        ),
        // ---- 星官：目录与成员归属 ----
        AssetContract(
            domain = DataDomain.ASTERISM,
            assetName = "astro/asterisms.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("code", "name", "parentGroup", "source"),
            optionalFields = emptyList(),
            fallback = "星官目录缺失时成员层不分组，星点按坐标直出。",
            minVersion = CONTRACT_VERSION,
            minRows = 232,
        ),
        AssetContract(
            domain = DataDomain.ASTERISM,
            assetName = "astro/asterism_members.csv",
            format = AssetFormat.CSV,
            requiredFields = listOf("asterismId", "starId"),
            optionalFields = listOf("memberIndex", "linkToNext", "source", "confidence"),
            fallback = "成员关联缺失时星官不标成员星，仅保留星官名层。",
            minVersion = CONTRACT_VERSION,
            minRows = 768,
        ),
        // ---- 古地名坐标：经纬度与就近检索 ----
        AssetContract(
            domain = DataDomain.ANCIENT_COORD,
            assetName = "map/ancient/ancient_coords.tsv",
            format = AssetFormat.TSV,
            requiredFields = listOf("name", "kind", "lon", "lat"),
            optionalFields = listOf("method", "anchor", "confidence"),
            fallback = "古地名坐标缺失时地名不打点，仅出文字条目；越界 / 非数值坐标行进坏行清单，不参与就近检索。",
            minVersion = CONTRACT_VERSION,
            minRows = 10515,
        ),
        // ---- 书籍：排版引擎正文 ----
        AssetContract(
            domain = DataDomain.BOOK,
            assetName = "books/*.txt",
            format = AssetFormat.TEXT,
            requiredFields = listOf("正文"),
            optionalFields = listOf("书名", "作者", "朝代"),
            fallback = "正文为空走空书态；书目元信息缺失时书架条只显文件名。",
            minVersion = CONTRACT_VERSION,
        ),
        // ---- 图标 / 字体：呈现资源 ----
        AssetContract(
            domain = DataDomain.ICON,
            assetName = "bg/*.jpg",
            format = AssetFormat.IMAGE,
            requiredFields = emptyList(),
            optionalFields = emptyList(),
            fallback = "背景图缺失时回落默认纯色底，不崩封面槽。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.FONT,
            assetName = "fonts/*.otf",
            format = AssetFormat.FONT,
            requiredFields = listOf("字体族", "字重"),
            optionalFields = listOf("coverage", "子集清单"),
            fallback = "字体子集缺失时回落系统衬线，不阻塞正文排版。",
            minVersion = CONTRACT_VERSION,
        ),
        AssetContract(
            domain = DataDomain.INFRA,
            assetName = "defaultData/*.json",
            format = AssetFormat.JSON,
            requiredFields = emptyList(),
            optionalFields = emptyList(),
            fallback = "规则 / 配置缺失时回落内置默认值，不阻塞阅读主路径。",
            minVersion = CONTRACT_VERSION,
        ),
    )

    /** 域名归一化：wire 文案 / 枚举名双向可查；查不到返回 null（不抛异常）。 */
    fun knownDomain(domainRaw: String): DataDomain? {
        val raw = domainRaw.trim()
        return DataDomain.entries.firstOrNull { it.wire == raw || it.name == raw }
    }

    /** 按域 + 资产名取契约；未登记资产返回 null，由准入闸落 UnknownAsset。 */
    fun contractOf(domain: DataDomain, assetName: String): AssetContract? =
        contracts.firstOrNull { it.domain == domain && it.assetName == assetName }

    /** 资产内容供给接缝：接线层在装配期注入；core 内核不直接读盘 / 不联网。 */
    private var source: AssetSource? = null

    /** 注入资产内容供给；测试装配 Fake 供给，生产装配平台 Provider。 */
    fun attachSource(provider: AssetSource) {
        source = provider
    }

    /**
     * 工厂入口：按域 + 资产名取读取句柄；契约未登记返回 null。
     * 为什么走句柄而不是直接返文本：契约（必填列 / 格式 / 行下限）随句柄一并带出，
     * 解析器侧不必回查注册表；供给未注入时句柄仍在，[AssetReader.text] 落 null 降级态。
     * 谁调用：core/data/parse 各表的 `fromRegistry` 工厂；单测据此自证接线。
     */
    fun open(domain: DataDomain, assetName: String): AssetReader? {
        val contract = contractOf(domain, assetName) ?: return null
        val provider = source ?: EmptyAssetSource
        return AssetReader(contract, provider)
    }

    /**
     * 单资产准入判定。探测件由接线层读盘后回填；本件不读盘。
     *
     * 判定次序：未知域 → 未登记资产 → 资产缺失 → 版本不符 → 必填字段缺列 → 准入通过；
     * 任一不合规落对应 sealed 分支，禁 `null` 兜底、禁静默放行。
     */
    fun admit(probe: AssetProbe): AdmissionVerdict {
        val domain = knownDomain(probe.domainRaw)
            ?: return AdmissionVerdict.UnknownDomain(probe.domainRaw)
        val contract = contractOf(domain, probe.assetName)
            ?: return AdmissionVerdict.UnknownAsset(probe.assetName)

        if (!probe.present) {
            return AdmissionVerdict.AssetMissing(
                assetName = probe.assetName,
                reason = "资产未随包注入；降级态见契约 fallback",
            )
        }
        if (!versionAtLeast(probe.version, contract.minVersion)) {
            return AdmissionVerdict.VersionMismatch(
                assetName = probe.assetName,
                required = contract.minVersion,
                actual = probe.version,
            )
        }
        val missing = contract.requiredFields - probe.fieldNames.toSet()
        if (missing.isNotEmpty()) {
            return AdmissionVerdict.FieldMissing(assetName = probe.assetName, missing = missing.toList())
        }
        return AdmissionVerdict.Admitted
    }

    /**
     * 整域准入判定：域下一件探测都没有 → [AdmissionVerdict.DomainMissing]；
     * 否则逐件过 [admit]，结论汇总成 [DomainReport]。消费方接线前先读本闸。
     */
    fun admitDomain(domain: DataDomain, probes: List<AssetProbe>): DomainReport {
        val verdicts = if (probes.none { it.present }) {
            listOf(AdmissionVerdict.DomainMissing(domain))
        } else {
            probes.map { admit(it) }
        }
        return DomainReport(domain = domain, verdicts = verdicts)
    }

    /** 版本分段比较：actual ≥ min 才过；非数字段按 0 处理，缺段补 0。 */
    private fun versionAtLeast(actual: String, min: String): Boolean {
        val a = versionSegments(actual)
        val b = versionSegments(min)
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return true
    }

    private fun versionSegments(version: String): List<Int> =
        version.trim().split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
}

/** 一件待准入资产的探测快照（接线层读盘后构造；core 内核不直接构造读盘逻辑）。 */
data class AssetProbe(
    /** 域原文：枚举名或 wire 文案；归一化失败落未知域。 */
    val domainRaw: String,
    /** assets 下相对路径；通配契约以清单展开后的真实资产名回填。 */
    val assetName: String,
    /** 资产是否随包存在；false 落资产缺失降级态。 */
    val present: Boolean,
    /** 实际读到的字段名清单；必填缺列据此判定。 */
    val fieldNames: List<String>,
    /** 资产契约版本；低于契约 minVersion 落版本不符。 */
    val version: String,
)

/** 资产内容供给方：按域 + 资产名取 UTF-8 解码后文本；无内容返回 null，不抛异常穿透。 */
fun interface AssetSource {
    fun load(domain: DataDomain, assetName: String): String?
}

/** 未注入供给时的空实现：句柄可开出，文本落 null，交解析器走降级态。 */
private object EmptyAssetSource : AssetSource {
    override fun load(domain: DataDomain, assetName: String): String? = null
}

/**
 * 一件已过契约登记的资产读取句柄：契约回源注册表，文本由 [AssetSource] 注入。
 * 解析器只认本句柄，不直接碰文件路径；句柄不缓存文本，每次取数回供给方，
 * 便于接线层在测试 / 生产之间互换实现。
 */
class AssetReader internal constructor(
    val contract: AssetContract,
    private val source: AssetSource,
) {
    /** 资产正文（UTF-8 解码后）；未注入 / 缺件返回 null。 */
    val text: String? get() = source.load(contract.domain, contract.assetName)
}

/** 资产格式登记：决定接线层用哪种解析口径；本件不做解析。 */
enum class AssetFormat { TSV, CSV, JSON, TEXT, BIN, JS_BUNDLE, FONT, IMAGE, HTML }

/** 一件资产的契约声明：必填 / 可选字段、缺失降级态、最低契约版本、数据行下限。 */
data class AssetContract(
    val domain: DataDomain,
    val assetName: String,
    val format: AssetFormat,
    val requiredFields: List<String>,
    val optionalFields: List<String>,
    val fallback: String,
    val minVersion: String,
    /** 数据行下限（实测盘点口径，不含表头）；0 表示本表不设行数门禁。 */
    val minRows: Int = 0,
)

/** 整域准入报告：域 + 逐件判定；消费方据此决定是否接线。 */
data class DomainReport(
    val domain: DataDomain,
    val verdicts: List<AdmissionVerdict>,
) {
    /** 域是否整体准入：所有判定均为 [AdmissionVerdict.Admitted] 才放行。 */
    val admitted: Boolean get() = verdicts.all { it is AdmissionVerdict.Admitted }
}

/**
 * 准入结论密封分型：未知域 / 域缺失 / 资产缺失 / 字段缺列 / 版本不符 / 未知资产 / 通过。
 * 失败一律返回值分型，不抛运行时异常、不返 null。
 */
sealed interface AdmissionVerdict {

    /** 准入通过：资产在包、版本相符、必填字段齐。 */
    object Admitted : AdmissionVerdict

    /** 域未登记：探测域名不在 [DataAssetRegistry] 域表内。 */
    data class UnknownDomain(val domainRaw: String) : AdmissionVerdict

    /** 域整体缺失：域下没有一件在场资产。 */
    data class DomainMissing(val domain: DataDomain) : AdmissionVerdict

    /** 单件资产缺失：契约登记了资产但未随包注入。 */
    data class AssetMissing(val assetName: String, val reason: String) : AdmissionVerdict

    /** 必填字段缺列：缺哪些字段逐条列出，回源契约 requiredFields。 */
    data class FieldMissing(val assetName: String, val missing: List<String>) : AdmissionVerdict

    /** 版本不符：实际版本低于契约最低版本。 */
    data class VersionMismatch(val assetName: String, val required: String, val actual: String) : AdmissionVerdict

    /** 资产未登记：该域下没有这条资产契约。 */
    data class UnknownAsset(val assetName: String) : AdmissionVerdict
}
