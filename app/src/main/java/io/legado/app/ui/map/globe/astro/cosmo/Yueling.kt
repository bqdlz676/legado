package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 月令全谱表（纯 JVM 内核，12 行）。
 *
 * 出处：切片-27 T4（443–449 行，字段 / 出处 / 单测锚点 / 未验证项）；
 * 逐行回源《礼记·月令》十二月段（`app/src/main/assets/books/礼记.txt:875`/899/919/945/969/993/
 * 1013/1031/1063/1093/1121/1149），旁证《周礼·春官·大宗伯》祀典段（`app/src/main/assets/books/周礼.txt:331`）。
 * 口径：`documentaryXiu` 逐字照录文献宿，不换算、不改正（冲突 4 第 1 条）；`todayXiu` 一期距度插值
 * 精度不足，置 null 标「今测待核」，不编宿名（冲突 4 第 4 条）。一期以《礼记》为准，
 * 《吕览·十二纪》《淮南子·时则训》异文不列（T4 第 5 条）。
 * 适用条件：月令卡正文全谱行；缺字段行不渲染正文行，出处行必填（§4.4 第 6 条空态）。
 */
object Yueling {

    /**
     * 一条月令全谱（T4 第 2 条字段逐字对齐；字段释义见各 KDoc）。
     *
     * @param monthName 月次（孟春…季冬）；
     * @param solarTermStart 当月起首节气；
     * @param documentaryXiu 文献宿（日在某宿 + 昏中 + 旦中，原文逐字）；
     *   唯一例外：孟夏原文（礼记 945）作「日婺女中」，脱了「旦」字，本表按三宿体例补作「旦婺女中」，
     *   因为「日在 / 昏 / 旦」三宿是这一栏的固定体例，脱字会让卡面出现「昏…日…」的错格；其余十一行逐字照录。
     * @param todayXiu 今测宿（可空；一期标待核，不编宿名）；
     * @param emperor 当月帝；@param spirit 当月佐神；
     * @param element 该月段**原文所配**五行（「其日」干支所属，如季夏「其日丙丁」= 火）；
     *   注意它不是当令五行：季夏段原文仍按火写，「土」在紧随其后的「中央土」独立段里。
     * @param dominantElement 当令 / 盛德五行（季夏归土，对应规格 C-08 长夏归土；与 [element] 在季夏一月不同值）；
     * @param ganzhiDayNote 其日天干注记（原文短语）；@param wuxingDay 某日五行短语注记（非命理解读）；
     * @param soundLü 律名；@param number 其数；@param taste 其味；@param odor 其臭；
     * @param sacrifice 其祀与祭先；@param attireColor 服色；@param grain 食谷；
     * @param hou 当月物候（一期仅初候 1 条，次末候二期扩，冲突 10）；
     * @param edict 行令（**照抄**本月段原文片段，如「盛德在木，迎春于东郊」，跨句拼接时不添字；
     *   《礼记》原文此段是「天子是月行事」而非「令」，字段名沿用契约，语义以此为准）；@param sourceRef 卷次 + 库内行号锚点。
     */
    data class Yueling(
        val monthName: String,
        val solarTermStart: String,
        val documentaryXiu: String,
        val todayXiu: String?,
        val emperor: String,
        val spirit: String,
        val element: String,
        val dominantElement: String,
        val ganzhiDayNote: String,
        val wuxingDay: String,
        val soundLü: String,
        val number: String,
        val taste: String,
        val odor: String,
        val sacrifice: String,
        val attireColor: String,
        val grain: String,
        val hou: List<String>,
        val edict: String,
        val sourceRef: String,
        /** 当月禁令（逐字取《礼记·月令》当月最典型一条；行号见 [PROHIBITION_SOURCE]）。 */
        val prohibition: String = "",
        /** 当月之德：取《尚书·洪范》五行德性（曲直 / 炎上 / 稼穑 / 从革 / 润下），与 [Wuxing.ROWS] 同源。 */
        val virtue: String = "",
    )

    /**
     * 禁令出处行号（礼记.txt，1 基）：每条禁令逐字取自该月段内的这一行。
     * 为什么单列一张表：禁令短句在古文里跨月重复（「毋或失时」出现在仲春与仲秋），
     * 只靠字符串搜会命中错月；行号是唯一能回源且不歧义的锚。
     */
    val PROHIBITION_SOURCE: Map<String, Int> = mapOf(
        "孟春" to 893, "仲春" to 909, "季春" to 931,
        "孟夏" to 955, "仲夏" to 989, "季夏" to 1003,
        "孟秋" to 1023, "仲秋" to 1041, "季秋" to 1069,
        "孟冬" to 1105, "仲冬" to 1127, "季冬" to 1129,
    )

