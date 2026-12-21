package io.legado.app.core.chronicle

/**
 * 国学层「神仙体系」46 条种子索引与消歧裁决内核（纯 JVM 纯数据 + 纯函数查询）。
 *
 * 数据唯一映射源：`docs/落文-规格切片/切片-27-国学宇宙观层.md` §8.4（A 27 / B 12 /
 * C 4 / D 3）。本件只出常量表、查询结论与消歧枚举；不读文件、不联网、不读时钟、
 * 不引平台包、不引日期库。wire 类别名未过闸门 G3 拍板前，一律写占位 [WIRE_CATEGORY_PENDING]。
 *
 * ## 分组与体系口径（§8.3.1 / §8.4）
 * - A 国家祀典 `state_cult` 27 条，库内可回源；B 上古神话 `myth` 12 条，库内可回源；
 *   C 道教神谱 `taoist` 4 条、D 民间神祇 `folk` 3 条，库内无正文，一期只立骨架、
 *   许可待核（§8.5.3）。
 * - 四体系枚举带显式 wire 小写值，裸枚举不直接落库；体系是首要分组维度，不用自由字符串。
 *
 * ## 消歧口径（§8.6.1）
 * 同名异轨条目分立、不合并：后土（五神·中央土正）≠ 社神（平九州土地）；
 * 土地（民间）≠ 社神；东君（楚辞日神）与国家祀典日神互参挂边不合并；
 * 祀典门神与民间神荼 / 郁垒分立。诸说并存写入 [DeityEntry.variantNote]，只列异说不写取舍。
 *
 * ## 边界口径
 * 空名、纯标点、超长名（> [MAX_NAME_LEN] 字）、单字（沿冲突 8 单字不命中口径）、
 * 非法分组字母一律落 sealed 结论并带回理由；禁 null 兜底、禁就近猜测、禁静默择一。
 * 输出清单恒按声明序（id 升序），不依赖哈希遍历序；同输入同输出。
 */
interface DeitySeedContract {

    /** 四体系：wire 值钉死小写四值（§8.3.1），裸枚举不得直接落库。 */
    enum class DeitySystem(val wire: String, val label: String) {
        STATE_CULT("state_cult", "国家祀典"),
        MYTH("myth", "上古神话"),
        TAOIST("taoist", "道教神谱"),
        FOLK("folk", "民间神祇"),
    }

    /** 一期四分组：A 祀典 / B 神话 / C 道教骨架 / D 民间骨架。 */
    enum class DeityGroup(val code: String, val size: Int) {
        A("A", 27),
        B("B", 12),
        C("C", 4),
        D("D", 3),
    }

    /** 许可台账标记：公有领域 / 待核 / 禁入。禁入为预留台账态，一期 46 条内不使用。 */
    enum class LicenseMark(val label: String) {
        PUBLIC_DOMAIN("公有领域"),
        TO_VERIFY("待核"),
        BANNED("禁入"),
    }

    /**
     * 单条种子记录。
     *
     * @param id 稳定条目键，与将来 `OpenArtifact.artifactId` 同值（§8.2.2）。
     * @param name 正名（原名数据允许保留）。
     * @param aliases 别名 / 异写表，可空；只收有据可查者，不据后世文献补注（§8.6.3）。
     * @param duty 职司键（kebab 短键，不写中文展示句）。
     * @param system 所属体系键。
     * @param group 一期分组。
     * @param license 许可台账标记。
     * @param parentId 从属神祇条目 id（如句芒 → 大皞），可空。
     * @param sourceAnchor 库内回源锚点 `文件:行号`；外部公版条目留空（§8.3.4）。
     * @param variantNote 诸说并存注记，只列异说不仲裁（§8.6.2）。
     * @param disambiguation 同名消歧注记。
     * @param wuxing 五行键（木 / 火 / 土 / 金 / 水），无归属置空。
     * @param direction 方位键（东 / 南 / 中 / 西 / 北），无归属置空。
     * @param yueLingMonth 月令月次键，无归属置空。
     * @param relatedIds 同列 / 配祀 / 从属条目 id 挂边。
     * @param wireCategory wire 类别占位名，闸门 G3 拍板回填前恒为 [WIRE_CATEGORY_PENDING]。
     */
    data class DeityEntry(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val duty: String,
        val system: DeitySystem,
        val group: DeityGroup,
        val license: LicenseMark,
        val parentId: String? = null,
        val sourceAnchor: String? = null,
        val variantNote: String? = null,
        val disambiguation: String? = null,
        val wuxing: String? = null,
        val direction: String? = null,
        val yueLingMonth: String? = null,
        val relatedIds: List<String> = emptyList(),
        val wireCategory: String = WIRE_CATEGORY_PENDING,
    )

