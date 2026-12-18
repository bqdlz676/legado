package io.legado.app.ui.map

/**
 * 舆图入口解析（契约 211 / 原文-10 §二 六入口 + 二附）。
 *
 * 〔为什么单独一层〕六个主入口 + 两个附入口的差别只在三个标量：哪个区（中国 / 世界）、
 * 哪个视图（2D / 沙盘 / 地球 / 星空）、带不带专题意图（马克思 / 党史 / 战役 / 人物行迹 / 本书地理）。
 * 把这三个标量的解析写成纯函数，入口接线就只剩「读 extras → resolve → 灌进壳」三步，
 * 不会出现六处入口各写一遍 if，也不会出现某个入口忘了处理非法值把壳开成白屏。
 *
 * 〔兜底为什么这么定〕非法 / 缺省的视图不猜单一默认，而是按「分区 + 专题意图」回落：
 * 世界→地球仪（任何网络状态都能程序化成图）、中国→沙盘（18 朝代滑条与疆域 morph 只在沙盘成立）、
 * 党史→穿越（长征预载的是推演壳）。三条落地路径都自带兜底数据，不会开成白屏。
 * 缺省区是中国：六个入口里四个半都落在中国（发现页地图、党史、中国战役、阅读页中国地名）。
 *
 * 适用条件：只做标量归一，不读 Intent、不碰 Android 类型——入口在 Activity 里把 extras 摊成
 * 字符串与两个经纬度再调这里，单测因此可以不碰 Robolectric。
 */
object MapShellEntry {

    /** 舆图分区：中国（朝代图层 + 沙盘）/ 世界（全球战役 + 地球仪）。 */
    enum class Region(val label: String) {
        CN("中国"),
        WORLD("世界"),
    }

    /** 入口携带的专题意图；[NONE] = 普通进入（不预载专题图层）。 */
    enum class Subject {
        NONE,
        MARX,
        PARTY,
        CAMPAIGN,
        PERSON_TRAIL,
        BOOK_PLACES,
    }

    /**
     * 一次进入舆图的完整意图。
     *
     * @param region 分区（决定默认瓦片 / 地球构图与朝代滑条是否出现）
     * @param view 初始视图（非法值已在 [resolve] 内收口成 [MapMode.GLOBE]）
     * @param subject 专题意图（决定是否预载马克思行迹 / 根据地 / 战役图元）
     * @param lat / lng 定位键；两者必须同时给出才算有效，只给一个视为没给
     * @param bookKey 名著场景书名分量（入口侧携带；缺省 / 非法回落内置 honglou 场景）
     * @param chapter 回跳阅读页章节锚点（纯标量，可空）
     * @param placeId 回跳阅读页地点锚点（纯标量，可空）
     */
    data class Request(
        val region: Region,
        val view: MapMode,
        val subject: Subject,
        val lat: Double? = null,
        val lng: Double? = null,
        val bookKey: String? = null,
        val chapter: String? = null,
        val placeId: String? = null,
    ) {
        /** 是否有可用定位键：经纬度同时存在且在合法范围内。 */
        val hasFocus: Boolean
            get() = lat != null && lng != null &&
                lat in -90.0..90.0 && lng in -180.0..180.0
    }

    /**
     * 「回原文」回跳契约：沙盘地点卡 → 阅读页章节锚点。
     *
     * 纯数据记录，不带 Android / Compose 类型，阅读页消费方在阅读线接入；
     * 本侧只负责把地点主键 / 章节 / 原典引文原样交回宿主，不解析章节落点。
     *
     * @param placeId 地点主键（对应名著场景 DTO 的 placeId）
     * @param sourceChapter 原典回目序号；场景缺出处时为 null
     * @param sourceQuote 原典引文短句；场景缺引文时为 null
     */
    data class SourceReturnRoute(
        val placeId: String,
        val sourceChapter: Int?,
        val sourceQuote: String?,
    )

