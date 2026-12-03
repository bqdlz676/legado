package io.legado.app.core.shelf

/**
 * 书架卡片右上徽标显示规则的模型层：徽标类型封闭集、阈值常量、sealed 状态与事件封闭集合。
 *
 * 为什么存在：书架卡片右上要挂哪枚状态徽标（未读 / 在读 / 已读完）、同卡多枚时谁先展示、
 * 谁被挤下并计数留痕，是一条零平台依赖的纯规则；视觉层只读本件输出的快照去绘制，内核不碰
 * View / Canvas / 平台类型。裁决过程收口在 [ShelfBadgePlanner]，本件只承载不可变数据与状态面。
 *
 * 〔分工边界〕
 * - 本件只做：类型 / 优先级 / 阈值 / 状态 / 事件 / 拒绝原因码的封闭定义。
 * - 不做：分组级未读数聚合归 [ShelfGroupSummarizer]，刷新指示归 [ShelfRefreshMachine]，
 *   封面裁切分域归 [ShelfCoverCropper]；本件不反向依赖它们的私有符号。
 * - 别域对照：七类四角位书籍状态角标裁决归 `core/badge/BookStateBadge.kt`；本件只做单卡右上
 *   三枚阅读状态徽标的显示判定与优先级取舍，不做角位排布、停读时长与文案覆盖解析。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-10-书架页.md:11` 只定义进度线配色（朱砂=已读 /
 * 云灰=未读），`docs/落文-规格切片/切片-25-卡片设计规格.md:19` 只定义进度竖线样式与右下金点；
 * 切片未给徽标清单、同卡展示枚数上限与进度百分比区间条文。下列区间 / 上限均为**兜底口径**，
 * 取值理由逐条写在 [ShelfBadgeLimits] 常量 KDoc；规格补出条文后只改常量表。
 *
 * 〔边界口径〕sealed 结果态，禁 `null`、禁抛异常、禁静默降级：
 * - 徽标集为空 / 类型重复 / 进度越界 / 书籍 id 空白 / 容量非法 → [ShelfBadgeState.Rejected]，
 *   带原因码与涉案标识；
 * - 入参合法但无徽标可展示 → [ShelfBadgeState.None]（全部隐藏，隐藏数必须计数回报）；
 * - 其余 → [ShelfBadgeState.Displayed]，携带展示徽标与隐藏徽标数。
 */
object ShelfBadgeLimits {

    /** 兜底：进度百分比下限（含）；小于本值落进度越界拒绝。
     *  理由：切片以进度比例区分已读 / 未读，百分比口径下限取 0，与既有
     *  [ShelfGroupSummaryLimits.PROGRESS_PERCENT_MIN] 的 0 起点对齐，只是量纲改百分制。
     *  改口径只改本常量。 */
    const val PROGRESS_PERCENT_MIN: Int = 0

    /** 兜底：进度百分比上限（含）；大于本值落进度越界拒绝。
     *  理由：百分比天然上界 100，与 [PROGRESS_PERCENT_MIN] 构成闭区间 [0,100]。 */
    const val PROGRESS_PERCENT_MAX: Int = 100

    /** 兜底：视为已读完的进度阈值；进度百分比等于本值按已读完，小于本值按未读 / 在读。
     *  理由：切片未给「读完」进度条文，按日常口径 100% 即读完；进度 = 0 仍属未读。 */
    const val FINISHED_PROGRESS_PERCENT: Int = 100

    /** 兜底：同卡右上槽位最多展示的徽标枚数。
     *  理由：切片-25:19 未给徽标数量上限；书架竖排窄卡（宽=屏宽×0.28）右上空间有限，
     *  纵向叠放取 2 枚为限，超出即按优先级挤低并计数留痕，不压书名竖排。规格补出枚数条文后
     *  以规格为准并回填本常量。 */
    const val MAX_DISPLAY_BADGES: Int = 2
}