    /** 名称 / 别名查询结论：唯一命中 / 同名歧义 / 未命中，互斥，禁 null 兜底。 */
    sealed interface DeityLookupResult {
        /** 唯一命中。 */
        data class Hit(val entry: DeityEntry) : DeityLookupResult

        /** 同名多神或别名冲突：带体系括注的候选列表，不直跳单一义项（§9.3.3）。 */
        data class Ambiguous(val candidates: List<DeityEntry>, val reason: String) : DeityLookupResult

        /** 未命中：空名 / 纯标点 / 超长 / 单字 / 查无此神，带回理由键。 */
        data class Miss(val reason: String) : DeityLookupResult
    }

    /** 分组查询结论：解得 / 分组字母非法。 */
    sealed interface GroupQueryResult {
        data class Resolved(val group: DeityGroup, val entries: List<DeityEntry>) : GroupQueryResult
        data class UnknownGroup(val code: String) : GroupQueryResult
    }

    /**
     * 完整性自检结论：缺职司 / 缺许可标记 / 同名同组重复逐条点名；不静默填空串。
     * @param missingDuty 缺职司的条目 id 清单。
     * @param missingLicense 缺许可标记的条目 id 清单。
     * @param duplicateNameGroup 同名同组重复条目（名称 · 分组）清单。
     */
    data class IntegrityReport(
        val total: Int,
        val missingDuty: List<String>,
        val missingLicense: List<String>,
        val duplicateNameGroup: List<String>,
        val clean: Boolean,
    )

    /** 闸门 G3 未拍板前的 wire 类别占位名（§〇.3 / §十二.14）。 */
    companion object {
        const val WIRE_CATEGORY_PENDING: String = "PENDING_G3"

        /** 超长名阈值：派单边界口径 >64 字判未命中；兜底取值，无规格数值可引。 */
        const val MAX_NAME_LEN: Int = 64
    }

    /** 纯函数门面：种子表、查询、消歧与完整性自检收口于此。 */
    object Contract {

