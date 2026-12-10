package io.legado.app.ui.card

/**
 * 卡片字号档位名：与 [CardTokens] 的 `text22`…`text8` 九个字号属性一一对应。
 *
 * 为什么只记名不持有 `TextUnit`：本包判定逻辑保持纯数据，不引 Compose 类型；
 * 渲染层按 [tokenName] 回 [CardTokens] 取具体 sp 值，[fontSp] 仅用于本地几何折算，
 * 两处值同源（切片-25 字号阶梯），禁止在本件另造档位或裸写色值。
 */
enum class CardFontTier(
    /** 对应 [CardTokens] 属性名（契约 token 名），渲染层按名取档。 */
    val tokenName: String,
    /** 字号（sp），与同名 token 同档值；仅参与折行与行高估算。 */
    val fontSp: Float,
) {
    /** 22sp：书架卡书名竖排主标题（墨色 Bold）。 */
    T22("text22", 22f),

    /** 18sp：党史 / 人物卡竖排标题、分享卡文段、空态主文案。 */
    T18("text18", 18f),

    /** 16sp：战役横卡标题、典籍竖卡书名、名物类别名。 */
    T16("text16", 16f),

    /** 14sp：专题标题、搜索书名、名物条目名称、关系卡本名、设置行标题。 */
    T14("text14", 14f),

    /** 12sp：战役副标题、条目数、空态引导语、设置行当前值。 */
    T12("text12", 12f),

    /** 11sp：书架卡作者、一句话描述、名物条目描述。 */
    T11("text11", 11f),

    /** 10sp：字数、朝代、预览、年代国别、关系、时间标签。 */
    T10("text10", 10f),

    /** 9sp：出处、相关引文斜体。 */
    T9("text9", 9f),

    /** 8sp：搜索来源标签、典籍卡字数。 */
    T8("text8", 8f),
}

/**
 * 12 类卡片枚举：键名与 core 规格表 `CardType.specKey` 同口径，接线层与持久化只认 [specKey]。
 */
enum class CardKind(
    /** 规格键名，供令牌表与判定方按名命中；不兜底成默认档。 */
    val specKey: String,
) {
    /** 一、书架页·书籍卡片（切片-25:19）。 */
    BOOK("bookshelf-book"),

    /** 二、发现页·战役精选横卡（切片-25:23）。 */
    BATTLE("campaign-featured-row"),

    /** 三、发现页·典籍竖卡（切片-25:27）。 */
    CLASSIC("classic-vertical"),

    /** 四、发现页·专题横条卡（切片-25:30）。 */
    TOPIC("topic-bar"),

    /** 五、发现页·马克思/党史卡片（切片-25:33）。 */
    MARX_PARTY("marx-party-history"),

    /** 六、搜索结果卡（切片-25:36）。 */
    SEARCH_RESULT("search-result"),

    /** 七、名物索引卡片·类别入口（切片-25:39）。 */
    OBJECT_INDEX("object-index-entry"),

    /** 八、名物条目卡片·详情列表行（切片-25:42）。 */
    OBJECT_ENTRY("object-entry"),

    /** 九、人物关系卡·力导向图节点弹出（切片-25:45）。 */
    RELATION_NODE("relation-node"),

    /** 十、分享卡片·书摘生成图片（切片-25:48）。 */
    SHARE("share-excerpt"),

    /** 十一、空状态卡·三变体（切片-25:51）。 */
    EMPTY_STATE("empty-state"),

    /** 十二、设置行卡片（切片-25:56）。 */
    SETTING_ROW("setting-row"),
}