/**
 * 徽标类型封闭集合：类型码 / 优先级 / 展示名一处定义。
 *
 * @property code 类型码（接线层持久化 / 日志用，稳定不变）
 * @property priority 裁决优先级：数值越大越先展示；已读完 > 未读 > 在读（兜底梯度 100→40）
 * @property label 内置展示名；规格文案表补齐后由接线层覆盖，本件不持文案键
 */
enum class ShelfBadgeType(
    val code: String,
    val priority: Int,
    val label: String,
) {
    /** 已读完：进度 = 100；三态中优先级最高。 */
    FINISHED(code = "finished", priority = 100, label = "已读完"),

    /** 未读：进度 = 0；优先级次于已读完，高于在读。 */
    UNREAD(code = "unread", priority = 70, label = "未读"),

    /** 在读：进度开区间 (0,100)；三态中优先级最低。 */
    READING(code = "reading", priority = 40, label = "在读"),
}

/**
 * 徽标裁决拒绝原因码封闭集合：非法输入被显式挡回，记忆仍可信；细节文案进
 * [ShelfBadgeState.Rejected.detail]，原因码供接入层逐字对账 / 埋点 / 单测断言。
 *
 * 为什么用枚举码而不是自由文案：文案可改，原因码必须稳定；码本身不散落魔法字符串。
 */
enum class ShelfBadgeRejectReason {

    /** 书籍 id 空白（空串 / 纯空格）：卡片无法归属书目，拒收，不造空白归属徽标。 */
    BLANK_BOOK_ID,

    /** 徽标集为空：无候选徽标可裁决；不是「无边」空态，是入参缺集，显式拒收。 */
    EMPTY_BADGE_SET,

    /** 徽标类型重复：同一类型在候选集出现多次；不静默去重，拒绝并带涉案类型。 */
    DUPLICATE_BADGE_TYPE,

    /** 进度百分比不在 [ShelfBadgeLimits.PROGRESS_PERCENT_MIN] ..
     *  [ShelfBadgeLimits.PROGRESS_PERCENT_MAX] 闭区间；不落截断默认值。 */
    PROGRESS_OUT_OF_RANGE,

    /** 容量非法：同卡展示枚数上限 < 0；本件不猜默认容量，交上层修配置。 */
    INVALID_CAPACITY,
}

/**
 * 隐藏留痕原因：可回源解释该候选徽标为何没进入展示列表。
 */
enum class ShelfBadgeHideReason {

    /** 与进度派生状态不一致：进度已读完却挂未读等；降入隐藏，不与高一致徽标争槽。 */
    INCOMPATIBLE_PROGRESS,

    /** 容量超出：与进度一致但同卡枚数超 [ShelfBadgeLimits.MAX_DISPLAY_BADGES]，按优先级挤低。 */
    CAPACITY_EXCEEDED,
}

/**
 * 展示徽标描述：内核输出面，视觉层只据此绘制，不反查入参字段。
 *
 * @property type 徽标类型（含类型码 / 优先级 / 展示名）
 * @property priority 裁决优先级冗余副本，便于接线层二次排序不回查枚举
 * @property label 内置展示名冗余副本
 * @property agreesWithProgress 是否与进度派生状态一致；false 表示容量有余补位展示，
 *  视觉层应降淡处理，不与一致徽标同权重
 */
data class ShelfBadgeEntry(
    val type: ShelfBadgeType,
    val priority: Int,
    val label: String,
    val agreesWithProgress: Boolean,
)

/**
 * 隐藏候选留痕：合法但未展示；隐藏必须计数回报，禁静默丢弃。
 *
 * @property type 候选徽标类型
 * @property priority 该类型优先级冗余副本
 * @property reason 隐藏原因
 */
data class ShelfHiddenBadge(
    val type: ShelfBadgeType,
    val priority: Int,
    val reason: ShelfBadgeHideReason,
)

