package io.legado.app.core.bubble

/**
 * 气泡内容模型与四类动作冻结纯 JVM 内核（A 段写码期；core 侧只落不可变 DTO 与封闭裁决，
 * 不接 Provider 查询、不接 UI 渲染、不触网、不读时钟）。
 *
 * 〔规格回源〕唯一来源 `docs/落文-规格切片/切片-02-气泡协议.md`：
 *  - :1-11 BubbleContent 十字段（kind / token / phonetic / headline / body / detail /
 *    actions / candidates / source）；
 *  - :14-18 sealed Action 四子类 OpenMap / OpenPerson / OpenTimeline / OpenRelation；
 *  - :21 六级识别优先级与冲突规则「同位置多命中取更高优先级；同优先级取更长词；全空走 Missing」；
 *  - :21 各类型字段表（字 / 典故 / 人名 / 地名 / 年号 五行的 headline / body / detail / action）；
 *  - :22 人名「本名 / 字 / 号 / 封号 / 生卒 / 一件最出名的事」；
 *  - :23 纪年对照「前722年 = 周平王49年 = 郑庄公22年，干支辛酉」；
 *  - :21 冷启动 ≤300ms、之后 ≤80ms（本件只锚常量行号，不计时）。
 *
 * 〔分工划界〕优先级链装配、准入闸与 Missing / Rejected / DataInsufficient 裁决归同域
 * [BubbleProviderChain]（W291）；上下文富化（同场人物 / 前后缀 / 首末出场）归
 * [BubbleContextEnricher]（W171）。本件只回答「胜出之后气泡里装什么、能跳哪四类动作、
 * 展示态落哪一种降级结论」，不做排布、不做候选轮换、不做分词与点击。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；缺源字段一律 `null` 缺失态，不返回空串占位；
 * 禁 Android / Compose / 网络 / 时钟引用；不抛检查异常，所有边界进 sealed 分支。
 */

// ---- 时间预算锚点（只锚规格行号；本件不计时，实测留 B 段） ----

/**
 * 气泡响应时间预算锚点常量。
 *
 * 〔回源〕切片-02:21：「冷启动后第一次点字，气泡 ≤ 300ms（含加载）；之后 ≤ 80ms」。
 * 本件不读时钟、不做节流；两个数值仅作为上层计时口径的锚点常量，改口径只改这里。
 */
object BubbleTimeBudget {

    /** 冷启动首次点字预算（毫秒，含加载）；切片-02:21 原文 ≤300ms。 */
    const val COLD_START_MS: Int = 300

    /** 热路径后续点按预算（毫秒）；切片-02:21 原文 ≤80ms。 */
    const val WARM_PATH_MS: Int = 80

    /**
     * 首触气泡预算（毫秒）：切片-08:78「首触气泡 ≤50ms」。值 50L；常量已立，消费点待接线（后续单）。
     *
     * 〔口径冲突留裁〕本条与同对象 [COLD_START_MS]=300（切片-02:21 / 切片-04:25 冷）、
     * [WARM_PATH_MS]=80（切片-02:21 / 切片-04:25 热）并存：切片-08:78 取最严 ≤50ms，
     * 300/80 为另一套冷/热分档口径，三条线如何统一待立项裁决；本件只锚常量，不改既有两条。
     */
    const val BUBBLE_FIRST_TOUCH_MS: Long = 50L
}

// ---- 动作类别 ----

/**
 * 动作类别枚举：四类冻结动作各对应一档。
 *
 * sealed 子类实例带 [BubbleAction.kind] 回查本类，供上层按类别分发而不必拆 sealed；
 * 类别名与 [BubbleProviderChain] 的 MissingAction（查网络 / 生字本）互不隶属：兜底入口
 * 不是导航动作，不进本枚举。
 */
enum class ActionKind {

    /** 打开古今地图（地名槽）。 */
    MAP,

    /** 打开人物档案页（人名槽）。 */
    PERSON,

    /** 打开人物关系图（人名槽并列动作）。 */
    RELATION,

    /** 打开纪年对照时间轴（年号 / 干支槽）。 */
    TIMELINE,
}

// ---- 出处 ----

