package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.SolarTermPhenologyContract.Region
/**
 * 二十四节气七十二候物候与农事对应内核（纯 JVM，功能侧冻结项；不联网、不读外部历书、不读系统时钟）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W84 节气气象（[SolarTermWeatherContract]）：W84 管「公历日期 → 所处节气 → 场景氛围参数」——
 *   五态气象强度、云量、色温偏移、粒子上限、冷暖指数；本层不做日期定位、不产出氛围参数，只回答
 *   「该节气该候候名是什么、物候如何、农事做什么」，以及把正文中出现的物候词反查回节气与候。
 *   两层共用同一套二十四节气位次，但气象基线与物候条目分表维护，改一处不串另一处。
 * - 对 W75 年表（[ChronicleTableContract]）：W75 管历史事件的年号 / 干支 / 史实纪年换算与成表；
 *   本层不做纪年换算、不排年表、不接帝王条目，只按节气位次内置七十二候与农事常量。
 * - 节气卡 UI（候名横幅、物候条目、农事清单、南北偏移标注）与真实历书交节时刻接入另单；
 *   本内核只给不可变条目与 sealed 结论，不持有视图状态、不渲染。
 *
 * ## 口径与边界
 *
 * 七十二候与农事为内置常量（依据见 [Contract.PHENOLOGY] KDoc：《月令七十二候集解》体系），
 * 不引外部历书、不联网。节气未知、候次越界（须 1..3）、描述为空、反查无登记、南北偏移越界，
 * 一律落到 sealed 分支，禁 `null` 兜底、禁静默择一、禁空白态、禁抛运行时异常。
 *
 * 〔南北偏移口径〕物候随纬度南北早晚不同：北方偏晚（同一候物候顺延一候位）、南方偏早（提前一候位）；
 * 偏移只给建议候次，不改写候名与物候条目本体。偏移后候次落在 1..3 之外即显式拒绝，不夹取。
 */
interface SolarTermPhenologyContract {

    /**
     * 地域口径：调用方按作品地理背景注入；本层不读定位、不判经纬度。
     * 〔为什么单列 CENTRAL〕中原基准位不偏移；南北两端各给一候建议偏移，避免把「偏晚 / 偏早」
     * 写成散落魔法数。
     */
    enum class Region {
        /** 中原基准：候次不偏移，物候按标准七十二候位次归属。 */
        CENTRAL,

        /** 北方：物候偏晚，候次顺延一候（同候物候在北方要等到下一候位显现）。 */
        NORTH,

        /** 南方：物候偏早，候次提前一候（同候物候在南方早一候位显现）。 */
        SOUTH,
    }

    /**
     * 单候条目（不可变）：一个节气三候，二十四节气共七十二候。
     *
     * @param term 节气名（如「春分」）；查询与回源以此为键。
     * @param houIndex 候次，闭区间 1..3；1 = 初候，2 = 二候，3 = 三候。
     * @param houName 候名（如「玄鸟至」）；反查以此为主键。
     * @param phenology 代表性物候描述一句中文（该候所见自然征象）。
     * @param farming 该节气主要农事条目一句中文；同一节气三候共用同一条农事口径。
     */
    data class HouEntry(
        val term: String,
        val houIndex: Int,
        val houName: String,
        val phenology: String,
        val farming: String,
    )

    /**
     * 反查候选条目（不可变）：歧义并列时逐条保留，不静默择一。
     *
     * @param term 候选节气名。
     * @param houIndex 候选候次 1..3。
     * @param houName 候选候名。
     */
    data class Match(
        val term: String,
        val houIndex: Int,
        val houName: String,
    )

    /**
     * 四态封闭结论：常态求解 / 南北偏移建议 / 反查歧义并列 / 数据不足，互斥，禁 null 兜底。
     * 分支优先级：数据不足先于歧义，歧义先于偏移，全部确定且基准位才落 [Resolved]。
     */
    sealed interface PhenologyOutcome {

        /**
         * 常态求解成功：节气与候次均登记在表，地域为基准位（或未注入地域）。
         *
         * @param term 节气名。
         * @param hou 候次 1..3。
         * @param phenology 该候代表性物候描述。
         * @param farming 该节气主要农事条目。
         */
        data class Resolved(
            val term: String,
            val hou: Int,
            val phenology: String,
            val farming: String,
        ) : PhenologyOutcome

