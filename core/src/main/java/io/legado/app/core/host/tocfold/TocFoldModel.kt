package io.legado.app.core.host.tocfold

/**
 * 目录层级折叠状态机模型（目录面板 · 折叠态）。纯 JVM 纯数据，不持有任何 UI / 平台
 * 类型；本包独立声明自己的标记与状态枚举，不引用其他 host 包。
 *
 * 两级记忆约定：[FoldState.collapsed] 只记录每个节点自身的折叠态；父级折叠对子树的
 * 遮蔽是派生结果，折叠父节点时绝不改写子节点各自的 collapsed 标记，因此展开父节点
 * 后子节点能恢复各自原折叠态。
 */

/**
 * 目录节点。
 *
 * @property id 节点唯一标识。
 * @property title 展示标题。
 * @property depth 层级深度，从 0 起；与父级深度不衔接时按非法深度降级。
 * @property parentId 父节点 id；null 表示根级。
 */
data class TocNode(
    val id: String,
    val title: String,
    val depth: Int,
    val parentId: String?,
)

/**
 * 折叠快照（不可变，外部只读）。
 *
 * @property nodes 归一化后的全量节点，保持原始输入序。
 * @property collapsed 各自显式折叠的节点 id 集合（第一级记忆：节点自身折叠态）。
 * @property visibleIds 派生可见节点 id 序，与原始输入序一致。
 */
data class FoldState(
    val nodes: List<TocNode>,
    val collapsed: Set<String>,
    val visibleIds: List<String>,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocFoldHost]。 */
sealed interface FoldEvent {
    /** 目录数据就绪（全量替换）。 */
    data class DataReady(val nodes: List<TocNode>) : FoldEvent

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : FoldEvent

    /** 切换某节点折叠 / 展开；目标不存在不动作。 */
    data class Toggle(val id: String) : FoldEvent

    /** 展开全部：清空 collapsed。 */
    data object ExpandAll : FoldEvent

    /** 折叠全部：仅折叠确有子节点的节点。 */
    data object CollapseAll : FoldEvent

    /** 复位：清空节点与折叠态，回 Empty。 */
    data object Reset : FoldEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 目标节点不存在；[DEGRADED] 数据被降级处置。 */
enum class FoldMark { PLAIN, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 常规；[Degraded] 存在非法深度或 parentId 成环；[Empty] 零节点；
 * [Failed] 数据缺失 / 无法解释的坏状态。
 */
enum class FoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