/**
 * 出处标注（切片-02:10「出处标注，如 "CBDB #xxx" "《说文解字》"」；:21「每个字词 /
 * 人物 / 事件标来源和版本：CBDB 标 Harvard CBDB 和收录号；典籍用公版影印 / 公版校本
 * 并写明」）。
 *
 * 缺源字段返回 [null] 缺失态，不填空串：[recordId] 无收录号、[edition] 无版本 / 校本
 * 时为 null；[label] 是出处主体名，无出处条目的整项 [BubbleContent.source] 为 null。
 *
 * @param label 出处主体名，如「Harvard CBDB」「《说文解字》」。
 * @param recordId 收录号 / 条目主键；孤证无编号时 null。
 * @param edition 版本 / 校本标注（公版影印 / 公版校本）；未考版本时 null。
 */
data class SourceRef(
    val label: String,
    val recordId: String?,
    val edition: String?,
)

// ---- 类型八值 ----

/**
 * 气泡类型八值（切片-02:2 注释逐字：字 | 词 | 典故 | 人名 | 地名 | 年号 | 干支 | 朔望）。
 *
 * [slot] 回挂 [BubbleProviderChain] 的六级槽位：年号 / 干支 / 朔望同归第一级
 * 「纪年 / 干支 / 朔望」；六级顺序以 [Slot.rank] 为唯一来源，本枚举不另立优先级号。
 *
 * [permittedActions] 回源切片-02:21 字段表末列：人名 OpenPerson / OpenRelation，
 * 地名 OpenMap，年号 OpenTimeline；字 / 典故行 action 为「—」（无可执行跳转）。
 */
enum class Kind(
    val wire: String,
    val slot: Slot,
    val permittedActions: List<ActionKind>,
) {

    /** 单字：字义 + 说文 + 用例（切片-02:21 字行）；无可执行跳转。 */
    CHAR("字", Slot.CHAR, emptyList()),

    /** 普通多字词：zh_ci 2~5 字（切片-02:21 多字词行）；无可执行跳转。 */
    WORD("词", Slot.WORD, emptyList()),

    /** 典故：词表命中 2~4 字，已下划线优先（切片-02:21 典故行）；无可执行跳转。 */
    ALLUSION("典故", Slot.ALLUSION, emptyList()),

    /** 人名：本名 + 身份；动作 OpenPerson / OpenRelation（切片-02:21 人名行）。 */
    PERSON("人名", Slot.PERSON, listOf(ActionKind.PERSON, ActionKind.RELATION)),

    /** 地名：古名今址；动作 OpenMap（切片-02:21 地名行）。 */
    PLACE("地名", Slot.PLACE, listOf(ActionKind.MAP)),

    /** 年号 / 纪年：公元年 + 干支；动作 OpenTimeline（切片-02:21 年号行）。 */
    ERA("年号", Slot.DATE, listOf(ActionKind.TIMELINE)),

    /** 干支：随纪年对照进时间轴（兜底推断：切片-02:23 干支辛酉与纪年并列对照）。 */
    GANZHI("干支", Slot.DATE, listOf(ActionKind.TIMELINE)),

    /** 朔望：月相纪日；切片-02:21 字段表未列其动作，无可执行跳转。 */
    PHASE("朔望", Slot.DATE, emptyList()),
}

// ---- 展示副信息 ----

/**
 * 展示副信息（标题 headline 归 [BubbleContent] 主字段；本件只放二级展示位）。
 *
 * [subtitle] 副题：规格未单列副题字段——兜底从「本名 + 身份 / 古名今址」等二级摘要行
 * 推出；无二级行时为 null。[eraLabel] 时代标注（如「春秋」）；干支归 [EraFacts.ganzhi]，
 * 不在此重复挂。缺源均为 null，不猜。
 *
 * @param subtitle 副题二级摘要行；无二级行 null。
 * @param eraLabel 时代 / 朝代标注；缺年代锚 null。
 */
data class BubbleDisplay(
    val subtitle: String?,
    val eraLabel: String?,
)

/**
 * 人物档案事实（切片-02:22「本名 / 字 / 号 / 封号 / 生卒 / 一件最出名的事」）。
 *
 * 别名归并到本名后填入 [name]；缺源分项为 null，生卒无考不猜年份；同名区分（《史记》
 * 不止一个「张仪」）由上层消歧层落候选，本结构只承载已归并到一人的事实。
 *
 * @param name 本名。
 * @param courtesyName 字；无记载 null。
 * @param artName 号；无记载 null。
 * @param honorificTitle 封号；无封号 null。
 * @param lifeSpan 生卒纪年串（如「前757-前701」）；不可考 null。
 * @param notableEvent 一件最出名的事；无事迹 null。
 */
