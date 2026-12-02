package io.legado.app.core.shelf

/**
 * 书架分组折叠迁移的拒绝原因码封闭集合。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，
 * 文案可改，原因码必须稳定；文案细节进各状态的 `detail` 字段，码本身不散落魔法字符串。
 *
 * 本文件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （core 纯度闸口径见 `data_scripts/check-core-purity.py:9-10,31`）。
 */
enum class FoldRejectReason {

    /** 折叠 / 展开目标组键不在当前已知组集合内；显式拒绝，不静默忽略。 */
    UNKNOWN_GROUP_KEY,

    /** 组键为空白串（null 不入类型，空白在入口即拒收）。 */
    BLANK_GROUP_KEY,

    /** 分组层级深度超过 [ShelfGroupFolder.MAX_GROUP_DEPTH]；拒绝登记，状态回滚到拒绝前。 */
    DEPTH_EXCEEDED,
}

/**
 * 折叠迁移内部失败原因码：不变量被破坏、状态不可修复时落 [ShelfGroupFoldState.Failed]，
 * 不允许用 null / 默认值兜底绕过。
 */
enum class FoldFailureReason {

    /** 折叠记忆集合与已知组键集合不一致（折叠了不存在的组）。 */
    STATE_CORRUPT,

    /** reducer 收到无法识别的事件变体（sealed 穷尽性失守）。 */
    UNKNOWN_EVENT,
}

/**
 * 书架分组折叠状态封闭集合（不可变快照；一切迁移只走 [ShelfGroupFolder.reduce]）。
 *
 * 〔分工〕本件只描述「哪些组折叠」的结论态，不持有书目、滚动位置、排序键；
 * 书目与生命周期归 [ShelfState]，排序归 [ShelfOrderPolicy]，分组归类归 [ShelfGroupPolicy]。
 *
 * 〔不可变承诺〕各状态持有的组键集合一律为快照副本：外部改原始 Set 不影响状态内集合，
 * 也不允许在状态上就地增删；派生新态由 reducer 返回新实例。
 *
 * 〔边界口径〕空组集合同样显式成态：已知组为空时落 [AllExpanded] 空集合，不返回 null、
 * 不造空白壳；拒绝 / 失败态均带原因码，禁静默降级。
 */
sealed interface ShelfGroupFoldState {

    /**
     * 全展开：当前已知组集合内没有任何组处于折叠态。
     *
     * @param groupKeys 当前已登记的组键全集（快照）；空书架 / 未登记分组时为空集合
     */
    data class AllExpanded(val groupKeys: Set<String>) : ShelfGroupFoldState

    /**
     * 部分折叠：仅 [collapsedKeys] 内的组折叠，集合外的已知组展开。
     *
     * @param groupKeys 当前已登记的组键全集（快照）
     * @param collapsedKeys 折叠中的组键集合（快照）；必为 [groupKeys] 的子集
     */
    data class PartiallyCollapsed(
        val groupKeys: Set<String>,
        val collapsedKeys: Set<String>,
    ) : ShelfGroupFoldState

    /**
     * 全部折叠：当前已知组键全集均在折叠态。
     *
     * @param groupKeys 当前已登记并折叠的组键全集（快照）
     */
    data class AllCollapsed(val groupKeys: Set<String>) : ShelfGroupFoldState

    /**
     * 超深拒绝：分组层级深度超过 [ShelfGroupFolder.MAX_GROUP_DEPTH]，登记被拒收。
     *
     * 为什么单独成支：深度越界是「输入结构越界」，与「目标组不存在」的用户操作错误分开，
     * 接入层可分别给提示；拒绝不改写既有折叠记忆，[previous] 保留拒绝前快照供回滚与审计。
     *
     * @param depth 被拒组申报的层级深度
     * @param maxDepth 当前允许的最大层级深度（锚定 reducer 常量）
     * @param reason 原因码，固定为 [FoldRejectReason.DEPTH_EXCEEDED]
     * @param previous 拒绝前的折叠状态快照；拒绝发生在首帧前时为 null
     */
    data class DepthRejected(
        val depth: Int,
        val maxDepth: Int,
        val reason: FoldRejectReason,
        val previous: ShelfGroupFoldState?,
    ) : ShelfGroupFoldState

    /**
     * 显式拒绝：未知组键 / 空白键等操作被拒收，不静默忽略、不回退默认态。
     *
     * @param reason 拒绝原因码（[FoldRejectReason.UNKNOWN_GROUP_KEY] / [FoldRejectReason.BLANK_GROUP_KEY]）
     * @param detail 人类可读的拒收细节，供提示与单测逐字断言
     * @param previous 拒绝前的折叠状态快照；拒绝发生在首帧前时为 null
     */
    data class Rejected(
        val reason: FoldRejectReason,
        val detail: String,
        val previous: ShelfGroupFoldState?,
    ) : ShelfGroupFoldState

    /**
     * 失败态：内部不变量被破坏、状态不可修复；后续事件不得在本态上继续推结论。
     *
     * 为什么不与 [Rejected] 合并：拒绝是合法边界输入被挡回，记忆仍可信；失败是内核自校验
     * 失守，需要上层复位后重新登记，二者处置路径不同。
     *
     * @param reason 失败原因码
     * @param message 失败细节（不含平台异常类型，保持纯 JVM 可复述）
     */
    data class Failed(
        val reason: FoldFailureReason,
        val message: String,
    ) : ShelfGroupFoldState
}

/**
 * 书架分组折叠事件封闭集合；reducer 只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件命名对齐既有 [ShelfAction] 体例（`core/.../shelf/ShelfReducer.kt:9-39`）：
 * 事件携带必要参数，不持有平台类型；组键为稳定字符串（口径同 [ShelfGroupPolicy.groupKey]）。
 */
sealed interface ShelfGroupFoldEvent {

    /** 折叠单个已知组；目标未知 / 空白时落 [ShelfGroupFoldState.Rejected]。 */
    data class CollapseGroup(val key: String) : ShelfGroupFoldEvent

    /** 展开单个已知组；目标未知 / 空白时落 [ShelfGroupFoldState.Rejected]。 */
    data class ExpandGroup(val key: String) : ShelfGroupFoldEvent

    /** 全展开：清空折叠记忆，已知组集合不变。 */
    data object ExpandAll : ShelfGroupFoldEvent

    /** 全折叠：已知组集合整体进入折叠态。 */
    data object CollapseAll : ShelfGroupFoldEvent

    /**
     * 登记一个新分组键；新组默认展开，不继承任何既有组的折叠记忆。
     *
     * @param key 稳定组键；空白拒收
     * @param depth 该组在分组树中的层级（根组为 0）；超过上限落 [ShelfGroupFoldState.DepthRejected]
     */
    data class GroupAdded(val key: String, val depth: Int) : ShelfGroupFoldEvent

    /** 摘除一个分组键；其余组的折叠记忆按组键稳定保留，不随删组复位。 */
    data class GroupRemoved(val key: String) : ShelfGroupFoldEvent
}