/**
 * 徽标裁决状态封闭集合（不可变快照；一切裁决只走 [ShelfBadgePlanner]）。
 *
 * 〔不可变承诺〕状态持有的徽标列表为快照副本；外部改原始列表不影响状态内列表，
 * 也不允许在状态上就地增删；派生新态由裁决器返回新实例。
 */
sealed interface ShelfBadgeState {

    /**
     * 已显示：入参合法，至少一枚徽标进入展示列表。
     *
     * @property bookId 书目稳定标识（已去空白）
     * @property progressPercent 进度百分比 [0,100]
     * @property derived 进度派生状态徽标（进度 0 → 未读；(0,100) → 在读；100 → 已读完）
     * @property displayed 展示徽标，按「一致优先、优先级降序、类型声明序」稳定排序
     * @property hidden 隐藏留痕：进度不一致在前，其后为容量超出挤掉的候选；隐藏数即本列表长度
     */
    data class Displayed(
        val bookId: String,
        val progressPercent: Int,
        val derived: ShelfBadgeType,
        val displayed: List<ShelfBadgeEntry>,
        val hidden: List<ShelfHiddenBadge>,
    ) : ShelfBadgeState

    /**
     * 无边：入参合法但无徽标可展示（候选全部被进度一致性或容量规则隐藏）；不是错误态，
     * 接入层挂无徽标卡片，禁空白屏。
     *
     * @property bookId 书目稳定标识（已去空白）
     * @property progressPercent 进度百分比 [0,100]
     * @property derived 进度派生状态徽标
     * @property hidden 全部候选的隐藏留痕；隐藏数必须等于候选总数
     */
    data class None(
        val bookId: String,
        val progressPercent: Int,
        val derived: ShelfBadgeType,
        val hidden: List<ShelfHiddenBadge>,
    ) : ShelfBadgeState

    /**
     * 显式拒绝：非法输入被挡回，不静默忽略、不回退默认态。
     *
     * @property reason 拒绝原因码；文案细节不替代原因码
     * @property detail 人类可读的拒收细节，供提示与单测逐字断言
     * @property offendingBookId 涉案书目 id；空白 id 拒收时带上原始串，无涉案 id 为 null
     * @property offendingType 涉案徽标类型；类型重复拒收时带上，无涉案类型为 null
     */
    data class Rejected(
        val reason: ShelfBadgeRejectReason,
        val detail: String,
        val offendingBookId: String?,
        val offendingType: ShelfBadgeType?,
    ) : ShelfBadgeState
}

/**
 * 徽标裁决事件封闭集合：视觉层 / 接线层只发事件，不就地改状态；规则全部收口在裁决器。
 */
sealed interface ShelfBadgeEvent {

    /**
     * 规划事件：一本书的候选徽标集 + 进度百分比 + 容量上限，请求裁决展示列表。
     *
     * @property bookId 书目稳定标识；空白落 [ShelfBadgeRejectReason.BLANK_BOOK_ID]
     * @property progressPercent 进度百分比 [0,100]；越界落 [ShelfBadgeRejectReason.PROGRESS_OUT_OF_RANGE]
     * @property badges 候选徽标类型集；空集落 [ShelfBadgeRejectReason.EMPTY_BADGE_SET]，
     *  重复落 [ShelfBadgeRejectReason.DUPLICATE_BADGE_TYPE]
     * @property maxDisplay 同卡最多展示枚数；< 0 落 [ShelfBadgeRejectReason.INVALID_CAPACITY]，
     *  不传取 [ShelfBadgeLimits.MAX_DISPLAY_BADGES]
     */
    data class Plan(
        val bookId: String,
        val progressPercent: Int,
        val badges: List<ShelfBadgeType>,
        val maxDisplay: Int = ShelfBadgeLimits.MAX_DISPLAY_BADGES,
    ) : ShelfBadgeEvent
}