data class PersonFacts(
    val name: String,
    val courtesyName: String?,
    val artName: String?,
    val honorificTitle: String?,
    val lifeSpan: String?,
    val notableEvent: String?,
)

/**
 * 地名沿革事实（切片-02:21 地名行「古名今址 / 一句话沿革 + 治所迁移」）。
 *
 * @param ancientName 古名；无考 null。
 * @param modernAddress 今址；无考 null。
 * @param historyNote 一句话沿革；无沿革 null。
 * @param seatMigration 治所迁移说明；未迁 / 无考 null。
 */
data class PlaceFacts(
    val ancientName: String?,
    val modernAddress: String?,
    val historyNote: String?,
    val seatMigration: String?,
)

/**
 * 纪年对照事实（切片-02:23「鲁隐公元年 = 前722年 = 周平王49年 = 郑庄公22年，干支辛酉」）。
 *
 * @param gregorianYear 公元年，负数为公元前；不可考 null。
 * @param ganzhi 干支（如「辛酉」）；无干支换算 null。
 * @param peerReigns 同期各政权 / 诸侯纪年对照（如「周平王49年」「郑庄公22年」）；
 *   无对照条目为空列表，不塞假政权。
 */
data class EraFacts(
    val gregorianYear: Int?,
    val ganzhi: String?,
    val peerReigns: List<String>,
)

/**
 * 单字字义事实（切片-02:21 字行「部首 + 笔画 + 义项 1 / 全义项 + 说文 + 古籍用例」）。
 *
 * @param radical 部首；无字库 null。
 * @param strokes 笔画数；无字库 null。
 * @param headSense 义项 1（气泡内首见释义）。
 * @param shuowen 《说文》释义；无说文条目 null。
 * @param usageExamples 古籍用例；无用例为空列表。
 */
data class CharFacts(
    val radical: String?,
    val strokes: Int?,
    val headSense: String?,
    val shuowen: String?,
    val usageExamples: List<String>,
)

/**
 * 分类型结构化事实挂点：不适用的事实组为 null，组内缺源分项为 null，列表缺项为空列表。
 *
 * 适用性回源切片-02:21 字段表：[person] 仅人名、[place] 仅地名、[era] 仅年号 / 干支、
 * [char] 仅单字；典故 / 多字词不取结构化事实，释义走 body / detail 自由文本。
 */
data class BubbleFacts(
    val person: PersonFacts? = null,
    val place: PlaceFacts? = null,
    val era: EraFacts? = null,
    val char: CharFacts? = null,
)

// ---- 四类动作冻结 ----

/**
 * 气泡可执行动作 · 冻结四子类（切片-02:14-18）。
 *
 * 新增跳转意图必须先改本 sealed；UI 层 `when(action)` 按四子类穷尽分支，禁 `else`
 * 吞掉未显式处理的子类。「查网络 / 加入生字本」不是导航动作，属 Missing 兜底入口，
 * 不进本层级（见 [BubbleProviderChain] 的 MissingAction）。
 *
 * 各子类末尾的可空字段是路由附加信息（地名展示名 / 人物主键 / 时间轴标题 / 关系另一端），
 * 不是新增动作类型；冻结主键参 [OpenMap.placeId] / [OpenPerson.name] /
 * [OpenTimeline.year] / [OpenRelation.name] 不可改。
 */
sealed class BubbleAction {

    /** 动作类别回查；与子类一一对应，供上层按类别分发而不拆 sealed。 */
    abstract val kind: ActionKind

    /**
     * 打开古今地图（切片-02:15 `OpenMap(val placeId: String)`）。
     *
     * @param placeId 地名主键；对齐时空地名本体主键，不可空。
     * @param placeName 地名展示名（古名 / 今址）；无主键按名检索时使用，缺源 null。
     */
    data class OpenMap(
        val placeId: String,
        val placeName: String? = null,
    ) : BubbleAction() {
        override val kind: ActionKind get() = ActionKind.MAP
    }

    /**
     * 打开人物档案页（切片-02:16 `OpenPerson(val name: String)`）。
     *
     * @param name 本名；别名归并到本名后填入，不可空。
     * @param personId 人物库 / CBDB 主键；仅按名检索时为 null。
     */
    data class OpenPerson(
        val name: String,
        val personId: String? = null,
    ) : BubbleAction() {
        override val kind: ActionKind get() = ActionKind.PERSON
    }