    /** 月令全谱 12 行（孟春 → 季冬；中央土段见《礼记》1009 行，为土德单独柱，不并入十二月行）。 */
    val YUELING_TABLE: List<Yueling> = listOf(
        Yueling(
            monthName = "孟春",
            solarTermStart = "立春",
            documentaryXiu = "日在营室，昏参中，旦尾中",
            todayXiu = null,
            emperor = "大皞",
            spirit = "句芒",
            element = "木",
            dominantElement = "木",
            ganzhiDayNote = "其日甲乙",
            wuxingDay = "甲乙属木",
            soundLü = "大蔟",
            number = "八",
            taste = "酸",
            odor = "膻",
            sacrifice = "户，祭先脾",
            attireColor = "青衣，服仓玉",
            grain = "麦与羊",
            hou = listOf("东风解冻"),
            prohibition = "禁止伐木",
            virtue = "曲直",
            edict = "盛德在木，迎春于东郊",
            sourceRef = "《礼记·月令·孟春》app/src/main/assets/books/礼记.txt:875",
        ),
        Yueling(
            monthName = "仲春",
            solarTermStart = "惊蛰",
            documentaryXiu = "日在奎，昏弧中，旦建星中",
            todayXiu = null,
            emperor = "大皞",
            spirit = "句芒",
            element = "木",
            dominantElement = "木",
            ganzhiDayNote = "其日甲乙",
            wuxingDay = "甲乙属木",
            soundLü = "夹钟",
            number = "八",
            taste = "酸",
            odor = "膻",
            sacrifice = "户，祭先脾",
            attireColor = "青衣，服仓玉",
            grain = "麦与羊",
            hou = listOf("桃始华"),
            prohibition = "毋作大事，以妨农之事",
            virtue = "曲直",
            edict = "日夜分，雷乃发声",
            sourceRef = "《礼记·月令·仲春》app/src/main/assets/books/礼记.txt:899",
        ),
        Yueling(
            monthName = "季春",
            solarTermStart = "清明",
            documentaryXiu = "日在胃，昏七星中，旦牵牛中",
            todayXiu = null,
            emperor = "大皞",
            spirit = "句芒",
            element = "木",
            dominantElement = "木",
            ganzhiDayNote = "其日甲乙",
            wuxingDay = "甲乙属木",
            soundLü = "姑洗",
            number = "八",
            taste = "酸",
            odor = "膻",
            sacrifice = "户，祭先脾",
            attireColor = "青衣，服仓玉",
            grain = "麦与羊",
            hou = listOf("桐始华"),
            prohibition = "命野虞无伐桑柘",
            virtue = "曲直",
            edict = "生气方盛，阳气发泄",
            sourceRef = "《礼记·月令·季春》app/src/main/assets/books/礼记.txt:919",
        ),
        Yueling(
            monthName = "孟夏",
            solarTermStart = "立夏",
            documentaryXiu = "日在毕，昏翼中，旦婺女中",
            todayXiu = null,
            emperor = "炎帝",
            spirit = "祝融",
            element = "火",
            dominantElement = "火",
            ganzhiDayNote = "其日丙丁",
            wuxingDay = "丙丁属火",
            soundLü = "仲吕",
            number = "七",
            taste = "苦",
            odor = "焦",
            sacrifice = "灶，祭先肺",
            attireColor = "朱衣，服赤玉",
            grain = "菽与鸡",
            hou = listOf("蝼蝈鸣"),
            prohibition = "毋起土功",
            virtue = "炎上",
            edict = "盛德在火，迎夏于南郊",
            sourceRef = "《礼记·月令·孟夏》app/src/main/assets/books/礼记.txt:945",
        ),
        Yueling(
            monthName = "仲夏",
            solarTermStart = "芒种",
            documentaryXiu = "日在东井，昏亢中，旦危中",
            todayXiu = null,
            emperor = "炎帝",
            spirit = "祝融",
            element = "火",
            dominantElement = "火",
            ganzhiDayNote = "其日丙丁",
            wuxingDay = "丙丁属火",
            soundLü = "蕤宾",
            number = "七",
            taste = "苦",
            odor = "焦",
            sacrifice = "灶，祭先肺",
            attireColor = "朱衣，服赤玉",
            grain = "菽与鸡",
            hou = listOf("螳螂生"),
            prohibition = "毋用火南方",
            virtue = "炎上",
            edict = "日长至，阴阳争，死生分",
            sourceRef = "《礼记·月令·仲夏》app/src/main/assets/books/礼记.txt:969",
        ),
        Yueling(
            monthName = "季夏",
            solarTermStart = "小暑",
            documentaryXiu = "日在柳，昏火中，旦奎中",
            todayXiu = null,
            emperor = "炎帝",
            spirit = "祝融",
            element = "火",
            dominantElement = "土",
            ganzhiDayNote = "其日丙丁",
            wuxingDay = "丙丁属火",
            soundLü = "林钟",
            number = "七",
            taste = "苦",
            odor = "焦",
            sacrifice = "灶，祭先肺",
            attireColor = "朱衣，服赤玉",
            grain = "菽与鸡",
            hou = listOf("温风始至"),
            prohibition = "毋有斩伐",
            virtue = "稼穑",
            edict = "土润溽暑，大雨时行",
            sourceRef = "《礼记·月令·季夏》app/src/main/assets/books/礼记.txt:993",
        ),
        Yueling(
            monthName = "孟秋",
            solarTermStart = "立秋",
            documentaryXiu = "日在翼，昏建星中，旦毕中",
            todayXiu = null,
            emperor = "少皞",
            spirit = "蓐收",
            element = "金",
            dominantElement = "金",
            ganzhiDayNote = "其日庚辛",
            wuxingDay = "庚辛属金",
            soundLü = "夷则",
            number = "九",
            taste = "辛",
            odor = "腥",
            sacrifice = "门，祭先肝",
            attireColor = "白衣，服白玉",
            grain = "麻与犬",
            hou = listOf("凉风至"),
            prohibition = "禁止奸",
            virtue = "从革",
            edict = "盛德在金，迎秋于西郊",
            sourceRef = "《礼记·月令·孟秋》app/src/main/assets/books/礼记.txt:1013",
        ),
        Yueling(
            monthName = "仲秋",
            solarTermStart = "白露",
            documentaryXiu = "日在角，昏牵牛中，旦觜觿中",
            todayXiu = null,
            emperor = "少皞",
            spirit = "蓐收",
            element = "金",
            dominantElement = "金",
            ganzhiDayNote = "其日庚辛",
            wuxingDay = "庚辛属金",
            soundLü = "南吕",
            number = "九",
            taste = "辛",
            odor = "腥",
            sacrifice = "门，祭先肝",
            attireColor = "白衣，服白玉",
            grain = "麻与犬",
            hou = listOf("鸿鴈来"),
            prohibition = "毋或枉桡",
            virtue = "从革",
            edict = "日夜分，雷始收声",
            sourceRef = "《礼记·月令·仲秋》app/src/main/assets/books/礼记.txt:1031",
        ),
        Yueling(
            monthName = "季秋",
            solarTermStart = "寒露",
            documentaryXiu = "日在房，昏虚中，旦柳中",
            todayXiu = null,
            emperor = "少皞",
            spirit = "蓐收",
            element = "金",
            dominantElement = "金",
            ganzhiDayNote = "其日庚辛",
            wuxingDay = "庚辛属金",
            soundLü = "无射",
            number = "九",
            taste = "辛",
            odor = "腥",
            sacrifice = "门，祭先肝",
            attireColor = "白衣，服白玉",
            grain = "麻与犬",
            hou = listOf("鸿鴈来宾"),
            prohibition = "无有宣出",
            virtue = "从革",
            edict = "霜始降，则百工休",
            sourceRef = "《礼记·月令·季秋》app/src/main/assets/books/礼记.txt:1063",
        ),
        Yueling(
            monthName = "孟冬",
            solarTermStart = "立冬",
            documentaryXiu = "日在尾，昏危中，旦七星中",
            todayXiu = null,
            emperor = "颛顼",
            spirit = "玄冥",
            element = "水",
            dominantElement = "水",
            ganzhiDayNote = "其日壬癸",
            wuxingDay = "壬癸属水",
            soundLü = "应钟",
            number = "六",
            taste = "咸",
            odor = "朽",
            sacrifice = "行，祭先肾",
            attireColor = "黑衣，服玄玉",
            grain = "黍与彘",
            hou = listOf("水始冰"),
            prohibition = "无有不敛",
            virtue = "润下",
            edict = "盛德在水，迎冬于北郊",
            sourceRef = "《礼记·月令·孟冬》app/src/main/assets/books/礼记.txt:1093",
        ),
        Yueling(
            monthName = "仲冬",
            solarTermStart = "大雪",
            documentaryXiu = "日在斗，昏东壁中，轸旦中",
            todayXiu = null,
            emperor = "颛顼",
            spirit = "玄冥",
            element = "水",
            dominantElement = "水",
            ganzhiDayNote = "其日壬癸",
            wuxingDay = "壬癸属水",
            soundLü = "黄钟",
            number = "六",
            taste = "咸",
            odor = "朽",
            sacrifice = "行，祭先肾",
            attireColor = "黑衣，服玄玉",
            grain = "黍与彘",
            hou = listOf("鹖旦不鸣"),
            prohibition = "土事毋作",
            virtue = "润下",
            edict = "日短至，阴阳争，诸生荡",
            sourceRef = "《礼记·月令·仲冬》app/src/main/assets/books/礼记.txt:1121",
        ),
        Yueling(
            monthName = "季冬",
            solarTermStart = "小寒",
            documentaryXiu = "日在婺女，昏娄中，旦氐中",
            todayXiu = null,
            emperor = "颛顼",
            spirit = "玄冥",
            element = "水",
            dominantElement = "水",
            ganzhiDayNote = "其日壬癸",
            wuxingDay = "壬癸属水",
            soundLü = "大吕",
            number = "六",
            taste = "咸",
            odor = "朽",
            sacrifice = "行，祭先肾",
            attireColor = "黑衣，服玄玉",
            grain = "黍与彘",
            hou = listOf("鴈北乡"),
            prohibition = "毋得淫",
            virtue = "润下",
            edict = "日穷于次，岁且更始",
            sourceRef = "《礼记·月令·季冬》app/src/main/assets/books/礼记.txt:1149",
        ),
    )