        /**
         * 南北偏移建议：地域为北方 / 南方，候次按 [offset] 给出建议候位；条目本体未被改写。
         *
         * @param term 节气名。
         * @param hou 原始候次 1..3（调用方注入的基准位次）。
         * @param offset 建议偏移候次：北方 +1（偏晚），南方 -1（偏早）；基准位不进此分支。
         * @param suggestedHou 偏移后建议候位；落 [1, 3] 之内，越界已由闸门拒绝。
         * @param reason 偏移依据一句中文（地域早晚口径），回源用。
         */
        data class Shifted(
            val term: String,
            val hou: Int,
            val offset: Int,
            val suggestedHou: Int,
            val reason: String,
        ) : PhenologyOutcome

        /**
         * 反查歧义：物候描述同时命中多个候名（如「玄鸟」兼及「玄鸟至」「玄鸟归」）；
         * [candidates] 按节气位次与候次确定性排序并列，不静默择一。
         *
         * @param candidates 全部命中候选，排序确定，便于 UI 并列展示。
         * @param reason 歧义来源一句中文（如「候名同根，需上下文消歧」）。
         */
        data class Ambiguous(
            val candidates: List<Match>,
            val reason: String,
        ) : PhenologyOutcome

        /**
         * 数据不足 / 不可受理：节气未知、候次越界、描述为空、反查无登记、偏移越界；
         * [reason] 带回中文理由，不就近截断、不落默认候名。
         */
        data class InsufficientData(val reason: String) : PhenologyOutcome
    }

    /** 判定规则与七十二候口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 每节气候数：七十二候 = 二十四节气 × 三候；候次合法闭区间 [1, 3]。 */
        const val HOU_PER_TERM: Int = 3

        /** 北方偏移候次：偏晚一候，候位次顺延；集中此处，改口径只改这一行。 */
        const val NORTH_OFFSET: Int = 1

        /** 南方偏移候次：偏早一候，候位次前移；集中此处，改口径只改这一行。 */
        const val SOUTH_OFFSET: Int = -1