    /**
     * 打开纪年对照时间轴（切片-02:17 `OpenTimeline(val year: Int)`）。
     *
     * 切片只给单年载荷，不设年份区间字段；左右切同一年各诸侯归上层时间轴层。
     *
     * @param year 公元年；负数为公元前（兜底口径：纪年对照通行记法）。
     * @param label 轴标题（如「前722年 · 周平王49年」）；无标题由上层按年生成时 null。
     */
    data class OpenTimeline(
        val year: Int,
        val label: String? = null,
    ) : BubbleAction() {
        override val kind: ActionKind get() = ActionKind.TIMELINE
    }

    /**
     * 打开人物关系图（切片-02:18 `OpenRelation(val name: String)`）。
     *
     * @param name 关系主轴人物本名，不可空。
     * @param counterpart 关系另一端人物；切片未点名对端字段，按关系图双边语义兜底增设，
     *   对端缺源时 null，不猜关系对象。
     */
    data class OpenRelation(
        val name: String,
        val counterpart: String? = null,
    ) : BubbleAction() {
        override val kind: ActionKind get() = ActionKind.RELATION
    }
}

// ---- 展示降级态 ----

/**
 * 展示降级三态 + 正常态（sealed 四分支）。
 *
 *  - [Ready]：内容齐备，标题 / 正文 / 详情可上屏；
 *  - [EmptyContent]：内容为空（必要展示字段缺项，不拿空串占位）；
 *  - [Conflicted]：多源冲突（两个及以上来源结论不一致，列来源留痕，不猜采信哪一家）；
 *  - [MissingEntry]：无条目（词典 / 档案零命中；理由非空，交 Missing 兜底动作）。
 */
sealed class ContentState {

    /** 正常态：展示内容齐备。 */
    object Ready : ContentState()

    /**
     * 内容为空：必要展示字段缺项。
     *
     * @param reason 缺项定位说明；非空，回源是哪一栏空。
     */
    data class EmptyContent(val reason: String) : ContentState()

    /**
     * 多源冲突：两个及以上来源结论不一致。
     *
     * @param sources 冲突各方出处留痕；列表 ≥2，不静默取一家。
     * @param reason 分歧点说明；非空。
     */
    data class Conflicted(
        val sources: List<SourceRef>,
        val reason: String,
    ) : ContentState()

    /**
     * 无条目：词典 / 档案零命中。
     *
     * @param reason 未命中定位说明；非空，交 Missing 兜底动作（查网络 / 加入生字本）。
     */
    data class MissingEntry(val reason: String) : ContentState()
}

// ---- 优先级比较 ----

/**
 * 参与优先级比较的内容项：[kind] 决定槽位级，[token] 参与同级长词决胜。
 *
 * @param kind 气泡类型；槽位级取自 [Kind.slot]。
 * @param token 原文片段；同级比较按字数长短决胜。
 */
data class Rankable(
    val kind: Kind,
    val token: String,
)

/** 比较胜方指向：左项 / 右项。 */
enum class RankSide { LEFT, RIGHT }

/**
 * 优先级裁决密封结论（切片-02:21 冲突规则：同位置多命中取更高优先级；同优先级取更长词）。
 *
 *  - [SlotWon]：槽位级不同，高优先级（rank 小）一方胜；
 *  - [LongerWon]：同槽位，词更长一方胜；
 *  - [LexicalWon]：同槽位等长，按词面字典序稳定决胜（规格未点名等长收口，沿用链条件
 *    字典序口径，保证同输入两次结论一致，禁随机）；
 *  - [StableTie]：同槽位等长且词面相同，稳定并列。
 */
sealed class RankVerdict {

    /**
     * 槽位级决胜：胜方槽位优先级高于另一方。
     *
     * @param side 胜方指向。
     * @param slot 胜方槽位。
     * @param otherSlot 败方槽位。
     */
    data class SlotWon(
        val side: RankSide,
        val slot: Slot,
        val otherSlot: Slot,
    ) : RankVerdict()

    /**
     * 同级长词决胜：胜方词长更大。
     *
     * @param side 胜方指向。
     * @param winnerLength 胜方字数。
     */
    data class LongerWon(
        val side: RankSide,
        val winnerLength: Int,
    ) : RankVerdict()

    /**
     * 等长词面决胜：按字典序收口的胜方。
     *
     * @param side 胜方指向。
     * @param token 胜方词面。
     */
    data class LexicalWon(
        val side: RankSide,
        val token: String,
    ) : RankVerdict()

