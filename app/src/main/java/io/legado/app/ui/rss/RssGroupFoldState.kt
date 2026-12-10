package io.legado.app.ui.rss

/**
 * RSS 订阅分组折叠 / 展开状态机的分组模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅源按分组聚合后，分组行可单击折叠 / 展开、可一键全展开 / 全折叠；若用一个
 * 可空集合加错误串，组不存在、重复折叠、空白键都会被静默忽略，新增订阅还可能冲掉既有折叠选择。
 * 本件把每个出口钉成 sealed 分支：全展开 / 全折叠 / 部分展开 / 部分折叠 / 拒绝（带原因码与组键），
 * 消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；迁移规则（单击切换、一键折展、字典序稳定输出、
 * 幂等、默认展开集与显式状态合并、新增订阅保留旧态）见同包 [RssGroupFolder]。
 *
 * 〔边界口径〕空分组集合法成立：已知组为空时落 [AllCollapsed] 空集合（RSS 订阅分组空列表
 * 按全折叠口径展示），不返回 null、不造空白壳；拒绝态均带原因码、组键与拒绝前快照。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.rss` 非 import；同包类型可直接引用）。
 */

/**
 * 订阅分组折叠链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object RssFoldLimits {

    /**
     * 组内成员（订阅条数）登记口径下界；成员数不得为负，负数值属上游台账错误，不进本状态机。
     *
     * 〔W21 兜底〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS 分组成员数上下限条目
     * （切片-10 书架页、切片-25 卡片设计规格只定书目 / 卡片文案）；下界取 0 为计数口径天然起点，
     * 不存在可配阈值；规格补成员数上限口径后，以规格为准并回填本锚行。
     */
    const val MIN_MEMBER_COUNT: Int = 0
}

/**
 * 单个订阅分组快照：组键、成员数、默认展开标记；只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property key 分组稳定键（归一形式；空白键在入口即拒收，不落空白分组）
 * @property memberCount 组内订阅条数（台账登记口径，不得小于 [RssFoldLimits.MIN_MEMBER_COUNT]）
 * @property defaultExpanded `true` 表示首帧默认展开；`false` 表示首帧默认折叠
 */
data class RssFoldGroup(
    val key: String,
    val memberCount: Int,
    val defaultExpanded: Boolean,
)

/**
 * 折叠 / 展开拒绝原因码封闭集合。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；细节说明进 [RssGroupFoldState.Rejected.detail]，码本身不散落魔法字符串。
 */
enum class RssFoldRejectReason {

    /** 折叠 / 展开目标组键不在当前已知组集合内；显式拒绝，不静默忽略。 */
    UNKNOWN_GROUP_KEY,

    /** 组键为空白串（null 不入类型，空白在入口即拒收）。 */
    BLANK_GROUP_KEY,

    /** 重复折叠请求：目标组已处于折叠态，再次显式折叠被拒收；状态回滚到拒绝前快照。 */
    REPEATED_COLLAPSE,
}

/**
 * 订阅分组折叠状态封闭集合（不可变快照；一切迁移只走 [RssGroupFolder.reduce]）。
 *
 * 〔不可变承诺〕各状态持有的组键集合一律为快照副本：外部改原始 Set 不影响状态内集合，
 * 也不允许在状态上就地增删；派生新态由 reducer 返回新实例。
 *
 * 〔视图口径〕折叠记忆内部以折叠集为准；[Expanded] 为同一部分态的已展开键视图，
 * 由 [RssGroupFolder] 投影导出，两侧携带的组键集互为已知集的补集。
 */
sealed interface RssGroupFoldState {

    /**
     * 全展开：当前已知组集合内没有任何组处于折叠态。
     *
     * @property knownKeys 当前已登记的组键全集（快照，字典序无关；对外输出走排序函数）
     */
    data class AllExpanded(val knownKeys: Set<String>) : RssGroupFoldState

    /**
     * 全折叠：当前已知组键全集均在折叠态；空分组集合法成立，此时 [knownKeys] 为空集合。
     *
     * @property knownKeys 当前已登记并折叠的组键全集（快照）
     */
    data class AllCollapsed(val knownKeys: Set<String>) : RssGroupFoldState

    /**
     * 部分展开：携带已展开组键集；集合外的已知组处于折叠态。
     *
     * @property knownKeys 当前已登记的组键全集（快照）
     * @property expandedKeys 展开中的组键集合（快照）；必为 [knownKeys] 子集，可为空集 / 全集
     */
    data class Expanded(
        val knownKeys: Set<String>,
        val expandedKeys: Set<String>,
    ) : RssGroupFoldState

    /**
     * 部分折叠：携带已折叠组键集；集合外的已知组处于展开态。
     *
     * @property knownKeys 当前已登记的组键全集（快照）
     * @property collapsedKeys 折叠中的组键集合（快照）；必为 [knownKeys] 子集，可为空集 / 全集
     */
    data class Collapsed(
        val knownKeys: Set<String>,
        val collapsedKeys: Set<String>,
    ) : RssGroupFoldState

    /**
     * 显式拒绝：未知组键 / 空白键 / 重复折叠请求被拒收，不静默忽略、不回退默认态。
     *
     * @property reason 拒绝原因码
     * @property groupKey 触发拒绝的组键；空白键场景保留原始入参供提示与断言，可能为空串
     * @property detail 人类可读的拒收细节，供提示与单测逐字断言
     * @property previous 拒绝前的折叠状态快照；拒绝发生在首帧前时为 null
     */
    data class Rejected(
        val reason: RssFoldRejectReason,
        val groupKey: String?,
        val detail: String,
        val previous: RssGroupFoldState?,
    ) : RssGroupFoldState
}

/**
 * 折叠 / 展开事件封闭集合；reducer 只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件携带必要参数，不持有平台类型；组键为稳定字符串。
 */
sealed interface RssGroupFoldEvent {

    /** 单击切换单组：折叠者展开、展开者折叠；目标未知 / 空白时落 [RssGroupFoldState.Rejected]。 */
    data class ToggleGroup(val key: String) : RssGroupFoldEvent

    /** 显式折叠单个已知组；目标未知 / 空白拒收；已折叠再折叠按重复折叠请求拒收。 */
    data class CollapseGroup(val key: String) : RssGroupFoldEvent

    /** 显式展开单个已知组；目标未知 / 空白拒收；已展开再展开幂等无操作。 */
    data class ExpandGroup(val key: String) : RssGroupFoldEvent

    /** 全展开一键：清空折叠记忆，已知组集合不变。 */
    data object ExpandAll : RssGroupFoldEvent

    /** 全折叠一键：已知组集合整体进入折叠态。 */
    data object CollapseAll : RssGroupFoldEvent

    /**
     * 登记一个新分组（含订阅新增落组）；新组按其默认展开标记落位，既有组的折叠记忆按组键保留。
     *
     * @property key 稳定组键；空白拒收
     * @property memberCount 组内订阅条数；仅登记进分组快照，不改写既有组折叠态
     * @property defaultExpanded 新组首帧默认展开标记
     */
    data class GroupAdded(
        val key: String,
        val memberCount: Int,
        val defaultExpanded: Boolean,
    ) : RssGroupFoldEvent
}
