package io.legado.app.ui.rss

/**
 * RSS 订阅源按标签多选筛选与计数状态机的 sealed 状态、事件、订阅源快照、标签计数模型与集中阈值
 * （纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅源列表要按若干标签多选过滤，命中口径为并集（OR：源携带任一被选标签即入选）；
 * 未选任何标签视为全选；有筛选但零命中须显式回报空结果，不许静默退成全选。若把筛选结果藏进
 * ViewModel 的可空列表，空标签串、超长标签、超选标签、选中不存在的标签这些脏输入会被静默忽略，
 * 空结果会被误读成全量；本件把每个出口钉成 sealed 分支，命中源序列、被选标签、标签计数与拒绝原因
 * 随态携带，消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义订阅源模型、计数模型、状态、事件与阈值；归一、并集命中、计数聚合与守卫规则见
 * [FeedTagFilterMachine]。文章排序归 [FeedOrderMachine]、分组折叠归 [RssGroupFolder]、
 * 已读判定归 [ReadMarkMachine]，本件只按标签过滤源集合，不重排、不折叠、不翻转已读。
 */

/**
 * 标签筛选链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FeedTagFilterLimits {

    /**
     * 一次筛选允许选中的去重标签数上限；超出显式拒绝，不静默截断。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS 订阅源标签筛选条数上限条目
     * （切片-10 书架页、切片-25 卡片设计规格只定书目 / 卡片文案，不定筛选标签数）；`docs/落文-设计规格.md`
     * 亦无 RSS 标签条目；仓内同包既有件 `RssGroupRenameState.MAX_GROUP_COUNT = 200` 为分组槽位上限，
     * 口径不同不可直接借用。兜底取 20：多选筛选芯片在列表内逐行排布，20 个标签已覆盖常见主题分组，
     * 超量通常意味着选择失控，待规格件确认后回源改一处。
     */
    const val MAX_SELECTED_TAG_COUNT: Int = 20

    /**
     * 单个标签允许的最大码元（Char）数；超出显式拒绝，不截断、不静默缩短。
     *
     * 〔W21 锚点〕规格切片与 `docs/落文-设计规格.md` 均无 RSS 标签长度条目；仓内同包
     * `RssGroupRenameState.MAX_NAME_LENGTH = 40` 为分组名长度守卫，标签与分组名同为列表行单行展示，
     * 沿用 40 个码元，待规格件确认后回源改一处。
     */
    const val MAX_TAG_LENGTH: Int = 40
}

/**
 * 单个订阅源标签快照：稳定标识与携带标签集；只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property sourceId 订阅源稳定标识；同批快照内作为命中序列的兜底次序基准
 * @property tags 该源携带的原始标签串集合；归一与去重由机器完成，入参列表不被就地改写
 */
data class FeedTagSource(
    val sourceId: String,
    val tags: List<String>,
)

/**
 * 单个标签计数快照：归一后标签名与携带该标签的去重源数。
 *
 * @property tag 归一后的标签名（去首尾空白、内部连续空白压为单空格、转小写）
 * @property sourceCount 携带该标签的订阅源数；同一源内重复标签只计一次
 */
data class FeedTagCount(
    val tag: String,
    val sourceCount: Int,
)

/** 拒绝细分码：与 [FeedTagFilterState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class FeedTagFilterRejectReason {

    /** 空标签串：选中标签归一后为空白；整批拒绝，不静默忽略。 */
    EMPTY_TAG,

    /** 标签超长：标签归一后码元数超 [FeedTagFilterLimits.MAX_TAG_LENGTH]；整批拒绝，不截断。 */
    TAG_TOO_LONG,

    /** 选中标签数超限：去重后被选标签数超 [FeedTagFilterLimits.MAX_SELECTED_TAG_COUNT]；整批拒绝。 */
    TAG_COUNT_EXCEEDED,

    /** 选中标签不存在：被选标签归一后不在全部标签集（目录）内；整批拒绝，不静默当成无命中。 */
    UNKNOWN_TAG,
}

/**
 * 标签筛选链路状态（sealed 四态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FeedTagFilterState {

    /**
     * 已筛选：被选标签非空且存在命中源；命中口径为并集（OR）。
     *
     * @property matchedSourceIds 命中源标识序列（字典序升序，确定性次序，不依赖输入 Set 的 hash 序）
     * @property selectedTags 本次实际采用的被选标签（归一后，字典序升序）
     * @property matchedCount 命中源数（与 [matchedSourceIds] 等长）
     * @property selectedCount 被选标签数（与 [selectedTags] 等长）
     * @property counts 全量标签计数聚合（按标签名字典序升序）
     */
    data class Filtered(
        val matchedSourceIds: List<String>,
        val selectedTags: List<String>,
        val matchedCount: Int,
        val selectedCount: Int,
        val counts: List<FeedTagCount>,
    ) : FeedTagFilterState

    /**
     * 全选：未选任何标签，视为不过滤；全部源参与计数，不出空组壳、不造占位标签。
     *
     * @property counts 全量标签计数聚合（按标签名字典序升序）
     * @property totalSourceCount 入参源总数（全选口径下的可见源数）
     */
    data class AllSelected(
        val counts: List<FeedTagCount>,
        val totalSourceCount: Int,
    ) : FeedTagFilterState

    /**
     * 空结果：被选标签非空且通过守卫（标签均在目录内），但当前源池并集口径下零命中；
     * 显式回报，不退化为全选。典型场景：目录缓存了旧标签，其源已被移除，残留选择落到空池。
     *
     * @property selectedTags 被选标签（归一后，字典序升序）
     * @property counts 全量标签计数聚合（按标签名字典序升序）
     */
    data class EmptyResult(
        val selectedTags: List<String>,
        val counts: List<FeedTagCount>,
    ) : FeedTagFilterState

    /**
     * 拒绝：入参被守卫挡回；不产出命中序列。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接展示给上层核对）
     * @property offendingTags 触发拒绝的标签清单（原值不丢；[FeedTagFilterRejectReason.UNKNOWN_TAG]
     *   与 [FeedTagFilterRejectReason.TAG_TOO_LONG] 时为归一后标签）
     */
    data class Rejected(
        val reason: FeedTagFilterRejectReason,
        val reasonText: String,
        val offendingTags: List<String> = emptyList(),
    ) : FeedTagFilterState
}

/**
 * 标签筛选链路事件（sealed 两类：多选筛选、清空选择）。
 */
sealed interface FeedTagFilterEvent {

    /**
     * 多选筛选：按给定标签集过源；命中为并集口径。
     *
     * @property tags 被选标签原始串；归一与守卫由机器完成
     */
    data class SelectTags(
        val tags: List<String>,
    ) : FeedTagFilterEvent

    /** 清空选择：回到全选口径；幂等——当前已是全选时重复清空结论逐字段一致。 */
    data object ClearSelection : FeedTagFilterEvent
}