        /**
         * 内置七十二候与农事表。
         *
         * 依据：《月令七十二候集解》体系通行候名（立春「东风解冻 / 蛰虫始振 / 鱼陟负冰」
         * ……大寒「鸡始乳 / 征鸟厉疾 / 水泽腹坚」），物候描述按候名本义作一句白话释义，
         * 农事条目按黄河流域传统农时常识归纳；本表只服务定性物候与农事对照，不做交节时刻
         * 推算、不引外部历书。真实全量农事历（按稻作 / 旱作 / 茶果分区）另单扩表，
         * 本层不联网、不读外部文件。扩表时条目按 [HouEntry] 结构追加，不改求解函数。
         */
        val PHENOLOGY: List<HouEntry> = listOf(
            // 立春：备耕整地，检修农具，春肥备施，早春菜田管理。
            HouEntry("立春", 1, "东风解冻", "东风送暖，地气始通，冻土表层消融开裂。", "备耕整地，检修农具，春肥备施，早春菜田管理。"),
            HouEntry("立春", 2, "蛰虫始振", "蛰伏越冬的虫类受暖气惊动，渐于土中微动。", "备耕整地，检修农具，春肥备施，早春菜田管理。"),
            HouEntry("立春", 3, "鱼陟负冰", "河冰渐解，鱼儿上游近水面，如背负残冰而行。", "备耕整地，检修农具，春肥备施，早春菜田管理。"),
            // 雨水：清沟排渍，油菜追肥，麦类拔节前管理，果树修剪。
            HouEntry("雨水", 1, "獭祭鱼", "水獭捕鱼陈列岸边，如祭祀般依次排开。", "清沟排渍，油菜追肥，麦类拔节前管理，果树修剪。"),
            HouEntry("雨水", 2, "候雁北", "候雁感知阳气自南归北，北返旧巢。", "清沟排渍，油菜追肥，麦类拔节前管理，果树修剪。"),
            HouEntry("雨水", 3, "草木萌动", "草木随地中阳气上腾，芽苞初绽萌动。", "清沟排渍，油菜追肥，麦类拔节前管理，果树修剪。"),
            // 惊蛰：春耕备播，冬麦返青追肥，防治虫害，果园清园。
            HouEntry("惊蛰", 1, "桃始华", "桃花初绽，花色粉艳，春意上枝。", "春耕备播，冬麦返青追肥，防治虫害，果园清园。"),
            HouEntry("惊蛰", 2, "仓庚鸣", "黄莺（仓庚）感春阳而啼，鸣声婉转。", "春耕备播，冬麦返青追肥，防治虫害，果园清园。"),
            HouEntry("惊蛰", 3, "鹰化为鸠", "鹰感阴退阳生，匿爪藏翼，化而为布谷之鸠。", "春耕备播，冬麦返青追肥，防治虫害，果园清园。"),
            // 春分：春耕播种，麦田间管，蔬菜育苗，植树造林。
            HouEntry("春分", 1, "玄鸟至", "燕子（玄鸟）自南归至，衔泥营巢于檐间。", "春耕播种，麦田间管，蔬菜育苗，植树造林。"),
            HouEntry("春分", 2, "雷乃发声", "阳气振阴，春雷始鸣，声震地底。", "春耕播种，麦田间管，蔬菜育苗，植树造林。"),
            HouEntry("春分", 3, "始电", "雷雨交作，电光始见于云天。", "春耕播种，麦田间管，蔬菜育苗，植树造林。"),
            // 清明：春耕春播，茶园采摘，麦类拔节，清明前后植树。
            HouEntry("清明", 1, "桐始华", "白桐花开，花色淡紫，清芬入风。", "春耕春播，茶园采摘，麦类拔节，清明前后植树。"),
            HouEntry("清明", 2, "田鼠化为鴽", "田鼠避阳匿藏，鴽鸟（鹌鹑类）感阳出而代之。", "春耕春播，茶园采摘，麦类拔节，清明前后植树。"),
            HouEntry("清明", 3, "虹始见", "雨后日光穿云，彩虹始见于天际。", "春耕春播，茶园采摘，麦类拔节，清明前后植树。"),
            // 谷雨：播种移苗，栽瓜点豆，稻田整地，茶园春采。
            HouEntry("谷雨", 1, "萍始生", "水面浮萍随雨水滋生，浮于池泽。", "播种移苗，栽瓜点豆，稻田整地，茶园春采。"),
            HouEntry("谷雨", 2, "鸣鸠拂其羽", "斑鸠振羽啼鸣，催农布谷。", "播种移苗，栽瓜点豆，稻田整地，茶园春采。"),
            HouEntry("谷雨", 3, "戴胜降于桑", "戴胜鸟落于桑树，育雏于葚枝之间。", "播种移苗，栽瓜点豆，稻田整地，茶园春采。"),
            // 立夏：夏收准备，油菜结荚，麦田管理，蔬菜定植。
            HouEntry("立夏", 1, "蝼蝈鸣", "蝼蛄与蛙类感暑而鸣，声起田间。", "夏收准备，油菜结荚，麦田管理，蔬菜定植。"),
            HouEntry("立夏", 2, "蚯蚓出", "蚯蚓感阳气盛而出土，松土翻泥。", "夏收准备，油菜结荚，麦田管理，蔬菜定植。"),
            HouEntry("立夏", 3, "王瓜生", "王瓜（瓜类）藤蔓攀爬，茎叶渐茂。", "夏收准备，油菜结荚，麦田管理，蔬菜定植。"),
            // 小满：麦田灌溉防虫，油菜收获，夏播备耕，蚕事管理。
            HouEntry("小满", 1, "苦菜秀", "苦菜枝叶繁茂，初生可采作蔬。", "麦田灌溉防虫，油菜收获，夏播备耕，蚕事管理。"),
            HouEntry("小满", 2, "靡草死", "细弱草类不胜阳气，枯萎而死。", "麦田灌溉防虫，油菜收获，夏播备耕，蚕事管理。"),
            HouEntry("小满", 3, "麦秋至", "麦子将熟，夏收之期（麦秋）将至。", "麦田灌溉防虫，油菜收获，夏播备耕，蚕事管理。"),
            // 芒种：抢收麦类，抢插稻秧，夏播夏管，防汛排涝。
            HouEntry("芒种", 1, "螳螂生", "螳螂破卵而出，攀枝待蝉。", "抢收麦类，抢插稻秧，夏播夏管，防汛排涝。"),
            HouEntry("芒种", 2, "鵙始鸣", "伯劳（鵙）感阴初起而啼，声裂疏林。", "抢收麦类，抢插稻秧，夏播夏管，防汛排涝。"),
            HouEntry("芒种", 3, "反舌无声", "百舌（反舌鸟）感阴气至，收声不鸣。", "抢收麦类，抢插稻秧，夏播夏管，防汛排涝。"),
            // 夏至：稻田中耕除草，伏耕备肥，蔬菜遮阳，夏播田间管理。
            HouEntry("夏至", 1, "鹿角解", "鹿角感阴气始生而脱落。", "稻田中耕除草，伏耕备肥，蔬菜遮阳，夏播田间管理。"),
            HouEntry("夏至", 2, "蜩始鸣", "蝉（蜩）破土登枝，始鸣于夏木。", "稻田中耕除草，伏耕备肥，蔬菜遮阳，夏播田间管理。"),
            HouEntry("夏至", 3, "半夏生", "半夏药草喜阴而生，生于沼泽田野。", "稻田中耕除草，伏耕备肥，蔬菜遮阳，夏播田间管理。"),
            // 小暑：早稻田间管理，防伏旱灌溉，棉田整枝，夏秋菜播种。
            HouEntry("小暑", 1, "温风至", "热风熏人，风已带暑气，不复清凉。", "早稻田间管理，防伏旱灌溉，棉田整枝，夏秋菜播种。"),
            HouEntry("小暑", 2, "蟋蟀居壁", "蟋蟀离野趋垣，居于墙隙檐下。", "早稻田间管理，防伏旱灌溉，棉田整枝，夏秋菜播种。"),
            HouEntry("小暑", 3, "鹰始挚", "雏鹰感阴始起，习飞搏击于长空。", "早稻田间管理，防伏旱灌溉，棉田整枝，夏秋菜播种。"),
            // 大暑：抗旱保苗，早稻追肥，防洪排涝，双季稻抢收抢种。
            HouEntry("大暑", 1, "腐草为萤", "腐草化萤，萤火点点夜游于草际。", "抗旱保苗，早稻追肥，防洪排涝，双季稻抢收抢种。"),
            HouEntry("大暑", 2, "土润溽暑", "土地湿润闷热，暑气蒸郁难散。", "抗旱保苗，早稻追肥，防洪排涝，双季稻抢收抢种。"),
            HouEntry("大暑", 3, "大雨时行", "雷雨时至，骤雨倾泻，暑热稍解。", "抗旱保苗，早稻追肥，防洪排涝，双季稻抢收抢种。"),
            // 立秋：晚秋作物管理，稻田防虫，棉花整枝，秋菜播种。
            HouEntry("立秋", 1, "凉风至", "西风渐起，凉风送爽，暑气初退。", "晚秋作物管理，稻田防虫，棉花整枝，秋菜播种。"),
            HouEntry("立秋", 2, "白露降", "晨间水汽凝于草叶，白露始降。", "晚秋作物管理，稻田防虫，棉花整枝，秋菜播种。"),
            HouEntry("立秋", 3, "寒蝉鸣", "寒蝉感秋阴而鸣，声凄于柳梢。", "晚秋作物管理，稻田防虫，棉花整枝，秋菜播种。"),
            // 处暑：秋收备耕，中稻收割，秋菜定植，抗旱保墒。
            HouEntry("处暑", 1, "鹰乃祭鸟", "老鹰捕禽陈列，如祭而后食。", "秋收备耕，中稻收割，秋菜定植，抗旱保墒。"),
            HouEntry("处暑", 2, "天地始肃", "天地间杀气渐起，草木由盛转肃。", "秋收备耕，中稻收割，秋菜定植，抗旱保墒。"),
            HouEntry("处暑", 3, "禾乃登", "黍稷稻粱陆续成熟，农人登场收获。", "秋收备耕，中稻收割，秋菜定植，抗旱保墒。"),
            // 白露：秋收田间管理，晚稻追肥，秋菜培土，采棉拾棉。
            HouEntry("白露", 1, "鸿雁来", "鸿雁自北南飞，避寒南下。", "秋收田间管理，晚稻追肥，秋菜培土，采棉拾棉。"),
            HouEntry("白露", 2, "玄鸟归", "燕子（玄鸟）感知秋寒，归巢南去。", "秋收田间管理，晚稻追肥，秋菜培土，采棉拾棉。"),
            HouEntry("白露", 3, "群鸟养羞", "众鸟蓄存食粮，备作冬藏。", "秋收田间管理，晚稻追肥，秋菜培土，采棉拾棉。"),
            // 秋分：抢收抢晒，晚稻田间管理，秋播备耕，果树秋管。
            HouEntry("秋分", 1, "雷始收声", "阳气渐收，雷声匿息，不复震响。", "抢收抢晒，晚稻田间管理，秋播备耕，果树秋管。"),
            HouEntry("秋分", 2, "蛰虫坯户", "蛰虫封塞穴口，坯土筑户以备冬。", "抢收抢晒，晚稻田间管理，秋播备耕，果树秋管。"),
            HouEntry("秋分", 3, "水始涸", "雨水日减，池泽水浅，河道渐涸。", "抢收抢晒，晚稻田间管理，秋播备耕，果树秋管。"),
            // 寒露：秋收扫尾，晚稻收割，秋种秋播，果园采收。
            HouEntry("寒露", 1, "鸿雁来宾", "鸿雁南来栖止，如客居南方。", "秋收扫尾，晚稻收割，秋种秋播，果园采收。"),
            HouEntry("寒露", 2, "雀入大水为蛤", "雀鸟入海化蛤（古说），蚌蛤盛于海滨。", "秋收扫尾，晚稻收割，秋种秋播，果园采收。"),
            HouEntry("寒露", 3, "菊有黄华", "菊花傲霜而开，黄花遍野。", "秋收扫尾，晚稻收割，秋种秋播，果园采收。"),
            // 霜降：收菜贮菜，冬小麦播种，果林修剪，防冻保暖。
            HouEntry("霜降", 1, "豺乃祭兽", "豺兽捕兽陈列，如祭而后食。", "收菜贮菜，冬小麦播种，果林修剪，防冻保暖。"),
            HouEntry("霜降", 2, "草木黄落", "草木叶黄枯槁，飘零辞枝。", "收菜贮菜，冬小麦播种，果林修剪，防冻保暖。"),
            HouEntry("霜降", 3, "蛰虫咸俯", "蛰虫皆垂头藏穴，蛰伏冬眠。", "收菜贮菜，冬小麦播种，果林修剪，防冻保暖。"),
            // 立冬：冬小麦播种，农田冬翻，积肥造肥，蔬菜贮藏。
            HouEntry("立冬", 1, "水始冰", "水感寒始凝，薄冰初结于水面。", "冬小麦播种，农田冬翻，积肥造肥，蔬菜贮藏。"),
            HouEntry("立冬", 2, "地始冻", "土地寒凝，表层渐冻开裂。", "冬小麦播种，农田冬翻，积肥造肥，蔬菜贮藏。"),
            HouEntry("立冬", 3, "雉入大水为蜃", "雉鸟潜入水化为大蛤（古说），蜃蛤见于水滨。", "冬小麦播种，农田冬翻，积肥造肥，蔬菜贮藏。"),
            // 小雪：冬麦田管，兴修水利，积肥造肥，蔬菜防冻贮藏。
            HouEntry("小雪", 1, "虹藏不见", "阳气匿伏，彩虹不现于天。", "冬麦田管，兴修水利，积肥造肥，蔬菜防冻贮藏。"),
            HouEntry("小雪", 2, "天气上升地气下降", "天之气上升，地之气下降，上下不交。", "冬麦田管，兴修水利，积肥造肥，蔬菜防冻贮藏。"),
            HouEntry("小雪", 3, "闭塞而成冬", "天地闭塞，寒气凝定，遂成冬季。", "冬麦田管，兴修水利，积肥造肥，蔬菜防冻贮藏。"),
            // 大雪：冬麦积雪保墒，果园防寒，副业编织，水利冬修。
            HouEntry("大雪", 1, "鹖鴠不鸣", "鹖鴠（寒号鸟）感极寒而噤，不再啼鸣。", "冬麦积雪保墒，果园防寒，副业编织，水利冬修。"),
            HouEntry("大雪", 2, "虎始交", "虎感阳气微萌，始求交配。", "冬麦积雪保墒，果园防寒，副业编织，水利冬修。"),
            HouEntry("大雪", 3, "荔挺出", "荔草（马蔺）感阳气萌生，挺芽出土。", "冬麦积雪保墒，果园防寒，副业编织，水利冬修。"),
            // 冬至：冬小麦镇压保墒，积肥造肥，副业加工，检修农具。
            HouEntry("冬至", 1, "蚯蚓结", "蚯蚓感阴蜷缩，固结于土中。", "冬小麦镇压保墒，积肥造肥，副业加工，检修农具。"),
            HouEntry("冬至", 2, "麋角解", "麋角感阴气而脱落。", "冬小麦镇压保墒，积肥造肥，副业加工，检修农具。"),
            HouEntry("冬至", 3, "水泉动", "地下水泉微温，阳气初动于寒泉之下。", "冬小麦镇压保墒，积肥造肥，副业加工，检修农具。"),
            // 小寒：冬麦防寒，油菜冬管，积肥保温，副业生产。
            HouEntry("小寒", 1, "雁北乡", "大雁感知阳气回萌，北向旧乡。", "冬麦防寒，油菜冬管，积肥保温，副业生产。"),
            HouEntry("小寒", 2, "鹊始巢", "喜鹊筑巢于枝，备孵新雏。", "冬麦防寒，油菜冬管，积肥保温，副业生产。"),
            HouEntry("小寒", 3, "雉始雊", "野鸡感阳而鸣，雉雊于野。", "冬麦防寒，油菜冬管，积肥保温，副业生产。"),
            // 大寒：年终备耕，冬季积肥，农闲整修农具，备接春事。
            HouEntry("大寒", 1, "鸡始乳", "母鸡感阳气回暖，始孵育雏。", "年终备耕，冬季积肥，农闲整修农具，备接春事。"),
            HouEntry("大寒", 2, "征鸟厉疾", "远飞之鸟（鹰隼）凌厉迅疾，搏击于寒空。", "年终备耕，冬季积肥，农闲整修农具，备接春事。"),
            HouEntry("大寒", 3, "水泽腹坚", "水域冰封坚实，厚结至水底。", "年终备耕，冬季积肥，农闲整修农具，备接春事。"),
        )