        /** 一期 46 条种子，声明序即稳定输出序（id 升序）。 */
        val SEEDS: List<DeityEntry> = buildList {
            // ── A 国家祀典 · 27 条（库内可回源，公有领域） ──
            add(DeityEntry("deity-01", "昊天上帝", emptyList(), "supreme.deity",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/周礼.txt:331"))
            add(DeityEntry("deity-02", "日神", emptyList(), "sun.ritual",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:2672",
                relatedIds = listOf("deity-03")))
            add(DeityEntry("deity-03", "月神", emptyList(), "moon.ritual",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:2672",
                relatedIds = listOf("deity-02")))
            add(DeityEntry("deity-04", "司中", emptyList(), "si.zhong",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/周礼.txt:331",
                relatedIds = listOf("deity-05")))
            add(DeityEntry("deity-05", "司命", emptyList(), "si.ming",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:2680",
                relatedIds = listOf("deity-04")))
            add(DeityEntry("deity-06", "风师", listOf("飌师"), "wind.master",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/周礼.txt:331",
                relatedIds = listOf("deity-07")))
            add(DeityEntry("deity-07", "雨师", listOf("屏翳"), "rain.master",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:36",
                variantNote = "诸说并存：云师 / 雨师 / 风师",
                relatedIds = listOf("deity-06")))
            add(DeityEntry("deity-08", "社神", listOf("后土", "句龙"), "earth.altar",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:2684",
                disambiguation = "与 deity-25 五神·后土同名异轨：平九州土地之神，非中央土正",
                relatedIds = listOf("deity-09")))
            add(DeityEntry("deity-09", "稷神", listOf("后稷", "弃"), "grain.deity",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/诗经.txt:1642",
                relatedIds = listOf("deity-08")))
            add(DeityEntry("deity-10", "五岳", listOf("岱", "华", "衡", "恒", "岳"), "five.peaks",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/尔雅.txt:956"))
            add(DeityEntry("deity-11", "四渎", listOf("江", "河", "淮", "济"), "four.rivers",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/尔雅.txt:999"))
            add(DeityEntry("deity-12", "山林川谷丘陵之神", emptyList(), "mountain.forest.stream",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:2672"))
            add(DeityEntry("deity-13", "户神", emptyList(), "door.household",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:875"))
            add(DeityEntry("deity-14", "灶神", emptyList(), "stove",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:945"))
            add(DeityEntry("deity-15", "门神", emptyList(), "door.ritual",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1013",
                disambiguation = "祀典五祀门神，与 deity-46 民间神荼 / 郁垒分立"))
            add(DeityEntry("deity-16", "行神", emptyList(), "road.ritual",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1093"))
            add(DeityEntry("deity-17", "中霤神", listOf("中溜"), "central.household",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1009"))
            add(DeityEntry("deity-18", "五帝·大皞", listOf("太皞"), "emperor.wood",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:875",
                wuxing = "木", direction = "东", yueLingMonth = "孟春",
                relatedIds = listOf("deity-23")))
            add(DeityEntry("deity-19", "五帝·炎帝", emptyList(), "emperor.fire",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:945",
                wuxing = "火", direction = "南", yueLingMonth = "孟夏",
                relatedIds = listOf("deity-24")))
            add(DeityEntry("deity-20", "五帝·黄帝", emptyList(), "emperor.earth",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1009",
                wuxing = "土", direction = "中", yueLingMonth = "中央土",
                relatedIds = listOf("deity-25")))
            add(DeityEntry("deity-21", "五帝·少皞", listOf("少昊"), "emperor.metal",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1013",
                wuxing = "金", direction = "西", yueLingMonth = "孟秋",
                relatedIds = listOf("deity-26")))
            add(DeityEntry("deity-22", "五帝·颛顼", emptyList(), "emperor.water",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/礼记.txt:1093",
                wuxing = "水", direction = "北", yueLingMonth = "孟冬",
                relatedIds = listOf("deity-27")))
            add(DeityEntry("deity-23", "五神·句芒", emptyList(), "minister.wood",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/春秋左传.txt:3439",
                parentId = "deity-18", wuxing = "木", direction = "东", yueLingMonth = "孟春"))
            add(DeityEntry("deity-24", "五神·祝融", emptyList(), "minister.fire",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/春秋左传.txt:3439",
                parentId = "deity-19", wuxing = "火", direction = "南", yueLingMonth = "孟夏"))
            add(DeityEntry("deity-25", "五神·后土", listOf("后土"), "minister.earth",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/春秋左传.txt:3439",
                parentId = "deity-20", wuxing = "土", direction = "中", yueLingMonth = "中央土",
                disambiguation = "与 deity-08 社神同名异轨：中央土正，从属黄帝"))
            add(DeityEntry("deity-26", "五神·蓐收", emptyList(), "minister.metal",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/春秋左传.txt:3439",
                parentId = "deity-21", wuxing = "金", direction = "西", yueLingMonth = "孟秋"))
            add(DeityEntry("deity-27", "五神·玄冥", emptyList(), "minister.water",
                DeitySystem.STATE_CULT, DeityGroup.A, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/春秋左传.txt:3439",
                parentId = "deity-22", wuxing = "水", direction = "北", yueLingMonth = "孟冬"))
            // ── B 上古神话 · 12 条（楚辞九歌系统，库内可回源） ──
            add(DeityEntry("deity-28", "东皇太一", emptyList(), "god.taiyi",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:49"))
            add(DeityEntry("deity-29", "云中君", listOf("丰隆"), "cloud.deity",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:50",
                variantNote = "诸说并存：云神 / 雷神"))
            add(DeityEntry("deity-30", "湘君", emptyList(), "xiang.male",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:51",
                variantNote = "诸说并存：水神说 / 舜妃娥皇说",
                relatedIds = listOf("deity-31")))
            add(DeityEntry("deity-31", "湘夫人", emptyList(), "xiang.female",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:52",
                variantNote = "诸说并存：水神说 / 女英说",
                relatedIds = listOf("deity-30")))
            add(DeityEntry("deity-32", "大司命", emptyList(), "fate.life",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:53",
                relatedIds = listOf("deity-33")))
            add(DeityEntry("deity-33", "少司命", emptyList(), "fate.child",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:54",
                relatedIds = listOf("deity-32")))
            add(DeityEntry("deity-34", "东君", emptyList(), "sun.chuci",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:55",
                disambiguation = "楚辞日神，与 deity-02 祀典日神互参不合并",
                relatedIds = listOf("deity-02")))
            add(DeityEntry("deity-35", "河伯", emptyList(), "river.bo",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:56"))
            add(DeityEntry("deity-36", "山鬼", emptyList(), "mountain.spirit",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:57"))
            add(DeityEntry("deity-37", "宓妃", emptyList(), "luo.goddess",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:36"))
            add(DeityEntry("deity-38", "羲和", emptyList(), "sun.charioteer",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:36",
                parentId = "deity-02"))
            add(DeityEntry("deity-39", "望舒", emptyList(), "moon.charioteer",
                DeitySystem.MYTH, DeityGroup.B, LicenseMark.PUBLIC_DOMAIN,
                sourceAnchor = "app/src/main/assets/books/楚辞补注.txt:36",
                parentId = "deity-03"))
            // ── C 道教神谱 · 4 条（库内无正文，骨架，许可待核） ──
            add(DeityEntry("deity-40", "天官", emptyList(), "official.heaven",
                DeitySystem.TAOIST, DeityGroup.C, LicenseMark.TO_VERIFY,
                sourceAnchor = null, relatedIds = listOf("deity-41", "deity-42")))
            add(DeityEntry("deity-41", "地官", emptyList(), "official.earth",
                DeitySystem.TAOIST, DeityGroup.C, LicenseMark.TO_VERIFY,
                sourceAnchor = null, relatedIds = listOf("deity-40", "deity-42")))
            add(DeityEntry("deity-42", "水官", emptyList(), "official.water",
                DeitySystem.TAOIST, DeityGroup.C, LicenseMark.TO_VERIFY,
                sourceAnchor = null, relatedIds = listOf("deity-40", "deity-41")))
            add(DeityEntry("deity-43", "北斗星君", listOf("七星"), "dipper.star.god",
                DeitySystem.TAOIST, DeityGroup.C, LicenseMark.TO_VERIFY,
                sourceAnchor = null,
                disambiguation = "神格化条目，与 astronomy 表天文星名不混（§8.2.4）"))
            // ── D 民间神祇 · 3 条（库内无正文，谨慎骨架，许可待核） ──
            add(DeityEntry("deity-44", "城隍", emptyList(), "city.guardian",
                DeitySystem.FOLK, DeityGroup.D, LicenseMark.TO_VERIFY, sourceAnchor = null))
            add(DeityEntry("deity-45", "土地", emptyList(), "village.guardian",
                DeitySystem.FOLK, DeityGroup.D, LicenseMark.TO_VERIFY, sourceAnchor = null,
                disambiguation = "民间地方小神，与 deity-08 国家祀典社神同名异轨，分立消歧"))
            add(DeityEntry("deity-46", "神荼", listOf("郁垒"), "door.folk",
                DeitySystem.FOLK, DeityGroup.D, LicenseMark.TO_VERIFY, sourceAnchor = null,
                disambiguation = "民间门神，旧说出处《山海经》库内无正文；与 deity-15 祀典门神分立"))
        }

        /** 全量种子，恒按声明序返回。 */
        fun all(): List<DeityEntry> = SEEDS.toList()

        /** 按体系取全部条目，声明序。 */
        fun bySystem(system: DeitySystem): List<DeityEntry> =
            SEEDS.filter { it.system == system }

        /** 按分组字母取清单；字母非法落 [GroupQueryResult.UnknownGroup]。 */
        fun byGroup(code: String): GroupQueryResult {
            val group = DeityGroup.entries.firstOrNull { it.code == code }
                ?: return GroupQueryResult.UnknownGroup(code)
            return GroupQueryResult.Resolved(group, SEEDS.filter { it.group == group })
        }

        /**
         * 按正名或别名查询。命中规则：正名 / 别名精确相等；多候选落 [DeityLookupResult.Ambiguous]。
         * 边界：空名、纯标点、超长、单字、查无此神落 [DeityLookupResult.Miss]，理由键回传。
         */
        fun lookup(name: String): DeityLookupResult {
            val token = name.trim()
            if (token.isEmpty()) return DeityLookupResult.Miss("empty")
            if (isPunctuationOnly(token)) return DeityLookupResult.Miss("punctuation")
            if (token.length > MAX_NAME_LEN) return DeityLookupResult.Miss("too_long")
            if (token.length == 1) return DeityLookupResult.Miss("single_char")
            val candidates = SEEDS.filter { entry ->
                entry.name == token || entry.aliases.any { alias -> alias == token }
            }
            return when {
                candidates.isEmpty() -> DeityLookupResult.Miss("not_found")
                candidates.size == 1 -> DeityLookupResult.Hit(candidates.first())
                else -> DeityLookupResult.Ambiguous(candidates, "same_name_multi_deity")
            }
        }

        /**
         * 完整性自检：缺职司 / 缺许可标记 / 同名同组重复逐条点名；clean 为真当且仅当三表皆空。
         * 降级条目只进结论清单，不在种子表内静默填空串。
         */
        fun integrityReport(): IntegrityReport {
            val missingDuty = SEEDS.filter { it.duty.isBlank() }.map { it.id }
            // license 为非空 LicenseMark（必传），无缺许可标记条目；报告字段与 clean 判定口径保留，
            // 待闸门 G3 拍板许可是否可缺后，再决定是否整体移除该自检项。
            val missingLicense = emptyList<String>()
            val duplicateNameGroup = SEEDS
                .groupBy { it.group.code to it.name }
                .filter { it.value.size > 1 }
                .map { (key, entries) -> "${key.second}·${key.first}·${entries.joinToString("/") { e -> e.id }}" }
            return IntegrityReport(
                total = SEEDS.size,
                missingDuty = missingDuty,
                missingLicense = missingLicense,
                duplicateNameGroup = duplicateNameGroup,
                clean = missingDuty.isEmpty() && missingLicense.isEmpty() && duplicateNameGroup.isEmpty(),
            )
        }

        /** 纯标点判定：去空白后每字符都落在标点表内（中英标点）。 */
        private fun isPunctuationOnly(token: String): Boolean {
            val body = token.filterNot { it.isWhitespace() }
            if (body.isEmpty()) return true
            return body.all { it in PUNCTUATION }
        }

        /** 判定用标点表：ASCII 标点 + 常见中文标点；不含任何汉字。 */
        private val PUNCTUATION: Set<Char> = setOf(
            ' ', '　', '、', '，', '。', '：', '；', '？', '！', '“', '”', '‘', '’',
            '（', '）', '《', '》', '—', '…', '·', '・',
            '.', ',', ':', ';', '?', '!', '(', ')', '[', ']', '{', '}', '/', '-', '_',
        )
    }
}

/**
 * 神仙种子索引门面（归功能侧）：规则收口在 [DeitySeedContract.Contract]，
 * 本对象只做门面转发，全限定嵌套类型不绕行。
 */
object DeitySeedIndex : DeitySeedContract {

    /** 全量种子门面。 */
    fun all(): List<DeitySeedContract.DeityEntry> = DeitySeedContract.Contract.all()

    /** 按体系查询门面。 */
    fun bySystem(system: DeitySeedContract.DeitySystem): List<DeitySeedContract.DeityEntry> =
        DeitySeedContract.Contract.bySystem(system)

    /** 按分组查询门面。 */
    fun byGroup(code: String): DeitySeedContract.GroupQueryResult =
        DeitySeedContract.Contract.byGroup(code)

    /** 名称 / 别名消歧查询门面。 */
    fun lookup(name: String): DeitySeedContract.DeityLookupResult =
        DeitySeedContract.Contract.lookup(name)

    /** 完整性自检门面。 */
    fun integrityReport(): DeitySeedContract.IntegrityReport =
        DeitySeedContract.Contract.integrityReport()
}