    /**
     * 稳定并列：同槽位等长且词面逐字相同。
     *
     * @param leftToken 左项词面。
     * @param rightToken 右项词面。
     */
    data class StableTie(
        val leftToken: String,
        val rightToken: String,
    ) : RankVerdict()
}

/**
 * 优先级比较纯函数：只裁决两个同位置候选的先后，不装配链条、不过准入闸。
 *
 * 裁决次序（冻结）：槽位 rank 小者胜 → 同槽位字数长者胜 → 等长按词面字典序 → 逐字相同
 * 落 [RankVerdict.StableTie]。比较全程不读时钟、不查词表、不产生随机次序。
 */
object BubbleRank {

    /**
     * 比较两个候选。
     *
     * @param left 左项。
     * @param right 右项。
     * @return 密封结论四分支之一；胜方指向恒为 [RankSide.LEFT] 或 [RankSide.RIGHT]。
     */
    fun compare(left: Rankable, right: Rankable): RankVerdict {
        val leftSlot = left.kind.slot
        val rightSlot = right.kind.slot

        // 第一级：槽位优先级不同，高优先级（rank 数字小）胜。
        if (leftSlot.rank != rightSlot.rank) {
            return if (leftSlot.rank < rightSlot.rank) {
                RankVerdict.SlotWon(RankSide.LEFT, leftSlot, rightSlot)
            } else {
                RankVerdict.SlotWon(RankSide.RIGHT, rightSlot, leftSlot)
            }
        }

        // 第二级：同槽位取更长词（切片-02:21「同优先级取更长词」）。
        if (left.token.length != right.token.length) {
            return if (left.token.length > right.token.length) {
                RankVerdict.LongerWon(RankSide.LEFT, left.token.length)
            } else {
                RankVerdict.LongerWon(RankSide.RIGHT, right.token.length)
            }
        }

        // 第三级：等长按词面字典序稳定收口；逐字相同落并列。
        val lexical = left.token.compareTo(right.token)
        return when {
            lexical < 0 -> RankVerdict.LexicalWon(RankSide.LEFT, left.token)
            lexical > 0 -> RankVerdict.LexicalWon(RankSide.RIGHT, right.token)
            else -> RankVerdict.StableTie(left.token, right.token)
        }
    }
}

// ---- 主 DTO ----

/**
 * 一张气泡的完整内容（切片-02:1-11 字段名 / 类型逐字对齐；不可变纯数据）。
 *
 * @param kind 气泡类型，[Kind] 八值之一。
 * @param token 原文片段，如「鲁隐公元年」。
 * @param phonetic 注音 / 拼音，可空；无字库读音时 null，不猜。
 * @param headline 一行摘要，如「郑庄公 · 春秋初霸」。
 * @param body 气泡内 2~3 行解释。
 * @param detail 进半屏 sheet 的完整内容。
 * @param actions 可执行动作，顺序即按钮顺序；类别须落在 [Kind.permittedActions] 内。
 * @param candidates 同名 / 多义候选裸串列表；无候选为空列表，绝不塞假数据。
 * @param source 出处标注；缺源为 null，不填空串。
 * @param display 二级展示位（副题 / 时代）。
 * @param facts 分类型结构化事实挂点；不适用组为 null。
 * @param state 展示降级态；非 [ContentState.Ready] 时上屏文案按对应分支消费。
 */
data class BubbleContent(
    val kind: Kind,
    val token: String,
    val phonetic: String?,
    val headline: String,
    val body: String,
    val detail: String,
    val actions: List<BubbleAction>,
    val candidates: List<String>,
    val source: SourceRef?,
    val display: BubbleDisplay,
    val facts: BubbleFacts = BubbleFacts(),
    val state: ContentState,
)

// ---- 动作类别合规裁决 ----

/**
 * 动作合规纯函数：核对一张气泡挂载的动作类别是否落在其类型允许清单内
 * （切片-02:21 字段表末列）。本件只做核对与违例留痕，不删动作、不改类型。
 */
object BubbleContentPolicy {

    /**
     * 返回违例动作类别清单：[content.actions] 中类别不在 [Kind.permittedActions] 内者；
     * 合规返回空列表。重复违例按动作出现顺序保留，不去重，便于回源是哪一条动作越界。
     */
    fun violations(content: BubbleContent): List<ActionKind> {
        val allowed = content.kind.permittedActions.toSet()
        return content.actions.map { it.kind }.filter { it !in allowed }
    }
}