    /**
     * 解析入口标量。全部参数可空——任何入口只要有一个字段没传，都必须落到一个能成图的默认值，
     * 不许抛、不许返回「待定」。
     *
     * 视图名兼容三套写法：中文本名（中国 / 世界不同，视图用「平面/沙盘/地球/星空/穿越」）、
     * 枚举名（PLANAR/SANDBOX/GLOBE/SKY/CROSSING）、以及 2D/3D 口语写法（2D→平面、3D→沙盘）。
     */
    fun resolve(
        view: String? = null,
        region: String? = null,
        subject: String? = null,
        lat: Double? = null,
        lng: Double? = null,
        bookKey: String? = null,
        chapter: String? = null,
        placeId: String? = null,
    ): Request {
        val resolvedSubject = parseSubject(subject)
        val resolvedRegion = parseRegion(region) ?: defaultRegionFor(resolvedSubject)
        val resolvedView = parseView(view) ?: defaultViewFor(resolvedRegion, resolvedSubject)
        return Request(
            region = resolvedRegion,
            view = resolvedView,
            subject = resolvedSubject,
            lat = lat?.takeIf { it in -90.0..90.0 },
            lng = lng?.takeIf { it in -180.0..180.0 },
            bookKey = sanitizeBookKey(bookKey),
            chapter = sanitizeScalar(chapter),
            placeId = sanitizeScalar(placeId),
        )
    }

    /**
     * 书名分量收口：空白 → null；含目录分隔符或路径穿越段 → null。
     * bookKey 只作内置资产文件名分量（sandbox/<bookKey>.json），不拼目录，
     * 带 `/` 或 `..` 的入口值一律按没给处理，不顺着分量开流。
     */
    private fun sanitizeBookKey(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.contains("/") || text.contains("..")) return null
        return text
    }

    /** 章节 / 地点标量收口：空白 → null，其余原样保留（不做目录或穿越校验，纯锚点串）。 */
    private fun sanitizeScalar(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }

    private fun parseRegion(raw: String?): Region? {
        val text = raw?.trim()?.uppercase()
        return when {
            text.isNullOrEmpty() -> null
            text == "CN" || text == "CHINA" || text.contains("中国") -> Region.CN
            text == "WORLD" || text == "GLOBAL" || text.contains("世界") -> Region.WORLD
            // 无法识别的区名按「没说」处理，交给 [defaultRegionFor] 用专题意图推，不猜成世界。
            else -> null
        }
    }

    private fun parseSubject(raw: String?): Subject = when (raw?.trim()?.uppercase()) {
        "MARX", "马克思" -> Subject.MARX
        "PARTY", "党史", "根据地", "长征" -> Subject.PARTY
        "CAMPAIGN", "战役" -> Subject.CAMPAIGN
        "PERSON", "PERSON_TRAIL", "行迹" -> Subject.PERSON_TRAIL
        "BOOK", "BOOK_PLACES", "本书地理" -> Subject.BOOK_PLACES
        else -> Subject.NONE
    }

    private fun parseView(raw: String?): MapMode? = when (raw?.trim()?.uppercase()) {
        null, "" -> null
        "PLANE", "PLANAR", "2D", "平面", "中国地图", "世界地图" -> MapMode.PLANAR
        "SANDBOX", "3D", "沙盘" -> MapMode.SANDBOX
        "GLOBE", "EARTH", "地球", "地球仪" -> MapMode.GLOBE
        "SKY", "星空", "天球" -> MapMode.SKY
        "CROSSING", "穿越", "推演" -> MapMode.CROSSING
        else -> null
    }

    /** 专题意图自带分区偏好：马克思是全球行迹、党史是中国、战役按书名/战役归属（由入口显式给区）。 */
    private fun defaultRegionFor(subject: Subject): Region = when (subject) {
        Subject.MARX -> Region.WORLD
        Subject.PARTY -> Region.CN
        else -> Region.CN
    }

    /**
     * 视图默认值：中国默认沙盘（朝代图层只有沙盘能吃），世界默认地球仪（世界战役贴球面更好读）。
     * 为什么不是统一默认地球仪：中国模式的 18 朝代滑条与疆域 morph 只在沙盘上成立，
     * 把中国默认开成地球仪会让滑条无处安放，等于把功能砍一半。
     */
    private fun defaultViewFor(region: Region, subject: Subject): MapMode = when {
        subject == Subject.CAMPAIGN && region == Region.WORLD -> MapMode.GLOBE
        subject == Subject.CAMPAIGN && region == Region.CN -> MapMode.SANDBOX
        subject == Subject.PARTY -> MapMode.CROSSING
        region == Region.WORLD -> MapMode.GLOBE
        else -> MapMode.SANDBOX
    }
}