        /** 二十四节气固定顺序；反查候选排序与节气名校验均按此序，禁散落另一处副本。 */
        val TERM_ORDER: List<String> = PHENOLOGY.map { it.term }.distinct()

        /**
         * 求解入口：节气名 + 候次 + 地域口径 → 四态结论；校验顺序见 [PhenologyOutcome] KDoc。
         * 本函数纯：不读时钟、不读定位、不抛异常、不做网络读取。
         *
         * @param term 节气名（如「春分」）；空白或未登记落数据不足。
         * @param hou 候次，须落 [1, 3]；越界显式拒绝，不夹取。
         * @param region 地域口径；默认 [Region.CENTRAL] 基准位，不偏移。
         */
        fun resolve(term: String, hou: Int, region: Region = Region.CENTRAL): PhenologyOutcome {
            // 闸门①：节气名空白——无键可回源，不出默认候名。
            if (term.isBlank()) {
                return PhenologyOutcome.InsufficientData("节气名空白：无可定位的节气，不臆断归属")
            }
            // 闸门②：节气未登记于二十四节气表；不就近猜近义节气。
            val entry = PHENOLOGY.firstOrNull { it.term == term }
                ?: return PhenologyOutcome.InsufficientData(
                    "节气未知：「$term」未登记于二十四节气表，不臆断归属",
                )
            // 闸门③：候次越界——每节气仅三候，0、4、负数均拒绝，不夹取到首末候。
            if (hou !in 1..HOU_PER_TERM) {
                return PhenologyOutcome.InsufficientData(
                    "候次越界：${term} 候次须落 1..$HOU_PER_TERM，实得 $hou",
                )
            }
            val matched = PHENOLOGY.firstOrNull { it.term == term && it.houIndex == hou }
                ?: return PhenologyOutcome.InsufficientData(
                    "候次 $hou 在「$term」条目中缺失，表内不成三候",
                )

            // 闸门④：地域偏移；基准位直落常态，南北两端按常量给建议候位。
            val offset = when (region) {
                Region.CENTRAL -> 0
                Region.NORTH -> NORTH_OFFSET
                Region.SOUTH -> SOUTH_OFFSET
            }
            if (offset == 0) {
                return PhenologyOutcome.Resolved(
                    term = matched.term,
                    hou = matched.houIndex,
                    phenology = matched.phenology,
                    farming = matched.farming,
                )
            }
            val suggestedHou = matched.houIndex + offset
            if (suggestedHou !in 1..HOU_PER_TERM) {
                return PhenologyOutcome.InsufficientData(
                    "偏移越界：${term} 第 $hou 候经${regionLabel(region)}偏移 $offset 候" +
                        "落得 $suggestedHou，超出 1..$HOU_PER_TERM，不夹取",
                )
            }
            val reason = when (region) {
                Region.NORTH -> "北方物候偏晚：第 ${matched.houIndex} 候顺延一候，建议候位 $suggestedHou"
                Region.SOUTH -> "南方物候偏早：第 ${matched.houIndex} 候提前一候，建议候位 $suggestedHou"
                Region.CENTRAL -> "基准位不偏移"
            }
            return PhenologyOutcome.Shifted(
                term = matched.term,
                hou = matched.houIndex,
                offset = offset,
                suggestedHou = suggestedHou,
                reason = reason,
            )
        }