/**
 * 单类卡片的令牌绑定：标题 / 描述 / 出处三槽字号档、各槽行数上限与最小 / 最大高。
 *
 * 为什么收成一张不可变表：12 类卡片的字号档与边界只在规格里出现一次，判定方只读本表，
 * 不在组件内散落魔法数；规格未给 dp 高的类，上下限记 [CardKindTokens.UNBOUNDED]，
 * 其纵向边界由比例 / 档位模块另单协商。
 *
 * @param kind 卡片类型枚举。
 * @param titleTier 标题槽字号档；该槽无标题时仍取主标题档。
 * @param descTier 描述 / 副标题槽字号档；规格无此槽记 `null`，该槽 0 行 0 高。
 * @param sourceTier 出处 / 标注槽字号档；规格无此槽记 `null`，该槽 0 行 0 高。
 * @param titleMaxLines 标题行数上限，超出即截断。
 * @param descMaxLines 描述行数上限，超出即截断。
 * @param sourceMaxLines 出处行数上限，超出即截断。
 * @param minHeightDp 最小高（dp）；未设下限记 [CardKindTokens.UNBOUNDED]。
 * @param maxHeightDp 最大高（dp）；未设上限记 [CardKindTokens.UNBOUNDED]。
 */
data class CardKindTokenBinding(
    val kind: CardKind,
    val titleTier: CardFontTier,
    val descTier: CardFontTier?,
    val sourceTier: CardFontTier?,
    val titleMaxLines: Int,
    val descMaxLines: Int,
    val sourceMaxLines: Int,
    val minHeightDp: Float,
    val maxHeightDp: Float,
)

/**
 * 12 类卡片令牌绑定唯一登记表：值只取自 [CardFontTier]（对应 [CardTokens] 字号 token 名）
 * 与切片-25 尺寸 / 行数口径，本件不写裸色值、不引 Compose 类型。
 */
object CardKindTokens {

    /** 未设硬边界哨兵：规格只给比例 / 未给 dp 高时，最小高 / 最大高记此值，不参与上下限比较。 */
    const val UNBOUNDED: Float = -1f

    /** 标题行数上限（通用兜底档）：超出即截断并留痕；个别卡片在绑定表内单独收紧。 */
    const val DEFAULT_TITLE_MAX_LINES: Int = 2

    /** 描述行数上限（通用兜底档）：超出即截断；个别单行槽位在绑定表内收紧为 1。 */
    const val DEFAULT_DESC_MAX_LINES: Int = 3

    /** 出处行数上限（通用兜底档）：超出即截断；无出处槽的类记 0。 */
    const val DEFAULT_SOURCE_MAX_LINES: Int = 1