    /**
     * 按月次取月令条目；月次闭合 12 行，查不到返回 null（空态由 UI 不渲染正文行，§4.4 第 6 条）。
     *
     * 消费方现状：本域主代码无调用点（`grep monthOf(` 于 `astro/` 只命中本行）。保留理由是
     * 「按『孟春 / 仲夏』这类月次名直接取行」的域外调用（月令卡「读原文」跳转、词条分派按名取谱）；
     * 域内的当月取法一律走 [monthOfBranch]（月建唯一映射源）。若确认域外也不用，可与后者合并删一个。
     */
    fun monthOf(monthName: String): Yueling? = YUELING_TABLE.firstOrNull { it.monthName == monthName }

    /**
     * 月建（十二支）→ 月令行。月令表的行序本身就是「寅 = 孟春」起，
     * 所以这张映射是「月建到月令」的唯一源；别处（如 [CosmoState]）不要再各写一份。
     * 查不到返回 null（十二支闭合输入下不会发生，留着仅为不抛）。
     */
    fun monthOfBranch(monthBranch: String): Yueling? {
        val index = BRANCH_ORDER.indexOf(monthBranch)
        return if (index < 0) null else YUELING_TABLE.getOrNull(index)
    }

    /** 月建顺序：寅…丑，与 [YUELING_TABLE] 行序一一对应。 */
    private val BRANCH_ORDER: List<String> =
        listOf("寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥", "子", "丑")

    /** 由起首节气反查月令条目；节气名与 [Jieqi] 表同值，查不到返回 null。 */
    fun bySolarTerm(solarTermStart: String): Yueling? =
        YUELING_TABLE.firstOrNull { it.solarTermStart == solarTermStart }
            // 十二「中气」（雨水 / 春分 / 谷雨 / 小满 / 夏至 / 大暑 / 处暑 / 秋分 / 霜降 / 小雪 / 冬至 / 大寒）
            // 不是任何一行的 solarTermStart。这里第二级查找保证「点中气至少有归属」（落到当月全谱），
            // 而不是返回 null 直接空卡（规格 269 行禁空白态）。
            // 反方考虑过的做法：让中气出独立「节气卡」（λ / 律 / 候）。那属于词条层分派，不该由月令表决定；
            // 本函数只承担「气 → 月」这一件事，出什么卡由调用侧按词条类型分，故此处不改语义。
            ?: Jieqi.JIEQI_TABLE.firstOrNull { it.name == solarTermStart }
                ?.let { monthOfBranch(it.monthBranch) }
}