        /**
         * 反查入口：正文中的物候描述 → 命中候的节气与候；唯一命中落常态，多命中并列歧义，
         * 无登记落数据不足。本函数纯：不做模糊分词、不联网，只做候名包含匹配。
         *
         * 匹配口径：先取候名全等；再取「查询包含候名」（正文摘出整段候名）；
         * 最后取「候名包含查询」（只摘出候名中的词根，如「玄鸟」）。同一条目在多档命中只记一次。
         *
         * @param description 正文物候描述；空白落数据不足。
         */
        fun reverseLookup(description: String): PhenologyOutcome {
            // 闸门①：描述为空——无词可匹配，不出空白候选。
            if (description.isBlank()) {
                return PhenologyOutcome.InsufficientData("物候描述为空：无可反查的候名词根")
            }
            val exact = PHENOLOGY.filter { it.houName == description }
            val queryContains = PHENOLOGY.filter { description.contains(it.houName) }
            val nameContains = PHENOLOGY.filter { it.houName.contains(description) }
            val hits = (exact + queryContains + nameContains).distinctBy {
                it.term to it.houIndex
            }.sortedWith(compareBy({ TERM_ORDER.indexOf(it.term) }, { it.houIndex }))

            if (hits.isEmpty()) {
                return PhenologyOutcome.InsufficientData(
                    "未在七十二候中登记：「$description」不对应任何候名，不臆断归属",
                )
            }
            if (hits.size > 1) {
                val candidates = hits.map { Match(it.term, it.houIndex, it.houName) }
                return PhenologyOutcome.Ambiguous(
                    candidates = candidates,
                    reason = "描述同时命中多个候名（同根词跨节气复用），需上下文消歧，不静默择一",
                )
            }
            val hit = hits.first()
            return PhenologyOutcome.Resolved(
                term = hit.term,
                hou = hit.houIndex,
                phenology = hit.phenology,
                farming = hit.farming,
            )
        }

        /** 地域可读名：偏移理由与回源文案用，不另建散落中文常量。 */
        private fun regionLabel(region: Region): String = when (region) {
            Region.CENTRAL -> "中原基准"
            Region.NORTH -> "北方（偏晚）"
            Region.SOUTH -> "南方（偏早）"
        }
    }
}

/**
 * 物候农事纯函数门面（归功能侧）：规则收口在 [SolarTermPhenologyContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [SolarTermPhenologyContract.PhenologyOutcome]，不裸写嵌套类型。
 */
object SolarTermPhenologyAdvisor : SolarTermPhenologyContract {

    /** 求解门面：委托 [SolarTermPhenologyContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        term: String,
        hou: Int,
        region: SolarTermPhenologyContract.Region = SolarTermPhenologyContract.Region.CENTRAL,
    ): SolarTermPhenologyContract.PhenologyOutcome =
        SolarTermPhenologyContract.Contract.resolve(term, hou, region)

    /** 反查门面：委托 [SolarTermPhenologyContract.Contract.reverseLookup]。 */
    fun reverseLookup(description: String): SolarTermPhenologyContract.PhenologyOutcome =
        SolarTermPhenologyContract.Contract.reverseLookup(description)
}