    /** 12 类绑定全表，顺序与 [CardKind] 枚举一致；新增卡片只能在本表追加一行。 */
    val all: List<CardKindTokenBinding> = listOf(
        // 一、书籍卡：书名 22sp / 作者 11sp / 字数 10sp；高=屏高×0.42，无 dp 边界。
        CardKindTokenBinding(
            kind = CardKind.BOOK,
            titleTier = CardFontTier.T22,
            descTier = CardFontTier.T11,
            sourceTier = CardFontTier.T10,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = DEFAULT_DESC_MAX_LINES,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = UNBOUNDED,
            maxHeightDp = UNBOUNDED,
        ),
        // 二、战役横卡：标题 16sp / 一句话描述 11sp / 副标题 12sp 借出处槽；高 96dp。
        CardKindTokenBinding(
            kind = CardKind.BATTLE,
            titleTier = CardFontTier.T16,
            descTier = CardFontTier.T11,
            sourceTier = CardFontTier.T12,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 1,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = 96f,
            maxHeightDp = 96f,
        ),
        // 三、典籍竖卡：书名 16sp / 朝代 10sp / 字数 8sp；高 160dp。
        CardKindTokenBinding(
            kind = CardKind.CLASSIC,
            titleTier = CardFontTier.T16,
            descTier = CardFontTier.T10,
            sourceTier = CardFontTier.T8,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 1,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = 160f,
            maxHeightDp = 160f,
        ),
        // 四、专题横条卡：标题 14sp / 预览 10sp 单行；无出处行；高 72dp。
        CardKindTokenBinding(
            kind = CardKind.TOPIC,
            titleTier = CardFontTier.T14,
            descTier = CardFontTier.T10,
            sourceTier = null,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 1,
            sourceMaxLines = 0,
            minHeightDp = 72f,
            maxHeightDp = 72f,
        ),
        // 五、马恩党史卡：标题 18sp / 副标题 12sp；无出处行；规格未给 dp 高。
        CardKindTokenBinding(
            kind = CardKind.MARX_PARTY,
            titleTier = CardFontTier.T18,
            descTier = CardFontTier.T12,
            sourceTier = null,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = DEFAULT_DESC_MAX_LINES,
            sourceMaxLines = 0,
            minHeightDp = UNBOUNDED,
            maxHeightDp = UNBOUNDED,
        ),
        // 六、搜索结果卡：书名 14sp / 作者·年份·进度 10sp；来源标签 8sp 为第四槽，三行模型不收；高 56dp。
        CardKindTokenBinding(
            kind = CardKind.SEARCH_RESULT,
            titleTier = CardFontTier.T14,
            descTier = CardFontTier.T10,
            sourceTier = CardFontTier.T10,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 2,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = 56f,
            maxHeightDp = 56f,
        ),
        // 七、名物索引卡：类别名 16sp / 预览 10sp 单行 / 条目数 12sp 借出处槽；高 72dp。
        CardKindTokenBinding(
            kind = CardKind.OBJECT_INDEX,
            titleTier = CardFontTier.T16,
            descTier = CardFontTier.T10,
            sourceTier = CardFontTier.T12,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 1,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = 72f,
            maxHeightDp = 72f,
        ),
        // 八、名物条目卡：名称 14sp / 描述 11sp 两行 / 出处 9sp；高自适应 60-80dp。
        CardKindTokenBinding(
            kind = CardKind.OBJECT_ENTRY,
            titleTier = CardFontTier.T14,
            descTier = CardFontTier.T11,
            sourceTier = CardFontTier.T9,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 2,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = 60f,
            maxHeightDp = 80f,
        ),
        // 九、人物关系卡：本名 14sp / 关系·国别 10sp / 引文 9sp；宽=屏宽×0.45，规格未给 dp 高。
        CardKindTokenBinding(
            kind = CardKind.RELATION_NODE,
            titleTier = CardFontTier.T14,
            descTier = CardFontTier.T10,
            sourceTier = CardFontTier.T9,
            titleMaxLines = DEFAULT_TITLE_MAX_LINES,
            descMaxLines = 1,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = UNBOUNDED,
            maxHeightDp = UNBOUNDED,
        ),
        // 十、分享卡：文段 18sp / 出处 10sp；无描述行；规格未给 dp 高。
        CardKindTokenBinding(
            kind = CardKind.SHARE,
            titleTier = CardFontTier.T18,
            descTier = null,
            sourceTier = CardFontTier.T10,
            titleMaxLines = DEFAULT_DESC_MAX_LINES,
            descMaxLines = 0,
            sourceMaxLines = DEFAULT_SOURCE_MAX_LINES,
            minHeightDp = UNBOUNDED,
            maxHeightDp = UNBOUNDED,
        ),
        // 十一、空状态卡：主文案 18sp / 引导语 12sp；无出处行；规格未给 dp 高。
        CardKindTokenBinding(
            kind = CardKind.EMPTY_STATE,
            titleTier = CardFontTier.T18,
            descTier = CardFontTier.T12,
            sourceTier = null,
            titleMaxLines = 1,
            descMaxLines = 1,
            sourceMaxLines = 0,
            minHeightDp = UNBOUNDED,
            maxHeightDp = UNBOUNDED,
        ),
        // 十二、设置行卡：标题 14sp / 当前值 12sp；无出处行；每行 48dp。
        CardKindTokenBinding(
            kind = CardKind.SETTING_ROW,
            titleTier = CardFontTier.T14,
            descTier = CardFontTier.T12,
            sourceTier = null,
            titleMaxLines = 1,
            descMaxLines = 1,
            sourceMaxLines = 0,
            minHeightDp = 48f,
            maxHeightDp = 48f,
        ),
    )

    /** 按枚举取绑定；枚举全量覆盖 [all]，命中必然非空。 */
    fun bindingOf(kind: CardKind): CardKindTokenBinding =
        all.first { it.kind == kind }

    /** 按规格键名查绑定；未命中返回 `null`，由判定方落未知类型态，不兜底成默认档。 */
    fun fromSpecKey(key: String): CardKindTokenBinding? =
        all.firstOrNull { it.kind.specKey == key }
}
