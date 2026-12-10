package io.legado.app.core.port

/**
 * 业务卡种端口（FU-256，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕列表 / 发现页有 12 类业务卡种，每类各配一个空态文案；既有视觉件
 * 分散在 `app/src/main/java/io/legado/app/ui/card/` 十二件（BattleCard / BookCard /
 * CategoryCard / ClassicCard / EmptyStateCard / EntityRowCard / PersonPopCard /
 * SearchResultCard / SettingRowCard / ShareCard / TopicCard / TopicMarxCard）。
 * 纯 JVM 单测需要钉死「卡种枚举数量 == 12、每类都有空态」，故出本端口。
 *
 * 〔边界·R5 并存〕对照 `core/src/main/java/io/legado/app/core/port/CardPort.kt:44`
 * `enum class CardKind { ELEVATED, GLASS, OUTLINE }`——那是容器三档质感
 * （抬升 / 玻璃 / 描边），回答「卡片长什么质地」；本件 [CardKind2] 是 12 类业务卡种，
 * 回答「这张卡装的是什么内容」。两者语义不同、互不替代，按 R5 加 `2` 后缀并存，
 * 不删不改既有 [io.legado.app.core.port.CardKind]。
 *
 * 〔契约硬闸〕[CardKind2] 条目数恒为 12；每类必须携一个非空白空态文案
 * [CardKind2.emptyLabel]，缺一判红。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface CardKind2Port {

    /** 当前卡种快照；不可变。 */
    fun snapshot(): CardKind2State

    /** 全量卡种描述表（12 条）；每条含卡种与其空态文案。 */
    fun entries(): List<CardKind2Entry>
}

/**
 * 业务卡种封闭集合（钉死 12 类）。
 *
 * @param emptyLabel 该类空态文案；非空白，对照既有空态件引导口径。
 */
enum class CardKind2(val emptyLabel: String) {

    /** 战役 / 战况卡（对照 `ui/card/BattleCard.kt:109` `fun BattleCard(`）。 */
    BATTLE("暂无战役记录"),

    /** 书籍卡（对照 `ui/card/BookCard.kt:67` `fun BookCard(`）。 */
    BOOK("书架还没有书"),

    /** 分类卡（对照 `ui/card/CategoryCard.kt:52` `fun CategoryCard(`）。 */
    CATEGORY("暂无分类"),

    /** 典籍卡（对照 `ui/card/ClassicCard.kt:64` `fun ClassicCard(`）。 */
    CLASSIC("暂无典籍"),

    /** 空态卡（对照 `ui/card/EmptyStateCard.kt:81` `fun EmptyStateCard(`）。 */
    EMPTY("暂无内容"),

    /** 实体行卡（对照 `ui/card/EntityRowCard.kt:45` `fun EntityRowCard(`）。 */
    ENTITY_ROW("暂无实体条目"),

    /** 人物弹出卡（对照 `ui/card/PersonPopCard.kt:37` `fun PersonPopCard(`）。 */
    PERSON_POP("暂无人物信息"),

    /** 检索结果卡（对照 `ui/card/SearchResultCard.kt:69` `fun SearchResultCard(`）。 */
    SEARCH_RESULT("检索无结果"),

    /** 设置行卡（对照 `ui/card/SettingRowCard.kt:62` `fun SettingRowCard(`）。 */
    SETTING_ROW("暂无设置项"),

    /** 分享卡（对照 `ui/card/ShareCard.kt:93` `fun ShareCard(`）。 */
    SHARE("暂无可分享内容"),

    /** 专题卡（对照 `ui/card/TopicCard.kt:67` `fun TopicCard(`）。 */
    TOPIC("暂无专题"),

    /** 专题主视觉卡（对照 `ui/card/TopicMarxCard.kt:127` `fun TopicHeroCard(`）。 */
    TOPIC_HERO("暂无专题主视觉"),
}

/**
 * 卡种描述条目（纯数据，不携平台句柄）。
 *
 * @param kind 业务卡种；见 [CardKind2]。
 * @param emptyLabel 该类空态文案；取自 [CardKind2.emptyLabel]。
 */
data class CardKind2Entry(
    val kind: CardKind2,
    val emptyLabel: String,
)

/**
 * 卡种快照（纯数据，不可变）。
 *
 * @param current 当前选中 / 渲染的业务卡种。
 */
data class CardKind2State(val current: CardKind2)

/**
 * 内存假件：全量描述表由枚举派生，当前卡种可切换。非生产实现。
 *
 * @param initial 当前卡种快照。
 */
class FakeCardKind2Port(initial: CardKind2State) : CardKind2Port {

    private var state: CardKind2State = initial

    override fun snapshot(): CardKind2State = state

    override fun entries(): List<CardKind2Entry> = CardKind2.values()
        .map { CardKind2Entry(kind = it, emptyLabel = it.emptyLabel) }

    /** 脚本切换当前卡种；整体替换快照。 */
    fun setSnapshot(next: CardKind2State) {
        state = next
    }
}
